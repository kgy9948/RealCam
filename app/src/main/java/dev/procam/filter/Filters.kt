package dev.procam.filter


import dev.procam.tx
import dev.procam.txf
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Deterministic, purely mathematical colour filters (no AI / scene detection).
 * Every filter is a fixed set of parameters evaluated by the same GPU shader for
 * preview, video recording and still photos, so what you see is what you get.
 */
data class Rgb(val r: Float, val g: Float, val b: Float) {
    companion object {
        val NEUTRAL = Rgb(0.5f, 0.5f, 0.5f)
        val LUMA = Rgb(0.299f, 0.587f, 0.114f)
        val RED = Rgb(1f, 0f, 0f)
        val GREEN = Rgb(0f, 1f, 0f)
        val BLUE = Rgb(0f, 0f, 1f)

        /** Split-toning colour from a hue (degrees) and strength (0..1), centred on neutral grey. */
        fun tone(hueDeg: Float, strength: Float): Rgb {
            val h = Math.toRadians(hueDeg.toDouble())
            // Opponent-colour wheel: 0° = red, 120° = green, 240° = blue.
            val r = cos(h).toFloat()
            val g = cos(h - 2.0943951).toFloat()
            val b = cos(h + 2.0943951).toFloat()
            val s = strength.coerceIn(0f, 1f) * 0.12f
            return Rgb(0.5f + r * s, 0.5f + g * s, 0.5f + b * s)
        }
    }

    /** Inverse of [tone]: hue in degrees and strength 0..1. */
    fun toneHueStrength(): Pair<Float, Float> {
        val r = this.r - 0.5f; val g = this.g - 0.5f; val b = this.b - 0.5f
        val x = r - (g + b) / 2f
        val y = (g - b) * 0.8660254f
        val mag = sqrt(x * x + y * y) / 1.5f
        var hue = Math.toDegrees(atan2(y.toDouble(), x.toDouble())).toFloat()
        if (hue < 0f) hue += 360f
        return hue to (mag / 0.12f).coerceIn(0f, 1f)
    }
}

data class FilterParams(
    val exposure: Float = 0f,     // stops, -2..2
    val contrast: Float = 0f,     // -1..1
    val highlights: Float = 0f,   // -1..1
    val shadows: Float = 0f,      // -1..1
    val saturation: Float = 0f,   // -1..1
    val vibrance: Float = 0f,     // -1..1
    val shadowSat: Float = 0f,    // -1..1 saturation in the shadows only
    val highlightSat: Float = 0f, // -1..1 saturation in the highlights only
    val temperature: Float = 0f,  // -1 (cool) .. 1 (warm)
    val tint: Float = 0f,         // -1 (green) .. 1 (magenta)
    val fade: Float = 0f,         // 0..1  lifted blacks / softened whites
    val filmCurve: Float = 0f,    // 0..1  S-shaped film tone curve
    val grain: Float = 0f,        // 0..1  grain amount
    val grainSize: Float = 1f,    // 0.5..3 grain particle size (relative to image height, so preview == photo)
    val grainRough: Float = 0.5f, // 0..1  0 = soft round grain, 1 = gritty multi-octave grain
    val grainColor: Float = 0f,   // 0..1  0 = luminance grain (B&W / modern stock), 1 = dye-cloud colour grain
    val halation: Float = 0f,     // 0..1  red glow around highlights (remjet-less cine film)
    val vignette: Float = 0f,     // 0..1
    val sharpen: Float = 0f,      // 0..1  simple 3x3 unsharp mask (linear, not AI)
    val shadowColor: Rgb = Rgb.NEUTRAL,
    val highlightColor: Rgb = Rgb.NEUTRAL,
    val split: Float = 0f,        // 0..1 split-toning strength
    val mono: Float = 0f,         // 0..1 black & white amount
    val monoMix: Rgb = Rgb.LUMA,
    /** Channel mixer rows (dye cross-talk of a film stock): out.r = dot(mixR, in) … */
    val mixR: Rgb = Rgb.RED,
    val mixG: Rgb = Rgb.GREEN,
    val mixB: Rgb = Rgb.BLUE,
    /** Colour point: keep one hue, turn everything else grey. 0 = off, 1 = other colours fully grey. */
    val keep: Float = 0f,
    val keepHue: Float = 0f,      // 0..360, HSV hue that stays in colour (0 red, 120 green, 240 blue)
    val keepWidth: Float = 22f,   // ± degrees around keepHue that count as "the colour"
) {
    val isIdentity: Boolean get() = this == IDENTITY

    companion object {
        val IDENTITY = FilterParams()
    }
}

