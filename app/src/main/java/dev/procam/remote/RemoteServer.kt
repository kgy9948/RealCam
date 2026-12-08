package dev.procam.remote

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Camera side of RealConnect: listens on the local network while RealCam is in front and RealConnect is on,
 * lets one viewer in after the code handshake ([RemoteProto]), sends it preview JPEGs and state, takes its commands.
 * Connections from outside the local network are closed before a byte is read.
 */
class RemoteServer(private val ctx: Context, private val listener: Listener) {

    interface Listener {
        /** A viewer connected (name) or left (null). Called on a network thread. */
        fun onViewer(name: String?)
        /** The viewer's RealCam version ("" = before 1.0.5) and protocol, right after it connected (or was turned away). */
        fun onViewerVersion(name: String, version: String, compatible: Boolean) {}
        /** A command from the viewer. Called on a network thread. */
        fun onCommand(cmd: JSONObject)
    }

    @Volatile var port = 0; private set
    @Volatile private var server: ServerSocket? = null
    @Volatile private var code = "0000"
    @Volatile private var name = "RealCam"
    /** This phone's RealCam version, sent in HELLO. */
    private val appVersion: String = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: ""
    private val lockout = RemoteProto.Lockout()
    private val client = AtomicReference<Client?>(null)
    private val sendExec = Executors.newSingleThreadExecutor { r -> Thread(r, "RealCam-remote-tx") }
    private val frameBusy = AtomicBoolean(false)
    private var nsdReg: NsdManager.RegistrationListener? = null

    val running: Boolean get() = server != null
    val hasViewer: Boolean get() = client.get() != null

    private inner class Client(val sock: Socket, val out: DataOutputStream, val name: String) {
        fun close() { try { sock.close() } catch (_: Throwable) {} }
    }

