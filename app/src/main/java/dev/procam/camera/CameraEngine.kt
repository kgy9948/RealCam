package dev.procam.camera


import dev.procam.tx
import dev.procam.txf
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraConstrainedHighSpeedCaptureSession
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureFailure
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.DngCreator
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.ColorSpaceTransform
import android.hardware.camera2.params.DynamicRangeProfiles
import android.hardware.camera2.params.MeteringRectangle
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.RggbChannelVector
import android.hardware.camera2.params.SessionConfiguration
import android.hardware.camera2.params.TonemapCurve
import android.media.Image
import android.media.ImageReader
import android.media.MediaActionSound
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Range
import android.util.Size
import android.view.Surface
import androidx.exifinterface.media.ExifInterface
import dev.procam.filter.FilterParams
import dev.procam.gl.PhotoFilterProcessor
import dev.procam.gl.PreviewRenderer
import dev.procam.media.MediaStoreSaver
import dev.procam.media.VideoRecorder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import android.os.Build
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** Everything that requires a new capture session when it changes. */
data class SessionSpec(
    val lens: LensCaps,
    val mode: CaptureMode,
    val previewSize: Size,
    val jpegSize: Size?,
    val rawSize: Size?,
    val hiRes: Boolean,
    val video: VideoSpec?,
    /** Set when photos are made by the multi-frame merge (YUV burst) instead of the ISP JPEG. */
    val yuvSize: Size? = null,
    /** Target width/height when the sensor has no stream of the chosen aspect (e.g. 1:1): photos are centre-cropped in software. */
    val cropRatio: Float? = null,
    /** Camera2 vendor extension (the maker's own AI / multi-frame processing) used for photos, if any. */
    val extension: Int? = null,
)

data class VideoSpec(
    val size: Size,
    val fps: Int,
    /** Camera -> encoder without the GPU (no filter baked in, allows 10-bit HLG). */
    val direct: Boolean,
    val hdr10: Boolean,
    val recorder: VideoRecorder.Config,
    /** Slow motion through a constrained high-speed session: automatic exposure, camera -> encoder only. */
    val highSpeed: Boolean = false,
)

class CameraEngine(private val ctx: Context, private val renderer: PreviewRenderer, private val cb: Callbacks) {

    interface Callbacks {
        fun onMessage(msg: String)
        fun onLiveInfo(info: LiveInfo)
        fun onSessionReady(spec: SessionSpec)
        fun onShutter()
        fun onPhotoSaved(uri: Uri?, thumb: Bitmap?)
        fun onRecordingChanged(recording: Boolean, uri: Uri?)
        fun onRecordingPaused(paused: Boolean) {}
        fun onFocusLocked(locked: Boolean)
        /** Number of merged photos still being processed. */
        fun onProcessing(count: Int)
        /** The camera for [spec] could not be started (open error, session refused, or no frames). */
        fun onLensFailed(spec: SessionSpec) {}
        /** The vendor extension session could not be opened: rebuild the spec without it. */
        fun onExtensionFailed(spec: SessionSpec) {}
        /** First preview frame of a new session arrived. */
        fun onPreviewStarted(spec: SessionSpec) {}
        /** Night burst: [done] of [total] frames exposed (total = 0 when finished). */
        fun onCaptureProgress(done: Int, total: Int, plan: NightPlan?) {}
    }

    private val thread = HandlerThread("RealCam-Camera").apply { start() }
    private val handler = Handler(thread.looper)
    private val executor = Executor { handler.post(it) }
    private val writer = Executors.newSingleThreadExecutor()
    private val cm = ctx.getSystemService(CameraManager::class.java)
    private val sound = MediaActionSound().apply { load(MediaActionSound.SHUTTER_CLICK); load(MediaActionSound.START_VIDEO_RECORDING); load(MediaActionSound.STOP_VIDEO_RECORDING) }

    private var surfaceTexture: SurfaceTexture? = null
    private var wantedSpec: SessionSpec? = null
    private var spec: SessionSpec? = null
    private var device: CameraDevice? = null
    private var opening = false
    /** A device we asked to close that has not reported onClosed yet: the next camera opens after it. */
    private var closingDevice: CameraDevice? = null
    private var gotFrame = false
    private var restartTries = 0
    private val closeTimeout = Runnable { closingDevice = null; wantedSpec?.let { if (device == null) openDevice(it) } }
    private val watchdog = Runnable { onNoFrames() }
    private var session: CameraCaptureSession? = null
    private var previewSurface: Surface? = null
    private var jpegReader: ImageReader? = null
    private var rawReader: ImageReader? = null
    private var yuvReader: ImageReader? = null
    private var burst: Burst? = null
    private val mergeExec = Executors.newSingleThreadExecutor()
    private val mergesPending = AtomicInteger(0)
    @Volatile private var tweaks = Tweaks()
    @Volatile private var soundOn = true
    private var recorder: VideoRecorder? = null
    private var recording = false
    private var sessionGeneration = 0

    @Volatile var manual = ManualSettings(); private set
    @Volatile var photo = PhotoSettings(); private set
    @Volatile var video = VideoSettings(); private set

    private var regions: Array<MeteringRectangle>? = null
    private var tapFocusActive = false
    private var aeAfLocked = false
    private val revertFocus = Runnable { clearTapFocus() }

    // last values reported while 3A was automatic
    private var autoIso = 100
    private var autoExposure = 10_000_000L
    private var autoCcm: ColorSpaceTransform? = null

    /** The "auto" half of a priority mode: the app's metering when it has run, else the last camera AE value. */
    private fun meteredIso(m: ManualSettings) = if (m.meterIso > 0) m.meterIso else autoIso
    private fun meteredExposure(m: ManualSettings) = if (m.meterExposureNs > 0) m.meterExposureNs else autoExposure
    private var frameCounter = 0
    private var precaptureThen: (() -> Unit)? = null
    private var precaptureDeadline = 0L
    private var precaptureSeen = false

    private val pendingShots = ArrayDeque<Shot>()

    // ------------------------------------------------------------------ public API

    fun setSurfaceTexture(st: SurfaceTexture) = handler.post {
        surfaceTexture = st
        wantedSpec?.let { apply(it) }
    }

    fun configure(newSpec: SessionSpec) = handler.post {
        wantedSpec = newSpec
        if (surfaceTexture != null) apply(newSpec)
    }

    fun updateSettings(m: ManualSettings, p: PhotoSettings, v: VideoSettings) = handler.post {
        manual = m; photo = p; video = v
        setRepeating()
    }

    /** 엑스퍼트 theme in a photo mode: digital zoom is shown as a frame on the lens's own view ([FrameZoom]). */
    /** Zoom of the next optical lens while 엑스퍼트 frames are on (0 = off). */
    @Volatile private var frameLimit = 0f
    fun setFrameZoom(limit: Float) = handler.post { if (limit != frameLimit) { frameLimit = limit; setRepeating() } }
    /** Zoom of the live picture: the lens's own view while a [FrameZoom] frame is shown, else the photo's zoom. */
    private fun viewZoom(z: Float, lens: LensCaps): Float = if (FrameZoom.framed(frameLimit, lens.isFront, lens.equivFocal, z)) 1f else z
    private fun framedNow(lens: LensCaps): Boolean = FrameZoom.framed(frameLimit, lens.isFront, lens.equivFocal, manual.zoom)

    fun updateTweaks(t: Tweaks, shutterSound: Boolean) = handler.post {
        tweaks = t; soundOn = shutterSound
        setRepeating()
    }

    @Volatile private var preferredMic: android.media.AudioDeviceInfo? = null
    /** Where the phone is, for photo EXIF / DNG / video metadata (null = location tagging off or unknown). */
    @Volatile var location: android.location.Location? = null
    /** 가상 조리개 f-number for the next photos (0 = off) and the segmenter that cuts the subject out. */
    @Volatile var virtualF: Float = 0f
    /** 사진 꾸미기 (워터마크 · 스트랩 · 프레임), baked into JPEGs at save time. */
    @Volatile var mark: MarkSettings = MarkSettings()
    /** EXIF Artist / Copyright for JPEGs (설정 › 사진 › 촬영자 정보); blank = left out. */
    @Volatile var exifArtist: String = ""
    @Volatile var exifCopyright: String = ""
    @Volatile var masker: SubjectMasker? = null
    @Volatile private var lastFocusD: Float = 0f
    /** External microphone for the next recording (null = built-in). */
    fun setPreferredMic(d: android.media.AudioDeviceInfo?) { preferredMic = d }

    /** Which shutter tone to play (set by the view model: the skin's, or SYSTEM). */
    @Volatile var toneFor: () -> ShutterTone = { ShutterTone.SYSTEM }
    private val tones = TonePlayer(ctx)

    private fun playSound(kind: Int) {
        if (!soundOn) return
        val t = if (kind == MediaActionSound.SHUTTER_CLICK) toneFor() else ShutterTone.SYSTEM
        if (t != ShutterTone.SYSTEM && tones.canPlay()) tones.play(t) else sound.play(kind)
    }

    /** 설정 › 들어보기. */
    fun previewTone(t: ShutterTone) = handler.post { if (t == ShutterTone.SYSTEM || !tones.canPlay()) sound.play(MediaActionSound.SHUTTER_CLICK) else tones.play(t) }

    fun close() = handler.post {
        if (recording) stopRecordingInternal()
        wantedSpec = null
        closeDevice()
    }

    fun release() {
        close()
        handler.post {
            sound.release()
            tones.release()
            // after close(): a clip or photo still being finished is queued by then and gets written
            writer.shutdown()
            mergeExec.shutdown()
            thread.quitSafely()
        }
    }

    /** Tap on the viewfinder; coordinates normalised to the upright preview (0..1). */
    fun focusAt(nx: Float, ny: Float, lock: Boolean) = handler.post {
        val s = spec ?: return@post
        val lens = s.lens
        val (sx, sy) = viewToSensor(nx, ny, lens)
        val zoom = if (lens.requestKeys.contains(CaptureRequest.CONTROL_ZOOM_RATIO)) viewZoom(manual.zoom, lens).coerceIn(lens.zoomRange.lower, lens.zoomRange.upper) else 1f
        val aa = lens.activeArray
        val effZoom = max(zoom, 1f)
        val cw = aa.width() / effZoom
        val ch = aa.height() / effZoom
        val left = (aa.width() - cw) / 2f
        val top = (aa.height() - ch) / 2f
        val half = min(cw, ch) * 0.06f
        val cx = left + sx * cw
        val cy = top + sy * ch
        val r = Rect(
            (cx - half).roundToInt().coerceIn(0, aa.width() - 1),
            (cy - half).roundToInt().coerceIn(0, aa.height() - 1),
            (cx + half).roundToInt().coerceIn(1, aa.width()),
            (cy + half).roundToInt().coerceIn(1, aa.height()),
        )
        regions = arrayOf(MeteringRectangle(r, MeteringRectangle.METERING_WEIGHT_MAX - 1))
        handler.removeCallbacks(revertFocus)
        aeAfLocked = lock
        tapFocusActive = manual.focus != FocusMode.MANUAL
        setRepeating()
        if (tapFocusActive) triggerAf()
        cb.onFocusLocked(lock)
        if (!lock && manual.focus == FocusMode.CONTINUOUS) handler.postDelayed(revertFocus, 5000)
    }

    fun clearFocusLock() = handler.post { clearTapFocus() }

    fun capture(deviceOrientation: Int, params: FilterParams, intensity: Float) = handler.post {
        val s = spec ?: return@post
        if (extSession != null) { doExtCapture(deviceOrientation, params, intensity); return@post }
        if (s.video != null || session == null) return@post
        val m = manual
        val manualFlash = manualFlashOn(s, m)
        val needPre = !manualFlash && s.lens.hasFlash && !m.manualExposure && (m.flash == FlashMode.AUTO || m.flash == FlashMode.ON) && !s.hiRes &&
            tweaks.bracket == Bracket.OFF
        val go = { if (yuvReader != null) doBurst(deviceOrientation, params, intensity, flash = needPre || manualFlash) else doCapture(deviceOrientation, params, intensity) }
        if (needPre) runPrecapture(go) else go()
    }

    /**
     * One frame of a held burst (셔터 연속 촬영): a plain single capture — no multi-frame merge, precapture, bracket or
     * 가상 조리개 — so frames come as fast as the JPEG pipeline allows. Dropped silently while 3 shots are still saving.
     */
    fun captureBurstFrame(deviceOrientation: Int, params: FilterParams, intensity: Float) = handler.post {
        val s = spec ?: return@post
        if (extSession != null || s.video != null || session == null) return@post
        doCapture(deviceOrientation, params, intensity, burst = true)
    }

