package dev.procam.camera


import dev.procam.tx
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaActionSound
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Shutter sounds of the skins (설정 › 촬영 보조 › 테마별 셔터음). Synthesized at start-up — no sound files and nothing
 * sampled from any camera. SYSTEM = the phone's own shutter sound (MediaActionSound).
 */
enum class ShutterTone(val label: String) {
    SYSTEM(tx("시스템")), SOFT(tx("부드러운 이중 클릭")), CRISP(tx("전자식 짧은 클릭")), DIGI(tx("디지털 셔터")), GLASS(tx("유리 클릭")),
    PHONE(tx("휴대폰 이중 셔터")), MECH(tx("포컬플레인 셔터")), MIRROR(tx("미러 업·다운")), FILM(tx("필름 감기 모터")), LEAF(tx("리프 셔터")),
    BEEP(tx("전자음 + 클릭")), CHIME(tx("알림 차임")), POP(tx("팝")), TICK(tx("가벼운 틱")), CLUNK(tx("묵직한 리프 셔터")), WIND(tx("리프 셔터 + 썸휠 감기")), PENCIL(tx("연필 스케치 + 종이 탭")),
}

object ToneSynth {
    const val RATE = 44100

    fun pcm(t: ShutterTone): ShortArray {
        val b = Buf(0.45f)
        when (t) {
            ShutterTone.SYSTEM -> Unit
            ShutterTone.SOFT -> { b.noise(0f, 0.012f, 0.5f, 0.004f, lp = 0.25f); b.noise(0.07f, 0.014f, 0.4f, 0.005f, lp = 0.2f) }
            ShutterTone.CRISP -> { b.sine(0f, 0.012f, 3200f, 0.35f, 0.004f); b.noise(0f, 0.012f, 0.8f, 0.003f, lp = 0.8f); b.noise(0.045f, 0.01f, 0.6f, 0.003f, lp = 0.7f) }
            ShutterTone.DIGI -> { b.noise(0f, 0.045f, 0.7f, 0.012f, lp = 0.5f); b.sine(0f, 0.03f, 1800f, 0.2f, 0.01f); b.noise(0.09f, 0.05f, 0.55f, 0.014f, lp = 0.35f) }
            ShutterTone.GLASS -> { b.sine(0f, 0.025f, 2400f, 0.35f, 0.008f); b.noise(0.012f, 0.06f, 0.55f, 0.015f, lp = 0.45f) }
            ShutterTone.PHONE -> { b.noise(0f, 0.05f, 0.75f, 0.014f, lp = 0.6f); b.noise(0.11f, 0.06f, 0.65f, 0.018f, lp = 0.22f) }
            ShutterTone.MECH -> {
                b.noise(0f, 0.008f, 0.9f, 0.002f, lp = 0.9f); b.sine(0f, 0.02f, 4500f, 0.15f, 0.006f)
                b.noise(0.035f, 0.01f, 0.8f, 0.0025f, lp = 0.85f); b.sine(0.035f, 0.025f, 3900f, 0.12f, 0.007f)
            }
            ShutterTone.MIRROR -> {
                b.sine(0f, 0.06f, 120f, 0.6f, 0.02f); b.noise(0f, 0.03f, 0.6f, 0.008f, lp = 0.3f)
                b.noise(0.08f, 0.012f, 0.7f, 0.003f, lp = 0.8f)
                b.sine(0.16f, 0.05f, 140f, 0.45f, 0.015f); b.noise(0.16f, 0.03f, 0.5f, 0.008f, lp = 0.3f)
            }
            ShutterTone.FILM -> {
                b.noise(0f, 0.01f, 0.8f, 0.003f, lp = 0.8f)
                b.motor(0.06f, 0.32f, 0.35f)
            }
            ShutterTone.LEAF -> b.noise(0f, 0.01f, 0.45f, 0.003f, lp = 0.35f)
            ShutterTone.BEEP -> { b.square(0f, 0.07f, 2000f, 0.25f); b.noise(0.11f, 0.03f, 0.6f, 0.008f, lp = 0.5f) }
            ShutterTone.CHIME -> { b.sine(0f, 0.09f, 1318.5f, 0.35f, 0.035f); b.sine(0.07f, 0.16f, 987.8f, 0.35f, 0.06f) }
            ShutterTone.TICK -> { b.sine(0f, 0.02f, 2600f, 0.25f, 0.006f); b.noise(0f, 0.006f, 0.35f, 0.002f, lp = 0.6f) }
            ShutterTone.CLUNK -> { b.sine(0f, 0.08f, 90f, 0.55f, 0.025f); b.noise(0f, 0.02f, 0.55f, 0.006f, lp = 0.3f); b.noise(0.05f, 0.015f, 0.45f, 0.004f, lp = 0.25f) }
            ShutterTone.WIND -> {
                b.noise(0f, 0.01f, 0.5f, 0.003f, lp = 0.4f)
                for (k in 0 until 6) b.noise(0.12f + k * 0.035f, 0.006f, 0.45f, 0.0015f, lp = 0.75f)
            }
            ShutterTone.PENCIL -> {
                // two quick pencil strokes on paper, then a soft tap of the page
                b.noise(0f, 0.05f, 0.28f, 0.03f, lp = 0.6f); b.noise(0.06f, 0.07f, 0.32f, 0.04f, lp = 0.55f)
                b.noise(0.15f, 0.01f, 0.5f, 0.003f, lp = 0.3f)
            }
            ShutterTone.POP -> { b.sweep(0f, 0.05f, 900f, 300f, 0.55f); b.noise(0f, 0.004f, 0.4f, 0.0015f, lp = 0.6f) }
        }
        return b.toPcm()
    }