    @Synchronized fun start(code: String, name: String) {
        this.code = code
        this.name = name
        if (server != null) return
        val s = try {
            ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(RemoteProto.DEFAULT_PORT)) }
        } catch (_: Throwable) {
            try { ServerSocket(0) } catch (_: Throwable) { return }
        }
        server = s
        port = s.localPort
        Thread({ acceptLoop(s) }, "RealCam-remote-accept").start()
        registerNsd()
    }

    @Synchronized fun stop() {
        unregisterNsd()
        try { server?.close() } catch (_: Throwable) {}
        server = null
        client.getAndSet(null)?.let { it.close(); listener.onViewer(null) }
    }

    /** New code: the current viewer is dropped and must pair again. */
    fun changeCode(c: String) {
        code = c
        client.getAndSet(null)?.let { it.close(); listener.onViewer(null) }
    }

    fun disconnectViewer() { client.getAndSet(null)?.let { it.close(); listener.onViewer(null) } }

    private fun acceptLoop(s: ServerSocket) {
        while (!s.isClosed) {
            val sock = try { s.accept() } catch (_: Throwable) { break }
            val addr = sock.inetAddress
            if (addr == null || !RemoteProto.isLocal(addr) || lockout.locked(addr.hostAddress ?: "")) {
                try { sock.close() } catch (_: Throwable) {}
                continue
            }
            Thread({ serve(sock) }, "RealCam-remote-rx").start()
        }
    }

    private fun serve(sock: Socket) {
        val who = sock.inetAddress.hostAddress ?: "?"
        var me: Client? = null
        try {
            sock.tcpNoDelay = true
            sock.soTimeout = 15_000
            val inp = DataInputStream(BufferedInputStream(sock.getInputStream()))
            val out = DataOutputStream(BufferedOutputStream(sock.getOutputStream(), 64 * 1024))
            val cn = RemoteProto.nonce()
            RemoteProto.write(out, RemoteProto.T_HELLO, JSONObject().put("v", RemoteProto.VERSION).put("name", name).put("n", cn).put("app", appVersion).toString())
            val auth = RemoteProto.read(inp)
            if (auth.type != RemoteProto.T_AUTH) { sock.close(); return }
            val j = JSONObject(auth.text)
            val vn = j.optString("n")
            val want = RemoteProto.proof(code, "v", cn, vn)
            if (vn.length < 16 || !RemoteProto.same(want, j.optString("p"))) {
                lockout.fail(who)
                RemoteProto.write(out, RemoteProto.T_DENY, JSONObject().put("why", if (lockout.locked(who)) "locked" else "code").toString())
                sock.close()
                return
            }
            lockout.ok(who)
            RemoteProto.write(out, RemoteProto.T_OK, JSONObject().put("p", RemoteProto.proof(code, "c", cn, vn)).toString())
            val viewerName = j.optString("name").take(40).ifBlank { who }
            // a viewer from before 1.0.5 sends no "v": it speaks protocol 1
            val compatible = j.optInt("v", 1) == RemoteProto.VERSION
            listener.onViewerVersion(viewerName, j.optString("app").take(20), compatible)
            if (!compatible) { sock.close(); return }
            me = Client(sock, out, viewerName)
            // One viewer at a time: the newest wins (an old one is often just a dead Wi-Fi link).
            client.getAndSet(me)?.close()
            frameBusy.set(false)
            listener.onViewer(viewerName)
            sock.soTimeout = 30_000   // the viewer pings every few seconds
            while (true) {
                val f = RemoteProto.read(inp)
                when (f.type) {
                    RemoteProto.T_CMD -> try { listener.onCommand(JSONObject(f.text)) } catch (_: Throwable) {}
                    RemoteProto.T_PING -> Unit
                    else -> Unit
                }
            }
        } catch (_: Throwable) {
        } finally {
            try { sock.close() } catch (_: Throwable) {}
            if (me != null && client.compareAndSet(me, null)) listener.onViewer(null)
        }
    }

    /** Whether a new preview frame would be sent now (skip the JPEG work otherwise). */
    fun wantsFrame(): Boolean = client.get() != null && !frameBusy.get()

    fun sendFrame(jpeg: ByteArray) = send(RemoteProto.T_JPEG, jpeg, frame = true)

    fun sendState(json: String) = send(RemoteProto.T_STATE, json.toByteArray(Charsets.UTF_8), frame = false)

    fun sendThumb(meta: String, jpeg: ByteArray) = send(RemoteProto.T_THUMB, RemoteProto.packThumb(meta, jpeg), frame = false)

    fun sendShot(meta: String, jpeg: ByteArray) = send(RemoteProto.T_SHOT, RemoteProto.packThumb(meta, jpeg), frame = false)

    private fun send(type: Int, payload: ByteArray, frame: Boolean) {
        val c = client.get() ?: return
        if (frame && !frameBusy.compareAndSet(false, true)) return
        try {
            sendExec.execute {
                try { RemoteProto.write(c.out, type, payload) } catch (_: Throwable) {
                    c.close()
                } finally { if (frame) frameBusy.set(false) }
            }
        } catch (_: Throwable) { if (frame) frameBusy.set(false) }
    }

    fun release() { stop(); sendExec.shutdownNow() }

    // ------------------------------------------------------------------ discovery

    private fun registerNsd() {
        val nsd = ctx.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
        val info = NsdServiceInfo().apply {
            serviceName = "RealCam $name".take(60)
            serviceType = RemoteProto.SERVICE_TYPE
            port = this@RemoteServer.port
        }
        val l = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(i: NsdServiceInfo) {}
            override fun onRegistrationFailed(i: NsdServiceInfo, e: Int) {}
            override fun onServiceUnregistered(i: NsdServiceInfo) {}
            override fun onUnregistrationFailed(i: NsdServiceInfo, e: Int) {}
        }
        try { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, l); nsdReg = l } catch (_: Throwable) {}
    }

    private fun unregisterNsd() {
        val l = nsdReg ?: return
        nsdReg = null
        try { (ctx.getSystemService(Context.NSD_SERVICE) as? NsdManager)?.unregisterService(l) } catch (_: Throwable) {}
    }

    companion object {
        /** This device's local-network IPv4 addresses (Wi-Fi, hotspot, Ethernet), for the pairing QR code. */
        fun localAddresses(): List<String> = try {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .sortedBy { n -> listOf("wlan", "swlan", "ap", "eth").indexOfFirst { n.name.startsWith(it) }.let { if (it < 0) 9 else it } }
                .flatMap { n -> n.inetAddresses.toList() }
                .filterIsInstance<java.net.Inet4Address>()
                .filter { RemoteProto.isLocal(it) && !it.isLoopbackAddress && !it.isLinkLocalAddress }
                .mapNotNull { it.hostAddress }
                .distinct()
        } catch (_: Throwable) { emptyList() }
    }
}