enum class FilterCategory(val label: String) { BASIC(tx("기본")), FILM(tx("필름")), MONO(tx("흑백")), POINT(tx("포인트")), LAB(tx("실험실")), MINE(tx("내 프리셋")) }

data class FilterPreset(
    val id: String,
    val name: String,
    val params: FilterParams,
    /** ARGB colour used for the little swatch in the filter strip. */
    val swatch: Long,
    val category: FilterCategory = FilterCategory.BASIC,
    /** One-line description (film presets describe the stock they emulate). */
    val note: String = "",
)

object FilterPresets {
    val ORIGINAL = FilterPreset("original", tx("원본"), FilterParams.IDENTITY, 0xFF9E9E9E)
    private val B = FilterCategory.BASIC
    private val F = FilterCategory.FILM
    private val M = FilterCategory.MONO
    private val P = FilterCategory.POINT
    private fun point(id: String, name: String, hue: Float, width: Float, swatch: Long) =
        FilterPreset("point_$id", name, FilterParams(keep = 1f, keepHue = hue, keepWidth = width, contrast = 0.06f), swatch, P,
            txf("{0} 계열만 컬러로 남기고 나머지는 흑백", tx(dev.procam.L.ko(name).removeSuffix("만")).lowercase()))

    /** 실험실 › 실험실 필터 프리셋: shown as their own tab only while that switch is on. */
    val lab: List<FilterPreset> = listOf(
        FilterPreset("lab_expired", tx("만료 필름"), FilterParams(
            contrast = -0.18f, saturation = -0.22f, temperature = 0.18f, tint = 0.12f, fade = 0.32f, filmCurve = 0.25f,
            shadowColor = Rgb(0.5f, 0.42f, 0.56f), highlightColor = Rgb(0.62f, 0.56f, 0.4f), split = 0.45f,
            vignette = 0.3f, grain = 0.45f, grainSize = 1.4f, grainRough = 0.7f, grainColor = 0.6f,
        ), 0xFFB79A7E, FilterCategory.LAB, tx("유통기한이 지난 필름 · 들뜬 검정, 마젠타 그림자, 거친 색 입자")),
        FilterPreset("lab_xpro", tx("크로스 프로세스"), FilterParams(
            contrast = 0.32f, saturation = 0.28f, highlights = -0.1f, temperature = -0.05f, tint = -0.18f, filmCurve = 0.55f,
            shadowColor = Rgb(0.36f, 0.42f, 0.66f), highlightColor = Rgb(0.66f, 0.64f, 0.34f), split = 0.6f, vignette = 0.2f, grain = 0.18f,
        ), 0xFF9CCC65, FilterCategory.LAB, tx("슬라이드 필름을 네거티브 약품으로 현상한 듯 · 노란 하이라이트, 파란 그림자, 강한 대비")),
        FilterPreset("lab_push", tx("2스톱 증감"), FilterParams(
            exposure = 0.25f, contrast = 0.4f, shadows = -0.2f, saturation = 0.08f, filmCurve = 0.5f,
            grain = 0.55f, grainSize = 1.6f, grainRough = 0.8f, grainColor = 0.3f,
        ), 0xFF5D4037, FilterCategory.LAB, tx("ISO를 두 단 올려 찍고 길게 현상한 필름 · 깊은 검정, 큰 입자")),
        FilterPreset("lab_ir", tx("적외선 흉내"), FilterParams(
            mono = 1f, monoMix = Rgb(0.15f, 1.05f, -0.2f), contrast = 0.3f, highlights = 0.15f, filmCurve = 0.4f, halation = 0.35f,
            grain = 0.3f, vignette = 0.25f,
        ), 0xFFECEFF1, FilterCategory.LAB, tx("흑백 적외선 필름처럼 · 하얀 나뭇잎, 어두운 하늘, 번지는 빛")),
        FilterPreset("lab_selenium", tx("셀레늄 토닝"), FilterParams(
            mono = 1f, contrast = 0.2f, filmCurve = 0.35f, shadowColor = Rgb(0.56f, 0.44f, 0.5f), highlightColor = Rgb(0.52f, 0.5f, 0.47f),
            split = 0.55f, grain = 0.22f,
        ), 0xFF8E6E7A, FilterCategory.LAB, tx("흑백 인화지를 셀레늄으로 토닝 · 자줏빛 그림자")),
    )

