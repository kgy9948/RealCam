package dev.procam.camera


import dev.procam.tx
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenter
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

/**
 * 가상 조리개 (virtual aperture), for phones whose lenses have one fixed f-stop (S24/S25 Ultra…).
 * Like Samsung's own feature it does not change the exposure: the subject is cut out with on-device subject
 * segmentation and the rest of the frame is blurred by an amount that follows the chosen f-number and the focus distance.
 */
object VirtualAperture {
    /** Full stops offered, f/1.4 (most blur) … f/16 (practically none). */
    val STOPS = listOf(1.4f, 2f, 2.8f, 4f, 5.6f, 8f, 11f, 16f)
    const val DEFAULT_F = 2.8f
    /** Blur radius at f/1.4 with a close subject, as a fraction of the frame height. */
    private const val MAX_RADIUS = 0.03f

    /**
     * Background blur radius (fraction of the frame height) for [f] and the lens focus distance in diopters
     * (0 = infinity). 0 = no blur. A close subject separates more from its background, as with a real lens.
     */
    fun radius(f: Float, focusDiopters: Float): Float {
        if (f <= 0f) return 0f
        val open = ((1.4f / f) - (1.4f / 16f)) / (1f - 1.4f / 16f)
        val near = 0.3f + 0.7f * sqrt((focusDiopters.coerceIn(0f, 3.3f)) / 3.3f)
        return MAX_RADIUS * open.coerceIn(0f, 1f) * near
    }

    fun label(f: Float): String = if (f <= 0f) tx("끔") else "f/" + (if (f == f.toInt().toFloat()) f.toInt().toString() else f.toString())

    /**
     * Turns a foreground confidence map into an 8-bit mask, feathered by one pixel. Returns null when there is no
     * real subject (under 0.4 % of the frame), so a landscape stays sharp instead of being blurred all over.
     */
    fun toMask(conf: FloatArray, w: Int, h: Int): Mask? {
        var fg = 0
        for (v in conf) if (v > 0.5f) fg++
        if (fg < w * h * 0.004f) return null
        val out = ByteArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var s = 0f
            var n = 0
            for (dy in -1..1) {
                val yy = y + dy
                if (yy < 0 || yy >= h) continue
                for (dx in -1..1) {
                    val xx = x + dx
                    if (xx < 0 || xx >= w) continue
                    s += conf[yy * w + xx]; n++
                }
            }
            out[y * w + x] = ((s / n).coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()
        }
        return Mask(out, w, h)
    }

    /** Rotates a mask clockwise by 0/90/180/270 degrees. */
    fun rotate(m: Mask, degrees: Int): Mask {
        val d = ((degrees % 360) + 360) % 360
        if (d == 0) return m
        val w = m.w
        val h = m.h
        val src = m.data
        return when (d) {
            90 -> Mask(ByteArray(w * h).also { o -> for (y in 0 until w) for (x in 0 until h) o[y * h + x] = src[(h - 1 - x) * w + y] }, h, w)
            180 -> Mask(ByteArray(w * h).also { o -> for (y in 0 until h) for (x in 0 until w) o[y * w + x] = src[(h - 1 - y) * w + (w - 1 - x)] }, w, h)
            270 -> Mask(ByteArray(w * h).also { o -> for (y in 0 until w) for (x in 0 until h) o[y * h + x] = src[x * w + (w - 1 - y)] }, h, w)
            else -> m
        }
    }
}

/** 8-bit subject mask, row 0 = top of the image it was made from (255 = subject). */
class Mask(val data: ByteArray, val w: Int, val h: Int)

/** Where the on-device segmentation model stands. */
enum class VaState { IDLE, CHECKING, DOWNLOADING, READY, UNAVAILABLE }

/**
 * Thin wrapper round ML Kit subject segmentation. The model ships through Google Play services (downloaded once,
 * runs on the phone, no image leaves the device). Everything is guarded: without Play services the feature just
 * reports [VaState.UNAVAILABLE].
 */
class SubjectMasker(private val ctx: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val client: SubjectSegmenter? = try {
        SubjectSegmentation.getClient(SubjectSegmenterOptions.Builder().enableForegroundConfidenceMask().build())
    } catch (_: Throwable) { null }

    @Volatile var state: VaState = if (client == null) VaState.UNAVAILABLE else VaState.IDLE
        private set

    /** Makes sure the model is on the phone (downloads it if needed); [onState] runs on the main thread. */
    fun prepare(onState: (VaState) -> Unit) {
        val c = client
        if (c == null) { set(VaState.UNAVAILABLE, onState); return }
        if (state == VaState.READY || state == VaState.CHECKING || state == VaState.DOWNLOADING) { onState(state); return }
        set(VaState.CHECKING, onState)
        try {
            val mi = ModuleInstall.getClient(ctx)
            mi.areModulesAvailable(c).addOnSuccessListener { r ->
                if (r.areModulesAvailable()) set(VaState.READY, onState) else {
                    set(VaState.DOWNLOADING, onState)
                    mi.installModules(ModuleInstallRequest.newBuilder().addApi(c).build())
                        .addOnSuccessListener { set(VaState.READY, onState) }
                        .addOnFailureListener { set(VaState.UNAVAILABLE, onState) }
                }
            }.addOnFailureListener { set(VaState.UNAVAILABLE, onState) }
        } catch (_: Throwable) {
            set(VaState.UNAVAILABLE, onState)
        }
    }

    private fun set(s: VaState, onState: (VaState) -> Unit) {
        state = s
        main.post { onState(s) }
    }

    /** Subject mask for an upright bitmap, blocking (call from a worker thread). Null = no subject / failure. */
    fun maskBlocking(bmp: Bitmap, timeoutMs: Long = 4000): Mask? {
        val c = client ?: return null
        return try {
            val r = Tasks.await(c.process(InputImage.fromBitmap(bmp, 0)), timeoutMs, TimeUnit.MILLISECONDS)
            val buf = r.foregroundConfidenceMask ?: return null
            buf.rewind()
            val conf = FloatArray(bmp.width * bmp.height)
            buf.get(conf, 0, minOf(conf.size, buf.remaining()))
            VirtualAperture.toMask(conf, bmp.width, bmp.height)
        } catch (_: Throwable) { null }
    }

    /** Asynchronous variant for preview frames; [done] runs on a Play services worker thread. */
    fun maskAsync(bmp: Bitmap, done: (Mask?) -> Unit) {
        val c = client ?: return done(null)
        try {
            c.process(InputImage.fromBitmap(bmp, 0)).addOnCompleteListener(worker) { t ->
                val m = try {
                    val buf = t.result?.foregroundConfidenceMask
                    if (buf == null) null else {
                        buf.rewind()
                        val conf = FloatArray(bmp.width * bmp.height)
                        buf.get(conf, 0, minOf(conf.size, buf.remaining()))
                        VirtualAperture.toMask(conf, bmp.width, bmp.height)
                    }
                } catch (_: Throwable) { null }
                done(m)
            }
        } catch (_: Throwable) { done(null) }
    }
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor()

    fun close() { try { client?.close() } catch (_: Throwable) {}; worker.shutdown() }
}
