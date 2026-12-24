package dev.procam.remote


import dev.procam.tx
import dev.procam.txf
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors

/** Viewer side of RealConnect: one connection to a camera phone. Callbacks arrive on network threads. */
class RemoteClient(private val listener: Listener) {
    /** This device's RealCam version, sent to the camera so either side can ask the older one to update. */
    @Volatile var appVersion: String = dev.procam.UpdateCheck.current

    interface Listener {
        fun onConnected(cameraName: String)
        /** The camera phone's RealCam version ("" = before 1.0.5), right after [onConnected]. */
        fun onCameraVersion(version: String) {}
        fun onFrame(bmp: Bitmap)
        fun onState(state: JSONObject)
        /** A RealConnect gallery picture (thumbnail, or the big one with "big": true). */
        fun onThumb(meta: JSONObject, bmp: Bitmap?) {}
        /** A shot just taken: its JPEG bytes start at [at] in [data]. */
        fun onShot(meta: JSONObject, data: ByteArray, at: Int) {}
        /** The link ended; [why] is a user-facing reason (null after [close]). */
        fun onClosed(why: String?)
    }

    @Volatile private var sock: Socket? = null
    @Volatile private var out: DataOutputStream? = null
    @Volatile private var closedByUs = false
    /** Bytes and preview frames received so far (for the viewer's rate readout). */
    val bytesIn = java.util.concurrent.atomic.AtomicLong(0)
    val framesIn = java.util.concurrent.atomic.AtomicLong(0)
    /** The camera address that answered. */
    @Volatile var connectedHost: String? = null; private set
    private val tx = Executors.newSingleThreadExecutor { r -> Thread(r, "RawEye-viewer-tx") }

    /** Tries each host in turn; reports through the listener. */
    fun connect(hosts: List<String>, port: Int, code: String, myName: String) {
        closedByUs = false
        Thread({ run(hosts, port, code, myName) }, "RawEye-viewer-rx").start()
    }

    private fun run(hosts: List<String>, port: Int, code: String, myName: String) {
        var why: String? = tx("카메라에 연결할 수 없습니다. 같은 Wi-Fi(또는 핫스폿)에 있는지 확인하세요.")
        var s: Socket? = null
        for (h in hosts) {
            if (closedByUs) return
            try {
                val addr = InetAddress.getByName(h)
                if (!RemoteProto.isLocal(addr)) { why = txf("로컬 네트워크 주소가 아닙니다 ({0}). RealConnect는 같은 네트워크 안에서만 씁니다.", h); continue }
                val t = Socket()
                t.connect(InetSocketAddress(addr, port), 4000)
                s = t
                break
            } catch (_: Throwable) {}
        }
        if (s == null) { if (!closedByUs) listener.onClosed(why); return }
        sock = s
        connectedHost = s.inetAddress?.hostAddress
        try {
            s.tcpNoDelay = true
            s.soTimeout = 15_000
            val inp = DataInputStream(BufferedInputStream(s.getInputStream(), 128 * 1024))
            val o = DataOutputStream(BufferedOutputStream(s.getOutputStream()))
            val hello = RemoteProto.read(inp)
            if (hello.type != RemoteProto.T_HELLO) throw IllegalStateException()
            val hj = JSONObject(hello.text)
            val camApp = hj.optString("app")
            if (hj.optInt("v") != RemoteProto.VERSION) {
                val camOlder = hj.optInt("v") < RemoteProto.VERSION
                why = if (camOlder) txf("카메라 폰의 RawEye({0})이 이 기기({1})보다 이전 버전이라 연결할 수 없습니다. 카메라 폰에서 설정 › 정보 › 업데이트로 최신 버전을 받으세요.",
                        camApp.ifBlank { tx("1.0.4 이하") }, appVersion)
                    else txf("이 기기의 RawEye({0})이 카메라 폰({1})보다 이전 버전이라 연결할 수 없습니다. 이 기기의 RawEye를 최신 버전으로 업데이트하세요.",
                        appVersion, camApp.ifBlank { "?" })
                throw IllegalStateException()
            }
            val cn = hj.optString("n")
            val vn = RemoteProto.nonce()
            RemoteProto.write(o, RemoteProto.T_AUTH, JSONObject().put("n", vn).put("p", RemoteProto.proof(code, "v", cn, vn)).put("name", myName)
                .put("v", RemoteProto.VERSION).put("app", appVersion).toString())
            val ans = RemoteProto.read(inp)
            when (ans.type) {
                RemoteProto.T_OK -> {
                    val p = JSONObject(ans.text).optString("p")
                    if (!RemoteProto.same(p, RemoteProto.proof(code, "c", cn, vn))) {
                        why = tx("카메라 확인에 실패했습니다. 코드를 다시 확인하세요.")
                        throw IllegalStateException()
                    }
                }
                RemoteProto.T_DENY -> {
                    why = if (JSONObject(ans.text).optString("why") == "locked") tx("코드가 여러 번 틀려 1분 동안 연결이 막혔습니다.")
                    else tx("연결 코드가 맞지 않습니다.")
                    throw IllegalStateException()
                }
                else -> throw IllegalStateException()
            }
            out = o
            listener.onConnected(hj.optString("name").ifBlank { "RawEye" })
            listener.onCameraVersion(camApp)
            why = tx("카메라와의 연결이 끊겼습니다. 카메라 폰에서 RawEye가 켜져 있는지 확인하세요.")
            Thread({ pinger(o) }, "RawEye-viewer-ping").start()
            val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
            while (true) {
                val f = RemoteProto.read(inp)
                when (f.type) {
                    RemoteProto.T_JPEG -> {
                        bytesIn.addAndGet(f.payload.size.toLong()); framesIn.incrementAndGet()
                        BitmapFactory.decodeByteArray(f.payload, 0, f.payload.size, opts)?.let { listener.onFrame(it) }
                    }
                    RemoteProto.T_SHOT -> try {
                        bytesIn.addAndGet(f.payload.size.toLong())
                        val (meta, at) = RemoteProto.unpackThumb(f.payload) ?: continue
                        listener.onShot(JSONObject(meta), f.payload, at)
                    } catch (_: Throwable) {}
                    RemoteProto.T_STATE -> try { listener.onState(JSONObject(f.text)) } catch (_: Throwable) {}
                    RemoteProto.T_THUMB -> try {
                        val (meta, at) = RemoteProto.unpackThumb(f.payload) ?: continue
                        val bmp = if (f.payload.size > at) BitmapFactory.decodeByteArray(f.payload, at, f.payload.size - at, opts) else null
                        listener.onThumb(JSONObject(meta), bmp)
                    } catch (_: Throwable) {}
                    else -> Unit
                }
            }
        } catch (_: Throwable) {
        } finally {
            try { s.close() } catch (_: Throwable) {}
            out = null
            sock = null
            listener.onClosed(if (closedByUs) null else why)
        }
    }

