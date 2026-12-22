package dev.procam.media


import dev.procam.tx
import dev.procam.txf
import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTimestamp
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.Surface
import dev.procam.camera.AudioInput
import dev.procam.camera.AudioMath
import java.nio.ByteBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Hardware encoder (HEVC/H.264, 8- or 10-bit HLG) + 48 kHz stereo AAC + MP4 muxer.
 * The encoder is created up-front so recording starts instantly; one instance records one clip.
 */
class VideoRecorder(private val ctx: Context, val cfg: Config) {

    data class Config(
        val width: Int,
        val height: Int,
        val captureFps: Int,
        val mime: String,
        val bitrate: Int,
        val hdr10: Boolean,
        val audio: AudioInput,
        val timestampRealtime: Boolean,
        /** Seconds between key frames. */
        val keyframeSec: Float = 1f,
        /** Slow motion: every time stamp is stretched by this (capture rate / playback rate); no sound. */
        val stretch: Float = 1f,
        /** Time-lapse: the renderer already hands over the few frames with their clip time; no sound. */
        val lapse: Boolean = false,
        /** Frame rate the finished clip plays at. */
        val playFps: Int = captureFps,
        val lapseSec: Float = 1f,
        val gainDb: Int = 0,
    )

    val inputSurface: Surface
    private val videoCodec: MediaCodec
    private val codecThread = HandlerThread("RealCam-Enc").apply { start() }
    private val codecHandler = Handler(codecThread.looper)

    private var muxer: MediaMuxer? = null
    private var pfd: ParcelFileDescriptor? = null
    private var uri: Uri? = null
    private val muxLock = Object()
    private var videoTrack = -1
    private var audioTrack = -1
    private var muxerStarted = false
    private var baseUs = -1L
    /**
     * Added to every video timestamp to bring it onto the monotonic clock the audio uses. Camera frames can arrive in
     * BOOTTIME, MONOTONIC or an unrelated base depending on lens / consumer (hidden and physical lenses differ from the
     * main camera); mixing bases put the audio hours after the video and the clip lasted that long.
     */
    private var videoShiftUs: Long? = null
    private var lastVideoUs = -1L
    private var lastAudioUs = -1L
    private var samplesWritten = 0
    private val pending = ArrayList<Sample>()
    private val videoEos = CountDownLatch(1)
    @Volatile private var recording = false
    @Volatile var audioLevel: Float = 0f
        private set
    /** Peak of the left / right channel in the last audio block, 0..1. */
    @Volatile var peakL: Float = 0f; private set
    @Volatile var peakR: Float = 0f; private set
    /** Recording level in dB; may change while filming. */
    @Volatile var gainDb: Int = cfg.gainDb
    /** First timecode as (frame number, rate); written into the file when set before [stop]. */
    @Volatile var timecode: Pair<Long, Int>? = null
    /** Length of the clip written so far. */
    val clipMs: Long get() = lastVideoUs.coerceAtLeast(0L) / 1000

    /** External microphone to record from (null = the phone's own mics). Set before [start]. */
    @Volatile var preferredMic: android.media.AudioDeviceInfo? = null
    /** Written into the mp4 ('©xyz') when set before [start]. */
    @Volatile var location: android.location.Location? = null
    private var commDeviceSet = false

    /** Pause intervals on the monotonic clock (µs): finished ones, and the start of the current pause. */
    private val pauses = ArrayList<LongArray>()
    private var pauseStartUs = -1L
    /** After a resume, video waits for a key frame so the clip never continues from a half-predicted picture. */
    private var needKeyAfterUs = -1L
    val paused: Boolean get() = synchronized(muxLock) { pauseStartUs >= 0 }

    /** Stops writing samples; the encoder keeps running so resuming is instant. */
    fun pause() = synchronized(muxLock) {
        if (recording && pauseStartUs < 0 && !cfg.lapse) pauseStartUs = System.nanoTime() / 1000
    }