    /** Night mode shot: plans the burst from the latest auto exposure and runs it through the merge. */
    fun captureNight(deviceOrientation: Int, params: FilterParams, intensity: Float, tripod: Boolean, bright: Boolean, previewLuma: Float) = handler.post {
        val s = spec ?: return@post
        if (extSession != null) { doExtCapture(deviceOrientation, params, intensity); return@post }   // maker's night mode
        if (s.video != null || session == null || yuvReader == null) return@post
        val isoR = s.lens.isoRange ?: Range(50, 3200)
        val expR = s.lens.exposureRange ?: Range(100_000L, 1_000_000_000L)
        val plan = NightMath.plan(autoIso, autoExposure, previewLuma, isoR.lower, isoR.upper, expR.lower, expR.upper, tripod, bright)
        doBurst(deviceOrientation, params, intensity, flash = false, night = plan)
    }

    fun startRecording(deviceOrientation: Int) = handler.post {
        val s = spec ?: return@post
        val v = s.video ?: return@post
        val rec = recorder ?: run { cb.onMessage(tx("인코더 준비 실패 – 설정을 바꿔 보세요")); return@post }
        if (recording) return@post
        val o = snapOrientation(deviceOrientation)
        val front = s.lens.isFront
        // GPU path: the upright preview image is rotated into a landscape encoder frame.
        val rot = when (o) {
            0 -> 90f
            180 -> -90f
            90 -> if (front) 90f else -90f
            else -> if (front) -90f else 90f
        }
        val hint = if (v.direct) jpegOrientation(s.lens, o) else if (o == 0 || o == 180) 90 else 0
        rec.preferredMic = preferredMic
        rec.location = location
        val uri = try { rec.start(hint) } catch (t: Throwable) { null }
        if (uri == null) {
            cb.onMessage(tx("저장 공간에 파일을 만들 수 없습니다"))
            return@post
        }
        rec.gainDb = gainDb
        rec.timecode = timecodeFor(v.recorder.playFps)
        if (!v.direct) renderer.attachEncoder(rec.inputSurface, v.size.width, v.size.height, rot,
            if (v.recorder.lapse) LapseGate((v.recorder.lapseSec * 1e9).toLong(), v.recorder.playFps) else null)
        recording = true
        playSound(MediaActionSound.START_VIDEO_RECORDING)
        setRepeating()
        cb.onRecordingChanged(true, null)
    }

    fun stopRecording() = handler.post { stopRecordingInternal() }

    /**
     * QuickTake: in a photo session, record the (filtered) preview stream through the GPU encoder while the shutter is
     * held. The clip has the preview's size and aspect, at the preview frame rate, with sound.
     */
    fun startQuickTake(deviceOrientation: Int) = handler.post {
        val s = spec ?: return@post
        if (s.video != null || recording || (session == null && extSession == null)) return@post
        val w = s.previewSize.width and 1.inv()
        val h = s.previewSize.height and 1.inv()
        val v = video
        val mime = if (VideoRecorder.isSupported(v.codec.mime, w, h, 30)) v.codec.mime else android.media.MediaFormat.MIMETYPE_VIDEO_AVC
        val cfg = VideoRecorder.Config(w, h, 30, mime, VideoRecorder.bitrateFor(mime, w, h, 30, v.bitrate.bitsPerPixel, false),
            false, v.audio, s.lens.timestampRealtime)
        val rec = try { VideoRecorder(ctx, cfg) } catch (t: Throwable) { cb.onMessage(tx("QuickTake 인코더를 만들 수 없습니다")); return@post }
        val o = snapOrientation(deviceOrientation)
        val front = s.lens.isFront
        val rot = when (o) {
            0 -> 90f
            180 -> -90f
            90 -> if (front) 90f else -90f
            else -> if (front) -90f else 90f
        }
        rec.preferredMic = preferredMic
        rec.location = location
        rec.gainDb = gainDb
        val uri = try { rec.start(if (o == 0 || o == 180) 90 else 0) } catch (_: Throwable) { null }
        if (uri == null) { rec.release(); cb.onMessage(tx("저장 공간에 파일을 만들 수 없습니다")); return@post }
        renderer.attachEncoder(rec.inputSurface, w, h, rot)
        recorder = rec
        recording = true
        playSound(MediaActionSound.START_VIDEO_RECORDING)
        cb.onRecordingChanged(true, null)
    }

    /** Pause / resume the running clip (the camera keeps streaming; samples are just not written). */
    fun setRecordingPaused(pause: Boolean) = handler.post {
        val rec = recorder ?: return@post
        if (!recording) return@post
        if (rec.cfg.lapse) { renderer.encoderHold = pause; cb.onRecordingPaused(pause); return@post }
        if (pause) rec.pause() else rec.resume()
        cb.onRecordingPaused(rec.paused)
    }

    val audioLevel: Float get() = recorder?.audioLevel ?: 0f
    val audioPeaks: Pair<Float, Float> get() = recorder?.let { it.peakL to it.peakR } ?: (0f to 0f)
    /** 녹음 음량 in dB, also for the clip being recorded. */
    @Volatile var gainDb: Int = 0
        set(v) { field = v; recorder?.gainDb = v }
    /** First timecode of the next clip at a playback rate (null = no timecode track). */
    @Volatile var timecodeFor: (Int) -> Pair<Long, Int>? = { null }
    /** Length of the clip that just ended (for the running timecode). */
    @Volatile var onClipLength: (Long) -> Unit = {}

    // ------------------------------------------------------------------ session management

    private fun apply(newSpec: SessionSpec) {
        if (recording) stopRecordingInternal()
        restartTries = 0
        if (device?.id != newSpec.lens.openId) {
            closeDevice()
            openDevice(newSpec)
        } else {
            closeSession()
            if (newSpec.extension != null) {
                // A mode dial turned past 야간 / 스마트 must not open (and at once tear down) a maker extension session on
                // every stop: open it only once the mode has stayed put for a moment.
                val r = Runnable {
                    deferredCreate = null
                    if (wantedSpec == newSpec && device != null && session == null && extSession == null) createSession(newSpec)
                }
                deferredCreate = r
                handler.postDelayed(r, EXT_SETTLE_MS)
            } else createSession(newSpec)
        }
    }

    /** A pending (settling) extension session start, see [apply]. */
    private var deferredCreate: Runnable? = null

