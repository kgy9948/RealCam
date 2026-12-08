package dev.procam.camera

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** How one night shot is taken: [frames] exposures of [exposureNs] at [iso], merged and tone mapped up by [toneEv]. */
data class NightPlan(
    val frames: Int,
    val exposureNs: Long,
    val iso: Int,
    val toneEv: Float,
    val tripod: Boolean,
) {
    /** Wall-clock time the burst takes (frames are at least one 30 fps frame apart). */
    val totalMs: Long get() = frames * max(exposureNs, 33_333_333L) / 1_000_000L
}

/**
 * Night mode in the spirit of Pixel Night Sight / iPhone Night mode, with nothing learned:
 * longer exposures at low gain (less read noise per frame), many of them (noise falls by √N after alignment + merge),
 * the whole burst 1 stop under the target so street lights keep their shape, then a highlight-preserving tone curve
 * brings the shadows up. On a tripod (gyro still) each frame may be much longer.
 */
object NightMath {
    const val HANDHELD_MAX_NS = 250_000_000L    // 1/4 s: OIS + tile alignment keep this sharp hand-held
    const val TRIPOD_MAX_NS = 1_000_000_000L    // 1 s per frame when the phone does not move
    private const val HANDHELD_BUDGET_NS = 3_000_000_000L
    private const val TRIPOD_BUDGET_NS = 8_000_000_000L
    private const val UNDER_EV = 1.0            // protect lights; the tone curve gives it back
    private const val BASE_ISO = 100

    /**
     * @param autoIso / autoExposureNs what auto exposure chose for the preview
     * @param previewLuma mean sRGB luma (0..1) of the preview: when AE ran out of range (max ISO, longest preview
     *        exposure) the picture is still too dark and this tells by how much
     * @param bright Pixel-like bright look (true) or a more natural, darker night (false)
     */
    fun plan(
        autoIso: Int, autoExposureNs: Long, previewLuma: Float,
        isoMin: Int, isoMax: Int, expMinNs: Long, expMaxNs: Long,
        tripod: Boolean, bright: Boolean,
    ): NightPlan {
        val iso0 = autoIso.coerceAtLeast(isoMin).toDouble()
        val exp0 = autoExposureNs.coerceAtLeast(1_000_000L).toDouble()
        var product = iso0 * exp0                    // "how much light the scene needs" in ISO·ns
        // AE capped out (dark preview at maximum gain): ask for the missing light, up to 4 stops.
        val capped = autoIso >= isoMax * 0.7
        if (capped && previewLuma in 0.005f..0.35f) {
            val lin = previewLuma.toDouble().pow(2.2)
            product *= (0.18 / lin).coerceIn(1.0, 16.0)
        }
        val target = product / 2.0.pow(UNDER_EV)
        val maxT = min(if (tripod) TRIPOD_MAX_NS else HANDHELD_MAX_NS, expMaxNs)
        var t = (target / BASE_ISO).toLong().coerceIn(expMinNs, maxT)
        var iso = (target / t).roundToInt()
        if (iso < isoMin) { iso = isoMin; t = (target / isoMin).toLong().coerceIn(expMinNs, maxT) }
        iso = iso.coerceIn(isoMin, isoMax)
        // Light we could not get (gain maxed out): the tone curve lifts it instead, at most 2 more stops.
        val got = iso.toDouble() * t
        val missing = if (got < target) (ln(target / got) / ln(2.0)).coerceIn(0.0, 2.0) else 0.0
        val budget = if (tripod) TRIPOD_BUDGET_NS else HANDHELD_BUDGET_NS
        val perFrame = max(t, 33_333_333L)
        val frames = (budget / perFrame).toInt().coerceIn(if (tripod) 6 else 4, 15)
        val toneEv = (UNDER_EV + missing + if (bright) 0.8 else 0.3).toFloat()
        return NightPlan(frames, t, iso, toneEv, tripod)
    }

    /** Mean sRGB luma (0..1) of a luma histogram whose bins split 0..255 evenly. */
    fun meanLuma(bins: IntArray): Float {
        var n = 0L; var s = 0.0
        for (i in bins.indices) { n += bins[i]; s += bins[i] * (i + 0.5) / bins.size }
        return if (n == 0L) 0.5f else (s / n).toFloat()
    }

    /** Hand-held vs tripod from the gyroscope: average angular speed (rad/s) over the last second. */
    fun isTripod(avgRadPerSec: Float) = avgRadPerSec < 0.012f
}