    private class Buf(seconds: Float) {
        val d = FloatArray((seconds * RATE).toInt())
        private var seed = 12345

        private fun rnd(): Float { seed = seed * 1103515245 + 12345; return ((seed ushr 16) and 0x7FFF) / 16384f - 1f }

        private inline fun span(at: Float, len: Float, f: (Int, Float) -> Float) {
            val s = (at * RATE).toInt()
            val n = (len * RATE).toInt()
            for (i in 0 until n) { val k = s + i; if (k in d.indices) d[k] += f(i, i.toFloat() / RATE) }
        }

        /** Noise burst: [decay] = time constant (s), [lp] one-pole low-pass coefficient (1 = bright, small = dull). */
        fun noise(at: Float, len: Float, amp: Float, decay: Float, lp: Float) {
            var y = 0f
            span(at, len) { i, t -> y += lp * (rnd() - y); y * amp * exp(-t / decay) * attack(i) }
        }

        fun sine(at: Float, len: Float, hz: Float, amp: Float, decay: Float) =
            span(at, len) { i, t -> (sin(2 * PI * hz * t).toFloat()) * amp * exp(-t / decay) * attack(i) }

        fun square(at: Float, len: Float, hz: Float, amp: Float) =
            span(at, len) { i, t -> (if (sin(2 * PI * hz * t) >= 0) 1f else -1f) * amp * attack(i) * release(t, len) }

        fun sweep(at: Float, len: Float, from: Float, to: Float, amp: Float) {
            var ph = 0.0
            span(at, len) { i, t ->
                val hz = from + (to - from) * (t / len)
                ph += 2 * PI * hz / RATE
                sin(ph).toFloat() * amp * attack(i) * release(t, len)
            }
        }

        /** Film-advance motor: a buzzing, slightly wavering whirr. */
        fun motor(at: Float, len: Float, amp: Float) {
            var y = 0f
            var ph = 0.0
            span(at, len) { i, t ->
                val hz = 170f + 25f * sin(2 * PI * 9 * t).toFloat()
                ph += 2 * PI * hz / RATE
                y += 0.3f * (rnd() - y)
                ((ph / PI % 2.0).toFloat() - 1f) * 0.6f * amp * attack(i) * release(t, len) + y * amp * 0.5f * release(t, len)
            }
        }

        private fun attack(i: Int) = (i / 44f).coerceAtMost(1f)     // 1 ms
        private fun release(t: Float, len: Float) = ((len - t) / 0.01f).coerceIn(0f, 1f)

        fun toPcm(): ShortArray {
            var last = d.size
            while (last > 1 && kotlin.math.abs(d[last - 1]) < 1e-4f) last--
            return ShortArray(last + 200) { i -> if (i < last) (d[i].coerceIn(-1f, 1f) * 32000f).toInt().toShort() else 0 }
        }
    }
}

/** Plays the skin's shutter tone; falls back to the system sound where the region requires an audible shutter and the phone is muted. */
class TonePlayer(private val ctx: Context) {
    private val tracks = HashMap<ShutterTone, AudioTrack>()
    private val regional = try { MediaActionSound.mustPlayShutterSound() } catch (_: Throwable) { false }

    /** False when the system sound must be used instead (muted phone in a shutter-sound region). */
    fun canPlay(): Boolean {
        if (!regional) return true
        val am = ctx.getSystemService(AudioManager::class.java) ?: return false
        return am.ringerMode == AudioManager.RINGER_MODE_NORMAL
    }

    fun play(t: ShutterTone) {
        if (t == ShutterTone.SYSTEM) return
        val tr = tracks.getOrPut(t) {
            val pcm = ToneSynth.pcm(t)
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(ToneSynth.RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.size * 2).build()
                .also { it.write(pcm, 0, pcm.size) }
        }
        try {
            if (tr.playState == AudioTrack.PLAYSTATE_PLAYING) tr.stop()
            tr.reloadStaticData()
            tr.play()
        } catch (_: Throwable) {}
    }

    fun release() { tracks.values.forEach { try { it.release() } catch (_: Throwable) {} }; tracks.clear() }
}