    fun resume() {
        synchronized(muxLock) {
            if (pauseStartUs < 0) return
            val now = System.nanoTime() / 1000
            pauses += longArrayOf(pauseStartUs, now)
            pauseStartUs = -1L
            needKeyAfterUs = now
        }
        try {
            videoCodec.setParameters(android.os.Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) })
        } catch (_: Throwable) {}
    }

    private var audioThread: Thread? = null
    @Volatile private var audioRunning = false
    @Volatile private var withAudio = cfg.audio != AudioInput.OFF && cfg.stretch == 1f && !cfg.lapse

    private class Sample(val track: Int, val data: ByteBuffer, val info: MediaCodec.BufferInfo, val video: Boolean)

    init {
        val format = MediaFormat.createVideoFormat(cfg.mime, cfg.width, cfg.height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, cfg.bitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, cfg.captureFps)
            setFloat(MediaFormat.KEY_I_FRAME_INTERVAL, cfg.keyframeSec.coerceIn(0.1f, 10f))
            setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
            if (cfg.captureFps > 60) {
                setInteger(MediaFormat.KEY_OPERATING_RATE, cfg.captureFps)
                setInteger(MediaFormat.KEY_PRIORITY, 0)
            }
            setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
            if (cfg.hdr10) {
                setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10)
                setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT2020)
                setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_HLG)
            } else {
                setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709)
                setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
                when (cfg.mime) {
                    MediaFormat.MIMETYPE_VIDEO_HEVC -> setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.HEVCProfileMain)
                    MediaFormat.MIMETYPE_VIDEO_AVC -> setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileHigh)
                    MediaFormat.MIMETYPE_VIDEO_AV1 -> setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AV1ProfileMain8)
                }
            }
        }
        // Look the encoder up without the frame rate: many encoders under-report 120/240 fps capability.
        val lookup = MediaFormat(format).apply { removeKey(MediaFormat.KEY_FRAME_RATE); removeKey(MediaFormat.KEY_OPERATING_RATE); removeKey(MediaFormat.KEY_PRIORITY) }
        val name = MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(lookup)
            ?: run {
                if (cfg.hdr10) throw IllegalStateException(tx("이 해상도/프레임에서 10-bit HEVC 인코더를 찾을 수 없습니다"))
                format.removeKey(MediaFormat.KEY_PROFILE)
                lookup.removeKey(MediaFormat.KEY_PROFILE)
                MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(lookup)
            }
            ?: throw IllegalStateException(txf("{0}x{1}@{2} 인코더 없음", cfg.width, cfg.height, cfg.captureFps))
        videoCodec = MediaCodec.createByCodecName(name)
        videoCodec.setCallback(object : MediaCodec.Callback() {
            override fun onInputBufferAvailable(codec: MediaCodec, index: Int) {}
            override fun onOutputBufferAvailable(codec: MediaCodec, index: Int, info: MediaCodec.BufferInfo) {
                try {
                    val buf = codec.getOutputBuffer(index)
                    if (buf != null && info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && recording) {
                        writeSample(true, buf, info)
                    }
                    codec.releaseOutputBuffer(index, false)
                } catch (_: Throwable) {}
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) videoEos.countDown()
            }
            override fun onError(codec: MediaCodec, e: MediaCodec.CodecException) { videoEos.countDown() }
            override fun onOutputFormatChanged(codec: MediaCodec, format: MediaFormat) {
                synchronized(muxLock) {
                    val m = muxer
                    if (m != null && videoTrack < 0) { videoTrack = m.addTrack(format); maybeStartMuxer() }
                    else pendingVideoFormat = format
                }
            }
        }, codecHandler)
        videoCodec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        inputSurface = videoCodec.createInputSurface()
        videoCodec.start()
    }

    private var pendingVideoFormat: MediaFormat? = null

    /** Begin writing to a new MediaStore video. [orientationHint] is the clockwise display rotation. */
    fun start(orientationHint: Int): Uri? {
        val u = MediaStoreSaver.newVideo(ctx, MediaStoreSaver.baseName() + ".mp4") ?: return null
        val fd = ctx.contentResolver.openFileDescriptor(u, "rw") ?: return null
        uri = u
        pfd = fd
        synchronized(muxLock) {
            val m = MediaMuxer(fd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            m.setOrientationHint(orientationHint)
            location?.let { try { m.setLocation(it.latitude.toFloat(), it.longitude.toFloat()) } catch (_: Throwable) {} }
            muxer = m
            pendingVideoFormat?.let { videoTrack = m.addTrack(it) }
        }
        recording = true
        try {
            videoCodec.setParameters(android.os.Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) })
        } catch (_: Throwable) {}
        if (withAudio) startAudio()
        return u
    }

    private fun maybeStartMuxer() {
        val m = muxer ?: return
        if (muxerStarted || videoTrack < 0 || (withAudio && audioTrack < 0)) return
        m.start()
        muxerStarted = true
        val list = pending.sortedBy { it.info.presentationTimeUs + if (it.video) (videoShiftUs ?: 0L) else 0L }
        pending.clear()
        for (s in list) writeLocked(s.video, s.data, s.info)
    }

    private fun writeSample(video: Boolean, buf: ByteBuffer, info: MediaCodec.BufferInfo) {
        synchronized(muxLock) {
            if (video && videoShiftUs == null) videoShiftUs = clockShiftUs(info.presentationTimeUs)
            if (!muxerStarted) {
                if (pending.size < 600) {
                    val copy = ByteBuffer.allocateDirect(info.size)
                    buf.position(info.offset); buf.limit(info.offset + info.size)
                    copy.put(buf); copy.flip()
                    val i = MediaCodec.BufferInfo().apply { set(0, info.size, info.presentationTimeUs, info.flags) }
                    pending += Sample(if (video) 0 else 1, copy, i, video)
                }
                return
            }
            writeLocked(video, buf, info)
        }
    }

    private fun writeLocked(video: Boolean, buf: ByteBuffer, info: MediaCodec.BufferInfo) {
        val m = muxer ?: return
        val inPts = if (video) info.presentationTimeUs + (videoShiftUs ?: 0L) else info.presentationTimeUs
        if (video && baseUs < 0) {
            if (info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME == 0) return
            baseUs = inPts
        }
        if (baseUs < 0) return
        val cut = TimeMath.pausedBefore(inPts, pauses, pauseStartUs) ?: return
        if (video && needKeyAfterUs >= 0 && inPts >= needKeyAfterUs) {
            if (info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME == 0) return
            needKeyAfterUs = -1L
        }
        var pts = inPts - baseUs - cut
        if (pts < 0) return
        if (video && cfg.stretch != 1f) pts = (pts * cfg.stretch.toDouble()).toLong()
        if (!video && pts > lastVideoUs + 10_000_000L && lastVideoUs >= 0) return   // never let audio run far past the picture
        if (video) {
            if (pts <= lastVideoUs) pts = lastVideoUs + 1
            lastVideoUs = pts
        } else {
            if (pts <= lastAudioUs) pts = lastAudioUs + 1
            lastAudioUs = pts
        }
        val out = MediaCodec.BufferInfo().apply { set(info.offset, info.size, pts, info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM.inv()) }
        buf.position(info.offset); buf.limit(info.offset + info.size)
        try {
            m.writeSampleData(if (video) videoTrack else audioTrack, buf, out)
            samplesWritten++
        } catch (_: Throwable) {}
    }

    /** Audio is always stamped on the monotonic clock (System.nanoTime). */
    private fun nowNs(): Long = System.nanoTime()

    /** Offset that moves a just-arrived video timestamp onto the monotonic clock. */
    private fun clockShiftUs(ptsUs: Long): Long =
        TimeMath.shiftToMonotonic(ptsUs, System.nanoTime() / 1000, SystemClock.elapsedRealtimeNanos() / 1000)


    @SuppressLint("MissingPermission")
    private fun startAudio() {
        val rate = 48000
        val channelMask = AudioFormat.CHANNEL_IN_STEREO
        val ext = preferredMic
        val source = when {
            // CAMCORDER pins Samsung's built-in mic array; MIC follows the preferred (external) device.
            ext != null -> MediaRecorder.AudioSource.MIC
            cfg.audio == AudioInput.UNPROCESSED -> MediaRecorder.AudioSource.UNPROCESSED
            cfg.audio == AudioInput.MIC -> MediaRecorder.AudioSource.MIC
            else -> MediaRecorder.AudioSource.CAMCORDER
        }
        if (ext != null && MicWatcher.isBluetooth(ext.type)) {
            // Bluetooth headset mics only deliver audio once routed as the communication device (HFP).
            try { commDeviceSet = ctx.getSystemService(android.media.AudioManager::class.java).setCommunicationDevice(ext) } catch (_: Throwable) {}
        }
        val minBuf = AudioRecord.getMinBufferSize(rate, channelMask, AudioFormat.ENCODING_PCM_16BIT)
        val record = try {
            AudioRecord(source, rate, channelMask, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf * 4, 32768))
        } catch (t: Throwable) {
            null
        }
        if (ext != null) try { record?.setPreferredDevice(ext) } catch (_: Throwable) {}
        if (record == null || record.state != AudioRecord.STATE_INITIALIZED) {
            record?.release()
            synchronized(muxLock) { withAudio = false; maybeStartMuxer() }
            return
        }
        val fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, 2).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 320_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }
        val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        enc.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        enc.start()
        audioRunning = true
        audioThread = Thread({ audioLoop(record, enc, rate) }, "RealCam-Audio").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    private fun audioLoop(record: AudioRecord, enc: MediaCodec, rate: Int) {
        val bytesPerFrame = 4
        val ts = AudioTimestamp()
        val timebase = AudioTimestamp.TIMEBASE_MONOTONIC
        var haveTs = false
        var framesRead = 0L
        var lastTsRefresh = 0L
        val info = MediaCodec.BufferInfo()
        record.startRecording()
        var eosSent = false
        try {
            while (true) {
                if (!eosSent) {
                    val inIdx = enc.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = enc.getInputBuffer(inIdx)!!
                        inBuf.clear()
                        val toRead = minOf(inBuf.capacity(), 4096) / bytesPerFrame * bytesPerFrame
                        val n = record.read(inBuf, toRead)
                        val running = audioRunning
                        if (n > 0) {
                            val now = nowNs()
                            if (!haveTs || now - lastTsRefresh > 1_000_000_000L) {
                                haveTs = record.getTimestamp(ts, timebase) == AudioRecord.SUCCESS
                                lastTsRefresh = now
                            }
                            val ptsNs = if (haveTs) ts.nanoTime + (framesRead - ts.framePosition) * 1_000_000_000L / rate
                            else now - (n / bytesPerFrame) * 1_000_000_000L / rate
                            framesRead += n / bytesPerFrame
                            AudioMath.applyGain(inBuf, n, AudioMath.gain(gainDb))
                            audioLevel = AudioMath.rms(inBuf, n)
                            AudioMath.peaks(inBuf, n).let { (l, r) -> peakL = l; peakR = r }
                            enc.queueInputBuffer(inIdx, 0, n, ptsNs / 1000, if (running) 0 else MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        } else {
                            enc.queueInputBuffer(inIdx, 0, 0, nowNs() / 1000, if (running) 0 else MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        }
                        if (!running) eosSent = true
                    }
                }
                var outIdx = enc.dequeueOutputBuffer(info, 0)
                var done = false
                while (outIdx != MediaCodec.INFO_TRY_AGAIN_LATER) {
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        synchronized(muxLock) {
                            val m = muxer
                            if (m != null && audioTrack == -1) { audioTrack = m.addTrack(enc.outputFormat); maybeStartMuxer() }
                        }
                    } else if (outIdx >= 0) {
                        val b = enc.getOutputBuffer(outIdx)
                        if (b != null && info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) writeSample(false, b, info)
                        enc.releaseOutputBuffer(outIdx, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) { done = true; break }
                    }
                    outIdx = enc.dequeueOutputBuffer(info, 0)
                }
                if (done) break
                if (eosSent && !done) Thread.sleep(2)
            }
        } catch (_: Throwable) {
        } finally {
            try { record.stop() } catch (_: Throwable) {}
            record.release()
            try { enc.stop() } catch (_: Throwable) {}
            enc.release()
        }
    }

    /** Stops the clip. Call only after nothing renders into [inputSurface] any more. Blocking. */
    fun stop(): Uri? {
        audioRunning = false
        if (commDeviceSet) { try { ctx.getSystemService(android.media.AudioManager::class.java).clearCommunicationDevice() } catch (_: Throwable) {}; commDeviceSet = false }
        audioThread?.join(3000)
        try { videoCodec.signalEndOfInputStream() } catch (_: Throwable) {}
        videoEos.await(3, TimeUnit.SECONDS)
        recording = false
        val ok: Boolean
        synchronized(muxLock) {
            ok = muxerStarted && samplesWritten > 0
            try { if (muxerStarted) muxer?.stop() } catch (_: Throwable) {}
            try { muxer?.release() } catch (_: Throwable) {}
            muxer = null
        }
        release()
        val tc = timecode
        if (ok && tc != null) pfd?.fileDescriptor?.let { fd ->
            try {
                Mp4Timecode.embed(java.io.FileInputStream(fd).channel, java.io.FileOutputStream(fd).channel, tc.first, tc.second)
            } catch (t: Throwable) { android.util.Log.w("RealCam", "timecode", t) }   // the clip itself is complete without it
        }
        try { pfd?.close() } catch (_: Throwable) {}
        val u = uri ?: return null
        return if (ok) { MediaStoreSaver.publish(ctx, u); u } else { MediaStoreSaver.discard(ctx, u); null }
    }

    private var released = false

    /** Frees the encoder (used when a prepared recorder is never started). */
    fun release() {
        if (released) return
        released = true
        try { videoCodec.stop() } catch (_: Throwable) {}
        try { videoCodec.release() } catch (_: Throwable) {}
        try { inputSurface.release() } catch (_: Throwable) {}
        codecThread.quitSafely()
    }

    companion object {
        /** Bitrate for a resolution / frame rate / quality level, clamped to what the encoder accepts. */
        fun bitrateFor(mime: String, w: Int, h: Int, fps: Int, bitsPerPixel: Float, hdr: Boolean): Int {
            val codecFactor = if (mime == MediaFormat.MIMETYPE_VIDEO_AVC) 1.4f else 1f
            val hdrFactor = if (hdr) 1.2f else 1f
            // Frame rates above 60 need fewer bits per frame for the same perceived quality.
            val effFps = if (fps > 60) 60f + (fps - 60) * 0.35f else fps.toFloat()
            var br = (w.toLong() * h * effFps * bitsPerPixel * codecFactor * hdrFactor).toLong()
            val range = encoderBitrateRange(mime, w, h)
            if (range != null) br = br.coerceIn(range.first.toLong(), range.second.toLong())
            return br.coerceIn(2_000_000L, 400_000_000L).toInt()
        }

        /** [bps] kept within what the encoder accepts for this size. */
        fun clampBitrate(mime: String, w: Int, h: Int, bps: Long): Int {
            val range = encoderBitrateRange(mime, w, h)
            return (if (range != null) bps.coerceIn(range.first.toLong(), range.second.toLong()) else bps).coerceIn(1_000_000L, 400_000_000L).toInt()
        }

        /** A codec the app may offer at all. AV1 needs a hardware encoder and Android 14's MP4 writer. */
        fun offers(c: dev.procam.camera.VideoCodec): Boolean = c != dev.procam.camera.VideoCodec.AV1 || av1Hardware
        private val av1Hardware: Boolean by lazy {
            android.os.Build.VERSION.SDK_INT >= 34 && try {
                MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { i ->
                    i.isEncoder && i.isHardwareAccelerated && i.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AV1, true) }
                }
            } catch (_: Throwable) { false }
        }

        private fun encoderBitrateRange(mime: String, w: Int, h: Int): Pair<Int, Int>? {
            // the hardware encoder records; its limits count. A phone with only a software one for this size: that one's.
            for (hardware in listOf(true, false)) for (info in MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos) {
                if (!info.isEncoder || info.isHardwareAccelerated != hardware) continue
                if (info.supportedTypes.none { it.equals(mime, true) }) continue
                val vc = info.getCapabilitiesForType(mime).videoCapabilities ?: continue
                if (!vc.isSizeSupported(w, h)) continue
                return vc.bitrateRange.lower to vc.bitrateRange.upper
            }
            return null
        }

        fun isSupported(mime: String, w: Int, h: Int, fps: Int): Boolean {
            for (info in MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos) {
                if (!info.isEncoder) continue
                if (info.supportedTypes.none { it.equals(mime, true) }) continue
                val vc = info.getCapabilitiesForType(mime).videoCapabilities ?: continue
                try {
                    if (vc.areSizeAndRateSupported(w, h, fps.toDouble())) return true
                    // Some encoders under-report high frame rates; accept if the size is supported at all.
                    if (fps > 60 && vc.isSizeSupported(w, h)) return true
                } catch (_: Throwable) {}
            }
            return false
        }

        @Suppress("unused")
        private fun approxEq(a: Float, b: Float) = abs(a - b) < 0.01f
    }
}

/** Pure timestamp arithmetic of [VideoRecorder] (unit tested). */
object TimeMath {
    /** Offset (µs) that moves a just-arrived timestamp onto the monotonic clock. */
    fun shiftToMonotonic(ptsUs: Long, monoUs: Long, bootUs: Long): Long {
        val window = 5_000_000L   // a frame reaches the encoder output well within 5 s of capture
        return when {
            abs(ptsUs - monoUs) < window -> 0L
            abs(ptsUs - bootUs) < window -> monoUs - bootUs
            else -> monoUs - ptsUs   // unknown base: anchor the first frame to "now"
        }
    }

    /**
     * Time (µs) cut out by pauses before [ptsUs], or null when the sample falls inside a pause and is dropped.
     * [pauses] holds finished [start, end) intervals; [openStart] >= 0 is a pause still running.
     */
    fun pausedBefore(ptsUs: Long, pauses: List<LongArray>, openStart: Long): Long? {
        if (openStart in 0..ptsUs) return null
        var cut = 0L
        for (p in pauses) {
            if (ptsUs >= p[1]) cut += p[1] - p[0]
            else if (ptsUs >= p[0]) return null
        }
        return cut
    }
}
