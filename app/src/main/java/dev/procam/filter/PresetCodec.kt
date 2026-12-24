package dev.procam.filter


import dev.procam.tx
import dev.procam.txf
import java.io.ByteArrayOutputStream
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Base64
import java.util.Locale
import java.util.UUID
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * Text share codes: `RealCam:<kind>:1:<base64url(deflate("k=v;k=v"))>`.
 * Plain text survives every messenger (KakaoTalk, SMS, mail) and can be pasted back.
 */
object ShareCode {
    private val PATTERN = Regex("""(?:RawEye|RealCam|ProCam):([a-z]+):1:([A-Za-z0-9_-]{8,})""")   // RealCam · ProCam: codes from before the renames

    fun wrap(kind: String, kv: Map<String, String>): String {
        val body = kv.entries.joinToString(";") { (k, v) -> "$k=${enc(v)}" }
        return "RawEye:$kind:1:" + Base64.getUrlEncoder().withoutPadding().encodeToString(deflate(body.toByteArray(Charsets.UTF_8)))
    }

    /** Finds the first share code anywhere in [text] (a whole chat message can be pasted). */
    fun unwrap(text: String): Pair<String, Map<String, String>>? {
        val m = PATTERN.find(text) ?: return null
        return try {
            val raw = inflate(Base64.getUrlDecoder().decode(m.groupValues[2])) ?: return null
            val body = String(raw, Charsets.UTF_8)
            val kv = body.split(';').filter { '=' in it }.associate { it.substringBefore('=') to dec(it.substringAfter('=')) }
            m.groupValues[1] to kv
        } catch (_: Throwable) { null }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun dec(s: String) = URLDecoder.decode(s, "UTF-8")

    private fun deflate(b: ByteArray): ByteArray {
        val d = Deflater(Deflater.BEST_COMPRESSION)
        d.setInput(b); d.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(512)
        while (!d.finished()) out.write(buf, 0, d.deflate(buf))
        d.end()
        return out.toByteArray()
    }

    private fun inflate(b: ByteArray): ByteArray? {
        val i = Inflater()
        i.setInput(b)
        val out = ByteArrayOutputStream()
        val buf = ByteArray(512)
        while (!i.finished()) {
            val n = i.inflate(buf)
            if (n == 0 && (i.needsInput() || i.needsDictionary())) break
            out.write(buf, 0, n)
            if (out.size() > 64 * 1024) { i.end(); return null }
        }
        i.end()
        return out.toByteArray()
    }
}

object PresetCodec {
    const val KIND = "preset"

    private fun f(v: Float) = String.format(Locale.US, "%.3f", v).trimEnd('0').trimEnd('.').let { if (it == "-0") "0" else it }
    private fun rgb(c: Rgb) = "${f(c.r)},${f(c.g)},${f(c.b)}"

    fun encodeParams(p: FilterParams): Map<String, String> {
        val d = FilterParams.IDENTITY
        val m = LinkedHashMap<String, String>()
        fun put(k: String, v: Float, def: Float) { if (f(v) != f(def)) m[k] = f(v) }
        fun put(k: String, v: Rgb, def: Rgb) { if (rgb(v) != rgb(def)) m[k] = rgb(v) }
        put("ex", p.exposure, d.exposure); put("ct", p.contrast, d.contrast)
        put("hl", p.highlights, d.highlights); put("sh", p.shadows, d.shadows)
        put("sa", p.saturation, d.saturation); put("vi", p.vibrance, d.vibrance)
        put("ss", p.shadowSat, d.shadowSat); put("hs", p.highlightSat, d.highlightSat)
        put("te", p.temperature, d.temperature); put("ti", p.tint, d.tint)
        put("fa", p.fade, d.fade); put("fc", p.filmCurve, d.filmCurve)
        put("gr", p.grain, d.grain); put("gz", p.grainSize, d.grainSize)
        put("go", p.grainRough, d.grainRough); put("gc", p.grainColor, d.grainColor)
        put("ha", p.halation, d.halation); put("vg", p.vignette, d.vignette); put("sp", p.sharpen, d.sharpen)
        put("sc", p.shadowColor, d.shadowColor); put("hc", p.highlightColor, d.highlightColor); put("st", p.split, d.split)
        put("mo", p.mono, d.mono); put("mm", p.monoMix, d.monoMix)
        put("xr", p.mixR, d.mixR); put("xg", p.mixG, d.mixG); put("xb", p.mixB, d.mixB)
        put("ke", p.keep, d.keep); put("kh", p.keepHue, d.keepHue); put("kw", p.keepWidth, d.keepWidth)
        return m
    }

