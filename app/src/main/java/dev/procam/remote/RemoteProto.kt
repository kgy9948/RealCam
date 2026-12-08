package dev.procam.remote

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * RealConnect wire format and the checks around it. Plain Kotlin (no Android), so it is unit tested.
 *
 * One TCP connection per viewer. Every message is a frame: 1 byte type, 4 bytes big-endian length, payload.
 * Handshake (both sides prove they know the 4-digit code, the code itself never crosses the network):
 *   camera → viewer  HELLO  {"v":1,"name":…,"n":<camera nonce>,"app":<RealCam versionName, since 1.0.5>}
 *   viewer → camera  AUTH   {"n":<viewer nonce>,"p":proof(code,"v",cameraNonce,viewerNonce),"name":…,"v":1,"app":…}
 *   camera → viewer  OK     {"p":proof(code,"c",cameraNonce,viewerNonce)}   or  DENY {"why":…}
 * then camera → viewer STATE (JSON) and JPEG frames; viewer → camera CMD (JSON).
 */
object RemoteProto {
    const val VERSION = 1
    const val SERVICE_TYPE = "_realcam._tcp."
    const val DEFAULT_PORT = 48620
    const val SCHEME = "realcam-rv"

    const val T_HELLO = 1
    const val T_AUTH = 2
    const val T_OK = 3
    const val T_DENY = 4
    const val T_STATE = 5
    const val T_JPEG = 6
    const val T_CMD = 7
    const val T_PING = 8
    /** RealConnect gallery: [2-byte JSON length][JSON {"id","i","n","video","name","big"}][JPEG]. */
    const val T_THUMB = 9
    /** A shot just taken on the camera phone (same framing as [T_THUMB]): review on the viewer, maybe saved there. */
    const val T_SHOT = 10

