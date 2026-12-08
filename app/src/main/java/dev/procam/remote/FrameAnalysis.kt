package dev.procam.remote

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * RealConnect 실험실: focus peaking, highlight zebra and a luma histogram worked out on the viewer from the preview
 * JPEGs it already receives (nothing extra is sent by the camera). Coarse by nature: the preview is small and compressed.
 */
object FrameAnalysis {
    const val WIDTH = 320
    const val PEAK_COLOR = 0xFF39FF6A.toInt()
    const val ZEBRA_COLOR = 0xFFFF3B30.toInt()
    /** Luma at or above this counts as blown out. */
    const val CLIP = 250

    class Result(val overlay: Bitmap?, val hist: IntArray?)

    fun run(src: Bitmap, peak: Boolean, zebra: Boolean, hist: Boolean): Result {
        val w = minOf(WIDTH, src.width).coerceAtLeast(1)
        val h = (src.height * w / src.width.toFloat()).roundToInt().coerceAtLeast(1)
        val small = if (src.width == w && src.height == h) src else Bitmap.createScaledBitmap(src, w, h, true)
        val px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)
        val (out, hs) = analyze(px, w, h, peak, zebra, hist)
        return Result(out?.let { Bitmap.createBitmap(it, w, h, Bitmap.Config.ARGB_8888) }, hs)
    }

    /**
     * Plain Kotlin core (unit tested): [px] ARGB pixels → an ARGB overlay (transparent except peaking edges / zebra
     * stripes; null when both are off) and a 64-bin luma histogram (null when off).
     */
    fun analyze(px: IntArray, w: Int, h: Int, peak: Boolean, zebra: Boolean, hist: Boolean): Pair<IntArray?, IntArray?> {
        val y = IntArray(w * h) { val c = px[it]; (((c shr 16) and 255) * 77 + ((c shr 8) and 255) * 150 + (c and 255) * 29) shr 8 }
        val hs = if (hist) IntArray(64).also { a -> for (v in y) a[v shr 2]++ } else null
        if (!peak && !zebra) return null to hs
        val out = IntArray(w * h)
        if (peak && w > 2 && h > 2) {
            val g = IntArray(w * h)
            val gh = IntArray(511)
            for (j in 1 until h - 1) for (i in 1 until w - 1) {
                val k = j * w + i
                val v = abs(y[k + 1] - y[k - 1]) + abs(y[k + w] - y[k - w])
                g[k] = v; gh[v]++
            }
            // the sharpest ~7 % of the picture, but never plain noise on a flat frame
            val n = (w - 2) * (h - 2)
            var acc = 0; var t = 510
            while (t > 0 && acc + gh[t] < n * 0.07) { acc += gh[t]; t-- }
            val th = maxOf(t, 48)
            for (k in g.indices) if (g[k] > th) out[k] = PEAK_COLOR
        }
        if (zebra) for (j in 0 until h) for (i in 0 until w) {
            val k = j * w + i
            if (y[k] >= CLIP && ((i + j) / 3) % 2 == 0) out[k] = ZEBRA_COLOR
        }
        return out to hs
    }
}