    fun decodeParams(m: Map<String, String>): FilterParams {
        val d = FilterParams.IDENTITY
        fun g(k: String, def: Float, lo: Float, hi: Float) = (m[k]?.toFloatOrNull() ?: def).let { if (it.isNaN()) def else it.coerceIn(lo, hi) }
        fun c(k: String, def: Rgb): Rgb {
            val parts = m[k]?.split(',')?.mapNotNull { it.toFloatOrNull()?.takeIf { v -> !v.isNaN() } } ?: return def
            if (parts.size != 3) return def
            return Rgb(parts[0].coerceIn(-1f, 2f), parts[1].coerceIn(-1f, 2f), parts[2].coerceIn(-1f, 2f))
        }
        return FilterParams(
            exposure = g("ex", d.exposure, -2f, 2f), contrast = g("ct", d.contrast, -1f, 1f),
            highlights = g("hl", d.highlights, -1f, 1f), shadows = g("sh", d.shadows, -1f, 1f),
            saturation = g("sa", d.saturation, -1f, 1f), vibrance = g("vi", d.vibrance, -1f, 1f),
            shadowSat = g("ss", d.shadowSat, -1f, 1f), highlightSat = g("hs", d.highlightSat, -1f, 1f),
            temperature = g("te", d.temperature, -1f, 1f), tint = g("ti", d.tint, -1f, 1f),
            fade = g("fa", d.fade, 0f, 1f), filmCurve = g("fc", d.filmCurve, 0f, 1f),
            grain = g("gr", d.grain, 0f, 1f), grainSize = g("gz", d.grainSize, 0.5f, 3f),
            grainRough = g("go", d.grainRough, 0f, 1f), grainColor = g("gc", d.grainColor, 0f, 1f),
            halation = g("ha", d.halation, 0f, 1f), vignette = g("vg", d.vignette, 0f, 1f), sharpen = g("sp", d.sharpen, 0f, 1f),
            shadowColor = c("sc", d.shadowColor), highlightColor = c("hc", d.highlightColor), split = g("st", d.split, 0f, 1f),
            mono = g("mo", d.mono, 0f, 1f), monoMix = c("mm", d.monoMix),
            mixR = c("xr", d.mixR), mixG = c("xg", d.mixG), mixB = c("xb", d.mixB),
            keep = g("ke", d.keep, 0f, 1f), keepHue = g("kh", d.keepHue, 0f, 360f), keepWidth = g("kw", d.keepWidth, 4f, 90f),
        )
    }

    fun code(name: String, p: FilterParams): String =
        ShareCode.wrap(KIND, LinkedHashMap<String, String>().apply { put("name", name.take(40)); putAll(encodeParams(p)) })

    fun shareText(name: String, p: FilterParams): String =
        txf("RawEye 필터 프리셋 「{0}」\n{1}\n\nRawEye → 필터 → 가져오기 에서 붙여넣거나, 이 메시지를 RawEye로 공유하세요.", name, code(name, p))

    /** Parses a preset share code found anywhere in [text]; returns null if there is none. */
    fun parse(text: String): UserPreset? {
        val (kind, kv) = ShareCode.unwrap(text) ?: return null
        if (kind != KIND) return null
        val name = kv["name"]?.trim()?.take(40)?.ifBlank { null } ?: tx("가져온 프리셋")
        return UserPreset(newId(), name, decodeParams(kv))
    }

    fun newId(): String = "u_" + UUID.randomUUID().toString().replace("-", "").take(12)

    /** Local storage line (one preset per line). */
    fun toLine(u: UserPreset): String = ShareCode.wrap(KIND, LinkedHashMap<String, String>().apply {
        put("id", u.id); put("name", u.name); putAll(encodeParams(u.params))
    })

    fun fromLine(line: String): UserPreset? {
        val (kind, kv) = ShareCode.unwrap(line) ?: return null
        if (kind != KIND) return null
        val id = kv["id"] ?: return null
        return UserPreset(id, kv["name"] ?: tx("프리셋"), decodeParams(kv))
    }
}