    /**
     * Whether RealCam [a] is older than [b] ("1.0.10" > "1.0.9"). A blank version is a RealCam from before 1.0.5,
     * which did not send its version: older than any version that did.
     */
    fun olderApp(a: String, b: String): Boolean {
        if (a.isBlank() || b.isBlank()) return a.isBlank() && b.isNotBlank()
        fun parts(s: String) = s.trim().removePrefix("v").split('.', '-', '+').map { p -> p.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
        val x = parts(a); val y = parts(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d < 0
        }
        return false
    }

    fun packThumb(meta: String, jpeg: ByteArray): ByteArray {
        val m = meta.toByteArray(Charsets.UTF_8)
        require(m.size < 65536)
        return ByteArray(2 + m.size + jpeg.size).also { b ->
            b[0] = (m.size ushr 8).toByte(); b[1] = m.size.toByte()
            System.arraycopy(m, 0, b, 2, m.size); System.arraycopy(jpeg, 0, b, 2 + m.size, jpeg.size)
        }
    }
    /** (meta JSON text, JPEG offset) of a [T_THUMB] payload, or null if it is malformed. */
    fun unpackThumb(p: ByteArray): Pair<String, Int>? {
        if (p.size < 2) return null
        val n = ((p[0].toInt() and 0xff) shl 8) or (p[1].toInt() and 0xff)
        if (2 + n > p.size) return null
        return String(p, 2, n, Charsets.UTF_8) to (2 + n)
    }

    /** Biggest frame either side accepts (a 960 px preview JPEG is ~100 KB; an original photo sent for saving up to 24 MB). */
    const val MAX_FRAME = 24 * 1024 * 1024

    /** Wrong codes from one address before it is shut out for [LOCK_MS]. */
    const val MAX_FAILS = 5
    const val LOCK_MS = 60_000L

    class Frame(val type: Int, val payload: ByteArray) {
        val text: String get() = String(payload, Charsets.UTF_8)
    }

    fun write(out: DataOutputStream, type: Int, payload: ByteArray) {
        require(payload.size <= MAX_FRAME)
        synchronized(out) {
            out.writeByte(type)
            out.writeInt(payload.size)
            out.write(payload)
            out.flush()
        }
    }

    fun write(out: DataOutputStream, type: Int, text: String) = write(out, type, text.toByteArray(Charsets.UTF_8))

    fun read(inp: DataInputStream): Frame {
        val type = inp.readUnsignedByte()
        val len = inp.readInt()
        if (len < 0 || len > MAX_FRAME) throw IOException("bad frame length $len")
        val buf = ByteArray(len)
        inp.readFully(buf)
        return Frame(type, buf)
    }

    private val rng = SecureRandom()

    fun nonce(): String = ByteArray(16).also { rng.nextBytes(it) }.joinToString("") { "%02x".format(it) }

    /** A fresh 4-digit pairing code (0000–9999). */
    fun newCode(): String = "%04d".format(rng.nextInt(10_000))

    fun validCode(c: String): Boolean = c.length == 4 && c.all { it in '0'..'9' }

    /** HMAC-SHA256(code, role|cameraNonce|viewerNonce) as hex. [role] "v" = viewer's proof, "c" = camera's. */
    fun proof(code: String, role: String, cameraNonce: String, viewerNonce: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(("RealCam-remote:$code").toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal("$role|$cameraNonce|$viewerNonce".toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    /** Constant-time comparison of two proofs. */
    fun same(a: String, b: String): Boolean = MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

    /**
     * Whether [a] is on the local network: private IPv4 (10/8, 172.16/12, 192.168/16), carrier-grade NAT hotspot
     * ranges are NOT included, link-local, loopback, or IPv6 unique-local (fc00::/7) / link-local.
     */
    fun isLocal(a: InetAddress): Boolean {
        if (a.isLoopbackAddress || a.isLinkLocalAddress) return true
        return when (a) {
            is Inet4Address -> a.isSiteLocalAddress
            is Inet6Address -> {
                val b0 = a.address[0].toInt() and 0xFF
                (b0 and 0xFE) == 0xFC || a.isSiteLocalAddress || isMappedLocal(a)
            }
            else -> false
        }
    }

    private fun isMappedLocal(a: Inet6Address): Boolean {
        val b = a.address
        val mapped = (0 until 10).all { b[it].toInt() == 0 } && b[10].toInt() == -1 && b[11].toInt() == -1
        if (!mapped) return false
        return isLocal(InetAddress.getByAddress(b.copyOfRange(12, 16)))
    }

    /** What a pairing QR code holds: where the camera listens, its code, and its name. */
    data class Link(val hosts: List<String>, val port: Int, val code: String, val name: String) {
        fun toUri(): String = "$SCHEME://${hosts.joinToString(",")}:$port?c=$code&n=" + URLEncoder.encode(name, "UTF-8")

        companion object {
            /** Parses [toUri] output; null for anything else (wrong scheme, bad port or code). */
            fun parse(text: String): Link? {
                val t = text.trim()
                if (!t.startsWith("$SCHEME://", ignoreCase = true)) return null
                val rest = t.substring(SCHEME.length + 3)
                val authority = rest.substringBefore('?')
                val query = rest.substringAfter('?', "")
                val colon = authority.lastIndexOf(':')
                if (colon <= 0) return null
                val port = authority.substring(colon + 1).toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
                val hosts = authority.substring(0, colon).split(',').map { it.trim() }.filter { it.isNotEmpty() && validHost(it) }
                if (hosts.isEmpty()) return null
                val params = query.split('&').mapNotNull {
                    val k = it.substringBefore('=', "")
                    if (k.isEmpty()) null else k to (try { URLDecoder.decode(it.substringAfter('='), "UTF-8") } catch (_: Throwable) { "" })
                }.toMap()
                val code = params["c"]?.takeIf { validCode(it) } ?: return null
                return Link(hosts, port, code, params["n"].orEmpty().take(40))
            }

            /** Literal IPv4 / bracket-less IPv6 only: a QR code must not send the viewer to a host name. */
            private fun validHost(h: String): Boolean {
                val v4 = h.split('.')
                if (v4.size == 4 && v4.all { p -> p.toIntOrNull()?.let { it in 0..255 } == true && p.isNotEmpty() }) return true
                return h.contains(':') && h.all { it.isLetterOrDigit() || it == ':' || it == '%' || it == '.' }
            }
        }
    }

    /** Counts wrong codes per address; [now] is injectable for tests. */
    class Lockout(private val now: () -> Long = System::currentTimeMillis) {
        private val fails = HashMap<String, Pair<Int, Long>>()

        @Synchronized fun locked(addr: String): Boolean {
            val (n, at) = fails[addr] ?: return false
            if (now() - at > LOCK_MS) { fails.remove(addr); return false }
            return n >= MAX_FAILS
        }

        @Synchronized fun fail(addr: String) {
            val (n, at) = fails[addr] ?: (0 to now())
            fails[addr] = (if (now() - at > LOCK_MS) 1 else n + 1) to now()
        }

        @Synchronized fun ok(addr: String) { fails.remove(addr) }
    }
}

/** A QR code image for [text] (black on white, with a quiet zone). */
fun qrBitmap(text: String, size: Int): android.graphics.Bitmap? = try {
    val m = com.google.zxing.qrcode.QRCodeWriter().encode(text, com.google.zxing.BarcodeFormat.QR_CODE, size, size,
        mapOf(com.google.zxing.EncodeHintType.MARGIN to 2))
    val px = IntArray(m.width * m.height) { i -> if (m.get(i % m.width, i / m.width)) 0xFF000000.toInt() else -1 }
    android.graphics.Bitmap.createBitmap(px, m.width, m.height, android.graphics.Bitmap.Config.ARGB_8888)
} catch (_: Throwable) { null }
