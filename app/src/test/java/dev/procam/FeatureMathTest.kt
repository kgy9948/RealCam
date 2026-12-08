package dev.procam

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import dev.procam.camera.ExifMath
import dev.procam.media.LocationMath
import dev.procam.media.QrScanner
import dev.procam.media.QrText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class FeatureMathTest {

    @Test fun mirrorIsAnInvolution() {
        for (o in 1..8) assertEquals(o, ExifMath.mirrored(ExifMath.mirrored(o)))
        assertEquals(2, ExifMath.mirrored(1))
        assertEquals(5, ExifMath.mirrored(6))   // portrait selfie (sensor 270 → saved rotate 90): transpose
        assertEquals(7, ExifMath.mirrored(8))
        assertEquals(4, ExifMath.mirrored(3))
    }

    /** Applying the EXIF orientation to a pixel grid, then checking the mirrored tag is a left-right flip of the display. */
    @Test fun mirroredOrientationFlipsTheDisplayedPicture() {
        val w = 3; val h = 2
        val px = Array(h) { y -> IntArray(w) { x -> y * w + x } }
        for (o in listOf(1, 3, 6, 8)) {
            val shown = display(px, o)
            val mirrored = display(px, ExifMath.mirrored(o))
            for (y in shown.indices) assertTrue("o=$o", shown[y].reversedArray().contentEquals(mirrored[y]))
        }
    }

    /** Upright picture a viewer shows for EXIF orientation [o] (TIFF definitions). */
    private fun display(p: Array<IntArray>, o: Int): Array<IntArray> {
        val h = p.size; val w = p[0].size
        fun at(x: Int, y: Int) = p[y][x]
        return when (o) {
            1 -> Array(h) { y -> IntArray(w) { x -> at(x, y) } }
            2 -> Array(h) { y -> IntArray(w) { x -> at(w - 1 - x, y) } }
            3 -> Array(h) { y -> IntArray(w) { x -> at(w - 1 - x, h - 1 - y) } }
            4 -> Array(h) { y -> IntArray(w) { x -> at(x, h - 1 - y) } }
            5 -> Array(w) { y -> IntArray(h) { x -> at(y, x) } }                       // transpose
            6 -> Array(w) { y -> IntArray(h) { x -> at(y, h - 1 - x) } }               // rotate 90 CW
            7 -> Array(w) { y -> IntArray(h) { x -> at(w - 1 - y, h - 1 - x) } }       // transverse
            8 -> Array(w) { y -> IntArray(h) { x -> at(w - 1 - y, x) } }               // rotate 270 CW
            else -> error("o")
        }
    }

    @Test fun locationFixChoice() {
        val s = 1_000_000_000L
        assertTrue(LocationMath.fresh(0, 9 * 60 * s))
        assertFalse(LocationMath.fresh(0, 11 * 60 * s))
        assertTrue(LocationMath.better(10 * s, 5f, 0, 20f))      // newer and more accurate
        assertFalse(LocationMath.better(10 * s, 50f, 0, 20f))    // newer but worse, only 10 s
        assertTrue(LocationMath.better(20 * s, 50f, 0, 20f))     // worse but 20 s newer
    }

    @Test fun qrTextKinds() {
        assertEquals(QrText.Kind.LINK, QrText.describe("https://www.example.com/a?b=1").kind)
        assertEquals("example.com", QrText.describe("https://www.example.com/a?b=1").title)
        val wifi = QrText.describe("WIFI:T:WPA;S:My\\;Net;P:pa\\:ss;;")
        assertEquals(QrText.Kind.WIFI, wifi.kind)
        assertEquals("My;Net", wifi.title)
        assertEquals("pa:ss", wifi.copyText)
        assertNull(wifi.openUri)
        assertEquals(QrText.Kind.PHONE, QrText.describe("tel:010-1234-5678").kind)
        assertEquals(QrText.Kind.TEXT, QrText.describe("안녕하세요\n둘째 줄").kind)
        assertEquals("안녕하세요", QrText.describe("안녕하세요\n둘째 줄").title)
    }

    /** The real decode path: a QR drawn into a grey frame like the renderer's (with a margin and some blur). */
    @Test fun scannerDecodesAQrFrame() {
        val text = "https://example.com/realcam?q=한글"
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 300, 300, mapOf(com.google.zxing.EncodeHintType.CHARACTER_SET to "UTF-8"))
        val w = 600; val h = 800
        val lum = ByteArray(w * h) { 200.toByte() }
        for (y in 0 until 300) for (x in 0 until 300) if (m[x, y]) lum[(y + 250) * w + x + 150] = 30
        var got: String? = null
        val latch = CountDownLatch(1)
        val sc = QrScanner { got = it }
        sc.submit(lum, w, h) { latch.countDown() }
        assertTrue(latch.await(10, TimeUnit.SECONDS))
        sc.release()
        assertEquals(text, got)
    }
}
