package dev.procam.camera

import android.util.Size
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt

/** 셔터 각도: the part of a frame the sensor is exposed for (180° at 30 fps = 1/60 s). */
object ShutterAngle {
    val STOPS = listOf(11.25f, 22.5f, 45f, 60f, 72f, 90f, 120f, 144f, 150f, 172.8f, 180f, 216f, 240f, 270f, 300f, 324f, 360f)
    fun exposureNs(angle: Float, fps: Int): Long = (angle.coerceIn(1f, 360f) / 360.0 * 1e9 / fps.coerceAtLeast(1)).roundToLong()
    fun angleOf(exposureNs: Long, fps: Int): Float = (exposureNs * fps.toDouble() / 1e9 * 360.0).toFloat().coerceIn(0f, 360f)
    fun nearest(angle: Float): Float = STOPS.minBy { abs(it - angle) }
    fun label(a: Float): String = (if (abs(a - a.roundToInt()) < 0.01f) "${a.roundToInt()}" else "%.1f".format(java.util.Locale.US, a)) + "°"
}

/** One slow-motion choice of a lens: [highSpeed] = only through a constrained high-speed session (automatic exposure). */
data class SlowOption(val size: Size, val fps: Int, val highSpeed: Boolean) {
    val label: String get() = when (minOf(size.width, size.height)) { 2160 -> "4K"; 1440 -> "QHD"; 1080 -> "FHD"; 720 -> "HD"; else -> "${size.width}×${size.height}" } + " ${fps}fps"
}

object SlowMotion {
    /** Frame rate the clip plays at: the chosen rate when it is a playback rate, else 30. */
    fun playFps(fps: Int): Int = if (fps in 24..30) fps else 30

    /** What [lens] really offers, FHD and up first; at least twice the playback rate. Empty = no slow motion on this lens. */
    fun options(lens: LensCaps, modes: List<VideoMode>, playFps: Int): List<SlowOption> {
        val regular = modes.flatMap { m -> m.fps.filter { it !in m.forcedFps && it >= playFps * 2 }.map { SlowOption(m.size, it, false) } }
        val fast = if (lens.isPhysical) emptyList() else lens.highSpeedModes.flatMap { m -> m.fps.map { SlowOption(m.size, it, true) } }
        return (regular + fast.filter { f -> regular.none { it.size == f.size && it.fps == f.fps } })
            .filter { it.size.width * 9 == it.size.height * 16 && it.size.height >= 720 }
            .sortedWith(compareByDescending<SlowOption> { it.size.height }.thenBy { it.fps })
    }

    /** The stored choice if the lens has it, else 1080p at the highest rate up to 120, else whatever is fastest. */
    fun pick(options: List<SlowOption>, w: Int, h: Int, fps: Int): SlowOption? =
        options.firstOrNull { it.size.width == w && it.size.height == h && it.fps == fps }
            ?: options.filter { it.size.height == 1080 && it.fps <= 120 }.maxByOrNull { it.fps }
            ?: options.maxByOrNull { it.fps }
}

object LapseMath {
    const val MIN_SEC = 0.2f
    const val MAX_SEC = 600f
    val OPTIONS = listOf(0.5f, 1f, 2f, 3f, 5f, 10f, 30f, 60f)
    fun label(sec: Float): String = if (abs(sec - sec.roundToInt()) < 0.01f) "${sec.roundToInt()}" else "%.1f".format(java.util.Locale.US, sec)
    /** Length of the finished clip after filming for [realMs]. */
    fun clipMs(realMs: Long, lapseSec: Float, playFps: Int): Long = (realMs / (lapseSec * 1000.0)).toLong() * 1000L / playFps.coerceAtLeast(1)
    fun speedUp(lapseSec: Float, playFps: Int): Int = (lapseSec * playFps).roundToInt()
}

/** Which camera frames a time-lapse keeps, and the time stamp each gets in the clip (used on the GL thread only). */
class LapseGate(private val intervalNs: Long, playFps: Int) {
    private val stepNs = 1_000_000_000L / playFps.coerceAtLeast(1)
    private var firstTs = -1L
    private var nextDue = 0L
    private var count = 0L
    /** The clip time stamp for the frame at [ts], or null when it is left out. */
    fun take(ts: Long): Long? {
        if (firstTs < 0) { firstTs = ts; nextDue = ts }
        if (ts < nextDue) return null
        // stay on the interval's own grid; after a pause go on from now instead of catching up frame by frame
        nextDue = if (ts - nextDue > intervalNs) ts + intervalNs else nextDue + intervalNs
        return firstTs + stepNs * count++
    }
}

/** 16-bit stereo PCM: recording level and what the meter shows. */
object AudioMath {
    const val MIN_DB = -12
    const val MAX_DB = 24
    const val FLOOR_DB = -60f