    private fun pinger(o: DataOutputStream) {
        while (out === o) {
            try { Thread.sleep(4000) } catch (_: InterruptedException) { return }
            if (out !== o) return
            try { tx.execute { try { RemoteProto.write(o, RemoteProto.T_PING, ByteArray(0)) } catch (_: Throwable) {} } } catch (_: Throwable) { return }
        }
    }

    fun send(cmd: JSONObject) {
        val o = out ?: return
        try { tx.execute { try { RemoteProto.write(o, RemoteProto.T_CMD, cmd.toString()) } catch (_: Throwable) {} } } catch (_: Throwable) {}
    }

    fun close() {
        closedByUs = true
        out = null
        try { sock?.close() } catch (_: Throwable) {}
    }

    fun release() { close(); tx.shutdownNow() }
}

/** Finds RealCam cameras on the local network (DNS-SD). [onChange] gets the whole list, on a network thread. */
class RemoteFinder(ctx: Context, private val onChange: (List<Found>) -> Unit) {
    data class Found(val name: String, val host: String, val port: Int)

    private val nsd = ctx.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val found = LinkedHashMap<String, Found>()
    private var disc: NsdManager.DiscoveryListener? = null
    private val resolveExec = Executors.newSingleThreadExecutor()

    fun start() {
        val m = nsd ?: return
        if (disc != null) return
        val l = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(t: String) {}
            override fun onDiscoveryStopped(t: String) {}
            override fun onStartDiscoveryFailed(t: String, e: Int) {}
            override fun onStopDiscoveryFailed(t: String, e: Int) {}
            override fun onServiceFound(info: NsdServiceInfo) { resolveExec.execute { resolve(m, info) } }
            override fun onServiceLost(info: NsdServiceInfo) {
                synchronized(found) { found.remove(info.serviceName) }
                publish()
            }
        }
        try { m.discoverServices(RemoteProto.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, l); disc = l } catch (_: Throwable) {}
    }

    @Suppress("DEPRECATION")
    private fun resolve(m: NsdManager, info: NsdServiceInfo) {
        val latch = java.util.concurrent.CountDownLatch(1)
        try {
            m.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(i: NsdServiceInfo, e: Int) { latch.countDown() }
                override fun onServiceResolved(i: NsdServiceInfo) {
                    val h = i.host
                    if (h != null && RemoteProto.isLocal(h)) {
                        val name = i.serviceName.removePrefix("RawEye ").removePrefix("RealCam ").ifBlank { "RawEye" }
                        synchronized(found) { found[i.serviceName] = Found(name, h.hostAddress ?: "", i.port) }
                        publish()
                    }
                    latch.countDown()
                }
            })
            latch.await(5, java.util.concurrent.TimeUnit.SECONDS)
        } catch (_: Throwable) {}
    }

    private fun publish() = onChange(synchronized(found) { found.values.toList() })

    fun stop() {
        val l = disc ?: return
        disc = null
        try { nsd?.stopServiceDiscovery(l) } catch (_: Throwable) {}
        synchronized(found) { found.clear() }
    }

    fun release() { stop(); resolveExec.shutdownNow() }
}
