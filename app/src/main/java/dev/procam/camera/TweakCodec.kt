package dev.procam.camera


import dev.procam.txf
import dev.procam.filter.ShareCode

/** Tweak configs are shareable like GCam XML configs: `RealCam:config:1:…`. */
object TweakCodec {
    const val KIND = "config"

    fun encode(t: Tweaks): Map<String, String> = linkedMapOf(
        "merge" to t.merge.toString(), "frames" to t.mergeFrames.toString(), "hdr" to t.hdrEv.toString(),
        "deghost" to t.deghost.name, "ispnr" to t.ispNrBeforeMerge.toString(), "shading" to t.shading.name,
        "hotpixel" to t.hotPixel.name, "ca" to t.aberration.name, "distortion" to t.distortion.name,
        "flicker" to t.antibanding.name, "tone" to t.toneMap.name, "lowlight" to t.lowLightPreview.toString(),
        "bracket" to t.bracket.name, "isocap" to t.isoCap.toString(), "maxshutter" to t.maxShutterNs.toString(),
        "interval" to t.intervalSec.toString(), "intcount" to t.intervalCount.toString(),
    )

    fun decode(m: Map<String, String>): Tweaks {
        val d = Tweaks()
        fun b(k: String, def: Boolean) = m[k]?.toBooleanStrictOrNull() ?: def
        return Tweaks(
            merge = b("merge", d.merge),
            mergeFrames = (m["frames"]?.toIntOrNull() ?: d.mergeFrames).coerceIn(2, 15),
            hdrEv = (m["hdr"]?.toFloatOrNull()?.takeIf { !it.isNaN() } ?: d.hdrEv).coerceIn(0f, 2f),
            deghost = enumOr(m["deghost"], d.deghost),
            ispNrBeforeMerge = b("ispnr", d.ispNrBeforeMerge),
            shading = enumOr(m["shading"], d.shading),
            hotPixel = enumOr(m["hotpixel"], d.hotPixel),
            aberration = enumOr(m["ca"], d.aberration),
            distortion = enumOr(m["distortion"], d.distortion),
            antibanding = enumOr(m["flicker"], d.antibanding),
            toneMap = enumOr(m["tone"], d.toneMap),
            lowLightPreview = b("lowlight", d.lowLightPreview),
            bracket = enumOr(m["bracket"], d.bracket),
            isoCap = (m["isocap"]?.toIntOrNull() ?: d.isoCap).coerceIn(0, 102400),
            maxShutterNs = (m["maxshutter"]?.toLongOrNull() ?: d.maxShutterNs).coerceIn(0L, 1_000_000_000L),
            intervalSec = (m["interval"]?.toIntOrNull() ?: d.intervalSec).coerceIn(0, 3600),
            intervalCount = (m["intcount"]?.toIntOrNull() ?: d.intervalCount).coerceIn(0, 9999),
        )
    }

    private inline fun <reified E : Enum<E>> enumOr(n: String?, def: E): E = enumValues<E>().firstOrNull { it.name == n } ?: def

    fun shareText(t: Tweaks): String =
        txf("RealCam 트윅 설정\n{0}\n\nRealCam → 설정 → 트윅 → 가져오기 에서 붙여넣으세요.", ShareCode.wrap(KIND, encode(t)))

    fun parse(text: String): Tweaks? {
        val (kind, kv) = ShareCode.unwrap(text) ?: return null
        return if (kind == KIND) decode(kv) else null
    }
}