    fun gain(db: Int): Float = 10f.pow(db.coerceIn(MIN_DB, MAX_DB) / 20f)

    /** Multiplies [n] bytes of little-endian samples in place; peaks bend softly into full scale instead of wrapping. */
    fun applyGain(buf: ByteBuffer, n: Int, g: Float) {
        if (abs(g - 1f) < 0.001f) return
        var i = 0
        while (i + 1 < n) {
            val s = ((buf.get(i).toInt() and 0xFF) or (buf.get(i + 1).toInt() shl 8)).toShort() * g
            val v = soft(s / 32768f)
            val o = (v * 32767f).roundToInt()
            buf.put(i, o.toByte()); buf.put(i + 1, (o shr 8).toByte())
            i += 2
        }
    }

    /** Straight up to 0.8, then a knee that never passes 1. */
    fun soft(x: Float): Float {
        val a = abs(x)
        if (a <= 0.8f) return x
        val y = 0.8f + 0.2f * (1f - exp(-(a - 0.8f) / 0.2f))
        return if (x < 0) -y else y
    }

    /** Peak of the left and right channel, 0..1. */
    fun peaks(buf: ByteBuffer, n: Int): Pair<Float, Float> {
        var l = 0; var r = 0; var i = 0
        while (i + 3 < n) {
            l = max(l, abs(((buf.get(i).toInt() and 0xFF) or (buf.get(i + 1).toInt() shl 8)).toShort().toInt()))
            r = max(r, abs(((buf.get(i + 2).toInt() and 0xFF) or (buf.get(i + 3).toInt() shl 8)).toShort().toInt()))
            i += 4
        }
        return (l / 32768f).coerceAtMost(1f) to (r / 32768f).coerceAtMost(1f)
    }

    fun rms(buf: ByteBuffer, n: Int): Float {
        var sum = 0.0; var count = 0; var i = 0
        while (i + 1 < n) {
            val s = ((buf.get(i).toInt() and 0xFF) or (buf.get(i + 1).toInt() shl 8)).toShort().toDouble()
            sum += s * s; count++; i += 16
        }
        return if (count == 0) 0f else (sqrt(sum / count) / 32768.0).toFloat().coerceIn(0f, 1f)
    }

    fun db(level: Float): Float = if (level <= 0.001f) FLOOR_DB else (20f * log10(level)).coerceAtLeast(FLOOR_DB)
    /** Bar length 0..1 for a level: -60 dB … 0 dB. */
    fun bar(level: Float): Float = 1f - db(level) / FLOOR_DB
}

/** HH:MM:SS:FF, non-drop; the app only films at whole frame rates. */
object Timecode {
    const val DAY_MS = 86_400_000L
    fun frames(ms: Long, fps: Int): Long = ((ms % DAY_MS + DAY_MS) % DAY_MS) * fps / 1000
    fun text(frames: Long, fps: Int): String {
        val f = fps.coerceAtLeast(1)
        val day = 86_400L * f
        val n = (frames % day + day) % day
        val s = n / f
        return "%02d:%02d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60, n % f)
    }
    fun msOfDay(now: Long = System.currentTimeMillis()): Long = now + java.util.TimeZone.getDefault().getOffset(now)
}

/** 초점 · 줌 이동: a framing the camera can glide to. */
data class MovePoint(val zoom: Float, val focus: Float)

object MoveMath {
    val SECONDS = listOf(1, 2, 3, 5, 10)
    fun ease(t: Float): Float { val x = t.coerceIn(0f, 1f); return x * x * (3f - 2f * x) }
    /** Zoom moves by equal ratios (looks even to the eye), focus evenly in dioptres (even on the sensor). */
    fun at(a: MovePoint, b: MovePoint, t: Float): MovePoint {
        val e = ease(t)
        val za = a.zoom.coerceAtLeast(0.05f); val zb = b.zoom.coerceAtLeast(0.05f)
        return if (t >= 1f) b else MovePoint(exp(ln(za) + (ln(zb) - ln(za)) * e), a.focus + (b.focus - a.focus) * e)
    }
}

/** 폴스 컬러 bands: brightness in percent of the signal → colour (null = left grey). The shader uses the same numbers. */
enum class FalseBand(val from: Int, val to: Int, val argb: Long, val label: String) {
    CRUSHED(0, 3, 0xFF7319A6, dev.procam.tx("뭉침")),
    DARK(3, 12, 0xFF1A4DE6, dev.procam.tx("어두움")),
    MID(42, 50, 0xFF33BF4D, dev.procam.tx("중간 회색")),
    SKIN(58, 66, 0xFFF299A6, dev.procam.tx("밝은 피부")),
    BRIGHT(90, 97, 0xFFFFE01A, dev.procam.tx("밝음")),
    CLIPPED(97, 101, 0xFFFF1A1A, dev.procam.tx("날아감")),
}