    val all: List<FilterPreset> = listOf(
        ORIGINAL,
        FilterPreset("natural", tx("내추럴"), FilterParams(contrast = -0.08f, saturation = -0.08f, highlights = -0.15f, shadows = 0.1f), 0xFFB0BEC5, B),
        FilterPreset("vivid", tx("비비드"), FilterParams(contrast = 0.15f, saturation = 0.25f, vibrance = 0.2f), 0xFFE91E63, B),
        FilterPreset("chrome", tx("크롬"), FilterParams(contrast = 0.2f, saturation = -0.2f, highlights = -0.2f, shadows = -0.1f, filmCurve = 0.4f,
            shadowColor = Rgb(0.45f, 0.5f, 0.56f), split = 0.25f), 0xFF607D8B, B),
        FilterPreset("cine_teal", tx("시네마 틸"), FilterParams(contrast = 0.12f, saturation = -0.05f, filmCurve = 0.4f,
            shadowColor = Rgb(0.32f, 0.52f, 0.62f), highlightColor = Rgb(0.68f, 0.52f, 0.38f), split = 0.6f, vignette = 0.15f), 0xFF26A69A, B),
        FilterPreset("cine_warm", tx("시네마 웜"), FilterParams(contrast = 0.1f, temperature = 0.3f, tint = 0.05f, fade = 0.1f, filmCurve = 0.45f,
            highlightColor = Rgb(0.62f, 0.5f, 0.38f), split = 0.3f), 0xFFFF8F00, B),
        FilterPreset("bleach", tx("블리치 바이패스"), FilterParams(contrast = 0.35f, saturation = -0.45f, filmCurve = 0.3f, sharpen = 0.2f), 0xFF8D6E63, B),
        FilterPreset("matte", tx("매트"), FilterParams(contrast = -0.15f, saturation = -0.15f, fade = 0.45f), 0xFFBCAAA4, B),
        FilterPreset("cool", tx("쿨"), FilterParams(temperature = -0.3f, tint = -0.03f, saturation = -0.05f, highlights = -0.1f), 0xFF42A5F5, B),
        FilterPreset("golden", tx("골든아워"), FilterParams(temperature = 0.4f, tint = 0.08f, saturation = 0.1f, shadows = 0.15f,
            highlightColor = Rgb(0.65f, 0.55f, 0.35f), split = 0.3f), 0xFFFFB300, B),
        FilterPreset("pastel", tx("파스텔"), FilterParams(contrast = -0.25f, saturation = -0.2f, highlights = 0.1f, shadows = 0.3f, fade = 0.2f, exposure = 0.15f), 0xFFF8BBD0, B),

        // ---------------- colour film emulations (approximations, not affiliated with the manufacturers)
        FilterPreset("portra400", "Portra 400", FilterParams(
            contrast = -0.12f, highlights = -0.18f, shadows = 0.08f, saturation = -0.06f, vibrance = 0.06f, shadowSat = -0.3f, highlightSat = -0.12f,
            temperature = 0.12f, tint = 0.03f, fade = 0.07f, filmCurve = 0.35f,
            shadowColor = Rgb(0.48f, 0.5f, 0.52f), highlightColor = Rgb(0.56f, 0.52f, 0.46f), split = 0.3f,
            mixG = Rgb(0.05f, 0.92f, 0.03f),
            grain = 0.24f, grainSize = 1.0f, grainRough = 0.4f, grainColor = 0.25f,
        ), 0xFFE8B48E, F, tx("따뜻한 피부톤, 낮은 대비, 차분한 녹색 · 고운 입자")),
        FilterPreset("portra160", "Portra 160", FilterParams(
            contrast = -0.15f, highlights = -0.15f, shadows = 0.06f, saturation = -0.12f, shadowSat = -0.25f,
            temperature = 0.06f, tint = 0.02f, fade = 0.05f, filmCurve = 0.3f,
            highlightColor = Rgb(0.54f, 0.52f, 0.48f), split = 0.25f, mixG = Rgb(0.04f, 0.93f, 0.03f),
            grain = 0.13f, grainSize = 0.8f, grainRough = 0.3f, grainColor = 0.2f,
        ), 0xFFEAC9B0, F, tx("포트레이트용 저감도 – 아주 부드럽고 담백함")),
        FilterPreset("ektar100", "Ektar 100", FilterParams(
            contrast = 0.18f, shadows = -0.05f, saturation = 0.3f, vibrance = 0.1f, temperature = 0.05f, filmCurve = 0.45f,
            mixR = Rgb(1.08f, -0.05f, -0.03f), mixB = Rgb(-0.02f, -0.03f, 1.05f),
            grain = 0.08f, grainSize = 0.7f, grainRough = 0.3f, grainColor = 0.2f,
        ), 0xFFD84315, F, tx("가장 선명한 컬러 네거티브 – 진한 빨강·파랑")),
        FilterPreset("gold200", "Gold 200", FilterParams(
            contrast = 0.05f, saturation = 0.12f, temperature = 0.25f, tint = 0.04f, fade = 0.06f, filmCurve = 0.35f,
            highlightColor = Rgb(0.6f, 0.54f, 0.4f), split = 0.35f,
            grain = 0.26f, grainSize = 1.1f, grainRough = 0.5f, grainColor = 0.3f,
        ), 0xFFFFC107, F, tx("노란 햇살 느낌의 데일리 필름")),
        FilterPreset("ultramax400", "UltraMax 400", FilterParams(
            contrast = 0.12f, saturation = 0.18f, temperature = 0.18f, filmCurve = 0.4f, shadowColor = Rgb(0.53f, 0.48f, 0.47f), split = 0.25f,
            grain = 0.32f, grainSize = 1.2f, grainRough = 0.6f, grainColor = 0.35f, vignette = 0.12f,
        ), 0xFFFF7043, F, tx("필름 카메라 감성 – 진한 색, 거친 입자")),
        FilterPreset("superia400", "Superia 400", FilterParams(
            contrast = 0.1f, saturation = 0.1f, temperature = -0.04f, tint = -0.06f, filmCurve = 0.4f,
            shadowColor = Rgb(0.46f, 0.53f, 0.5f), split = 0.4f, mixG = Rgb(-0.02f, 1.04f, -0.02f),
            grain = 0.28f, grainSize = 1.15f, grainRough = 0.55f, grainColor = 0.35f,
        ), 0xFF43A047, F, tx("녹색 섀도, 시원한 필름 컬러")),
        FilterPreset("pro400h", "Pro 400H", FilterParams(
            exposure = 0.2f, contrast = -0.18f, highlights = -0.1f, saturation = -0.15f, temperature = -0.05f, fade = 0.12f, filmCurve = 0.2f,
            shadowColor = Rgb(0.5f, 0.53f, 0.5f), highlightColor = Rgb(0.47f, 0.52f, 0.54f), split = 0.35f,
            grain = 0.18f, grainSize = 0.95f, grainRough = 0.35f, grainColor = 0.25f,
        ), 0xFFA5D6A7, F, tx("밝고 공기감 있는 파스텔 – 웨딩 필름")),
        FilterPreset("velvia50", "Velvia 50", FilterParams(
            contrast = 0.3f, shadows = -0.12f, saturation = 0.4f, vibrance = 0.15f, temperature = -0.02f, tint = 0.04f, filmCurve = 0.55f,
            mixB = Rgb(-0.03f, -0.05f, 1.08f), vignette = 0.1f,
            grain = 0.05f, grainSize = 0.6f, grainRough = 0.2f, grainColor = 0.1f,
        ), 0xFF1E88E5, F, tx("풍경용 슬라이드 – 아주 진한 채도와 깊은 파랑")),
        FilterPreset("provia100", "Provia 100F", FilterParams(
            contrast = 0.15f, saturation = 0.12f, filmCurve = 0.4f,
            grain = 0.06f, grainSize = 0.65f, grainRough = 0.25f, grainColor = 0.1f,
        ), 0xFF5C6BC0, F, tx("중립적인 슬라이드 필름 – 깨끗한 기준 색")),
        FilterPreset("kchrome64", "K-Chrome 64", FilterParams(
            contrast = 0.2f, shadows = -0.08f, saturation = 0.22f, temperature = 0.08f, filmCurve = 0.5f,
            mixR = Rgb(1.06f, -0.04f, -0.02f), shadowColor = Rgb(0.5f, 0.48f, 0.47f), split = 0.2f,
            grain = 0.08f, grainSize = 0.75f, grainRough = 0.3f, grainColor = 0.15f,
        ), 0xFFC62828, F, tx("빈티지 슬라이드 – 깊은 빨강과 묵직한 섀도")),
        FilterPreset("cinestill800t", "CineStill 800T", FilterParams(
            contrast = 0.08f, highlights = -0.1f, saturation = 0.05f, temperature = -0.3f, tint = 0.02f, filmCurve = 0.4f,
            shadowColor = Rgb(0.44f, 0.5f, 0.58f), split = 0.35f, halation = 0.7f,
            grain = 0.32f, grainSize = 1.25f, grainRough = 0.55f, grainColor = 0.4f,
        ), 0xFF3949AB, F, tx("텅스텐 시네마 필름 – 푸른 밤, 빛 주변 붉은 할레이션")),
        FilterPreset("cinestill50d", "CineStill 50D", FilterParams(
            contrast = 0.1f, saturation = 0.08f, temperature = -0.04f, filmCurve = 0.35f, halation = 0.4f,
            grain = 0.07f, grainSize = 0.7f, grainRough = 0.3f, grainColor = 0.15f,
        ), 0xFF4FC3F7, F, tx("주광 시네마 필름 – 깨끗한 색 + 은은한 할레이션")),

        // ---------------- black & white
        FilterPreset("mono", tx("모노"), FilterParams(mono = 1f, contrast = 0.05f, filmCurve = 0.3f), 0xFFE0E0E0, M),
        FilterPreset("noir", tx("느와르"), FilterParams(mono = 1f, monoMix = Rgb(0.45f, 0.45f, 0.1f), contrast = 0.45f, filmCurve = 0.6f,
            shadows = -0.2f, grain = 0.3f, vignette = 0.45f), 0xFF212121, M),
        FilterPreset("sepia", tx("세피아"), FilterParams(mono = 1f, shadowColor = Rgb(0.45f, 0.4f, 0.32f), highlightColor = Rgb(0.62f, 0.55f, 0.42f),
            split = 0.8f, fade = 0.15f, grain = 0.15f), 0xFF8D6E63, M),
        FilterPreset("trix400", "Tri-X 400", FilterParams(
            mono = 1f, monoMix = Rgb(0.3f, 0.55f, 0.15f), contrast = 0.3f, shadows = -0.05f, filmCurve = 0.5f,
            grain = 0.45f, grainSize = 1.3f, grainRough = 0.75f,
        ), 0xFF424242, M, tx("다큐멘터리 흑백 – 강한 대비, 거친 입자")),
        FilterPreset("hp5", "HP5 Plus", FilterParams(
            mono = 1f, monoMix = Rgb(0.32f, 0.53f, 0.15f), contrast = 0.12f, fade = 0.04f, filmCurve = 0.35f,
            grain = 0.38f, grainSize = 1.2f, grainRough = 0.6f,
        ), 0xFF757575, M, tx("부드러운 계조의 흑백")),
        FilterPreset("delta3200", "Delta 3200", FilterParams(
            mono = 1f, monoMix = Rgb(0.33f, 0.5f, 0.17f), contrast = 0.2f, highlights = -0.1f, fade = 0.08f, filmCurve = 0.4f,
            grain = 0.7f, grainSize = 1.8f, grainRough = 0.85f, vignette = 0.15f,
        ), 0xFF303030, M, tx("초고감도 흑백 – 큼직한 입자")),
        point("red", tx("빨강만"), 0f, 20f, 0xFFE53935),
        point("orange", tx("주황만"), 28f, 14f, 0xFFFB8C00),
        point("yellow", tx("노랑만"), 55f, 16f, 0xFFFDD835),
        point("green", tx("초록만"), 115f, 35f, 0xFF43A047),
        point("sky", tx("하늘만"), 195f, 22f, 0xFF29B6F6),
        point("blue", tx("파랑만"), 225f, 25f, 0xFF1E63E9),
        point("purple", tx("보라만"), 275f, 25f, 0xFF8E24AA),
        point("pink", tx("분홍만"), 330f, 20f, 0xFFEC407A),
    )

