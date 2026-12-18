package dev.procam.media

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * 🧪 소리로 촬영 (실험실): listens to the microphone and calls [onLoud] on a sudden loud sound (a clap, a shout)
 * that stands well above the room's background level. Runs its own thread; nothing is recorded or stored.
 * The caller decides what a trigger does and keeps a cool-down (the shutter sound must not trigger the next shot).
 */
class SoundTrigger(private val onLoud: () -> Unit) {
    /** Each start gets a new number; a loop whose number is no longer current ends (stop → start never runs two). */
    @Volatile private var generation = 0
    @Volatile private var running = false
    val active: Boolean get() = running
    /** The microphone could not be opened (busy / refused); the caller stops retrying until the option is turned on again. */
    @Volatile var failed = false

    fun start(ctx: Context): Boolean {
        if (running) return true
        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return false
        running = true
        val gen = ++generation
        Thread({ loop(gen) }, "RealCamSoundTrigger").apply { isDaemon = true; start() }
        return true
    }

    fun stop() {
        running = false
        generation++
    }

    @Suppress("MissingPermission")
    private fun loop(gen: Int) {
        val rate = 16_000
        val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = try {
            AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(min, rate / 5) * 2)
        } catch (_: Throwable) { failed = true; if (gen == generation) running = false; return }
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); failed = true; if (gen == generation) running = false; return }
        val buf = ShortArray(rate / 20)          // 50 ms blocks
        var background = 0.0
        try {
            rec.startRecording()
            val started = SystemClock.elapsedRealtime()
            while (gen == generation) {
                val n = rec.read(buf, 0, buf.size)
                if (n <= 0) { if (n < 0) break else continue }
                var peak = 0
                var sum = 0.0
                for (i in 0 until n) { val a = abs(buf[i].toInt()); if (a > peak) peak = a; sum += a.toDouble() * a }
                val rms = sqrt(sum / n)
                val warm = SystemClock.elapsedRealtime() - started > 800
                if (warm && gen == generation && SoundMath.isTrigger(peak, rms, background)) onLoud()
                background = SoundMath.nextBackground(background, rms)
            }
        } catch (_: Throwable) {
        } finally {
            try { rec.stop() } catch (_: Throwable) {}
            rec.release()
            if (gen == generation) running = false
        }
    }
}

/** Trigger rule, kept apart for unit tests. */
object SoundMath {
    /** Loud: peak above ~55 % of full scale and the block's energy at least 4× the background (and not a quiet room's hiss). */
    fun isTrigger(peak: Int, rms: Double, background: Double): Boolean =
        peak > 18_000 && rms > max(background * 4.0, 1_800.0)

    /** Slowly following background level (a loud block moves it only a little). */
    fun nextBackground(bg: Double, rms: Double): Double = if (bg == 0.0) rms else bg * 0.95 + minOf(rms, bg * 3 + 200) * 0.05
}
