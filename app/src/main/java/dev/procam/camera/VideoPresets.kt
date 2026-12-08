package dev.procam.camera


import dev.procam.tx
import dev.procam.txf
import dev.procam.filter.ShareCode
import java.util.UUID

/**
 * A recording preset: the mode (동영상 / 프로 동영상) plus nearly everything in [VideoSettings] (resolution and aspect,
 * frame rate, codec, bitrate, HDR, stabilisation, tone, audio, processing, filter in video, key frames). The external
 * mic choice is left out on purpose: it depends on what is plugged into the phone.
 */
data class VideoPreset(
    val id: String,
    val name: String,
    val pro: Boolean,
    val v: VideoSettings,
    /** Set for the presets RealCam ships with (they can be deleted and restored). */
    val builtIn: Boolean = false,
    val note: String = "",
) {
    val summary: String get() = listOfNotNull(
        if (pro) tx("프로 동영상") else tx("동영상"),
        VideoRes.of(v.width, v.height)?.label,
        VideoPick.aspectOf(v.width, v.height)?.label,
        "${v.fps}fps",
        if (v.codec == VideoCodec.AVC) "H.264" else "HEVC",
        if (pro) txf("비트레이트 {0}", v.bitrate.label) else null,
        if (v.hdr10) "HDR" else null,
        if (v.tone != ToneProfile.STANDARD) v.tone.label else null,
        txf("손떨림 {0}", v.stabilization.label.substringBefore(' ')),
    ).joinToString(" · ")

    /** Same recording setup as [o] (names / ids aside). */
    fun sameAs(pro: Boolean, o: VideoSettings): Boolean = this.pro == pro && v.copy(externalMic = o.externalMic) == o
}

object VideoPresets {
    const val KIND = "video"

    /** Long-form YouTube: 4K 16:9 30p, HEVC at the high bitrate (≈ YouTube's recommended 35–45 Mbps), SDR, steady. */
    val YOUTUBE = VideoPreset(
        id = "builtin.youtube", name = tx("유튜브"), pro = true, builtIn = true,
        note = tx("가로로 들고 촬영 · 4K 16:9 · 업로드 권장 비트레이트"),
        v = VideoSettings(
            width = 3840, height = 2160, fps = 30, codec = VideoCodec.HEVC, bitrate = BitrateLevel.HIGH, hdr10 = false,
            stabilization = Stabilization.STANDARD, tone = ToneProfile.STANDARD, audio = AudioInput.CAMCORDER,
            processing = Processing.NATURAL, filterInVideo = true, keyframeSec = 1f,
        ),
    )

    /**
     * Reels / Shorts / TikTok: hold the phone upright for 9:16. 1080p is what these apps play back, H.264 SDR uploads
     * without colour shifts, and the strong stabilisation keeps walk-and-talk clips smooth.
     */
    val SHORTS = VideoPreset(
        id = "builtin.shorts", name = tx("릴스 · 숏츠 · 틱톡"), pro = false, builtIn = true,
        note = tx("세로로 들고 촬영하면 9:16 · 1080p · 강력 손떨림 보정"),
        v = VideoSettings(
            width = 1920, height = 1080, fps = 30, codec = VideoCodec.AVC, bitrate = BitrateLevel.HIGH, hdr10 = false,
            stabilization = Stabilization.PREVIEW, tone = ToneProfile.STANDARD, audio = AudioInput.CAMCORDER,
            processing = Processing.NATURAL, filterInVideo = true, keyframeSec = 1f,
        ),
    )

    val BUILT_INS = listOf(YOUTUBE, SHORTS)

    fun newId(): String = "u." + UUID.randomUUID().toString().take(8)

    fun encode(p: VideoPreset): Map<String, String> = linkedMapOf(
        "name" to p.name, "pro" to p.pro.toString(), "w" to p.v.width.toString(), "h" to p.v.height.toString(),
        "fps" to p.v.fps.toString(), "codec" to p.v.codec.name, "bitrate" to p.v.bitrate.name, "hdr" to p.v.hdr10.toString(),
        "stab" to p.v.stabilization.name, "tone" to p.v.tone.name, "audio" to p.v.audio.name, "proc" to p.v.processing.name,
        "filter" to p.v.filterInVideo.toString(), "gop" to p.v.keyframeSec.toString(), "note" to p.note,
    )

    fun decode(m: Map<String, String>, id: String, builtIn: Boolean = false): VideoPreset? {
        val d = VideoSettings()
        val w = m["w"]?.toIntOrNull()?.takeIf { it in 160..16384 } ?: return null
        val h = m["h"]?.toIntOrNull()?.takeIf { it in 120..16384 } ?: return null
        fun b(k: String, def: Boolean) = m[k]?.toBooleanStrictOrNull() ?: def
        // Built-in names / notes are stored in the language they were saved in: show them in the current one.
        val bi = if (builtIn) BUILT_INS.firstOrNull { it.id == id } else null
        fun same(stored: String?, now: String) = stored != null && dev.procam.L.ko(stored) == dev.procam.L.ko(now)
        return VideoPreset(
            id = id, name = if (bi != null && same(m["name"], bi.name)) bi.name else (m["name"] ?: tx("프리셋")).take(40).ifBlank { tx("프리셋") },
            pro = b("pro", false), builtIn = builtIn,
            note = if (bi != null && same(m["note"], bi.note)) bi.note else (m["note"] ?: "").take(80),
            v = VideoSettings(
                width = w, height = h, fps = (m["fps"]?.toIntOrNull() ?: d.fps).coerceIn(1, 960),
                codec = enumOr(m["codec"], d.codec), bitrate = enumOr(m["bitrate"], d.bitrate), hdr10 = b("hdr", d.hdr10),
                stabilization = enumOr(m["stab"], d.stabilization), tone = enumOr(m["tone"], d.tone),
                audio = enumOr(m["audio"], d.audio), processing = enumOr(m["proc"], d.processing),
                filterInVideo = b("filter", d.filterInVideo),
                keyframeSec = (m["gop"]?.toFloatOrNull()?.takeIf { !it.isNaN() } ?: d.keyframeSec).coerceIn(0.2f, 10f),
            ),
        )
    }

    private inline fun <reified E : Enum<E>> enumOr(n: String?, def: E): E = enumValues<E>().firstOrNull { it.name == n } ?: def

    /** One stored line: `id<TAB>builtIn<TAB>share code`. */
    fun toLine(p: VideoPreset): String = "${p.id}\t${p.builtIn}\t${ShareCode.wrap(KIND, encode(p))}"
    fun fromLine(line: String): VideoPreset? {
        val parts = line.split('\t')
        if (parts.size < 3) return null
        val (kind, kv) = ShareCode.unwrap(parts[2]) ?: return null
        return if (kind == KIND) decode(kv, parts[0], parts[1] == "true") else null
    }

    fun shareText(p: VideoPreset): String =
        txf("RealCam 녹화 프리셋 「{0}」\n{1}\n{2}\n\n", p.name, p.summary, ShareCode.wrap(KIND, encode(p))) +
            tx("RealCam → 설정 → 동영상 → 녹화 프리셋 → 붙여넣어 가져오기")

    /** A shared preset found anywhere in [text]; it gets a fresh id. */
    fun parse(text: String): VideoPreset? {
        val (kind, kv) = ShareCode.unwrap(text) ?: return null
        return if (kind == KIND) decode(kv, newId()) else null
    }
}
