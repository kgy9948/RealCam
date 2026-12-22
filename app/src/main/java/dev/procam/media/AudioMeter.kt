package dev.procam.media

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import dev.procam.camera.AudioInput
import dev.procam.camera.AudioMath
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 오디오 미터 before recording: reads the microphone the clip would use and keeps only the level of the last block.
 * Nothing is recorded. Runs only while the meter is switched on, in the video modes, with RealCam in front.
 */
class AudioMeter {
    @Volatile private var generation = 0
    @Volatile var running = false; private set
    @Volatile var peakL = 0f; private set
    @Volatile var peakR = 0f; private set
    @Volatile var gainDb = 0
    /** What the meter listens to now; a change restarts it. */
    private var key: Pair<AudioInput, Int?>? = null

    fun start(ctx: Context, input: AudioInput, mic: AudioDeviceInfo?) {
        val k = input to mic?.id
        if (running && key == k) return
        if (running) stop()
        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        key = k
        running = true
        val gen = ++generation
        Thread({ loop(gen, input, mic) }, "RealCam-Meter").apply { isDaemon = true; start() }
    }

    fun stop() { running = false; generation++; peakL = 0f; peakR = 0f }

    @Suppress("MissingPermission")
    private fun loop(gen: Int, input: AudioInput, mic: AudioDeviceInfo?) {
        val rate = 48_000
        val block = rate / 20 * 4   // 50 ms, 16-bit stereo
        val source = when {
            mic != null || input == AudioInput.MIC -> MediaRecorder.AudioSource.MIC
            input == AudioInput.UNPROCESSED -> MediaRecorder.AudioSource.UNPROCESSED
            else -> MediaRecorder.AudioSource.CAMCORDER
        }
        var rec: AudioRecord? = null
        try {
            val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT)
            rec = AudioRecord(source, rate, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, block) * 2)
            if (rec.state != AudioRecord.STATE_INITIALIZED) return
            if (mic != null) rec.setPreferredDevice(mic)
            rec.startRecording()
            val buf = ByteBuffer.allocateDirect(block).order(ByteOrder.nativeOrder())
            while (gen == generation) {
                val n = rec.read(buf, block)
                if (n < 0) break
                if (n == 0) continue
                AudioMath.applyGain(buf, n, AudioMath.gain(gainDb))
                val (l, r) = AudioMath.peaks(buf, n)
                if (gen == generation) { peakL = l; peakR = r }
            }
        } catch (_: Throwable) {
        } finally {
            try { rec?.stop() } catch (_: Throwable) {}
            rec?.release()
            if (gen == generation) { peakL = 0f; peakR = 0f }   // stays "running": a microphone that refuses is not retried in a loop
        }
    }
}
