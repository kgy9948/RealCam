package dev.procam.media

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.util.concurrent.Executors

/** Decodes QR codes from small grey preview frames on its own thread (ZXing, no Play services). */
class QrScanner(private val onResult: (String) -> Unit) {
    private val exec = Executors.newSingleThreadExecutor { r -> Thread(r, "RealCam-QR").apply { priority = Thread.MIN_PRIORITY } }
    private val reader = QRCodeReader()
    private val hints = mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE))

    /** [done] runs when the frame has been looked at, found or not. */
    fun submit(lum: ByteArray, w: Int, h: Int, done: () -> Unit) {
        try {
            exec.execute {
                try {
                    val src = PlanarYUVLuminanceSource(lum, w, h, 0, 0, w, h, false)
                    val text = reader.decode(BinaryBitmap(HybridBinarizer(src)), hints).text
                    if (!text.isNullOrBlank()) onResult(text)
                } catch (_: Throwable) {
                } finally {
                    reader.reset()
                    done()
                }
            }
        } catch (_: Throwable) { done() }
    }

    fun release() { exec.shutdownNow() }
}

/** What a scanned QR text is and what tapping it does (unit tested). */
object QrText {
    enum class Kind { LINK, WIFI, PHONE, EMAIL, MAP, TEXT, REMOTE }
    data class Info(val kind: Kind, val title: String, val openUri: String?, val copyText: String)

    fun describe(raw: String): Info {
        val t = raw.trim()
        val lower = t.lowercase()
        dev.procam.remote.RemoteProto.Link.parse(t)?.let { l ->
            return Info(Kind.REMOTE, "RealConnect · " + l.name.ifBlank { "RealCam" }, null, t)
        }
        return when {
            lower.startsWith("http://") || lower.startsWith("https://") -> {
                val rest = t.substringAfter("://")
                val host = rest.substringBefore('/').substringBefore('?').substringBefore('#').removePrefix("www.")
                Info(Kind.LINK, host.ifEmpty { t }, t, t)
            }
            lower.startsWith("www.") -> Info(Kind.LINK, t.substringBefore('/').removePrefix("www."), "https://$t", t)
            lower.startsWith("wifi:") -> {
                val ssid = field(t, "S") ?: "Wi-Fi"
                val pass = field(t, "P")
                Info(Kind.WIFI, ssid, null, pass ?: ssid)
            }
            lower.startsWith("tel:") -> Info(Kind.PHONE, t.substring(4), t, t.substring(4))
            lower.startsWith("mailto:") -> Info(Kind.EMAIL, t.substring(7).substringBefore('?'), t, t.substring(7).substringBefore('?'))
            lower.startsWith("geo:") -> Info(Kind.MAP, t.substring(4).substringBefore('?'), t, t)
            else -> Info(Kind.TEXT, t.lineSequence().first().take(40), null, t)
        }
    }

    /** One field of a "WIFI:T:WPA;S:name;P:pass;;" code, with \; \: \\ escapes undone. */
    private fun field(t: String, key: String): String? {
        val body = t.substringAfter(':')
        var i = 0
        while (i < body.length) {
            val start = i
            val sb = StringBuilder()
            while (i < body.length && body[i] != ';') {
                if (body[i] == '\\' && i + 1 < body.length) { sb.append(body[i + 1]); i += 2 } else { sb.append(body[i]); i++ }
            }
            i++
            val part = sb.toString()
            if (part.startsWith("$key:") && start < body.length) return part.substring(key.length + 1)
        }
        return null
    }
}
