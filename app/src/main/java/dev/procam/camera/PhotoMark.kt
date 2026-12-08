package dev.procam.camera


import dev.procam.tx
import dev.procam.txf
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 사진 꾸미기: what is baked into a saved photo. 일반 = nothing; 워터마크 = text on the picture; 스트랩 = an info bar
 * under the picture; 프레임 = the picture mounted in a frame with the info below. No camera-maker names or logos:
 * the device name and our own "RealCam" wordmark only.
 */
enum class MarkKind(val label: String) { NONE(tx("일반")), WATERMARK(tx("워터마크")), STRAP(tx("스트랩")), FRAME(tx("프레임")) }

/** 워터마크 text: 일반 = shooting info, 커스텀 = the user's own text. */
enum class WmText(val label: String) { INFO(tx("일반")), CUSTOM(tx("커스텀")) }

enum class WmStyle(val label: String) {
    LINE(tx("한 줄")), BADGE(tx("모서리 배지")), STAMP(tx("날짜 스탬프")), SIGN(tx("서명")), TILE(tx("반복 (보호)")),
}

enum class StrapStyle(val label: String) {
    WHITE(tx("화이트")), BLACK(tx("블랙")), FILM(tx("필름 데이터")), MINIMAL(tx("미니멀")), COLOR(tx("사진 색")),
}

enum class FrameStyle(val label: String) {
    GALLERY(tx("갤러리 매트")), BLACK(tx("블랙")), BLUR(tx("블러 배경")), WOOD(tx("나무 액자")), INSTANT(tx("인스턴트 인화")),
}

data class MarkSettings(
    val kind: MarkKind = MarkKind.NONE,
    val wmText: WmText = WmText.INFO,
    val wmStyle: WmStyle = WmStyle.LINE,
    val strap: StrapStyle = StrapStyle.WHITE,
    val frame: FrameStyle = FrameStyle.GALLERY,
    /** 커스텀 워터마크 text; also the caption of the instant print when set. */
    val customText: String = "",
    /** Name printed as the camera (blank = the phone's model name). */
    val deviceName: String = "",
    /** Our own "RealCam" wordmark on straps and frames. */
    val brand: Boolean = true,
    /** Date and time on the strap / frame / info watermark. */
    val date: Boolean = true,
) {
    val active get() = kind != MarkKind.NONE

    /** Short label for the quick panel and the settings summary. */
    val summary: String get() = when (kind) {
        MarkKind.NONE -> tx("일반")
        MarkKind.WATERMARK -> txf("워터마크 · {0} · {1}", wmText.label, wmStyle.label)
        MarkKind.STRAP -> txf("스트랩 · {0}", strap.label)
        MarkKind.FRAME -> txf("프레임 · {0}", frame.label)
    }
}

/** What the marks print. Everything except the size is optional (a HAL may leave tags out). */
data class ShotInfo(
    val model: String,
    val lensName: String? = null,
    val iso: Int? = null,
    val shutterS: Double? = null,
    val fNumber: Double? = null,
    val focal35: Int? = null,
    val ev: Double? = null,
    val time: Long = System.currentTimeMillis(),
    val width: Int = 0,
    val height: Int = 0,
    val bytes: Long = 0L,
) {
    val isoText get() = iso?.let { "ISO$it" }
    val mmText get() = focal35?.takeIf { it > 0 }?.let { "${it}mm" }
    val fText get() = fNumber?.takeIf { it > 0 }?.let { "F" + fmt1(it) }
    val shutterText get() = shutterS?.takeIf { it > 0 }?.let { shutter(it) }
    val evText get() = ev?.takeIf { abs(it) >= 0.05 }?.let { (if (it > 0) "+" else "") + fmt1(it) + "ev" }

    /** "ISO80 52mm F1.8 1/320s" */
    fun exifLine(sep: String = "  "): String = listOfNotNull(isoText, mmText, fText, shutterText).joinToString(sep)

    /** "ISO 250 | 300mm | -0.7ev | F8.0 | 1/400 s" */
    fun exifPipes(): String = listOfNotNull(iso?.let { "ISO $it" }, mmText, evText, fNumber?.takeIf { it > 0 }?.let { "F" + String.format(Locale.US, "%.1f", it) },
        shutterS?.takeIf { it > 0 }?.let { shutter(it).removeSuffix("s") + " s" }).joinToString(" | ")

    /** "19.02MB | 5184x3456 | 18MP" */
    fun sizeLine(): String = listOfNotNull(
        bytes.takeIf { it > 0 }?.let { String.format(Locale.US, "%.2fMB", it / 1_048_576.0) },
        "${width}x$height",
        "${((width.toLong() * height + 500_000) / 1_000_000)}MP",
    ).joinToString(" | ")

    fun dateLine(): String = SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.US).format(Date(time))
    fun stampLine(): String = SimpleDateFormat("''yy MM dd", Locale.US).format(Date(time))

    companion object {
        fun fmt1(v: Double): String = if (abs(v - v.roundToInt()) < 0.05) v.roundToInt().toString() else String.format(Locale.US, "%.1f", v)
        fun shutter(s: Double): String = when {
            s >= 0.95 -> fmt1(s) + "s"
            else -> "1/${(1.0 / s).roundToInt()}s"
        }
    }
}