    @SuppressLint("MissingPermission")
    private fun openDevice(target: SessionSpec) {
        // Samsung's HAL refuses / stalls an open while the previous camera is still shutting down: wait for onClosed.
        if (opening || closingDevice != null) return
        opening = true
        armWatchdog(target)
        try {
            cm.openCamera(target.lens.openId, executor, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    opening = false
                    device = camera
                    val want = wantedSpec
                    if (want == null) { camera.close(); device = null; return }
                    if (want.lens.openId != camera.id) { closeDevice(); openDevice(want); return }
                    createSession(want)
                }
                override fun onClosed(camera: CameraDevice) {
                    if (closingDevice == camera) {
                        closingDevice = null
                        handler.removeCallbacks(closeTimeout)
                        val want = wantedSpec
                        if (want != null && device == null) openDevice(want)
                    }
                }
                override fun onDisconnected(camera: CameraDevice) {
                    opening = false
                    camera.close()
                    if (device == camera) { device = null; session = null }
                }
                override fun onError(camera: CameraDevice, error: Int) {
                    opening = false
                    camera.close()
                    if (device == camera) { device = null; session = null }
                    handler.removeCallbacks(watchdog)
                    wantedSpec?.let { if (it.lens.openId == camera.id) cb.onLensFailed(it) }
                    cb.onMessage(
                        when (error) {
                            ERROR_CAMERA_IN_USE, ERROR_MAX_CAMERAS_IN_USE -> tx("다른 앱이 카메라를 사용 중입니다")
                            ERROR_CAMERA_DISABLED -> tx("기기 정책으로 카메라가 비활성화됨")
                            else -> txf("카메라 오류 ({0}) – 이 렌즈는 서드파티 앱에 열려있지 않을 수 있습니다", error)
                        }
                    )
                }
            })
        } catch (t: Throwable) {
            opening = false
            handler.removeCallbacks(watchdog)
            cb.onMessage(txf("카메라를 열 수 없음: {0}", t.message))
            cb.onLensFailed(target)
        }
    }

    /** If no preview frame arrives in time, reopen the camera once; then give up and let the app go back to a working lens. */
    private fun armWatchdog(target: SessionSpec) {
        gotFrame = false
        handler.removeCallbacks(watchdog)
        handler.postDelayed(watchdog, if (target.hiRes) 6000 else 3500)
    }

    private fun onNoFrames() {
        val want = wantedSpec ?: return
        if (gotFrame) return
        if (!opening && restartTries++ < 1) {
            closeDevice()
            openDevice(want)
        } else {
            cb.onLensFailed(want)
        }
    }

    private fun closeSession() {
        sessionGeneration++
        deferredCreate?.let { handler.removeCallbacks(it) }; deferredCreate = null
        try { session?.stopRepeating() } catch (_: Throwable) {}
        try { session?.close() } catch (_: Throwable) {}
        session = null
        try { extSession?.close() } catch (_: Throwable) {}
        extSession = null
        pendingShots.forEach { it.onDone?.invoke() }
        // An extension session still starting up keeps its reader until the framework is done with it: closing it now
        // makes the framework's own thread throw "Surface was abandoned" and takes the app down.
        jpegReader?.let { if (it !in extStarting) it.close() }; jpegReader = null
        rawReader?.close(); rawReader = null
        yuvReader?.close(); yuvReader = null
        burst?.let { abandonBurst(it) }
        if (!recording) { recorder?.release(); recorder = null }
        spec = null
        pendingShots.clear()
        precaptureThen = null
    }

    private fun closeDevice() {
        closeSession()
        handler.removeCallbacks(watchdog)
        device?.let { d ->
            closingDevice = d
            handler.removeCallbacks(closeTimeout)
            handler.postDelayed(closeTimeout, 1500)
            try { d.close() } catch (_: Throwable) { closingDevice = null }
        }
        device = null
        // The preview surface stays connected to the old camera until it has closed; drop it only now.
        previewSurface?.release(); previewSurface = null
    }

    private fun createSession(s: SessionSpec) {
        val dev = device ?: return
        val st = surfaceTexture ?: return
        val gen = ++sessionGeneration
        regions = null
        tapFocusActive = false
        aeAfLocked = false
        cb.onFocusLocked(false)

        st.setDefaultBufferSize(s.previewSize.width, s.previewSize.height)
        renderer.setContentSize(s.previewSize.width, s.previewSize.height, s.lens.sensorOrientation)
        // One Surface per camera device: a second producer Surface on the same SurfaceTexture can fail to connect.
        val preview = previewSurface ?: Surface(st).also { previewSurface = it }
        armWatchdog(s)
        if (s.extension != null) { createExtSession(dev, s, gen, preview); return }
        val outputs = ArrayList<OutputConfiguration>()
        val previewOut = OutputConfiguration(preview)
        outputs += previewOut

        val v = s.video
        if (v != null) {
            recorder = try { VideoRecorder(ctx, v.recorder) } catch (t: Throwable) {
                cb.onMessage(t.message ?: tx("인코더 오류")); null
            }
            val rec = recorder
            if (v.direct && rec != null) {
                val encOut = OutputConfiguration(rec.inputSurface)
                if (v.hdr10) {
                    encOut.dynamicRangeProfile = DynamicRangeProfiles.HLG10
                    val c = s.lens.dynamicProfiles?.getProfileCaptureRequestConstraints(DynamicRangeProfiles.HLG10) ?: emptySet()
                    previewOut.dynamicRangeProfile =
                        if (c.isEmpty() || c.contains(DynamicRangeProfiles.STANDARD)) DynamicRangeProfiles.STANDARD else DynamicRangeProfiles.HLG10
                }
                outputs += encOut
            }
        } else {
            if (s.jpegSize != null) {
                val r = ImageReader.newInstance(s.jpegSize.width, s.jpegSize.height, ImageFormat.JPEG, 4)
                r.setOnImageAvailableListener({ onJpeg(it) }, handler)
                jpegReader = r
                val o = OutputConfiguration(r.surface)
                if (s.hiRes) {
                    o.addSensorPixelModeUsed(CameraMetadata.SENSOR_PIXEL_MODE_MAXIMUM_RESOLUTION)
                    previewOut.addSensorPixelModeUsed(CameraMetadata.SENSOR_PIXEL_MODE_DEFAULT)
                }
                outputs += o
            }
            if (s.yuvSize != null) {
                val r = ImageReader.newInstance(s.yuvSize.width, s.yuvSize.height, ImageFormat.YUV_420_888, 4)
                r.setOnImageAvailableListener({ onYuv(it) }, handler)
                yuvReader = r
                outputs += OutputConfiguration(r.surface)
            }
            if (s.rawSize != null) {
                val r = ImageReader.newInstance(s.rawSize.width, s.rawSize.height, ImageFormat.RAW_SENSOR, 3)
                r.setOnImageAvailableListener({ onRaw(it) }, handler)
                rawReader = r
                outputs += OutputConfiguration(r.surface)
            }
        }

        if (s.lens.isPhysical) outputs.forEach { it.setPhysicalCameraId(s.lens.id) }
        // Same clock for every stream and for the audio (monotonic): the recorder still re-checks, see VideoRecorder.
        if (v != null && !v.highSpeed) outputs.forEach { o -> try { o.timestampBase = OutputConfiguration.TIMESTAMP_BASE_MONOTONIC } catch (_: Throwable) {} }

        val type = if (v?.highSpeed == true) SessionConfiguration.SESSION_HIGH_SPEED else SessionConfiguration.SESSION_REGULAR
        val config = SessionConfiguration(type, outputs, executor, object : CameraCaptureSession.StateCallback() {
            override fun onConfigured(sess: CameraCaptureSession) {
                if (gen != sessionGeneration) { sess.close(); return }
                session = sess
                spec = s
                setRepeating()
                cb.onSessionReady(s)
            }
            override fun onConfigureFailed(sess: CameraCaptureSession) {
                if (gen != sessionGeneration) return
                handler.removeCallbacks(watchdog)
                cb.onMessage(tx("이 조합은 카메라가 지원하지 않습니다 – 해상도/프레임/HDR 설정을 낮춰 보세요"))
                cb.onLensFailed(s)
            }
        })
        try {
            dev.createCaptureSession(config)
        } catch (t: Throwable) {
            handler.removeCallbacks(watchdog)
            cb.onMessage(txf("세션 생성 실패: {0}", t.message))
            cb.onLensFailed(s)
        }
    }

    // ------------------------------------------------------------------ vendor extension (maker's AI processing)

    private var extSession: android.hardware.camera2.CameraExtensionSession? = null
    private var extPending = 0
    /** Readers of extension sessions that have not reported configured / failed yet. */
    private val extStarting = HashSet<ImageReader>()
    /** The extension session is done starting: a session that is no longer wanted closes, then its reader. */
    private fun extStarted(r: ImageReader, es: android.hardware.camera2.CameraExtensionSession?, stale: Boolean) {
        if (!extStarting.remove(r)) return
        if (!stale) return
        try { es?.close() } catch (_: Throwable) {}
        if (jpegReader !== r) r.close()
    }

    private fun createExtSession(dev: CameraDevice, s: SessionSpec, gen: Int, preview: Surface) {
        val jpeg = s.jpegSize ?: return
        val r = ImageReader.newInstance(jpeg.width, jpeg.height, ImageFormat.JPEG, 3)
        r.setOnImageAvailableListener({ onJpeg(it) }, handler)
        jpegReader = r
        val outs = listOf(OutputConfiguration(preview), OutputConfiguration(r.surface))
        val fail = { why: String? ->
            handler.removeCallbacks(watchdog)
            cb.onMessage(tx("제조사 AI 처리를 열 수 없어 기본 처리로 바꿉니다") + (why?.let { " ($it)" } ?: ""))
            cb.onExtensionFailed(s)
        }
        extStarting += r
        // never heard back (device closed under it): let the reader go after a while
        handler.postDelayed({ extStarted(r, null, stale = gen != sessionGeneration) }, 8000)
        val cfg = android.hardware.camera2.params.ExtensionSessionConfiguration(s.extension!!, outs, executor,
            object : android.hardware.camera2.CameraExtensionSession.StateCallback() {
                override fun onConfigured(es: android.hardware.camera2.CameraExtensionSession) {
                    if (gen != sessionGeneration) { extStarted(r, es, stale = true); return }
                    extStarted(r, es, stale = false)
                    extSession = es
                    spec = s
                    setRepeating()
                    cb.onSessionReady(s)
                }
                override fun onConfigureFailed(es: android.hardware.camera2.CameraExtensionSession) {
                    extStarted(r, es, stale = gen != sessionGeneration)
                    if (gen == sessionGeneration) fail(null)
                }
            })
        try { dev.createExtensionSession(cfg) } catch (t: Throwable) { extStarting -= r; fail(t.message) }
    }

    /** Only the keys the extension declares may be set (zoom, AF/AE regions, EV on API 34+). */
    private fun applyExt(b: CaptureRequest.Builder, s: SessionSpec, still: Boolean) {
        val keys = s.lens.extensions[s.extension]?.requestKeys ?: return
        val z = if (still) manual.zoom else viewZoom(manual.zoom, s.lens)
        if (CaptureRequest.CONTROL_ZOOM_RATIO in keys) put(b, CaptureRequest.CONTROL_ZOOM_RATIO, z.coerceIn(s.lens.zoomRange.lower, s.lens.zoomRange.upper))
        regions?.let { rg ->
            if (CaptureRequest.CONTROL_AF_REGIONS in keys && s.lens.maxAfRegions > 0) put(b, CaptureRequest.CONTROL_AF_REGIONS, rg)
            if (CaptureRequest.CONTROL_AE_REGIONS in keys) put(b, CaptureRequest.CONTROL_AE_REGIONS, rg)
        }
        if (CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION in keys) {
            put(b, CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, manual.ev.coerceIn(s.lens.evRange.lower, s.lens.evRange.upper))
        }
    }

    private val extPreviewCallback = object : android.hardware.camera2.CameraExtensionSession.ExtensionCaptureCallback() {
        override fun onCaptureStarted(session: android.hardware.camera2.CameraExtensionSession, request: CaptureRequest, timestamp: Long) {
            val s = spec ?: return
            if (!gotFrame) { gotFrame = true; restartTries = 0; handler.removeCallbacks(watchdog); cb.onPreviewStarted(s) }
        }
        override fun onCaptureResultAvailable(session: android.hardware.camera2.CameraExtensionSession, request: CaptureRequest, result: TotalCaptureResult) {
            result.get(CaptureResult.SENSOR_SENSITIVITY)?.let { autoIso = it }
            result.get(CaptureResult.SENSOR_EXPOSURE_TIME)?.let { autoExposure = it }
            if (++frameCounter % 6 == 0) {
                cb.onLiveInfo(LiveInfo(
                    iso = result.get(CaptureResult.SENSOR_SENSITIVITY) ?: 0,
                    exposureNs = result.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: 0,
                ))
            }
        }
    }

    private fun setExtRepeating(es: android.hardware.camera2.CameraExtensionSession) {
        val dev = device ?: return
        val s = spec ?: return
        try {
            val b = dev.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
            b.addTarget(previewSurface!!)
            applyExt(b, s, still = false)
            es.setRepeatingRequest(b.build(), executor, extPreviewCallback)
        } catch (t: Throwable) {
            cb.onMessage(txf("미리보기 요청 실패: {0}", t.message))
        }
    }

    /** One photo through the maker's processing (several frames merged and AI-denoised inside the HAL). */
    private fun doExtCapture(deviceOrientation: Int, params: FilterParams, intensity: Float) {
        val es = extSession ?: return
        val dev = device ?: return
        val s = spec ?: return
        val reader = jpegReader ?: return
        if (pendingShots.size >= 2) { cb.onMessage(tx("AI 처리 중… 잠시 후 다시 촬영하세요")); return }
        val o = snapOrientation(deviceOrientation)
        val shot = Shot(
            orientation = jpegOrientation(s.lens, o), params = params, intensity = intensity,
            wantJpeg = true, wantRaw = false, lens = s.lens, quality = photo.jpegQuality,
            name = MediaStoreSaver.baseName(), crop = s.cropRatio,
            mirror = s.lens.isFront && photo.frontMirror, location = location,
            virtualF = virtualF, focusD = lastFocusD,
            mark = mark, focal35 = focal35(s.lens),
        )
        try {
            val b = dev.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE)
            b.addTarget(reader.surface)
            b.set(CaptureRequest.JPEG_ORIENTATION, shot.orientation)
            b.set(CaptureRequest.JPEG_QUALITY, photo.jpegQuality.toByte())
            applyExt(b, s, still = true)
            pendingShots.addLast(shot)
            extPending++
            cb.onProcessing(mergesPending.get() + extPending)
            val done = {
                if (extPending > 0) extPending--
                cb.onProcessing(mergesPending.get() + extPending)
            }
            shot.onDone = done
            es.capture(b.build(), executor, object : android.hardware.camera2.CameraExtensionSession.ExtensionCaptureCallback() {
                override fun onCaptureStarted(session: android.hardware.camera2.CameraExtensionSession, request: CaptureRequest, timestamp: Long) {
                    playSound(MediaActionSound.SHUTTER_CLICK)
                    cb.onShutter()
                }
                override fun onCaptureFailed(session: android.hardware.camera2.CameraExtensionSession, request: CaptureRequest) {
                    shot.failed = true
                    cb.onMessage(tx("AI 처리 촬영 실패"))
                    maybeFinish()
                }
            })
        } catch (t: Throwable) {
            pendingShots.remove(shot)
            shot.onDone?.invoke()
            cb.onMessage(txf("촬영 실패: {0}", t.message))
        }
    }

    // ------------------------------------------------------------------ requests

    private fun setRepeating() {
        extSession?.let { setExtRepeating(it); return }
        val sess = session ?: return
        val dev = device ?: return
        val s = spec ?: return
        val v = s.video
        try {
            val b = newRequest(dev, if (v != null) CameraDevice.TEMPLATE_RECORD else CameraDevice.TEMPLATE_PREVIEW)
            b.addTarget(previewSurface!!)
            if (recording && v?.direct == true) recorder?.let { b.addTarget(it.inputSurface) }
            applyCommon(b, s, still = false)
            if (sess is CameraConstrainedHighSpeedCaptureSession)
                sess.setRepeatingBurst(sess.createHighSpeedRequestList(b.build()), repeatingCallback, handler)
            else sess.setRepeatingRequest(b.build(), repeatingCallback, handler)
        } catch (t: Throwable) {
            cb.onMessage(txf("미리보기 요청 실패: {0}", t.message))
        }
    }

    private fun applyCommon(b: CaptureRequest.Builder, s: SessionSpec, still: Boolean) {
        val m = manual
        val lens = s.lens
        val v = s.video
        put(b, CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)

        // ---- zoom (the live picture keeps the lens's own view while a 엑스퍼트 frame marks the crop)
        val zoom = if (still) m.zoom else viewZoom(m.zoom, lens)
        if (lens.requestKeys.contains(CaptureRequest.CONTROL_ZOOM_RATIO)) {
            put(b, CaptureRequest.CONTROL_ZOOM_RATIO, if (s.hiRes) 1f else zoom.coerceIn(lens.zoomRange.lower, lens.zoomRange.upper))
        } else if (zoom > 1f) {
            val aa = lens.activeArray
            val z = zoom.coerceIn(1f, lens.zoomRange.upper)
            val w = (aa.width() / z).toInt(); val h = (aa.height() / z).toInt()
            put(b, CaptureRequest.SCALER_CROP_REGION, Rect((aa.width() - w) / 2, (aa.height() - h) / 2, (aa.width() + w) / 2, (aa.height() + h) / 2))
        }

        // ---- exposure
        val fps = v?.fps ?: 30
        // (a high-speed session only takes automatic exposure)
        if (m.manualExposure && lens.manualSensor && v?.highSpeed != true) {
            val isoR = lens.isoRange ?: Range(50, 3200)
            val expR = lens.exposureRange ?: Range(100_000L, 1_000_000_000L)
            var iso = (if (m.isoAuto) meteredIso(m) else m.iso).coerceIn(isoR.lower, isoR.upper)
            var exp = (if (m.shutterAuto) meteredExposure(m) else m.exposureNs).coerceIn(expR.lower, expR.upper)
            // A mode / manual aperture: only honoured with AE off, and only on a lens that really has several f-stops.
            if (m.aperture > 0f && lens.apertures.size > 1) {
                put(b, CaptureRequest.LENS_APERTURE, lens.apertures.minBy { kotlin.math.abs(it - m.aperture) })
            }
            var frame: Long
            if (v != null) {
                frame = 1_000_000_000L / fps
                exp = min(exp, frame)
            } else if (!still && exp > PREVIEW_MAX_EXPOSURE) {
                // Keep the viewfinder live during long exposures: simulate brightness with gain.
                iso = (iso * exp.toDouble() / PREVIEW_MAX_EXPOSURE).roundToInt().coerceIn(isoR.lower, isoR.upper)
                exp = PREVIEW_MAX_EXPOSURE
                frame = exp
            } else {
                frame = max(exp, 33_333_333L)
            }
            put(b, CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_OFF)
            put(b, CaptureRequest.SENSOR_SENSITIVITY, iso)
            put(b, CaptureRequest.SENSOR_EXPOSURE_TIME, exp)
            put(b, CaptureRequest.SENSOR_FRAME_DURATION, frame)
            when {
                m.flash == FlashMode.TORCH -> put(b, CaptureRequest.FLASH_MODE, CameraMetadata.FLASH_MODE_TORCH)
                still && m.flash == FlashMode.ON -> put(b, CaptureRequest.FLASH_MODE, CameraMetadata.FLASH_MODE_SINGLE)
                else -> put(b, CaptureRequest.FLASH_MODE, CameraMetadata.FLASH_MODE_OFF)
            }
            flashLevel(b, s, m, single = m.flash != FlashMode.TORCH)
        } else {
            val manualFlash = manualFlashOn(s, m)
            val aeMode = when {
                !lens.hasFlash || v != null || manualFlash -> CameraMetadata.CONTROL_AE_MODE_ON
                m.flash == FlashMode.AUTO -> CameraMetadata.CONTROL_AE_MODE_ON_AUTO_FLASH
                m.flash == FlashMode.ON -> CameraMetadata.CONTROL_AE_MODE_ON_ALWAYS_FLASH
                else -> CameraMetadata.CONTROL_AE_MODE_ON
            }
            put(b, CaptureRequest.CONTROL_AE_MODE, aeMode)
            put(b, CaptureRequest.FLASH_MODE, when {
                m.flash == FlashMode.TORCH && lens.hasFlash -> CameraMetadata.FLASH_MODE_TORCH
                manualFlash && still -> CameraMetadata.FLASH_MODE_SINGLE
                else -> CameraMetadata.FLASH_MODE_OFF
            })
            flashLevel(b, s, m, single = m.flash != FlashMode.TORCH)
            put(b, CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, m.ev.coerceIn(lens.evRange.lower, lens.evRange.upper))
            put(b, CaptureRequest.CONTROL_AE_LOCK, m.aeLock || aeAfLocked)
            if (v != null) {
                put(b, CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, if (v.highSpeed) Range(fps, fps) else lens.fpsRangeFor(fps) ?: Range(fps, fps))
            }
        }
        if (lens.maxAeRegions > 0) regions?.let { put(b, CaptureRequest.CONTROL_AE_REGIONS, it) }

        // ---- white balance
        when (m.wb) {
            WbMode.AUTO -> put(b, CaptureRequest.CONTROL_AWB_MODE, CameraMetadata.CONTROL_AWB_MODE_AUTO)
            WbMode.MANUAL -> applyManualWb(b, lens, m)
            else -> put(b, CaptureRequest.CONTROL_AWB_MODE, presetAwb(m.wb.kelvinHint, lens))
        }
        put(b, CaptureRequest.CONTROL_AWB_LOCK, m.awbLock && m.wb == WbMode.AUTO)

        // ---- focus
        val canAf = lens.afModes.size > 1 || lens.afModes.firstOrNull() != CameraMetadata.CONTROL_AF_MODE_OFF
        when {
            m.focus == FocusMode.MANUAL && lens.minFocusDiopters > 0f -> {
                put(b, CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_OFF)
                put(b, CaptureRequest.LENS_FOCUS_DISTANCE, m.focusDiopters.coerceIn(0f, lens.minFocusDiopters))
            }
            !canAf -> put(b, CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_OFF)
            tapFocusActive || m.focus == FocusMode.SINGLE -> put(b, CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_AUTO)
            else -> {
                val cont = if (v != null) CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO else CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                put(b, CaptureRequest.CONTROL_AF_MODE, if (lens.afModes.contains(cont)) cont else CameraMetadata.CONTROL_AF_MODE_AUTO)
            }
        }
        if (lens.maxAfRegions > 0) regions?.let { put(b, CaptureRequest.CONTROL_AF_REGIONS, it) }

        // ---- "no AI" processing: noise reduction / sharpening
        val proc = if (v != null) video.processing else photo.processing
        val nr = when (proc) {
            Processing.OFF -> pick(lens.nrModes, CameraMetadata.NOISE_REDUCTION_MODE_OFF, CameraMetadata.NOISE_REDUCTION_MODE_MINIMAL, CameraMetadata.NOISE_REDUCTION_MODE_FAST)
            Processing.NATURAL -> pick(lens.nrModes, CameraMetadata.NOISE_REDUCTION_MODE_MINIMAL, CameraMetadata.NOISE_REDUCTION_MODE_FAST)
            Processing.STANDARD -> pick(lens.nrModes, if (still) CameraMetadata.NOISE_REDUCTION_MODE_HIGH_QUALITY else CameraMetadata.NOISE_REDUCTION_MODE_FAST, CameraMetadata.NOISE_REDUCTION_MODE_FAST)
            Processing.HIGH_QUALITY -> pick(lens.nrModes, CameraMetadata.NOISE_REDUCTION_MODE_HIGH_QUALITY, CameraMetadata.NOISE_REDUCTION_MODE_FAST)
            // Strongest the ISP has, for captures and recordings (the photo preview stays FAST to keep its frame rate).
            Processing.AI_MAX -> pick(lens.nrModes, if (still || v != null) CameraMetadata.NOISE_REDUCTION_MODE_HIGH_QUALITY else CameraMetadata.NOISE_REDUCTION_MODE_FAST,
                CameraMetadata.NOISE_REDUCTION_MODE_FAST)
        }
        nr?.let { put(b, CaptureRequest.NOISE_REDUCTION_MODE, it) }
        val edge = when (proc) {
            Processing.OFF, Processing.NATURAL -> pick(lens.edgeModes, CameraMetadata.EDGE_MODE_OFF, CameraMetadata.EDGE_MODE_FAST)
            Processing.STANDARD -> pick(lens.edgeModes, if (still) CameraMetadata.EDGE_MODE_HIGH_QUALITY else CameraMetadata.EDGE_MODE_FAST, CameraMetadata.EDGE_MODE_FAST)
            Processing.HIGH_QUALITY -> pick(lens.edgeModes, CameraMetadata.EDGE_MODE_HIGH_QUALITY, CameraMetadata.EDGE_MODE_FAST)
            Processing.AI_MAX -> pick(lens.edgeModes, if (still || v != null) CameraMetadata.EDGE_MODE_HIGH_QUALITY else CameraMetadata.EDGE_MODE_FAST, CameraMetadata.EDGE_MODE_FAST)
        }
        edge?.let { put(b, CaptureRequest.EDGE_MODE, it) }

        // ---- stabilisation
        val stab = if (v != null) video.stabilization else Stabilization.OIS
        if (lens.oisModes.contains(CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON)) {
            put(b, CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                if (stab == Stabilization.OFF) CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_OFF else CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON)
        }
        val vsm = when {
            v == null -> CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_OFF
            stab == Stabilization.PREVIEW && lens.previewStabilization -> CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION
            (stab == Stabilization.STANDARD || stab == Stabilization.PREVIEW) &&
                lens.videoStabModes.contains(CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON) -> CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON
            else -> CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_OFF
        }
        put(b, CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, vsm)

        // ---- tone profile (flat / log) for video
        if (v != null && video.tone != ToneProfile.STANDARD && lens.toneCurveSupported && !v.hdr10) {
            put(b, CaptureRequest.TONEMAP_MODE, CameraMetadata.TONEMAP_MODE_CONTRAST_CURVE)
            put(b, CaptureRequest.TONEMAP_CURVE, toneCurve(video.tone, lens.maxCurvePoints))
        }

        applyTweaks(b, lens, v, still)

        if (still) {
            // No ZSL under a 엑스퍼트 frame: a zero-shutter-lag frame would come from the preview's (wider) zoom.
            if (lens.zslSupported && !m.manualExposure && m.flash == FlashMode.OFF && !s.hiRes && !framedNow(lens)) put(b, CaptureRequest.CONTROL_ENABLE_ZSL, true)
            put(b, CaptureRequest.CONTROL_CAPTURE_INTENT, if (m.manualExposure) CameraMetadata.CONTROL_CAPTURE_INTENT_MANUAL else CameraMetadata.CONTROL_CAPTURE_INTENT_STILL_CAPTURE)
            if (s.rawSize != null) put(b, CaptureRequest.STATISTICS_LENS_SHADING_MAP_MODE, CameraMetadata.STATISTICS_LENS_SHADING_MAP_MODE_ON)
        }
    }

    /** GCam-style low-level switches (only keys the lens advertises are touched). */
    private fun applyTweaks(b: CaptureRequest.Builder, lens: LensCaps, v: VideoSpec?, still: Boolean) {
        val aiMax = (if (v != null) video.processing else photo.processing) == Processing.AI_MAX
        // "AI 최대": every correction block at its high-quality setting, whatever the individual tweaks say.
        val t = if (aiMax && (still || v != null)) tweaks.copy(shading = IspBlock.HIGH, hotPixel = IspBlock.HIGH, aberration = IspBlock.HIGH, distortion = IspBlock.HIGH,
            toneMap = if (tweaks.toneMap == ToneMapTweak.DEFAULT) ToneMapTweak.HIGH else tweaks.toneMap) else tweaks
        fun block(avail: IntArray, mode: IspBlock, off: Int, hq: Int, fast: Int): Int? = when (mode) {
            IspBlock.DEFAULT -> null
            IspBlock.OFF -> if (avail.contains(off)) off else null
            IspBlock.HIGH -> pick(avail, hq, fast)
        }
        block(lens.shadingModes, t.shading, CameraMetadata.SHADING_MODE_OFF, CameraMetadata.SHADING_MODE_HIGH_QUALITY, CameraMetadata.SHADING_MODE_FAST)
            ?.let { put(b, CaptureRequest.SHADING_MODE, it) }
        block(lens.hotPixelModes, t.hotPixel, CameraMetadata.HOT_PIXEL_MODE_OFF, CameraMetadata.HOT_PIXEL_MODE_HIGH_QUALITY, CameraMetadata.HOT_PIXEL_MODE_FAST)
            ?.let { put(b, CaptureRequest.HOT_PIXEL_MODE, it) }
        block(lens.aberrationModes, t.aberration, CameraMetadata.COLOR_CORRECTION_ABERRATION_MODE_OFF,
            CameraMetadata.COLOR_CORRECTION_ABERRATION_MODE_HIGH_QUALITY, CameraMetadata.COLOR_CORRECTION_ABERRATION_MODE_FAST)
            ?.let { put(b, CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE, it) }
        block(lens.distortionModes, t.distortion, CameraMetadata.DISTORTION_CORRECTION_MODE_OFF,
            CameraMetadata.DISTORTION_CORRECTION_MODE_HIGH_QUALITY, CameraMetadata.DISTORTION_CORRECTION_MODE_FAST)
            ?.let { put(b, CaptureRequest.DISTORTION_CORRECTION_MODE, it) }
        val ab = when (t.antibanding) {
            Antibanding.AUTO -> null
            Antibanding.HZ50 -> CameraMetadata.CONTROL_AE_ANTIBANDING_MODE_50HZ
            Antibanding.HZ60 -> CameraMetadata.CONTROL_AE_ANTIBANDING_MODE_60HZ
            Antibanding.OFF -> CameraMetadata.CONTROL_AE_ANTIBANDING_MODE_OFF
        }
        if (ab != null && lens.antibandingModes.contains(ab)) put(b, CaptureRequest.CONTROL_AE_ANTIBANDING_MODE, ab)
        // Tone map tweak: photos, and videos that use the standard profile.
        val videoOwnsCurve = v != null && (video.tone != ToneProfile.STANDARD || v.hdr10)
        if (!videoOwnsCurve) {
            val tm = lens.tonemapModes
            when (t.toneMap) {
                ToneMapTweak.DEFAULT -> Unit
                ToneMapTweak.SRGB, ToneMapTweak.REC709 -> if (tm.contains(CameraMetadata.TONEMAP_MODE_PRESET_CURVE)) {
                    put(b, CaptureRequest.TONEMAP_MODE, CameraMetadata.TONEMAP_MODE_PRESET_CURVE)
                    put(b, CaptureRequest.TONEMAP_PRESET_CURVE,
                        if (t.toneMap == ToneMapTweak.SRGB) CameraMetadata.TONEMAP_PRESET_CURVE_SRGB else CameraMetadata.TONEMAP_PRESET_CURVE_REC709)
                }
                ToneMapTweak.GAMMA22 -> if (tm.contains(CameraMetadata.TONEMAP_MODE_GAMMA_VALUE)) {
                    put(b, CaptureRequest.TONEMAP_MODE, CameraMetadata.TONEMAP_MODE_GAMMA_VALUE)
                    put(b, CaptureRequest.TONEMAP_GAMMA, 2.2f)
                }
                ToneMapTweak.HIGH -> if (tm.contains(CameraMetadata.TONEMAP_MODE_HIGH_QUALITY)) put(b, CaptureRequest.TONEMAP_MODE, CameraMetadata.TONEMAP_MODE_HIGH_QUALITY)
            }
        }
        if (t.lowLightPreview && v == null && !still && !manual.manualExposure) {
            lens.aeFpsRanges.filter { it.upper == 30 && it.lower >= 8 }.minByOrNull { it.lower }
                ?.let { put(b, CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it) }
        }
    }

    private fun physId(): String? = spec?.lens?.takeIf { it.isPhysical }?.id

    /** Request builder that also addresses the physical lens when one is streamed directly. */
    private fun newRequest(dev: CameraDevice, template: Int): CaptureRequest.Builder {
        val p = physId() ?: return dev.createCaptureRequest(template)
        return try { dev.createCaptureRequest(template, setOf(p)) } catch (_: Throwable) { dev.createCaptureRequest(template) }
    }

    /**
     * Pro modes with a chosen flash brightness fire the flash "manually" (AE stays on, no pre-flash metering): Android
     * only honours FLASH_STRENGTH_LEVEL with AE mode ON/OFF and flash mode SINGLE/TORCH.
     */
    private fun manualFlashOn(s: SessionSpec, m: ManualSettings): Boolean =
        s.mode.isPro && m.flash == FlashMode.ON && m.flashStrength > 0f && s.lens.flashSingleMax > 1 && s.video == null

    private fun flashLevel(b: CaptureRequest.Builder, s: SessionSpec, m: ManualSettings, single: Boolean) {
        if (android.os.Build.VERSION.SDK_INT < 35 || !s.mode.isPro || m.flashStrength <= 0f || m.flash == FlashMode.OFF) return
        val max = if (single) s.lens.flashSingleMax else s.lens.flashTorchMax
        if (max <= 1) return
        put(b, CaptureRequest.FLASH_STRENGTH_LEVEL, (max * m.flashStrength).roundToInt().coerceIn(1, max))
    }

    private fun <T> put(b: CaptureRequest.Builder, key: CaptureRequest.Key<T>, value: T) {
        b.set(key, value)
        val p = physId() ?: return
        try { b.setPhysicalCameraKey(key, value, p) } catch (_: Throwable) {}
    }

    private fun pick(avail: IntArray, vararg prefs: Int): Int? = prefs.firstOrNull { avail.contains(it) }

    private fun presetAwb(kelvin: Int, lens: LensCaps): Int {
        val table = listOf(
            2850 to CameraMetadata.CONTROL_AWB_MODE_INCANDESCENT,
            4000 to CameraMetadata.CONTROL_AWB_MODE_FLUORESCENT,
            5500 to CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT,
            6500 to CameraMetadata.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT,
            7500 to CameraMetadata.CONTROL_AWB_MODE_SHADE,
        ).filter { lens.awbModes.contains(it.second) }
        return table.minByOrNull { kotlin.math.abs(it.first - kelvin) }?.second ?: CameraMetadata.CONTROL_AWB_MODE_AUTO
    }

    private fun applyManualWb(b: CaptureRequest.Builder, lens: LensCaps, m: ManualSettings) {
        val gains: RggbChannelVector? = if (lens.manualPost) lens.whiteBalance.gainsFor(m.kelvin, m.tint) else null
        val ccm = autoCcm
        if (gains != null && ccm != null) {
            put(b, CaptureRequest.CONTROL_AWB_MODE, CameraMetadata.CONTROL_AWB_MODE_OFF)
            put(b, CaptureRequest.COLOR_CORRECTION_MODE, CameraMetadata.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX)
            put(b, CaptureRequest.COLOR_CORRECTION_GAINS, gains)
            put(b, CaptureRequest.COLOR_CORRECTION_TRANSFORM, ccm)
        } else {
            put(b, CaptureRequest.CONTROL_AWB_MODE, presetAwb(m.kelvin, lens))
        }
    }

    private fun toneCurve(tone: ToneProfile, maxPoints: Int): TonemapCurve {
        val n = min(maxPoints, 64).coerceAtLeast(2)
        val pts = FloatArray(n * 2)
        for (i in 0 until n) {
            val x = (i.toFloat() / (n - 1)).pow(2)
            val log = 0.08f + 0.92f * (ln(1f + 8f * x) / ln(9f))
            val srgb = if (x <= 0.0031308f) 12.92f * x else 1.055f * x.pow(1f / 2.4f) - 0.055f
            val y = when (tone) {
                ToneProfile.LOG -> log
                ToneProfile.FLAT -> 0.5f * (log + srgb)
                ToneProfile.STANDARD -> srgb
            }
            pts[i * 2] = x
            pts[i * 2 + 1] = y.coerceIn(0f, 1f)
        }
        return TonemapCurve(pts, pts.copyOf(), pts.copyOf())
    }

    private fun captureOnce(sess: CameraCaptureSession, b: CaptureRequest.Builder) {
        if (sess is CameraConstrainedHighSpeedCaptureSession) sess.captureBurst(sess.createHighSpeedRequestList(b.build()), null, handler)
        else sess.capture(b.build(), null, handler)
    }

    private fun triggerAf() {
        val sess = session ?: return
        val dev = device ?: return
        val s = spec ?: return
        try {
            val b = newRequest(dev, if (s.video != null) CameraDevice.TEMPLATE_RECORD else CameraDevice.TEMPLATE_PREVIEW)
            b.addTarget(previewSurface!!)
            applyCommon(b, s, still = false)
            b.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_START)
            captureOnce(sess, b)
        } catch (_: Throwable) {}
    }

    private fun clearTapFocus() {
        handler.removeCallbacks(revertFocus)
        regions = null
        tapFocusActive = false
        aeAfLocked = false
        val sess = session
        val dev = device
        val s = spec
        if (sess != null && dev != null && s != null) {
            try {
                val b = newRequest(dev, CameraDevice.TEMPLATE_PREVIEW)
                b.addTarget(previewSurface!!)
                applyCommon(b, s, still = false)
                b.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_CANCEL)
                captureOnce(sess, b)
            } catch (_: Throwable) {}
        }
        setRepeating()
        cb.onFocusLocked(false)
    }

    private val repeatingCallback = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
            val s = spec ?: return
            if (!gotFrame) { gotFrame = true; restartTries = 0; handler.removeCallbacks(watchdog); cb.onPreviewStarted(s) }
            val aeMode = result.get(CaptureResult.CONTROL_AE_MODE)
            if (aeMode != null && aeMode != CameraMetadata.CONTROL_AE_MODE_OFF) {
                result.get(CaptureResult.SENSOR_SENSITIVITY)?.let { autoIso = it }
                result.get(CaptureResult.SENSOR_EXPOSURE_TIME)?.let { autoExposure = it }
            }
            if (result.get(CaptureResult.CONTROL_AWB_MODE) != CameraMetadata.CONTROL_AWB_MODE_OFF) {
                result.get(CaptureResult.COLOR_CORRECTION_TRANSFORM)?.let { autoCcm = it }
            }
            precaptureThen?.let { then ->
                val ae = result.get(CaptureResult.CONTROL_AE_STATE)
                if (ae == CameraMetadata.CONTROL_AE_STATE_PRECAPTURE) precaptureSeen = true
                val done = (precaptureSeen && ae != CameraMetadata.CONTROL_AE_STATE_PRECAPTURE) ||
                    ae == CameraMetadata.CONTROL_AE_STATE_FLASH_REQUIRED && precaptureSeen ||
                    SystemClock.uptimeMillis() > precaptureDeadline
                if (done) { precaptureThen = null; then() }
            }
            if (++frameCounter % (6 * ((s.video?.fps ?: 30) / 30).coerceAtLeast(1)) == 0) {
                cb.onLiveInfo(
                    LiveInfo(
                        iso = result.get(CaptureResult.SENSOR_SENSITIVITY) ?: 0,
                        exposureNs = result.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: 0,
                        focusDiopters = (result.get(CaptureResult.LENS_FOCUS_DISTANCE) ?: 0f).also { lastFocusD = it },
                        kelvin = s.lens.whiteBalance.estimateKelvin(result.get(CaptureResult.COLOR_CORRECTION_GAINS)),
                        aperture = result.get(CaptureResult.LENS_APERTURE) ?: 0f,
                        focalMm = result.get(CaptureResult.LENS_FOCAL_LENGTH) ?: 0f,
                        afState = result.get(CaptureResult.CONTROL_AF_STATE) ?: 0,
                        aeState = result.get(CaptureResult.CONTROL_AE_STATE) ?: 0,
                    )
                )
            }
        }
    }

    // ------------------------------------------------------------------ stills

    private class Shot(
        val orientation: Int,
        val params: FilterParams,
        val intensity: Float,
        val wantJpeg: Boolean,
        val wantRaw: Boolean,
        val lens: LensCaps,
        val quality: Int,
        val name: String,
        val crop: Float?,
        val mirror: Boolean = false,
        val location: android.location.Location? = null,
        val virtualF: Float = 0f,
        val focusD: Float = 0f,
        val mark: MarkSettings = MarkSettings(),
        val focal35: Int = 0,
    ) {
        var jpeg: ByteArray? = null
        var raw: Image? = null
        var result: TotalCaptureResult? = null
        var failed = false
        /** Called once when the shot leaves the queue (used to count AI-processing shots). */
        var onDone: (() -> Unit)? = null
        val complete get() = failed || ((!wantJpeg || jpeg != null) && (!wantRaw || (raw != null && result != null)))
    }

    private fun runPrecapture(then: () -> Unit) {
        val sess = session ?: return
        val dev = device ?: return
        val s = spec ?: return
        try {
            val b = newRequest(dev, CameraDevice.TEMPLATE_PREVIEW)
            b.addTarget(previewSurface!!)
            applyCommon(b, s, still = false)
            b.set(CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER, CameraMetadata.CONTROL_AE_PRECAPTURE_TRIGGER_START)
            precaptureSeen = false
            precaptureDeadline = SystemClock.uptimeMillis() + 1500
            precaptureThen = then
            sess.capture(b.build(), null, handler)
        } catch (t: Throwable) {
            precaptureThen = null
            then()
        }
    }

    private fun doCapture(deviceOrientation: Int, params: FilterParams, intensity: Float, burst: Boolean = false) {
        val sess = session ?: return
        val dev = device ?: return
        val s = spec ?: return
        if (pendingShots.size >= 3) { if (!burst) cb.onMessage(tx("저장 중… 잠시 후 다시 촬영하세요")); return }
        val lens = s.lens
        val m = manual
        val t = tweaks
        val isoR = lens.isoRange ?: Range(50, 3200)
        val expR = lens.exposureRange ?: Range(100_000L, 1_000_000_000L)
        val flashy = lens.hasFlash && !m.manualExposure && (m.flash == FlashMode.ON || m.flash == FlashMode.AUTO)

        // Base exposure: the manual values, or the metered one with the user's ISO / shutter limits applied.
        val base: Pair<Int, Long> = if (m.manualExposure) {
            (if (m.isoAuto) meteredIso(m) else m.iso) to (if (m.shutterAuto) meteredExposure(m) else m.exposureNs)
        } else {
            ExposureMath.limit(autoIso, autoExposure, t.isoCap, t.maxShutterNs, isoR.lower, isoR.upper, expR.lower, expR.upper)
        }
        val limited = !m.manualExposure && !flashy && lens.manualSensor && base != (autoIso to autoExposure)
        val evs = t.bracket.evSteps.takeIf { it.isNotEmpty() && lens.manualSensor && !burst }
        val focus = if (t.bracket.focusSteps > 0 && lens.minFocusDiopters > 0f && !burst) ExposureMath.focusSteps(lens.minFocusDiopters, t.bracket.focusSteps) else null
        if (t.bracket != Bracket.OFF && evs == null && focus == null && !burst) cb.onMessage(txf("이 렌즈는 {0} 브라케팅을 지원하지 않아 한 장만 찍습니다", t.bracket.label))
        // (exposure step, focus distance) per frame
        val frames: List<Pair<Float?, Float?>> = evs?.map { it to null } ?: focus?.map { null to it } ?: listOf(null to null)

        val o = snapOrientation(deviceOrientation)
        val baseName = MediaStoreSaver.baseName()
        val shots = frames.indices.map { k ->
            Shot(
                orientation = jpegOrientation(lens, o),
                params = params,
                intensity = intensity,
                wantJpeg = jpegReader != null,
                wantRaw = rawReader != null,
                lens = lens,
                quality = photo.jpegQuality,
                name = if (frames.size > 1) "${baseName}_BR${k + 1}" else baseName,
                crop = s.cropRatio,
                mirror = lens.isFront && photo.frontMirror,
                location = location,
                virtualF = if (burst) 0f else virtualF, focusD = lastFocusD,
                mark = mark, focal35 = focal35(lens),
            )
        }
        try {
            val reqs = frames.mapIndexed { k, (ev, fd) ->
                val b = newRequest(dev, CameraDevice.TEMPLATE_STILL_CAPTURE)
                jpegReader?.let { b.addTarget(it.surface) }
                rawReader?.let { b.addTarget(it.surface) }
                applyCommon(b, s, still = true)
                b.set(CaptureRequest.JPEG_ORIENTATION, shots[k].orientation)
                b.set(CaptureRequest.JPEG_QUALITY, photo.jpegQuality.toByte())
                if (s.hiRes) b.set(CaptureRequest.SENSOR_PIXEL_MODE, CameraMetadata.SENSOR_PIXEL_MODE_MAXIMUM_RESOLUTION)
                // Brackets run at a fixed exposure (shifted per frame) so every file matches; limits override auto exposure.
                if (lens.manualSensor && (ev != null || fd != null || limited)) {
                    val (iso, exp) = ExposureMath.shift(base.first, base.second, ev ?: 0f, isoR.lower, isoR.upper, expR.lower, expR.upper)
                    put(b, CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_OFF)
                    put(b, CaptureRequest.SENSOR_SENSITIVITY, iso)
                    put(b, CaptureRequest.SENSOR_EXPOSURE_TIME, exp)
                    put(b, CaptureRequest.SENSOR_FRAME_DURATION, max(exp, 33_333_333L))
                    put(b, CaptureRequest.FLASH_MODE, CameraMetadata.FLASH_MODE_OFF)
                }
                if (fd != null) {
                    put(b, CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_OFF)
                    put(b, CaptureRequest.LENS_FOCUS_DISTANCE, fd)
                }
                b.setTag(k)
                b.build()
            }
            shots.forEach { pendingShots.addLast(it) }
            val callback = object : CameraCaptureSession.CaptureCallback() {
                private var started = false
                private fun shotFor(r: CaptureRequest) = shots.getOrNull(r.tag as? Int ?: 0) ?: shots[0]
                override fun onCaptureStarted(session: CameraCaptureSession, request: CaptureRequest, timestamp: Long, frameNumber: Long) {
                    if (started) return
                    started = true
                    playSound(MediaActionSound.SHUTTER_CLICK)
                    cb.onShutter()
                }
                override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
                    shotFor(request).result = result
                    maybeFinish()
                }
                override fun onCaptureFailed(session: CameraCaptureSession, request: CaptureRequest, failure: CaptureFailure) {
                    shotFor(request).failed = true
                    cb.onMessage(txf("촬영 실패 ({0})", failure.reason))
                    maybeFinish()
                }
            }
            if (reqs.size == 1) sess.capture(reqs[0], callback, handler) else sess.captureBurst(reqs, callback, handler)
            if (reqs.size > 1) cb.onMessage(txf("{0} 브라케팅 · {1}개 파일로 저장", t.bracket.label, reqs.size))
            // restore AF/AE after a flash precapture
            if (manual.flash != FlashMode.OFF || reqs.size > 1) setRepeating()
        } catch (t: Throwable) {
            shots.forEach { pendingShots.remove(it) }
            cb.onMessage(txf("촬영 실패: {0}", t.message))
        }
    }

    private fun onJpeg(reader: ImageReader) {
        val img = try { reader.acquireNextImage() } catch (_: Throwable) { null } ?: return
        val buf = img.planes[0].buffer
        val bytes = ByteArray(buf.remaining()).also { buf.get(it) }
        img.close()
        val shot = pendingShots.firstOrNull { it.wantJpeg && it.jpeg == null }
        if (shot == null) return
        shot.jpeg = bytes
        maybeFinish()
    }

    private fun onRaw(reader: ImageReader) {
        val img = try { reader.acquireNextImage() } catch (_: Throwable) { null } ?: return
        val shot = pendingShots.firstOrNull { it.wantRaw && it.raw == null }
        if (shot == null) { img.close(); return }
        shot.raw = img
        maybeFinish()
    }

    private fun maybeFinish() {
        while (pendingShots.isNotEmpty() && pendingShots.first().complete) {
            val shot = pendingShots.removeFirst()
            shot.onDone?.invoke(); shot.onDone = null
            if (shot.failed) { shot.raw?.close(); continue }
            writer.execute { saveShot(shot) }
        }
    }

    private fun saveShot(shot: Shot) {
        var lastUri: Uri? = null
        var thumb: Bitmap? = null
        try {
            shot.raw?.let { raw ->
                val res = (if (shot.lens.isPhysical) shot.result!!.physicalCameraTotalResults[shot.lens.id] else null) ?: shot.result!!
                val uri = MediaStoreSaver.newImage(ctx, shot.name + ".dng", "image/x-adobe-dng")
                if (uri != null) {
                    ctx.contentResolver.openOutputStream(uri)?.use { out ->
                        DngCreator(shot.lens.chars, res).use { dng ->
                            val o = exifOrientation(shot.orientation)
                            dng.setOrientation(if (shot.mirror) ExifMath.mirrored(o) else o)
                            shot.location?.let { try { dng.setLocation(it) } catch (_: Throwable) {} }
                            dng.writeImage(out, raw)
                        }
                    }
                    MediaStoreSaver.publish(ctx, uri)
                    lastUri = uri
                }
                raw.close()
            }
            shot.jpeg?.let { original ->
                var data = original
                val filter = !shot.params.isIdentity && shot.intensity > 0f
                if (filter || shot.crop != null || shot.virtualF > 0f) {
                    val processed = processJpeg(original, shot, filter)
                    if (processed != null) data = processed
                    else cb.onMessage(tx("초고해상도 사진은 필터 없이 원본으로 저장됩니다"))
                }
                // 사진 꾸미기: turned upright (and mirrored) in the pixels, so the file's orientation becomes normal.
                var upright = false
                if (shot.mark.active) {
                    val info = infoFromExif(original, shot.lens, shot.focal35)
                    markJpeg(data, exifRotation(original), shot.mirror, shot.mark, info, shot.quality)?.let { data = it; upright = true }
                }
                val uri = MediaStoreSaver.newImage(ctx, shot.name + ".jpg", "image/jpeg")
                if (uri != null) {
                    ctx.contentResolver.openOutputStream(uri)?.use { it.write(data) }
                    if (data !== original) copyExif(original, uri)
                    if (upright) setUpright(uri)
                    finishExif(uri, shot.mirror && !upright, shot.location)
                    MediaStoreSaver.publish(ctx, uri)
                    lastUri = uri
                }
                thumb = if (upright) makeThumb(data, 0) else makeThumb(data, shot.orientation, shot.mirror)
            }
        } catch (t: Throwable) {
            shot.raw?.close()
            cb.onMessage(txf("저장 실패: {0}", t.message))
        }
        cb.onPhotoSaved(lastUri, thumb)
    }

    private fun processJpeg(jpeg: ByteArray, shot: Shot, filter: Boolean): ByteArray? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
        if (bounds.outWidth.toLong() * bounds.outHeight > 52_000_000L) return null
        var src = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }) ?: return null
        shot.crop?.let { src = centerCrop(src, it) }
        val mask = if (shot.virtualF > 0f) virtualMask(src, exifRotation(jpeg)) else null
        val radius = VirtualAperture.radius(shot.virtualF, shot.focusD)
        if (shot.virtualF > 0f && mask == null) cb.onMessage(tx("피사체를 찾지 못해 가상 조리개 없이 저장했습니다"))
        val out = if (filter || mask != null) PhotoFilterProcessor.apply(src, shot.params, if (filter) shot.intensity else 0f, mask, radius).also { src.recycle() } else src
        out ?: return null
        val bos = ByteArrayOutputStream(jpeg.size * 2)
        out.compress(Bitmap.CompressFormat.JPEG, shot.quality, bos)
        out.recycle()
        return bos.toByteArray()
    }

    /**
     * 가상 조리개: subject mask for a still in its stored pixel orientation. The picture is turned upright (people are
     * found best that way) at a small size, segmented, and the mask turned back to match the pixels.
     */
    private fun virtualMask(bmp: Bitmap, rotation: Int): Mask? = try {
        val m = masker
        if (m == null || m.state != VaState.READY) null else {
            val sc = 640f / maxOf(bmp.width, bmp.height)
            val small = Bitmap.createScaledBitmap(bmp, (bmp.width * sc).toInt().coerceAtLeast(1), (bmp.height * sc).toInt().coerceAtLeast(1), true)
            val rot = ((rotation % 360) + 360) % 360
            val upright = if (rot != 0) Bitmap.createBitmap(small, 0, 0, small.width, small.height, Matrix().apply { postRotate(rot.toFloat()) }, true) else small
            val mask = m.maskBlocking(upright)
            if (upright !== small) upright.recycle()
            small.recycle()
            mask?.let { VirtualAperture.rotate(it, 360 - rot) }
        }
    } catch (_: Throwable) { null }

    private fun exifRotation(jpeg: ByteArray): Int = try {
        ExifInterface(ByteArrayInputStream(jpeg)).rotationDegrees
    } catch (_: Throwable) { 0 }

    /** Centre crop to [ratio] (long side / short side keeps the image's own orientation); recycles [src] if it crops. */
    private fun centerCrop(src: Bitmap, ratio: Float): Bitmap {
        val r = if (src.width >= src.height) maxOf(ratio, 1f / ratio) else minOf(ratio, 1f / ratio)
        val (w, h) = CropMath.fit(src.width, src.height, r)
        if (w == src.width && h == src.height) return src
        val out = Bitmap.createBitmap(src, (src.width - w) / 2, (src.height - h) / 2, w, h)
        if (out !== src) src.recycle()
        return out
    }

    // ------------------------------------------------------------------ 사진 꾸미기

    /** 35 mm-equivalent focal length of the shot (lens × zoom). */
    private fun focal35(lens: LensCaps): Int {
        val z = if (lens.requestKeys.contains(CaptureRequest.CONTROL_ZOOM_RATIO)) manual.zoom.coerceIn(lens.zoomRange.lower, lens.zoomRange.upper) else 1f
        return (lens.equivFocal * (if (photo.hiRes) 1f else z)).roundToInt()
    }

    private fun lensName(lens: LensCaps, focal: Int): String =
        if (lens.isFront) txf("전면 {0}mm", focal) else (when {
            lens.relZoom < 0.9f -> tx("초광각")
            lens.relZoom > 1.5f -> tx("망원")
            else -> tx("광각")
        } + " ${focal}mm")

    private fun infoFromExif(jpeg: ByteArray, lens: LensCaps, focal: Int): ShotInfo {
        val e = try { ExifInterface(ByteArrayInputStream(jpeg)) } catch (_: Throwable) { null }
        fun d(tag: String) = e?.getAttributeDouble(tag, -1.0)?.takeIf { it > 0 }
        return ShotInfo(
            model = Build.MODEL, lensName = lensName(lens, focal),
            iso = e?.getAttributeInt(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, 0)?.takeIf { it > 0 },
            shutterS = d(ExifInterface.TAG_EXPOSURE_TIME), fNumber = d(ExifInterface.TAG_F_NUMBER),
            focal35 = focal.takeIf { it > 0 },
            ev = e?.getAttributeDouble(ExifInterface.TAG_EXPOSURE_BIAS_VALUE, 0.0),
            bytes = jpeg.size.toLong(),
        )
    }

    /** The user's own EV compensation goes on the mark (not the merge's internal under-exposure). */
    private fun infoFromResult(r: TotalCaptureResult?, focal: Int): ShotInfo = ShotInfo(
        model = Build.MODEL, lensName = spec?.lens?.let { lensName(it, focal) },
        iso = r?.get(CaptureResult.SENSOR_SENSITIVITY), shutterS = r?.get(CaptureResult.SENSOR_EXPOSURE_TIME)?.let { it / 1e9 },
        fNumber = r?.get(CaptureResult.LENS_APERTURE)?.toDouble(), focal35 = focal.takeIf { it > 0 },
        ev = r?.get(CaptureResult.CONTROL_AE_EXPOSURE_COMPENSATION)?.let { it * (spec?.lens?.evStep ?: 0f).toDouble() },
    )

    /** Decodes [jpeg], turns it upright, decorates it and encodes it again; null if it cannot (memory). */
    private fun markJpeg(jpeg: ByteArray, rotation: Int, mirror: Boolean, mark: MarkSettings, info: ShotInfo, quality: Int): ByteArray? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
        var sample = 1
        while (bounds.outWidth.toLong() / sample * (bounds.outHeight / sample) > PhotoMarker.MAX_PIXELS) sample *= 2
        if (sample > 1) cb.onMessage(txf("사진 꾸미기: 큰 사진은 1/{0} 크기로 줄여 저장합니다", sample))
        val src = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888; inMutable = true; inSampleSize = sample
        })
        val out = src?.let { markBitmap(it, rotation, mirror, mark, info) ?: run { it.recycle(); null } }
        out?.let { o ->
            val bos = ByteArrayOutputStream(jpeg.size + jpeg.size / 4)
            o.compress(Bitmap.CompressFormat.JPEG, quality, bos)
            o.recycle()
            bos.toByteArray()
        }
    } catch (e: Throwable) {
        cb.onMessage(if (e is OutOfMemoryError) tx("메모리 부족 – 사진 꾸미기 없이 저장했습니다") else txf("사진 꾸미기 실패: {0}", e.message))
        null
    }

    /** Upright + mirror + decorate. On success [src] is recycled (unless returned); on failure it is left intact. */
    private fun markBitmap(src: Bitmap, rotation: Int, mirror: Boolean, mark: MarkSettings, info: ShotInfo): Bitmap? {
        val temps = ArrayList<Bitmap>()
        return try {
            val rot = ((rotation % 360) + 360) % 360
            var up = src
            if (rot != 0 || mirror) {
                val mx = Matrix().apply { postRotate(rot.toFloat()); if (mirror) postScale(-1f, 1f) }
                up = Bitmap.createBitmap(src, 0, 0, src.width, src.height, mx, true).also { if (it !== src) temps += it }
            }
            if (!up.isMutable && mark.kind == MarkKind.WATERMARK) up = up.copy(Bitmap.Config.ARGB_8888, true).also { temps += it }
            val out = PhotoMarker.render(up, mark, info.copy(width = up.width, height = up.height))
            temps.forEach { if (it !== out) it.recycle() }
            if (src !== out) src.recycle()
            out
        } catch (e: Throwable) {
            temps.forEach { it.recycle() }
            cb.onMessage(if (e is OutOfMemoryError) tx("메모리 부족 – 사진 꾸미기 없이 저장했습니다") else txf("사진 꾸미기 실패: {0}", e.message))
            null
        }
    }

    private fun setUpright(uri: Uri) {
        try {
            ctx.contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                val e = ExifInterface(pfd.fileDescriptor)
                e.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
                e.saveAttributes()
            }
        } catch (_: Throwable) {}
    }

    private fun copyExif(original: ByteArray, uri: Uri) {
        try {
            val src = ExifInterface(ByteArrayInputStream(original))
            ctx.contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                val dst = ExifInterface(pfd.fileDescriptor)
                for (tag in EXIF_TAGS) src.getAttribute(tag)?.let { dst.setAttribute(tag, it) }
                dst.setAttribute(ExifInterface.TAG_SOFTWARE, "RealCam")
                dst.saveAttributes()
            }
        } catch (_: Throwable) {}
    }

    /**
     * Front camera "save as previewed": flip the picture left-right through the EXIF orientation (no re-encode), and
     * add the GPS position. Works on whatever orientation the file already carries (some HALs rotate the pixels).
     */
    private fun finishExif(uri: Uri, mirror: Boolean, loc: android.location.Location?) {
        val artist = exifArtist.trim()
        val copyright = exifCopyright.trim()
        if (!mirror && loc == null && artist.isEmpty() && copyright.isEmpty()) return
        try {
            ctx.contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                val e = ExifInterface(pfd.fileDescriptor)
                if (mirror) {
                    val o = e.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                    e.setAttribute(ExifInterface.TAG_ORIENTATION, ExifMath.mirrored(o).toString())
                }
                if (loc != null) e.setGpsInfo(loc)
                if (artist.isNotEmpty()) e.setAttribute(ExifInterface.TAG_ARTIST, artist)
                if (copyright.isNotEmpty()) e.setAttribute(ExifInterface.TAG_COPYRIGHT, copyright)
                e.saveAttributes()
            }
        } catch (_: Throwable) {}
    }

    private fun makeThumb(jpeg: ByteArray, orientation: Int, mirror: Boolean = false): Bitmap? = try {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, o)
        var sample = 1
        while (o.outWidth / (sample * 2) >= 256) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, BitmapFactory.Options().apply { inSampleSize = sample })
        if (bmp != null && (orientation != 0 || mirror)) {
            val mx = Matrix().apply { postRotate(orientation.toFloat()); if (mirror) postScale(-1f, 1f) }
            Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, mx, true)
        } else bmp
    } catch (_: Throwable) { null }

    // ------------------------------------------------------------------ multi-frame merge (GCam-style)

    private class Burst(
        val total: Int,
        val orientation: Int,
        val params: FilterParams,
        val intensity: Float,
        val quality: Int,
        val name: String,
        val ev: Float,
        val deghost: Float,
        val crop: Float?,
        val night: NightPlan? = null,
        val mirror: Boolean = false,
        val location: android.location.Location? = null,
        val virtualF: Float = 0f,
        val focusD: Float = 0f,
        val mark: MarkSettings = MarkSettings(),
        val focal35: Int = 0,
    ) {
        var expected = total
        var received = 0
        var result: TotalCaptureResult? = null
        var finished = false
        /** Only touched on the merge thread. */
        var merger: BurstMerger? = null
        var failed = false
    }

    private fun doBurst(deviceOrientation: Int, params: FilterParams, intensity: Float, flash: Boolean, night: NightPlan? = null) {
        val sess = session ?: return
        val dev = device ?: return
        val s = spec ?: return
        val reader = yuvReader ?: return
        if (burst != null || mergesPending.get() >= 2) { cb.onMessage(tx("합성 처리 중… 잠시 후 다시 촬영하세요")); return }
        val m = manual
        val t = tweaks
        val auto = !m.manualExposure && !flash && night == null
        val n = night?.frames ?: if (flash) 1 else t.mergeFrames.coerceIn(2, 15)
        var ev = 0f
        val b = Burst(n, jpegOrientation(s.lens, snapOrientation(deviceOrientation)), params, intensity, photo.jpegQuality,
            MediaStoreSaver.baseName(), 0f, t.deghost.factor, s.cropRatio,
            mirror = s.lens.isFront && photo.frontMirror, location = location,
            virtualF = if (night == null) virtualF else 0f, focusD = lastFocusD,
            mark = mark, focal35 = focal35(s.lens))
        try {
            val rb = newRequest(dev, CameraDevice.TEMPLATE_STILL_CAPTURE)
            rb.addTarget(reader.surface)
            applyCommon(rb, s, still = true)
            put(rb, CaptureRequest.CONTROL_ENABLE_ZSL, false)
            if (auto && s.lens.manualSensor) {
                // Freeze exposure for the whole burst, [hdrEv] stops under the metered value (highlights survive).
                val isoR = s.lens.isoRange ?: Range(50, 3200)
                val expR = s.lens.exposureRange ?: Range(100_000L, 1_000_000_000L)
                ev = t.hdrEv
                val comp = 2.0.pow((m.ev * s.lens.evStep).toDouble())
                val target = autoExposure * comp / 2.0.pow(ev.toDouble())
                var exp = target.toLong()
                var iso = autoIso
                if (exp < expR.lower) {
                    iso = (iso * exp.toDouble() / expR.lower).roundToInt()
                    exp = expR.lower
                }
                // Hand-held limit: trade time for gain beyond 1/8 s (or the user's shutter limit); the merge cleans the
                // extra noise. The user's ISO cap applies on top.
                val lim = ExposureMath.limit(iso, exp, t.isoCap, if (t.maxShutterNs > 0) t.maxShutterNs else 125_000_000L,
                    isoR.lower, isoR.upper, expR.lower, expR.upper)
                iso = lim.first; exp = lim.second
                put(rb, CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_OFF)
                put(rb, CaptureRequest.SENSOR_SENSITIVITY, iso.coerceIn(isoR.lower, isoR.upper))
                put(rb, CaptureRequest.SENSOR_EXPOSURE_TIME, exp.coerceIn(expR.lower, expR.upper))
                put(rb, CaptureRequest.SENSOR_FRAME_DURATION, exp)
                put(rb, CaptureRequest.FLASH_MODE, CameraMetadata.FLASH_MODE_OFF)
            }
            if (night != null && s.lens.manualSensor) {
                ev = night.toneEv
                put(rb, CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_OFF)
                put(rb, CaptureRequest.SENSOR_SENSITIVITY, night.iso)
                put(rb, CaptureRequest.SENSOR_EXPOSURE_TIME, night.exposureNs)
                put(rb, CaptureRequest.SENSOR_FRAME_DURATION, night.exposureNs)
                put(rb, CaptureRequest.FLASH_MODE, CameraMetadata.FLASH_MODE_OFF)
                // Long frames: OIS keeps working, but let the merge (not the ISP) do the noise reduction.
                pick(s.lens.nrModes, CameraMetadata.NOISE_REDUCTION_MODE_MINIMAL, CameraMetadata.NOISE_REDUCTION_MODE_OFF)
                    ?.let { put(rb, CaptureRequest.NOISE_REDUCTION_MODE, it) }
            }
            if (n > 1) {
                if (m.wb == WbMode.AUTO) put(rb, CaptureRequest.CONTROL_AWB_LOCK, true)
                if (!t.ispNrBeforeMerge && photo.processing != Processing.AI_MAX) {
                    pick(s.lens.nrModes, CameraMetadata.NOISE_REDUCTION_MODE_MINIMAL, CameraMetadata.NOISE_REDUCTION_MODE_OFF)
                        ?.let { put(rb, CaptureRequest.NOISE_REDUCTION_MODE, it) }
                }
            }
            val req = rb.build()
            val shot = Burst(b.total, b.orientation, params, intensity, b.quality, b.name, ev, b.deghost, b.crop, night, b.mirror, b.location, b.virtualF, b.focusD, b.mark, b.focal35)
            burst = shot
            mergesPending.incrementAndGet()
            cb.onProcessing(mergesPending.get())
            sess.captureBurst(List(n) { req }, object : CameraCaptureSession.CaptureCallback() {
                private var started = false
                override fun onCaptureStarted(session: CameraCaptureSession, request: CaptureRequest, timestamp: Long, frameNumber: Long) {
                    if (started) return
                    started = true
                    playSound(MediaActionSound.SHUTTER_CLICK)
                    cb.onShutter()
                }
                private var done = 0
                override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
                    if (shot.result == null) shot.result = result
                    done++
                    if (night != null) cb.onCaptureProgress(done, n, night)
                }
                override fun onCaptureFailed(session: CameraCaptureSession, request: CaptureRequest, failure: CaptureFailure) {
                    shot.expected--; checkBurst(shot)
                }
                override fun onCaptureBufferLost(session: CameraCaptureSession, request: CaptureRequest, target: Surface, frameNumber: Long) {
                    shot.expected--; checkBurst(shot)
                }
                override fun onCaptureSequenceCompleted(session: CameraCaptureSession, sequenceId: Int, frameNumber: Long) {
                    if (night != null) cb.onCaptureProgress(0, 0, null)
                    handler.postDelayed({ if (!shot.finished) finishBurst(shot) }, 3000)
                }
                override fun onCaptureSequenceAborted(session: CameraCaptureSession, sequenceId: Int) {
                    if (night != null) cb.onCaptureProgress(0, 0, null)
                    if (!shot.finished) finishBurst(shot)
                }
            }, handler)
            if (flash) setRepeating()
        } catch (e: Throwable) {
            burst?.let { abandonBurst(it) }
            cb.onMessage(txf("촬영 실패: {0}", e.message))
        }
    }

    private fun onYuv(reader: ImageReader) {
        val img = try { reader.acquireNextImage() } catch (_: Throwable) { null } ?: return
        val b = burst
        if (b == null || b.finished) { img.close(); return }
        val frame = try { copyYuv(img) } catch (_: Throwable) { null } finally { img.close() }
        if (frame == null) { b.expected--; checkBurst(b); return }
        b.received++
        mergeExec.execute {
            if (b.failed) return@execute
            try {
                val m = b.merger
                if (m == null) b.merger = BurstMerger(frame, b.deghost) else m.add(frame)
            } catch (e: Throwable) {
                // Out of memory or a size mismatch: keep what was merged so far.
                if (b.merger == null) b.failed = true
            }
        }
        checkBurst(b)
    }

    private fun checkBurst(b: Burst) {
        if (!b.finished && b.received >= b.expected) finishBurst(b)
    }

    private fun finishBurst(b: Burst) {
        if (b.finished) return
        b.finished = true
        if (burst === b) burst = null
        if (b.received == 0) {
            mergesPending.decrementAndGet(); cb.onProcessing(mergesPending.get())
            cb.onMessage(tx("촬영 실패 – 프레임을 받지 못했습니다"))
            return
        }
        mergeExec.execute { saveMerged(b) }
    }

    private fun abandonBurst(b: Burst) {
        b.failed = true
        if (!b.finished) {
            b.finished = true
            mergesPending.decrementAndGet(); cb.onProcessing(mergesPending.get())
        }
        if (burst === b) burst = null
    }

    /** Runs on the merge thread after every frame of [b] has been added. */
    private fun saveMerged(b: Burst) {
        var uri: Uri? = null
        var thumb: Bitmap? = null
        try {
            val merger = b.merger ?: throw IllegalStateException(tx("합성 실패"))
            val img = merger.result()
            b.merger = null
            val tm = ToneMapper(b.ev)
            var bmp = Bitmap.createBitmap(img.w, img.h, Bitmap.Config.ARGB_8888)
            val row = IntArray(img.w)
            for (y in 0 until img.h) { tm.row(img, y, row); bmp.setPixels(row, 0, img.w, 0, y, img.w, 1) }
            b.crop?.let { bmp = centerCrop(bmp, it) }
            val filter = !b.params.isIdentity && b.intensity > 0f
            val mask = if (b.virtualF > 0f) virtualMask(bmp, b.orientation) else null
            if (b.virtualF > 0f && mask == null) cb.onMessage(tx("피사체를 찾지 못해 가상 조리개 없이 저장했습니다"))
            if (filter || mask != null) {
                PhotoFilterProcessor.apply(bmp, b.params, if (filter) b.intensity else 0f, mask, VirtualAperture.radius(b.virtualF, b.focusD))
                    ?.let { f -> bmp.recycle(); bmp = f }
            }
            var upright = false
            if (b.mark.active) {
                val info = infoFromResult(b.result, b.focal35)
                markBitmap(bmp, b.orientation, b.mirror, b.mark, info)?.let { bmp = it; upright = true }
            }
            val bos = ByteArrayOutputStream(bmp.width * bmp.height / 2)
            bmp.compress(Bitmap.CompressFormat.JPEG, b.quality, bos)
            bmp.recycle()
            val jpeg = bos.toByteArray()
            uri = MediaStoreSaver.newImage(ctx, b.name + ".jpg", "image/jpeg")
            if (uri != null) {
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(jpeg) }
                writeMergedExif(uri, b, img.frames)
                if (upright) setUpright(uri)
                finishExif(uri, b.mirror && !upright, b.location)
                MediaStoreSaver.publish(ctx, uri)
            }
            thumb = if (upright) makeThumb(jpeg, 0) else makeThumb(jpeg, b.orientation, b.mirror)
        } catch (e: Throwable) {
            cb.onMessage(if (e is OutOfMemoryError) tx("메모리 부족 – 트윅에서 합성 프레임 수를 줄이세요") else txf("합성 저장 실패: {0}", e.message))
        } finally {
            mergesPending.decrementAndGet()
            cb.onProcessing(mergesPending.get())
        }
        cb.onPhotoSaved(uri, thumb)
    }

    private fun writeMergedExif(uri: Uri, b: Burst, frames: Int) {
        try {
            ctx.contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                val e = ExifInterface(pfd.fileDescriptor)
                e.setAttribute(ExifInterface.TAG_ORIENTATION, exifOrientation(b.orientation).toString())
                e.setAttribute(ExifInterface.TAG_MAKE, Build.MANUFACTURER)
                e.setAttribute(ExifInterface.TAG_MODEL, Build.MODEL)
                e.setAttribute(ExifInterface.TAG_SOFTWARE, if (b.night != null) txf("RealCam 야간 ({0}프레임 합성)", frames) else txf("RealCam ({0}프레임 합성)", frames))
                val now = java.text.SimpleDateFormat("yyyy:MM:dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())
                e.setAttribute(ExifInterface.TAG_DATETIME, now)
                e.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, now)
                b.result?.let { r ->
                    r.get(CaptureResult.SENSOR_SENSITIVITY)?.let { e.setAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, it.toString()) }
                    r.get(CaptureResult.SENSOR_EXPOSURE_TIME)?.let { e.setAttribute(ExifInterface.TAG_EXPOSURE_TIME, (it / 1e9).toString()) }
                    r.get(CaptureResult.LENS_APERTURE)?.let { e.setAttribute(ExifInterface.TAG_F_NUMBER, it.toString()) }
                    r.get(CaptureResult.LENS_FOCAL_LENGTH)?.let { e.setAttribute(ExifInterface.TAG_FOCAL_LENGTH, "${(it * 100).roundToInt()}/100") }
                }
                if (b.ev > 0f) e.setAttribute(ExifInterface.TAG_EXPOSURE_BIAS_VALUE, "${(-b.ev * 100).roundToInt()}/100")
                e.saveAttributes()
            }
        } catch (_: Throwable) {}
    }

    private fun copyYuv(img: Image): YuvFrame {
        val w = img.width; val h = img.height
        val cw = (w + 1) / 2; val ch = (h + 1) / 2
        val y = ByteArray(w * h)
        copyPlane(img.planes[0], w, h, y)
        val u = ByteArray(cw * ch)
        val v = ByteArray(cw * ch)
        copyPlane(img.planes[1], cw, ch, u)
        copyPlane(img.planes[2], cw, ch, v)
        return YuvFrame(w, h, y, u, v)
    }

    private fun copyPlane(p: Image.Plane, w: Int, h: Int, out: ByteArray) {
        val buf = p.buffer
        val rs = p.rowStride
        val ps = p.pixelStride
        if (ps == 1) {
            for (r in 0 until h) {
                buf.position(r * rs)
                buf.get(out, r * w, min(w, buf.remaining()))
            }
        } else {
            val tmp = ByteArray(rs)
            for (r in 0 until h) {
                buf.position(r * rs)
                val n = min(rs, buf.remaining())
                buf.get(tmp, 0, n)
                val o = r * w
                var i = 0
                while (i < w && i * ps < n) { out[o + i] = tmp[i * ps]; i++ }
            }
        }
    }

    // ------------------------------------------------------------------ video

    private fun stopRecordingInternal() {
        if (!recording) return
        recording = false
        val s = spec
        val direct = s?.video?.direct == true
        if (direct) setRepeating() else renderer.detachEncoder()
        val rec = recorder
        recorder = null
        playSound(MediaActionSound.STOP_VIDEO_RECORDING)
        val gen = sessionGeneration
        writer.execute {
            val uri = try { rec?.stop() } catch (_: Throwable) { null }
            if (uri != null && rec != null) onClipLength(rec.clipMs)
            cb.onRecordingChanged(false, uri)
            handler.post {
                if (gen != sessionGeneration || s == null || s.video == null) return@post   // QuickTake: nothing to re-arm
                if (direct) {
                    // The encoder surface is gone; rebuild the session with a fresh encoder.
                    closeSession(); createSession(s)
                } else {
                    recorder = try { VideoRecorder(ctx, s.video!!.recorder) } catch (t: Throwable) { cb.onMessage(t.message ?: tx("인코더 오류")); null }
                }
            }
        }
    }

    // ------------------------------------------------------------------ helpers

    private fun snapOrientation(o: Int): Int = if (o < 0) 0 else ((o + 45) / 90 * 90) % 360

    private fun jpegOrientation(lens: LensCaps, deviceOrientation: Int): Int {
        val d = if (lens.isFront) -deviceOrientation else deviceOrientation
        return (lens.sensorOrientation + d + 360) % 360
    }

    private fun exifOrientation(deg: Int): Int = when (deg) {
        90 -> ExifInterface.ORIENTATION_ROTATE_90
        180 -> ExifInterface.ORIENTATION_ROTATE_180
        270 -> ExifInterface.ORIENTATION_ROTATE_270
        else -> ExifInterface.ORIENTATION_NORMAL
    }

    /** Upright-preview coordinates -> normalised sensor coordinates. */
    private fun viewToSensor(u: Float, v: Float, lens: LensCaps): Pair<Float, Float> {
        val uu = if (lens.isFront) 1f - u else u   // undo the preview mirror
        return when (lens.sensorOrientation) {
            90 -> v to 1f - uu
            180 -> 1f - uu to 1f - v
            270 -> 1f - v to uu
            else -> uu to v
        }
    }

    companion object {
        private const val PREVIEW_MAX_EXPOSURE = 100_000_000L
        /** How long a mode must stay before its maker extension session opens (dials pass 야간 / 스마트 quickly). */
        const val EXT_SETTLE_MS = 300L

        /**
         * Last line of defence: the framework's extension session runs its start-up on its own thread and throws there
         * (e.g. "Surface was abandoned" when a session is torn down mid-start). Uncaught, that ends the whole app; the
         * session is unwanted by then anyway, so only that thread is let go. Everything else still crashes as before.
         */
        fun installExtensionCrashGuard() {
            if (guardInstalled) return
            guardInstalled = true
            val prev = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { t, e ->
                val ext = t.name.startsWith("CameraAdvancedExtensionSession") || t.name.startsWith("CameraExtensionSession")
                if (ext && (e is IllegalArgumentException || e is IllegalStateException)) {
                    android.util.Log.w("RealCam", "extension session thread ${t.name} ended: ${e.message}")
                } else prev?.uncaughtException(t, e)
            }
        }
        @Volatile private var guardInstalled = false
        private val EXIF_TAGS = listOf(
            ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_SUBSEC_TIME, ExifInterface.TAG_SUBSEC_TIME_ORIGINAL, ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
            ExifInterface.TAG_OFFSET_TIME, ExifInterface.TAG_OFFSET_TIME_ORIGINAL, ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
            ExifInterface.TAG_EXPOSURE_TIME, ExifInterface.TAG_F_NUMBER, ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
            ExifInterface.TAG_FOCAL_LENGTH, ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, ExifInterface.TAG_APERTURE_VALUE,
            ExifInterface.TAG_SHUTTER_SPEED_VALUE, ExifInterface.TAG_EXPOSURE_BIAS_VALUE, ExifInterface.TAG_EXPOSURE_PROGRAM,
            ExifInterface.TAG_WHITE_BALANCE, ExifInterface.TAG_FLASH, ExifInterface.TAG_METERING_MODE,
            ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_ORIENTATION,
            ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF, ExifInterface.TAG_GPS_LONGITUDE, ExifInterface.TAG_GPS_LONGITUDE_REF,
        )
    }
}

/** Pure geometry for centre crops (unit-tested). */
object CropMath {
    /** Largest w×h with w/h == [ratio] that fits inside [srcW]×[srcH]; returns the source if already within 1%. */
    fun fit(srcW: Int, srcH: Int, ratio: Float): Pair<Int, Int> {
        val cur = srcW.toFloat() / srcH
        if (kotlin.math.abs(cur - ratio) / ratio < 0.01f) return srcW to srcH
        return if (cur > ratio) {
            ((srcH * ratio).toInt() and 1.inv()) to srcH
        } else {
            srcW to ((srcW / ratio).toInt() and 1.inv())
        }
    }
}