    fun byId(id: String): FilterPreset? = all.firstOrNull { it.id == id } ?: lab.firstOrNull { it.id == id }
}

/** A look the user built in the editor; stored locally and shareable as a text code. */
data class UserPreset(val id: String, val name: String, val params: FilterParams) {
    fun asPreset(): FilterPreset = FilterPreset(id, name, params, swatchFor(params), FilterCategory.MINE)

    companion object {
        /** Swatch = a mid-grey run through the most visible parts of the look. */
        fun swatchFor(p: FilterParams): Long {
            var r = 0.55f + p.temperature * 0.2f + (p.highlightColor.r - 0.5f) * p.split + (p.shadowColor.r - 0.5f) * p.split
            var g = 0.55f - p.tint * 0.15f + (p.highlightColor.g - 0.5f) * p.split + (p.shadowColor.g - 0.5f) * p.split
            var b = 0.55f - p.temperature * 0.2f + (p.highlightColor.b - 0.5f) * p.split + (p.shadowColor.b - 0.5f) * p.split
            val l = (r + g + b) / 3f
            val s = (1f + p.saturation) * (1f - p.mono)
            r = l + (r - l) * s * 2f; g = l + (g - l) * s * 2f; b = l + (b - l) * s * 2f
            fun c(v: Float) = (min(1f, max(0f, v)) * 255).toLong()
            return 0xFF000000L or (c(r) shl 16) or (c(g) shl 8) or c(b)
        }
    }
}

/** True when two parameter sets render the same within tolerance. */
fun FilterParams.closeTo(o: FilterParams): Boolean = PresetCodec.encodeParams(this) == PresetCodec.encodeParams(o)