object PhotoMarker {
    /** Largest picture (pixels) decorated at full size; bigger ones are halved first so the frame fits in memory. */
    const val MAX_PIXELS = 26_000_000L

    /**
     * Returns the decorated picture. [photo] must be upright. A watermark draws on [photo] itself when it is mutable
     * (and returns it); straps and frames return a new bitmap and leave [photo] to the caller.
     */
    fun render(photo: Bitmap, m: MarkSettings, info: ShotInfo): Bitmap = when (m.kind) {
        MarkKind.NONE -> photo
        MarkKind.WATERMARK -> watermark(if (photo.isMutable) photo else photo.copy(Bitmap.Config.ARGB_8888, true), m, info)
        MarkKind.STRAP -> strap(photo, m, info)
        MarkKind.FRAME -> frame(photo, m, info)
    }

    private fun model(m: MarkSettings, info: ShotInfo) = m.deviceName.trim().ifEmpty { info.model }

    // ------------------------------------------------------------------ helpers

    private fun paint(color: Int, size: Float, face: Typeface = Typeface.DEFAULT, align: Paint.Align = Paint.Align.LEFT) =
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            this.color = color; textSize = size; typeface = face; textAlign = align
        }

    /**
     * Weight-based faces: Samsung's system sans-serif is a variable font, and the old style flags
     * (Typeface.create(…, BOLD)) come out regular on the phone, so ask for the weight itself.
     */
    private fun face(base: Typeface, weight: Int, italic: Boolean = false): Typeface = Typeface.create(base, weight, italic)
    private val BOLD get() = face(Typeface.SANS_SERIF, 700)
    private val MONO get() = face(Typeface.MONOSPACE, 700)

    /** Shrinks [p] until [text] fits in [maxW]. */
    private fun fit(p: Paint, text: String, maxW: Float): Paint {
        var w = p.measureText(text)
        while (w > maxW && p.textSize > 6f) { p.textSize *= 0.92f; w = p.measureText(text) }
        return p
    }

    /** Baseline that centres one line of [p] on [cy]. */
    private fun mid(p: Paint, cy: Float) = cy - (p.descent() + p.ascent()) / 2f

    private fun drawPhoto(c: Canvas, photo: Bitmap, dst: RectF, radius: Float = 0f) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (radius <= 0f) { c.drawBitmap(photo, null, dst, p); return }
        p.shader = android.graphics.BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(android.graphics.Matrix().apply {
                setScale(dst.width() / photo.width, dst.height() / photo.height); postTranslate(dst.left, dst.top)
            })
        }
        c.drawRoundRect(dst, radius, radius, p)
    }

    private fun shadow(c: Canvas, r: RectF, blur: Float, alpha: Int, radius: Float = 0f, dy: Float = blur * 0.35f) {
        if (blur < 1f) return
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(alpha, 0, 0, 0); maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL) }
        c.drawRoundRect(RectF(r.left, r.top + dy, r.right, r.bottom + dy), radius, radius, p)
    }

    /** Average colours of [n] vertical slices (left → right), for 사진 색. */
    fun palette(photo: Bitmap, n: Int = 5): IntArray {
        val small = Bitmap.createScaledBitmap(photo, n, 1, true)
        val out = IntArray(n) { small.getPixel(it, 0) or (0xFF shl 24) }
        if (small !== photo) small.recycle()
        return out
    }

    private fun average(photo: Bitmap): Int {
        val small = Bitmap.createScaledBitmap(photo, 1, 1, true)
        val c = small.getPixel(0, 0)
        if (small !== photo) small.recycle()
        return c or (0xFF shl 24)
    }

    private fun mix(a: Int, b: Int, t: Float): Int = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).roundToInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).roundToInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).roundToInt(),
    )

    private fun luma(c: Int) = (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f

    /** Cheap strong blur: shrink a lot, grow back with filtering (twice). */
    private fun blurred(photo: Bitmap, w: Int, h: Int): Bitmap {
        val s1 = Bitmap.createScaledBitmap(photo, max(1, w / 24), max(1, h / 24), true)
        val s2 = Bitmap.createScaledBitmap(s1, max(1, w / 64), max(1, h / 64), true)
        val up1 = Bitmap.createScaledBitmap(s2, max(1, w / 12), max(1, h / 12), true)
        val out = Bitmap.createScaledBitmap(up1, w, h, true)
        listOf(s1, s2, up1).forEach { if (it !== out && it !== photo) it.recycle() }
        return out
    }

    /** Small "RealCam" wordmark: "Real" bold + "Cam" light. Returns its width. */
    private fun wordmark(c: Canvas?, x: Float, baseline: Float, size: Float, color: Int, alignRight: Boolean = false): Float {
        // slanted by skew, not an italic face: Samsung's system font has no italic and would come out upright
        val a = paint(color, size, face(Typeface.SANS_SERIF, 800)).apply { textSkewX = -0.2f }
        val b = paint(color, size, face(Typeface.SANS_SERIF, 300)).apply { textSkewX = -0.2f; alpha = (Color.alpha(color) * 0.75f).toInt() }
        val wa = a.measureText("Real"); val wb = b.measureText("Cam")
        val x0 = if (alignRight) x - wa - wb else x
        c?.drawText("Real", x0, baseline, a)
        c?.drawText("Cam", x0 + wa, baseline, b)
        return wa + wb
    }

    // ------------------------------------------------------------------ 워터마크

    private fun watermark(bmp: Bitmap, m: MarkSettings, info: ShotInfo): Bitmap {
        val c = Canvas(bmp)
        val w = bmp.width.toFloat(); val h = bmp.height.toFloat()
        val u = min(w, h) / 100f
        val custom = m.wmText == WmText.CUSTOM
        val text = m.customText.trim().ifEmpty { "RealCam" }
        val name = model(m, info)
        val pad = 3.2f * u
        when (m.wmStyle) {
            WmStyle.LINE -> {
                val line = if (custom) text else listOfNotNull(name, info.exifLine("  ").ifEmpty { null }, if (m.date) info.dateLine() else null).joinToString("   ·   ")
                val p = fit(paint(Color.WHITE, 2.6f * u, BOLD), line, w - 2 * pad).apply { setShadowLayer(0.5f * u, 0f, 0.15f * u, Color.argb(170, 0, 0, 0)) }
                c.drawText(line, pad, h - pad, p)
            }
            WmStyle.BADGE -> {
                val l1 = if (custom) text else name
                val l2 = if (custom) null else listOfNotNull(info.exifLine("  ").ifEmpty { null }, if (m.date) info.dateLine() else null).joinToString("  ·  ").ifEmpty { null }
                val p1 = fit(paint(Color.WHITE, 2.8f * u, BOLD), l1, w * 0.6f)
                val p2 = paint(Color.argb(215, 255, 255, 255), 2.0f * u).also { if (l2 != null) fit(it, l2, w * 0.6f) }
                val tw = max(p1.measureText(l1), l2?.let { p2.measureText(it) } ?: 0f)
                val bh = (if (l2 != null) 8.6f else 5.6f) * u
                val r = RectF(w - pad - tw - 4.4f * u, h - pad - bh, w - pad, h - pad)
                c.drawRoundRect(r, bh / 2.4f, bh / 2.4f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(115, 0, 0, 0) })
                c.drawRoundRect(r, bh / 2.4f, bh / 2.4f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE; strokeWidth = 0.18f * u; color = Color.argb(90, 255, 255, 255)
                })
                if (l2 == null) c.drawText(l1, r.left + 2.2f * u, mid(p1, r.centerY()), p1)
                else {
                    c.drawText(l1, r.left + 2.2f * u, r.top + 3.9f * u, p1)
                    c.drawText(l2, r.left + 2.2f * u, r.top + 7.0f * u, p2)
                }
            }
            WmStyle.STAMP -> {
                val line = if (custom) text else info.stampLine()
                val p = fit(paint(Color.rgb(255, 146, 40), 4.6f * u, MONO, Paint.Align.RIGHT), line, w * 0.7f).apply {
                    letterSpacing = 0.08f
                    setShadowLayer(1.1f * u, 0f, 0f, Color.argb(200, 255, 90, 0))
                }
                c.drawText(line, w - pad * 1.6f, h - pad * 1.6f, p)
            }
            WmStyle.SIGN -> {
                val line = if (custom) text else name
                val p = fit(paint(Color.WHITE, 7f * u, face(Typeface.create("cursive", Typeface.NORMAL), 700), Paint.Align.RIGHT), line, w * 0.7f).apply {
                    setShadowLayer(0.8f * u, 0f, 0.2f * u, Color.argb(150, 0, 0, 0))
                }
                val sub = if (custom) null else listOfNotNull(info.exifLine("  ").ifEmpty { null }, if (m.date) info.dateLine() else null).joinToString("  ·  ").ifEmpty { null }
                val by = h - pad - (if (sub != null) 3.4f * u else 0f)
                c.drawText(line, w - pad, by, p)
                if (sub != null) c.drawText(sub, w - pad, h - pad, fit(paint(Color.argb(225, 255, 255, 255), 2.0f * u, align = Paint.Align.RIGHT), sub, w * 0.7f).apply {
                    setShadowLayer(0.4f * u, 0f, 0.1f * u, Color.argb(150, 0, 0, 0))
                })
            }
            WmStyle.TILE -> {
                val line = if (custom) text else listOfNotNull(name, if (m.date) info.dateLine() else null).joinToString("  ·  ")
                val p = paint(Color.argb(46, 255, 255, 255), 3.6f * u, BOLD).apply { setShadowLayer(0.3f * u, 0f, 0f, Color.argb(36, 0, 0, 0)) }
                val step = p.measureText(line) + 8f * u
                val rowH = 13f * u
                c.save()
                c.rotate(-28f, w / 2, h / 2)
                val diag = sqrt(w * w + h * h)
                var y = h / 2 - diag / 2; var row = 0
                while (y < h / 2 + diag / 2) {
                    var x = w / 2 - diag / 2 - (if (row % 2 == 0) 0f else step / 2)
                    while (x < w / 2 + diag / 2) { c.drawText(line, x, y, p); x += step }
                    y += rowH; row++
                }
                c.restore()
            }
        }
        return bmp
    }

    // ------------------------------------------------------------------ 스트랩

    private fun strap(photo: Bitmap, m: MarkSettings, info: ShotInfo): Bitmap {
        val w = photo.width; val ph = photo.height
        val short = min(w, ph).toFloat()
        val barH = (short * when (m.strap) { StrapStyle.MINIMAL -> 0.075f; StrapStyle.FILM -> 0.12f; else -> 0.11f }).roundToInt()
        val out = Bitmap.createBitmap(w, ph + barH, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawBitmap(photo, 0f, 0f, null)
        val bar = RectF(0f, ph.toFloat(), w.toFloat(), (ph + barH).toFloat())
        val name = model(m, info)
        val exif = info.exifLine(" ").ifEmpty { info.sizeLine() }
        val date = if (m.date) info.dateLine() else null
        val pad = barH * 0.42f
        when (m.strap) {
            StrapStyle.WHITE, StrapStyle.BLACK -> {
                val dark = m.strap == StrapStyle.BLACK
                c.drawRect(bar, Paint().apply { color = if (dark) Color.rgb(12, 12, 13) else Color.WHITE })
                val ink = if (dark) Color.WHITE else Color.rgb(20, 20, 22)
                val dim = if (dark) Color.rgb(150, 150, 155) else Color.rgb(130, 130, 136)
                twoSides(c, bar, pad, barH, exif, date, name, info.lensName, m.brand, ink, dim, if (dark) Color.rgb(70, 70, 74) else Color.rgb(205, 205, 210))
            }
            StrapStyle.FILM -> {
                c.drawRect(bar, Paint().apply { color = Color.rgb(20, 16, 12) })
                // sprocket holes along the top and bottom edges
                val holeW = barH * 0.16f; val holeH = barH * 0.11f; val gap = holeW * 0.9f
                val hp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(56, 48, 40) }
                var x = gap / 2
                while (x < w) {
                    c.drawRoundRect(RectF(x, bar.top + barH * 0.07f, x + holeW, bar.top + barH * 0.07f + holeH), holeH * 0.3f, holeH * 0.3f, hp)
                    c.drawRoundRect(RectF(x, bar.bottom - barH * 0.07f - holeH, x + holeW, bar.bottom - barH * 0.07f), holeH * 0.3f, holeH * 0.3f, hp)
                    x += holeW + gap
                }
                val amber = Color.rgb(255, 160, 52)
                val left = "▸ " + listOfNotNull(info.mmText, info.fText, info.shutterText, info.isoText).joinToString("  ").ifEmpty { name }
                val right = listOfNotNull(if (m.date) info.stampLine() else null, if (m.brand) "REALCAM" else name.uppercase(Locale.US)).joinToString("   ")
                val pl = paint(amber, barH * 0.22f, MONO).apply { letterSpacing = 0.06f; setShadowLayer(barH * 0.04f, 0f, 0f, Color.argb(160, 255, 110, 0)) }
                val pr = paint(amber, barH * 0.22f, MONO, Paint.Align.RIGHT).apply { letterSpacing = 0.06f; setShadowLayer(barH * 0.04f, 0f, 0f, Color.argb(160, 255, 110, 0)) }
                val room = w - 3 * pad
                val tot = pl.measureText(left) + pr.measureText(right)
                if (tot > room) { val k = room / tot; pl.textSize *= k; pr.textSize *= k }
                c.drawText(left, pad, mid(pl, bar.centerY()), pl)
                c.drawText(right, w - pad, mid(pr, bar.centerY()), pr)
            }
            StrapStyle.MINIMAL -> {
                c.drawRect(bar, Paint().apply { color = Color.WHITE })
                val line = listOfNotNull(name, info.exifLine("  ").ifEmpty { null }, date).joinToString("     ")
                val p = fit(paint(Color.rgb(96, 96, 100), barH * 0.28f, face(Typeface.SANS_SERIF, 400), Paint.Align.CENTER).apply { letterSpacing = 0.12f }, line, w - 2 * pad)
                c.drawText(line, w / 2f, mid(p, bar.centerY()), p)
            }
            StrapStyle.COLOR -> {
                val avg = average(photo)
                val bg = mix(avg, Color.BLACK, 0.25f)
                c.drawRect(bar, Paint().apply { color = bg })
                val light = luma(bg) < 0.55f
                val ink = if (light) Color.WHITE else Color.rgb(18, 18, 20)
                val dim = if (light) Color.argb(200, 255, 255, 255) else Color.argb(190, 18, 18, 20)
                // palette dots on the right
                val pal = palette(photo)
                val dot = barH * 0.2f
                var dx = w - pad - dot
                for (i in pal.indices.reversed()) {
                    c.drawCircle(dx, bar.centerY(), dot, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal[i] })
                    c.drawCircle(dx, bar.centerY(), dot, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = barH * 0.02f; color = Color.argb(140, Color.red(ink), Color.green(ink), Color.blue(ink)) })
                    dx -= dot * 2.5f
                }
                val textRight = dx + dot - pad * 0.6f
                val p1 = fit(paint(ink, barH * 0.24f, BOLD), name, textRight - pad)
                val l2 = listOfNotNull(exif, date).joinToString("   ")
                val p2 = fit(paint(dim, barH * 0.17f), l2, textRight - pad)
                c.drawText(name, pad, bar.top + barH * 0.45f, p1)
                c.drawText(l2, pad, bar.top + barH * 0.75f, p2)
                if (m.brand) {
                    // small wordmark centred between the text and the dots, only if it fits
                    val ww = wordmark(null, 0f, 0f, barH * 0.2f, ink)
                    val free0 = pad + max(p1.measureText(name), p2.measureText(l2)) + pad
                    if (textRight - free0 > ww) wordmark(c, (free0 + textRight - ww) / 2f, mid(p1, bar.centerY()), barH * 0.2f, dim)
                }
            }
        }
        return out
    }

    /** White / black strap: info on the left, wordmark | model + lens on the right (all scaled to fit). */
    private fun twoSides(
        c: Canvas, bar: RectF, pad: Float, barH: Int, exif: String, date: String?, name: String, lens: String?,
        brand: Boolean, ink: Int, dim: Int, sep: Int,
    ) {
        val w = bar.width()
        var k = 1f
        fun sizes(k: Float) = listOf(barH * 0.215f * k, barH * 0.155f * k, barH * 0.26f * k)
        fun widths(k: Float): Pair<Float, Float> {
            val (s1, s2, s3) = sizes(k)
            val left = max(paint(0, s1, BOLD).measureText(exif), date?.let { paint(0, s2).measureText(it) } ?: 0f)
            val rightText = max(paint(0, s1, BOLD).measureText(name), lens?.let { paint(0, s2).measureText(it) } ?: 0f)
            val right = rightText + (if (brand) wordmark(null, 0f, 0f, s3, 0) + pad * 1.2f else 0f)
            return left to right
        }
        while (k > 0.4f) { val (l, r) = widths(k); if (l + r + pad * 3 <= w) break; k *= 0.94f }
        val (s1, s2, s3) = sizes(k)
        val twoLine = date != null
        val y1 = if (twoLine) bar.top + barH * 0.46f else mid(paint(0, s1, BOLD), bar.centerY())
        val y2 = bar.top + barH * 0.74f
        c.drawText(exif, bar.left + pad, y1, paint(ink, s1, BOLD))
        if (date != null) c.drawText(date, bar.left + pad, y2, paint(dim, s2))
        // right block
        val pn = paint(ink, s1, BOLD); val pl = paint(dim, s2)
        val tw = max(pn.measureText(name), lens?.let { pl.measureText(it) } ?: 0f)
        val tx = bar.right - pad - tw
        if (lens != null) {
            c.drawText(name, tx, bar.top + barH * 0.46f, pn)
            c.drawText(lens, tx, y2, pl)
        } else c.drawText(name, tx, mid(pn, bar.centerY()), pn)
        if (brand) {
            val sx = tx - pad * 0.6f
            c.drawRect(sx - barH * 0.012f, bar.top + barH * 0.27f, sx + barH * 0.012f, bar.bottom - barH * 0.27f, Paint().apply { color = sep })
            wordmark(c, sx - pad * 0.6f, mid(paint(0, s3), bar.centerY()), s3, ink, alignRight = true)
        }
    }

    // ------------------------------------------------------------------ 프레임

    private fun frame(photo: Bitmap, m: MarkSettings, info: ShotInfo): Bitmap {
        val pw = photo.width.toFloat(); val ph = photo.height.toFloat()
        val short = min(pw, ph)
        val name = model(m, info)
        val l2 = info.sizeLine()
        val l3 = listOfNotNull(info.exifPipes().ifEmpty { null }, if (m.date) info.dateLine() else null).joinToString("  ·  ")
        return when (m.frame) {
            FrameStyle.GALLERY, FrameStyle.BLACK -> {
                val dark = m.frame == FrameStyle.BLACK
                val side = short * (if (dark) 0.05f else 0.075f)
                val textH = short * 0.25f
                val out = Bitmap.createBitmap((pw + 2 * side).roundToInt(), (ph + side + textH).roundToInt(), Bitmap.Config.ARGB_8888)
                val c = Canvas(out)
                c.drawColor(if (dark) Color.BLACK else Color.rgb(250, 249, 246))
                val dst = RectF(side, side, side + pw, side + ph)
                if (!dark) shadow(c, dst, short * 0.012f, 70)
                drawPhoto(c, photo, dst)
                textBlock(c, out.width / 2f, side + ph, textH, short, name, l2, l3, m.brand,
                    if (dark) Color.WHITE else Color.rgb(24, 24, 26), if (dark) Color.rgb(160, 160, 165) else Color.rgb(120, 120, 126), out.width - 2 * side)
                out
            }
            FrameStyle.BLUR -> {
                val side = short * 0.07f
                val textH = short * 0.24f
                val ow = (pw + 2 * side).roundToInt(); val oh = (ph + side + textH).roundToInt()
                val out = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
                val c = Canvas(out)
                // cover-fit the blurred photo as the background
                val bg = blurred(photo, ow, oh)
                c.drawBitmap(bg, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
                bg.recycle()
                c.drawColor(Color.argb(95, 0, 0, 0))
                // darker under the caption so a bright patch of the blur never washes the text out
                c.drawRect(0f, side + ph, ow.toFloat(), oh.toFloat(), Paint().apply {
                    shader = LinearGradient(0f, side + ph, 0f, oh.toFloat(), Color.argb(40, 0, 0, 0), Color.argb(150, 0, 0, 0), Shader.TileMode.CLAMP)
                })
                val dst = RectF(side, side, side + pw, side + ph)
                val r = short * 0.025f
                shadow(c, dst, short * 0.03f, 150, r)
                drawPhoto(c, photo, dst, r)
                textBlock(c, ow / 2f, side + ph, textH, short, name, l2, l3, m.brand, Color.WHITE, Color.argb(210, 255, 255, 255), ow - 2 * side, glow = true)
                out
            }
            FrameStyle.WOOD -> {
                val wood = short * 0.06f
                val mat = short * 0.06f
                val textH = short * 0.19f
                val ow = (pw + 2 * (wood + mat)).roundToInt()
                val oh = (ph + 2 * (wood + mat) + textH).roundToInt()
                val out = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
                val c = Canvas(out)
                woodBorder(c, ow.toFloat(), oh.toFloat(), wood)
                val inner = RectF(wood, wood, ow - wood, oh - wood)
                c.drawRect(inner, Paint().apply { color = Color.rgb(243, 237, 224) })
                // inner shadow of the moulding on the mat
                val sh = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE; strokeWidth = wood * 0.35f; color = Color.argb(70, 40, 24, 8)
                    maskFilter = BlurMaskFilter(wood * 0.25f, BlurMaskFilter.Blur.NORMAL)
                }
                c.drawRect(inner, sh)
                val dst = RectF(wood + mat, wood + mat, wood + mat + pw, wood + mat + ph)
                // bevel cut of the mat
                c.drawRect(RectF(dst.left - short * 0.006f, dst.top - short * 0.006f, dst.right + short * 0.006f, dst.bottom + short * 0.006f), Paint().apply { color = Color.rgb(252, 249, 241) })
                drawPhoto(c, photo, dst)
                val brown = Color.rgb(82, 54, 30)
                val pt = fit(paint(brown, short * 0.05f, face(Typeface.SERIF, 700, true), Paint.Align.CENTER), name, ow - 2 * (wood + mat))
                val ps = fit(paint(Color.rgb(130, 100, 70), short * 0.029f, Typeface.create(Typeface.SERIF, Typeface.NORMAL), Paint.Align.CENTER), l3, ow - 2 * (wood + mat))
                val ty = dst.bottom + mat * 0.5f
                c.drawText(name, ow / 2f, ty + textH * 0.45f, pt)
                c.drawText(l3, ow / 2f, ty + textH * 0.8f, ps)
                out
            }
            FrameStyle.INSTANT -> {
                val side = short * 0.055f
                val bottom = short * 0.26f
                val ow = (pw + 2 * side).roundToInt(); val oh = (ph + side + bottom).roundToInt()
                val out = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
                val c = Canvas(out)
                c.drawColor(Color.rgb(247, 244, 236))
                // faint paper texture: a soft vertical gradient
                c.drawRect(0f, 0f, ow.toFloat(), oh.toFloat(), Paint().apply {
                    shader = LinearGradient(0f, 0f, 0f, oh.toFloat(), Color.argb(0, 0, 0, 0), Color.argb(18, 90, 70, 40), Shader.TileMode.CLAMP)
                })
                val dst = RectF(side, side, side + pw, side + ph)
                drawPhoto(c, photo, dst)
                c.drawRect(dst, Paint().apply { style = Paint.Style.STROKE; strokeWidth = short * 0.002f; color = Color.argb(40, 0, 0, 0) })
                val ink = Color.rgb(38, 44, 70)
                val caption = m.customText.trim().ifEmpty { if (m.date) info.dateLine().substringBefore(' ') else name }
                val pc = fit(paint(ink, short * 0.075f, Typeface.create("cursive", Typeface.NORMAL), Paint.Align.CENTER), caption, ow - 2 * side)
                c.drawText(caption, ow / 2f, dst.bottom + bottom * 0.5f, pc)
                val sub = listOfNotNull(name.takeIf { caption != name }, info.exifLine("  ").ifEmpty { null }).joinToString("  ·  ")
                if (sub.isNotEmpty()) c.drawText(sub, ow / 2f, dst.bottom + bottom * 0.78f,
                    fit(paint(Color.rgb(140, 136, 128), short * 0.029f, align = Paint.Align.CENTER).apply { letterSpacing = 0.06f }, sub, ow - 2 * side))
                if (m.brand) wordmark(c, ow - side, oh - side * 0.6f, short * 0.022f, Color.rgb(170, 165, 155), alignRight = true)
                out
            }
        }
    }

    /** Centred three-line caption (model / size / exif) under a framed photo, plus the small wordmark. */
    private fun textBlock(
        c: Canvas, cx: Float, top: Float, h: Float, short: Float, name: String, l2: String, l3: String, brand: Boolean,
        ink: Int, dim: Int, maxW: Float, glow: Boolean = false,
    ) {
        val p1 = fit(paint(ink, short * 0.052f, BOLD, Paint.Align.CENTER), name, maxW)
        val p2 = fit(paint(dim, short * 0.031f, align = Paint.Align.CENTER), l2, maxW)
        val p3 = fit(paint(dim, short * 0.031f, align = Paint.Align.CENTER), l3, maxW)
        if (glow) listOf(p1, p2, p3).forEach { it.setShadowLayer(short * 0.006f, 0f, 0f, Color.argb(140, 0, 0, 0)) }
        c.drawText(name, cx, top + h * 0.37f, p1)
        c.drawText(l2, cx, top + h * 0.59f, p2)
        c.drawText(l3, cx, top + h * 0.76f, p3)
        if (brand) {
            val s = short * 0.024f
            val ww = wordmark(null, 0f, 0f, s, ink)
            wordmark(c, cx - ww / 2f, top + h * 0.93f, s, Color.argb(150, Color.red(dim), Color.green(dim), Color.blue(dim)))
        }
    }

    private fun woodBorder(c: Canvas, w: Float, h: Float, t: Float) {
        val base = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w, h, intArrayOf(Color.rgb(122, 78, 42), Color.rgb(150, 98, 54), Color.rgb(108, 68, 36)), null, Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w, h, base)
        // grain: thin wavy darker lines, deterministic
        val grain = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = max(1f, t * 0.03f); color = Color.argb(60, 50, 26, 8) }
        val rnd = java.util.Random(7)
        val path = android.graphics.Path()
        for (i in 0 until 16) {
            val off = t * (0.08f + 0.84f * i / 16f)
            val amp = t * 0.05f * (0.5f + rnd.nextFloat())
            val wl = w / (3f + rnd.nextFloat() * 4f)
            // top and bottom rails
            for (y0 in listOf(off, h - off)) {
                path.reset(); path.moveTo(0f, y0)
                var x = 0f
                while (x < w) { path.quadTo(x + wl / 4, y0 + amp, x + wl / 2, y0); path.quadTo(x + wl * 3 / 4, y0 - amp, x + wl, y0); x += wl }
                c.drawPath(path, grain)
            }
            for (x0 in listOf(off, w - off)) {
                path.reset(); path.moveTo(x0, 0f)
                var y = 0f
                val hl = h / (3f + rnd.nextFloat() * 4f)
                while (y < h) { path.quadTo(x0 + amp, y + hl / 4, x0, y + hl / 2); path.quadTo(x0 - amp, y + hl * 3 / 4, x0, y + hl); y += hl }
                c.drawPath(path, grain)
            }
        }
        // mitred corners + bevel highlights
        val light = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = max(1f, t * 0.06f); color = Color.argb(80, 255, 230, 190) }
        val darkL = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = max(1f, t * 0.06f); color = Color.argb(110, 30, 14, 4) }
        c.drawRect(t * 0.04f, t * 0.04f, w - t * 0.04f, h - t * 0.04f, light)
        c.drawRect(t * 0.96f, t * 0.96f, w - t * 0.96f, h - t * 0.96f, darkL)
        c.drawLine(0f, 0f, t, t, darkL); c.drawLine(w, 0f, w - t, t, darkL)
        c.drawLine(0f, h, t, h - t, darkL); c.drawLine(w, h, w - t, h - t, darkL)
    }

    // ------------------------------------------------------------------ sample for the settings preview

    /** A small made-up landscape (sky, sun, hills, lake) for the settings preview. */
    fun sample(w: Int = 900, h: Int = 600): Bitmap {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, h * 0.62f, intArrayOf(Color.rgb(46, 84, 150), Color.rgb(242, 150, 96), Color.rgb(255, 205, 140)), null, Shader.TileMode.CLAMP)
        })
        c.drawCircle(w * 0.68f, h * 0.5f, h * 0.09f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 236, 190) })
        val hill = android.graphics.Path().apply {
            moveTo(0f, h * 0.62f); quadTo(w * 0.2f, h * 0.38f, w * 0.42f, h * 0.58f); quadTo(w * 0.6f, h * 0.44f, w * 0.82f, h * 0.56f)
            quadTo(w * 0.92f, h * 0.5f, w.toFloat(), h * 0.55f); lineTo(w.toFloat(), h * 0.66f); lineTo(0f, h * 0.66f); close()
        }
        c.drawPath(hill, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(60, 52, 78) })
        c.drawRect(0f, h * 0.64f, w.toFloat(), h.toFloat(), Paint().apply {
            shader = LinearGradient(0f, h * 0.64f, 0f, h.toFloat(), intArrayOf(Color.rgb(220, 140, 100), Color.rgb(40, 60, 100)), null, Shader.TileMode.CLAMP)
        })
        val glint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(150, 255, 230, 180) }
        for (i in 0 until 7) c.drawRect(w * 0.68f - h * (0.08f - i * 0.008f), h * (0.68f + i * 0.035f), w * 0.68f + h * (0.08f - i * 0.008f), h * (0.68f + i * 0.035f) + h * 0.008f, glint)
        return b
    }

    fun sampleInfo(model: String) = ShotInfo(
        model = model, lensName = tx("광각 24mm"), iso = 50, shutterS = 1 / 320.0, fNumber = 1.7, focal35 = 24, ev = -0.7,
        width = 4000, height = 3000, bytes = 4_620_000L,
    )

}
