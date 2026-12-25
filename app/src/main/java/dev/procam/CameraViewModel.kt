package dev.procam

import dev.procam.ui.tone
import android.app.Application
import android.content.ContentUris
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.media.MediaFormat
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.procam.camera.*
import dev.procam.filter.FilterCategory
import dev.procam.filter.FilterParams
import dev.procam.filter.FilterPreset
import dev.procam.filter.FilterPresets
import dev.procam.filter.PresetCodec
import dev.procam.filter.UserPreset
import dev.procam.gl.Histogram
import dev.procam.gl.Overlays
import dev.procam.gl.PreviewRenderer
import dev.procam.media.VideoRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

data class ZoomStop(val label: String, val lensId: String, val zoom: Float, val relative: Float)

/** A field of view the lens picker offers: [relative] zoom (1 = main lens), its 35 mm equivalent and kind. */
data class FocalStop(val relative: Float, val label: String, val name: String, val mm: Int, val optical: Boolean)

/** One-time sheet over the camera: the how-to guide on a fresh install, the change list after an update. */
enum class IntroKind { GUIDE, WHATS_NEW }

/** Live state of the look editor: [draft] is rendered in the viewfinder while it is open. */
data class EditorState(val draft: FilterParams, val editingId: String?, val baseName: String)

class CameraViewModel @JvmOverloads constructor(
    app: Application,
    /** Behind [LockCameraActivity]: only this session's shots, no RealConnect, no intro sheets. */
    val lockMode: Boolean = false,
) : AndroidViewModel(app) {
    private val prefs = Prefs(app)
    private val main = Handler(Looper.getMainLooper())

    // ---------------- observable UI state
    var lenses by mutableStateOf<List<LensCaps>>(emptyList()); private set
    /** Why the last lens scan found nothing (empty when it worked). */
    var lensErrors by mutableStateOf<List<String>>(emptyList()); private set
    var lens by mutableStateOf<LensCaps?>(null); private set
    var mode by mutableStateOf(prefs.mode.let { m ->
        // RealCam 심플 shows only night · photo · video: start on photo if the saved mode is not one of them
        val expert = prefs.loadAssist().expertModes && prefs.skin != dev.procam.ui.Skin.SIMPLE
        val lab0 = prefs.loadLab()
        if (prefs.skin == dev.procam.ui.Skin.SIMPLE && m !in listOf(CaptureMode.NIGHT, CaptureMode.PHOTO, CaptureMode.VIDEO, CaptureMode.SNAP) ||
            m == CaptureMode.SLR && !(expert && prefs.skin.slrOk(lab0)) || m == CaptureMode.SNAP && !prefs.skin.snapOk(lab0))
            (if (expert) CaptureMode.AUTO else CaptureMode.PHOTO) else m
    }); private set
    var manual by mutableStateOf(ManualSettings()); private set
    var photo by mutableStateOf(prefs.loadPhoto()); private set
    /** 사진 꾸미기 (워터마크 · 스트랩 · 프레임). */
    var mark by mutableStateOf(prefs.loadMark()); private set
    var video by mutableStateOf(prefs.loadVideo()); private set
    var assist by mutableStateOf(prefs.loadAssist()); private set
    /** 실험실 (all off by default). */
    var lab by mutableStateOf(prefs.loadLab()); private set
    var tweaks by mutableStateOf(prefs.loadTweaks()); private set

    var filterId by mutableStateOf(prefs.filterId); private set
    var filterIntensity by mutableFloatStateOf(prefs.filterIntensity); private set
    var userPresets by mutableStateOf(prefs.loadUserPresets()); private set
    var customParams by mutableStateOf(prefs.loadCustom()); private set
    var editor by mutableStateOf<EditorState?>(null); private set

    var liveInfo by mutableStateOf(LiveInfo()); internal set   // internal: UI tests fake a dark scene
    var histogram by mutableStateOf<Histogram?>(null); private set
    var activeSpec by mutableStateOf<SessionSpec?>(null); internal set
    var recording by mutableStateOf(false); private set
    var recordStart by mutableLongStateOf(0L); private set
    var recordPaused by mutableStateOf(false); private set
    private var pausedMs = 0L
    private var pausedAt = 0L
    /** Length of the clip so far (paused time not counted). */
    fun recordedMs(now: Long): Long = ((if (pausedAt != 0L) pausedAt else now) - recordStart - pausedMs).coerceAtLeast(0L)
    fun togglePause() { if (recording) engine.setRecordingPaused(!recordPaused) }
    var audioLevel by mutableFloatStateOf(0f); private set
    var lastThumb by mutableStateOf<Bitmap?>(null); private set
    var lastUri by mutableStateOf<Uri?>(null); private set
    /** RealCam's own photo viewer (설정 › 저장 › 사진 열기) is open over the camera. */
    var viewerOpen by mutableStateOf(false)
    /** The newest photo / video in DCIM/RealCam for the gallery button: at start (nothing shot yet) and after a delete. */
    fun refreshLatest() {
        if (lockMode) { refreshLockShots(); return }
        viewModelScope.launch {
            val item = withContext(Dispatchers.IO) { try { dev.procam.media.RealCamMedia.latest(getApplication()) } catch (_: Throwable) { null } }
            if (item == null) { lastUri = null; lastThumb = null }
            else if (item.uri != lastUri) { lastUri = item.uri; loadThumb(item.uri) }
        }
    }
    /** Lock mode: what was taken since the camera was opened over the lock screen, oldest first. Nothing else is ever listed there. */
    var lockShots by mutableStateOf<List<Uri>>(emptyList()); private set
    private var lockOpen = false
    private var lockSession = 0
    private fun addLockShot(uri: Uri) { if (lockMode && lockOpen && uri !in lockShots) lockShots = lockShots + uri }
    /** After a delete: the newest shot of this session that is still there. */
    private fun refreshLockShots() {
        val session = lockSession
        viewModelScope.launch {
            val left = withContext(Dispatchers.IO) { dev.procam.media.RealCamMedia.items(getApplication(), lockShots) }
            if (session != lockSession) return@launch
            val uris = left.map { it.uri }
            lockShots = lockShots.filter { it in uris }
            val last = lockShots.lastOrNull()
            if (last == null) { lastUri = null; lastThumb = null } else if (last != lastUri) { lastUri = last; loadThumb(last) }
        }
    }
    /** The lock-screen camera left the screen: forget its shots (the files stay). */
    fun endLockSession() {
        if (!lockMode) return
        lockOpen = false; lockSession++
        lockShots = emptyList(); lastUri = null; lastThumb = null; viewerOpen = false
    }
    /** Another part of the app wants the settings opened (the lock-screen camera, after the unlock). */
    var settingsAsked by mutableStateOf(false)
    /** 잠금 화면에서 쓰기. */
    var lockCamera by mutableStateOf(LockCamera.enabled(app)); private set
    fun updateLockCamera(on: Boolean) { LockCamera.setEnabled(getApplication(), on); lockCamera = LockCamera.enabled(getApplication()); prefs.lockAsked = true }
    /** The one question "잠금 화면에서 바로 찍기를 켤까요?" is open. */
    var lockOffer by mutableStateOf(false); private set
    /** Asks once in the life of the installation, and never while the switch is on. */
    fun offerLockCamera() { if (!lockMode && !lockCamera && !prefs.lockAsked) lockOffer = true }
    fun answerLockOffer(on: Boolean) {
        lockOffer = false
        prefs.lockAsked = true
        if (!on) return
        updateLockCamera(true)
        toast(tx("켰습니다. 이제 잠금 화면에서 열면 바로 찍을 수 있어요"), 3500)
    }
    /** The setup showed the switch: that was the question. */
    fun lockQuestionSeen() { prefs.lockAsked = true }
    /** VIDEO_CAMERA: the video mode, unless a video mode is already chosen. */
    fun toVideoMode() { if (!mode.isVideo) changeMode(CaptureMode.VIDEO) }
    var message by mutableStateOf<String?>(null); private set
    var countdown by mutableIntStateOf(0); private set
    var shutterTick by mutableIntStateOf(0); private set
    var focusLocked by mutableStateOf(false); private set
    var processing by mutableIntStateOf(0); private set
    var deviceOrientation by mutableIntStateOf(0)
    /** The camera is restarting for another lens / size: the viewfinder shows a short veil instead of a stretched frame. */
    var switching by mutableStateOf(false); private set
    private val endSwitchLater = Runnable { switching = false }
    private fun beginSwitch() { switching = true; main.removeCallbacks(endSwitchLater); main.postDelayed(endSwitchLater, 1500) }
    private fun endSwitch() { main.removeCallbacks(endSwitchLater); main.postDelayed(endSwitchLater, 70) }

    // 가상 조리개 state: declared above init, which already pushes it to the renderer.
    private var maskerMade = false
    private var maskerInst: SubjectMasker? = null
    private val masker: SubjectMasker?
        get() {
            if (!maskerMade) { maskerMade = true; maskerInst = try { SubjectMasker(getApplication()) } catch (_: Throwable) { null } }
            return maskerInst
        }
    /** Whether the on-device segmentation model is there (IDLE = not asked yet). */
    var vaState by mutableStateOf(VaState.IDLE); private set
    /** f-number for Av · M · 프로 on a fixed lens (0 = off; Av always has one). */
    var virtualF by mutableStateOf(prefs.virtualF); private set
    /** The 사진 mode's own toggle (0 = off) — kept for old settings; 1.0.0 offers the virtual aperture in the 전문 set only. */
    var virtualFPhoto by mutableStateOf(prefs.virtualFPhoto); private set
    /** M's own toggle (0 = off). */
    var virtualFManual by mutableStateOf(prefs.virtualFManual); private set
    /** 화면 방향 (설정 › 디자인). */
    var screenOrient by mutableStateOf(prefs.screenOrient); private set
    fun updateScreenOrient(o: ScreenOrient) { screenOrient = o; prefs.screenOrient = o }
    private val skinLand = androidx.compose.runtime.mutableStateMapOf<dev.procam.ui.Skin, Boolean>()
    fun skinLandscape(s: dev.procam.ui.Skin): Boolean = skinLand.getOrPut(s) { prefs.skinLandscape(s) }
    fun setSkinLandscape(s: dev.procam.ui.Skin, land: Boolean) { skinLand[s] = land; prefs.setSkinLandscape(s, land) }
    /** The direction in force: AUTO, PORTRAIT or LANDSCAPE ("테마를 따라감" resolved for the current theme). */
    val orientLock: ScreenOrient get() = when (screenOrient) {
        ScreenOrient.THEME -> if (skinLandscape(dev.procam.ui.Themes.skin)) ScreenOrient.LANDSCAPE else ScreenOrient.PORTRAIT
        else -> screenOrient
    }

    /** 프로 동영상 (전문 set): P / Av / Tv / M. */
    var videoProgram by mutableStateOf(prefs.videoProgram); private set
    /** SLR mode (camera themes, 전문 set): P / Av / Tv / M. */
    var slrProgram by mutableStateOf(prefs.slrProgram); private set
    /** SLR / 스냅샷: the shutter is held, so the live picture is shown instead of the info screen. */
    var peeking by mutableStateOf(false); private set
    fun setPeek(on: Boolean) { peeking = on }
    /** SLR / 스냅샷 opened for the first time: the how-to card (null = none). */
    var holdTutorial by mutableStateOf<CaptureMode?>(null); private set
    fun dismissHoldTutorial() { holdTutorial?.let { prefs.setHoldTutorialSeen(it) }; holdTutorial = null }
    fun showHoldTutorial() { if (mode.holdView) holdTutorial = mode }
    /** False while the preview finds no subject (then nothing is blurred). */
    var vaSubject by mutableStateOf(true); private set

    val renderer: PreviewRenderer = PreviewRenderer(object : PreviewRenderer.Callback {
        override fun onSurfaceTextureReady(st: SurfaceTexture) = engine.setSurfaceTexture(st).let { }
        override fun onHistogram(h: Histogram) { main.post { histogram = h; meterStep() } }
        override fun onScanFrame(lum: ByteArray, w: Int, h: Int) { qrScanner.submit(lum, w, h) { renderer.scanBusy.set(false) } }
        override fun onSegFrame(bmp: Bitmap) {
            val m = masker
            if (m == null) { renderer.segBusy.set(false); return }
            m.maskAsync(bmp) { mask ->
                renderer.setMask(mask)
                bmp.recycle()
                main.post { vaSubject = mask != null }
                renderer.segBusy.set(false)
            }
        }
        override fun onRemoteFrame(bmp: Bitmap) { remote.onFrame(bmp) }
    })

    // ---------------- RealConnect (camera side)
    /** Whether viewers on the local network may connect (only while RealCam is in front). */
    var remoteEnabled by mutableStateOf(prefs.remoteEnabled); private set
    var remoteCode by mutableStateOf(prefs.remoteCode); private set
    /** Name of the connected viewer, null = none. */
    var remoteViewer by mutableStateOf<String?>(null); private set
    var remotePort by mutableIntStateOf(0); private set
    private val remoteServer = dev.procam.remote.RemoteServer(app, object : dev.procam.remote.RemoteServer.Listener {
        override fun onViewer(name: String?) {
            main.post {
                val was = remoteViewer
                remoteViewer = name
                if (name != null && was == null) toast(txf("RealConnect 연결됨 · {0}", name))
                if (name == null && was != null) toast(tx("RealConnect 연결 끊김"))
                if (name == null) remoteViewerVersion = null
            }
            remote.viewerChanged(name != null)
        }
        override fun onCommand(cmd: org.json.JSONObject) { remote.onCommand(cmd) }
        override fun onViewerVersion(name: String, version: String, compatible: Boolean) {
            main.post {
                remoteViewerVersion = version
                remoteVersionNote(name, version)?.let { toast(it, 6000) }
            }
        }
    })
    /** RealConnect viewer's RealCam version ("" = 1.0.4 or older). */
    var remoteViewerVersion by mutableStateOf<String?>(null); private set
    /** "Update the older one" when the connected viewer runs another RealCam version, else null. */
    fun remoteVersionNote(name: String, version: String): String? {
        val mine = UpdateCheck.current
        return when {
            mine.isBlank() -> null
            dev.procam.remote.RemoteProto.olderApp(version, mine) ->
                txf("{0}의 RawEye({1})이 이 휴대폰({2})보다 이전 버전입니다. 그 기기에서 설정 › 정보 › 업데이트로 최신 버전을 받으세요.",
                    name, version.ifBlank { tx("1.0.4 이하") }, mine)
            dev.procam.remote.RemoteProto.olderApp(mine, version) ->
                txf("이 휴대폰의 RawEye({0})이 {1}({2})보다 이전 버전입니다. 설정 › 정보 › 업데이트에서 최신 버전을 받으세요.", mine, name, version)
            else -> null
        }
    }
    val remote: dev.procam.remote.RemoteHost by lazy { dev.procam.remote.RemoteHost(this, remoteServer) }

    fun updateRemoteEnabled(on: Boolean) {
        remoteEnabled = on; prefs.remoteEnabled = on
        syncRemote()
    }
    fun newRemoteCode() {
        val c = dev.procam.remote.RemoteProto.newCode()
        remoteCode = c; prefs.remoteCode = c
        remoteServer.changeCode(c)
    }
    fun disconnectRemoteViewer() = remoteServer.disconnectViewer()
    /** Pairing link for the QR code (null while the server is not running). */
    fun remoteLink(): dev.procam.remote.RemoteProto.Link? {
        if (!remoteServer.running) return null
        val hosts = dev.procam.remote.RemoteServer.localAddresses()
        if (hosts.isEmpty()) return null
        return dev.procam.remote.RemoteProto.Link(hosts, remoteServer.port, remoteCode, android.os.Build.MODEL ?: "RawEye")
    }
    private fun syncRemote() {
        if (remoteEnabled && resumed && !lockMode) { remote.start(remoteCode); remotePort = remoteServer.port } else { remote.stop(); remotePort = 0 }
    }

    private val engine: CameraEngine = CameraEngine(app, renderer, object : CameraEngine.Callbacks {
        override fun onMessage(msg: String) { main.post { toast(msg) } }
        override fun onLiveInfo(info: LiveInfo) { main.post { liveInfo = info; pushBokeh() } }
        override fun onSessionReady(spec: SessionSpec) { main.post { activeSpec = spec } }
        override fun onShutter() { main.post { shutterTick++; onFilmShot() } }
        override fun onPhotoSaved(uri: Uri?, thumb: Bitmap?) {
            main.post {
                if (lockMode && !lockOpen) return@post   // saved after the session ended: not shown any more
                if (uri != null) { lastUri = movedTo[uri] ?: uri; addLockShot(movedTo[uri] ?: uri) }
                if (uri != null && remoteServer.hasViewer) remote.onShotSaved(uri)
                // RAW-only shots come without a decoded preview: ask the media store for one.
                if (thumb != null) lastThumb = thumb else if (uri != null) loadThumb(uri)
            }
        }
        override fun onRecordingChanged(recording: Boolean, uri: Uri?) {
            main.post {
                this@CameraViewModel.recording = recording
                if (recording) soundTrigger.stop()
                refreshStorage()
                if (recording) { recordStart = System.currentTimeMillis(); pausedMs = 0L; pausedAt = 0L }
                recordPaused = false
                if (!recording) quickLocked = false
                if (!recording && uri != null && !(lockMode && !lockOpen)) { loadThumb(uri); lastUri = movedTo[uri] ?: uri; addLockShot(movedTo[uri] ?: uri) }
            }
        }
        override fun onRecordingPaused(paused: Boolean) {
            main.post {
                if (paused && pausedAt == 0L) pausedAt = System.currentTimeMillis()
                if (!paused && pausedAt != 0L) { pausedMs += System.currentTimeMillis() - pausedAt; pausedAt = 0L }
                recordPaused = paused
            }
        }
        override fun onFocusLocked(locked: Boolean) { main.post { focusLocked = locked } }
        override fun onProcessing(count: Int) { main.post { processing = count } }
        override fun onCaptureProgress(done: Int, total: Int, plan: NightPlan?) {
            main.post { nightProgress = if (total == 0 || plan == null) null else NightProgress(done, total, plan) }
        }
        override fun onPreviewStarted(spec: SessionSpec) { main.post { lastGoodLensId = spec.lens.id; failedLensIds.remove(spec.lens.id); endSwitch() } }
        override fun onLensFailed(spec: SessionSpec) { main.post { recoverFrom(spec) } }
        override fun onExtensionFailed(spec: SessionSpec) {
            main.post { extFailedIds += spec.lens.id; configuredSpec = null; reconfigure() }
        }
    })

    /** External microphones plugged in right now (best first), and the one recordings will use (null = built-in). */
    var externalMics by mutableStateOf<List<android.media.AudioDeviceInfo>>(emptyList()); private set
    var recordingMic by mutableStateOf<android.media.AudioDeviceInfo?>(null); private set
    private val micWatcher = dev.procam.media.MicWatcher(app) { list ->
        val before = externalMics.map { it.id }.toSet()
        externalMics = list
        pickMic()
        val added = list.firstOrNull { it.id !in before }
        if (added != null && initDone) {
            val use = recordingMic?.id == added.id
            toast(txf("외부 마이크 연결됨: {0}", dev.procam.media.MicWatcher.describe(added)) + if (use) tx(" · 녹음에 사용") else "")
        }
    }
    private var initDone = false

    private fun pickMic() {
        val pref = video.externalMic
        val m = when (pref) {
            ExternalMic.OFF -> null
            ExternalMic.AUTO -> externalMics.firstOrNull { !dev.procam.media.MicWatcher.isBluetooth(it.type) }
            ExternalMic.AUTO_BT -> externalMics.firstOrNull()
        }
        recordingMic = m
        engine.setPreferredMic(m)
    }

    // ---------------- night mode
    data class NightProgress(val done: Int, val total: Int, val plan: NightPlan)
    /** Set while a night burst is being exposed (the UI shows a countdown ring). */
    var nightProgress by mutableStateOf<NightProgress?>(null); private set
    /** Gyroscope says the phone rests on something (tripod / table): night frames may be much longer. */
    var onTripod by mutableStateOf(false); private set
    private var gyroAvg = 1f
    /** Quicker-moving gyro average for 🧪 흔들림이 멈추면 촬영 (rad/s). */
    private var gyroFast = 1f
    private var stillSince = 0L
    private val sensors = app.getSystemService(android.hardware.SensorManager::class.java)
    private val gyroListener = object : android.hardware.SensorEventListener {
        override fun onSensorChanged(e: android.hardware.SensorEvent) {
            val w = kotlin.math.sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2])
            gyroAvg = gyroAvg * 0.9f + w * 0.1f
            gyroFast = gyroFast * 0.6f + w * 0.4f
            val now = android.os.SystemClock.elapsedRealtime()
            if (!NightMath.isTripod(gyroAvg)) stillSince = now
            val t = now - stillSince > 1000
            if (t != onTripod) onTripod = t
        }
        override fun onAccuracyChanged(s: android.hardware.Sensor?, a: Int) {}
    }

    /** Mean preview brightness (0..1) from the live histogram. */
    private val previewLuma: Float get() = histogram?.let { NightMath.meanLuma(it.luma) } ?: 0.3f

    /** What the next night shot will do, for the "약 3초" hint. */
    fun nightPlanPreview(): NightPlan? {
        val l = lens ?: return null
        val li = liveInfo
        if (li.iso <= 0 || li.exposureNs <= 0) return null
        val isoR = l.isoRange ?: android.util.Range(50, 3200)
        val expR = l.exposureRange ?: android.util.Range(100_000L, 1_000_000_000L)
        return NightMath.plan(li.iso, li.exposureNs, previewLuma, isoR.lower, isoR.upper, expR.lower, expR.upper, onTripod, photo.nightBright)
    }

    /** Photo mode in a dark scene: suggest night mode (like Pixel's Night Sight chip). */
    val suggestNight: Boolean get() = mode.isAutoPhoto && !recording && liveInfo.iso >= 1600 && liveInfo.exposureNs >= 30_000_000L

    private var lastGoodLensId: String? = null
    private val failedLensIds = HashSet<String>()

    /** A lens would not start (open error, refused session, frozen preview): go back to one that worked. */
    private fun recoverFrom(spec: SessionSpec) {
        val bad = spec.lens
        if (!resumed || bad.id != lens?.id) return
        failedLensIds += bad.id
        val rel = currentRelativeZoom
        val back = listOfNotNull(lastGoodLensId, "0").mapNotNull { id -> lenses.firstOrNull { it.id == id } }
            .firstOrNull { it.id != bad.id && it.id !in failedLensIds }
            ?: lenses.firstOrNull { !it.isFront && !it.isPhysical && it.id !in failedLensIds }
        if (back == null) { toast(tx("카메라 미리보기를 시작하지 못했습니다 – 앱을 다시 열어 보세요")); return }
        toast(txf("{0} 렌즈를 열지 못해 {1}로 돌아갑니다", bad.shortName, back.shortName))
        val z = (rel / back.relZoom).coerceIn(back.zoomRange.lower, back.zoomRange.upper)
        selectLens(back.id, z)
    }

    private var resumed = false
    private var configuredSpec: SessionSpec? = null
    private var timerJob: Job? = null
    private var toastJob: Job? = null

    // ---- state used by init (declared first: property initialisers run in order)
    /** Extra save folder (USB / SD / cloud app picked with the system folder picker). */
    var saveTarget by mutableStateOf(prefs.saveTarget); private set
    var saveFolder by mutableStateOf(prefs.saveFolder?.let { Uri.parse(it) }); private set
    var saveFolderName by mutableStateOf<String?>(null); private set
    /** Phone copies moved to the save folder ("folder only"): where the gallery button should point instead. */
    private val movedTo = HashMap<Uri, Uri>()
    var tapAdjustTick by mutableIntStateOf(0); private set
    var tapAdjustVisible by mutableStateOf(false); private set
    /** Extra shadow lift/crush from the tap slider (-1..1), layered on top of the current look. */
    var tapShadows by mutableFloatStateOf(0f); private set
    private var tapHideJob: kotlinx.coroutines.Job? = null
    /** QuickTake was slid to the lock: it keeps recording after the finger lifts, the shutter stops it. */
    var quickLocked by mutableStateOf(false); private set
    /** White full-brightness screen used as the front camera's flash. */
    var screenFlash by mutableStateOf(false); private set
    /** The QR code in view (cleared a few seconds after it leaves the frame). */
    var qr by mutableStateOf<dev.procam.media.QrText.Info?>(null); private set
    private var qrClearJob: Job? = null
    private var qrDismissed: String? = null
    private val locationTracker = dev.procam.media.LocationTracker(app) { l -> engine.location = l; hasFix = l != null }
    var hasFix by mutableStateOf(false); private set
    private val qrScanner: dev.procam.media.QrScanner = dev.procam.media.QrScanner { text ->
        main.post {
            if (!renderer.scanEnabled) return@post
            if (text != qrDismissed) qr = dev.procam.media.QrText.describe(text)
            qrClearJob?.cancel()
            qrClearJob = viewModelScope.launch { delay(3500); qr = null; qrDismissed = null }
        }
    }

    // ---------------- 전문가 녹화: LUT · 오디오 미터 · 타임코드 · 상태 띠 (state read by init: keep above it)
    private val lutStore = dev.procam.filter.LutStore(app)
    var luts by mutableStateOf(lutStore.list()); private set
    val lutName: String? get() = luts.firstOrNull { it.id == assist.lut }?.name
    /** The LUT is part of the clip (not only of the picture on screen). */
    val lutBaked: Boolean get() = assist.lut.isNotEmpty() && assist.lutInVideo && activeSpec?.video?.direct != true
    private var lutLoaded = ""
    private fun pushLut() {
        val id = assist.lut
        if (id == lutLoaded) return
        lutLoaded = id
        viewModelScope.launch {
            val l = withContext(Dispatchers.IO) { lutStore.load(id) }
            if (lutLoaded == id) renderer.setLut(l)
        }
    }
    /** Bring in a .cube file (system file picker); it becomes the LUT in use. */
    fun importLut(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val cr = getApplication<Application>().contentResolver
                    val file = cr.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
                    val lut = cr.openInputStream(uri)!!.use { dev.procam.filter.Lut.parseCube(it.reader(Charsets.UTF_8), file?.substringBeforeLast('.') ?: "LUT") }
                    lutStore.add(lut) to lut.name
                }
            }
            res.onSuccess { (id, name) -> luts = lutStore.list(); updateAssist(assist.copy(lut = id)); toast(txf("LUT 「{0}」을 불러왔습니다", name)) }
                .onFailure { toast(txf("LUT를 불러오지 못했습니다: {0}", (it as? IllegalArgumentException)?.message ?: tx("파일을 읽을 수 없습니다")), 4000) }
        }
    }
    fun deleteLut(id: String) {
        if (recording && lutBaked && id == assist.lut) return
        if (assist.lut == id) updateAssist(assist.copy(lut = "", lutInVideo = false))
        lutStore.delete(id); luts = lutStore.list()
    }

    private val meter = dev.procam.media.AudioMeter()
    /** Left / right peak of the microphone (0..1), and the held peaks. */
    var audioPeaks by mutableStateOf(0f to 0f); private set
    var audioHold by mutableStateOf(0f to 0f); private set
    private var holdAt = longArrayOf(0L, 0L)
    private fun wantsMeter() = resumed && assist.audioMeter && mode.isVideo && !recording && recordsSound
    /** The next clip has sound (slow motion and time-lapse have none). */
    val recordsSound: Boolean get() = video.audio != AudioInput.OFF && !altSpeed
    /** The clip in use really is slow motion or a time-lapse (a lens without fast frames records a slow-motion choice normally). */
    val altSpeed: Boolean get() = activeSpec?.video?.recorder?.let { it.lapse || it.stretch != 1f } ?: (video.speed != VideoSpeed.NORMAL)
    private fun syncMeter() { if (wantsMeter()) { meter.gainDb = video.audioGainDb; meter.start(getApplication(), video.audio, recordingMic) } else if (meter.running) meter.stop() }
    private fun meterTick() {
        val p = if (recording) engine.audioPeaks else if (meter.running) meter.peakL to meter.peakR else 0f to 0f
        if (p == audioPeaks && p == audioHold) return
        val now = android.os.SystemClock.uptimeMillis()
        fun hold(i: Int, v: Float, old: Float) = if (v >= old || now - holdAt[i] > 1500) { holdAt[i] = now; v } else old
        audioPeaks = p
        audioHold = hold(0, p.first, audioHold.first) to hold(1, p.second, audioHold.second)
    }
    /** 녹음 음량: also while a clip is being recorded. */
    fun setAudioGain(db: Int) {
        val g = db.coerceIn(AudioMath.MIN_DB, AudioMath.MAX_DB)
        video = video.copy(audioGainDb = g); prefs.saveVideo(video)
        engine.gainDb = g; meter.gainDb = g
    }

    /** 타임코드 '녹화 누적' so far. */
    var timecodeRunMs by mutableLongStateOf(prefs.timecodeRunMs); private set
    fun resetTimecodeRun() { if (!recording) { timecodeRunMs = 0L; prefs.timecodeRunMs = 0L } }
    /** Frame rate the clip plays at. */
    val playFps: Int get() = activeSpec?.video?.recorder?.playFps ?: video.fps
    /** Length of the clip being recorded (slow motion longer, time-lapse shorter than the time spent). */
    fun clipMs(now: Long): Long {
        val real = recordedMs(now)
        val r = activeSpec?.video?.recorder ?: return real
        return when { r.lapse -> LapseMath.clipMs(real, r.lapseSec, r.playFps); r.stretch != 1f -> (real * r.stretch).toLong(); else -> real }
    }
    fun timecodeText(now: Long): String {
        val run = if (recording) clipMs(now) else 0L
        val start = when {
            assist.timecode == TimecodeMode.RUN -> timecodeRunMs
            recording -> Timecode.msOfDay(recordStart)
            else -> Timecode.msOfDay(now)
        }
        return Timecode.text(Timecode.frames(start + run, playFps), playFps)
    }

    class BatteryState(val percent: Int, val charging: Boolean, val celsius: Float)
    var battery by mutableStateOf<BatteryState?>(null); private set
    private fun readBattery() {
        val i = try { getApplication<Application>().registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED)) } catch (_: Throwable) { null } ?: return
        val scale = i.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        battery = BatteryState(i.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, 0) * 100 / scale,
            i.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) != 0, i.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, 0) / 10f)
    }

    init {
        engine.mark = mark
        engine.gainDb = video.audioGainDb
        engine.timecodeFor = { fps ->
            when (assist.timecode) {
                TimecodeMode.OFF -> null
                TimecodeMode.CLOCK -> Timecode.frames(Timecode.msOfDay(), fps) to fps
                TimecodeMode.RUN -> Timecode.frames(timecodeRunMs, fps) to fps
            }
        }
        engine.onClipLength = { ms -> main.post { if (assist.timecode == TimecodeMode.RUN) { timecodeRunMs += ms; prefs.timecodeRunMs = timecodeRunMs } } }
        engine.exifArtist = photo.artist; engine.exifCopyright = photo.copyright
        // 엑스퍼트: digital zoom in photo modes shows a frame on the lens's own view (the engine keeps the preview wide)
        viewModelScope.launch { androidx.compose.runtime.snapshotFlow { frameLimit }.collect { engine.setFrameZoom(it) } }
        engine.toneFor = { if (assist.skinSound) dev.procam.ui.Themes.skin.tone else dev.procam.camera.ShutterTone.SYSTEM }
        prefs.applyTheme()
        applySaveTarget()
        refreshLatest()
        hookFolderSink()
        engine.updateTweaks(effTweaks, assist.shutterSound)
        renderer.start()
        reloadLenses()
        pushFilter()
        pushOverlays()
        viewModelScope.launch {
            var tick = 0
            while (true) {
                delay(100)
                tick++
                if (recording) audioLevel = engine.audioLevel
                if (assist.audioMeter && mode.isVideo) meterTick()
                if (assist.statusStrip && mode.isVideo && (tick % 50 == 0 || battery == null)) { readBattery(); if (!recording) refreshStorage() }
                if (tick % 5 == 0) syncMeter()
                // 남은 저장 공간: every 5 s while recording (stop cleanly before the storage is full), else every 30 s
                if (tick % (if (recording) 50 else 300) == 0) checkStorage()
                if (tick % 5 == 0) syncSoundTrigger()
            }
        }
        micWatcher.start()
        initDone = true
        sensors?.getDefaultSensor(android.hardware.Sensor.TYPE_GYROSCOPE)?.let {
            sensors.registerListener(gyroListener, it, android.hardware.SensorManager.SENSOR_DELAY_UI)
        }
    }

    /** Copy results go to the camera in front (the lock-screen camera has a view model of its own). */
    private fun hookFolderSink() {
        dev.procam.media.FolderSink.listener = { phone, copied, err ->
            main.post {
                if (copied != null && saveTarget == dev.procam.media.SaveTarget.FOLDER) {
                    movedTo[phone] = copied
                    if (lastUri == phone) lastUri = copied
                    if (phone in lockShots) lockShots = lockShots.map { if (it == phone) copied else it }
                }
                if (err != null) toast(txf("선택한 폴더에 저장하지 못했습니다 ({0}) – 휴대폰에 보관했습니다", err))
            }
        }
    }

    fun reloadLenses() {
        var list = LensCatalog.load(getApplication(), assist.probeHiddenLenses, assist.usePhysicalLenses)
        // Fall back to the plain OS list if the extra probing (hidden ids / physical lenses) broke the scan.
        if (list.isEmpty() && (assist.probeHiddenLenses || assist.usePhysicalLenses)) {
            list = LensCatalog.load(getApplication(), probeHidden = false, physical = false)
        }
        lensErrors = if (list.isEmpty()) LensCatalog.lastErrors.ifEmpty { listOf(tx("알 수 없는 이유")) } else emptyList()
        lenses = list
        lens = list.firstOrNull { it.id == prefs.lensId } ?: list.firstOrNull { it.id == "0" } ?: list.firstOrNull()
    }

    // ---------------- lifecycle
    fun onResume() {
        resumed = true
        lockOpen = lockMode
        hookFolderSink()
        // counters the lock-screen camera may have moved on meanwhile
        filmShots = prefs.filmShots; filmWound = prefs.filmWound; timecodeRunMs = prefs.timecodeRunMs
        // The camera service can be unavailable right after install / permission grant: scan again.
        if (lenses.isEmpty() || lens == null) reloadLenses()
        if (photo.location) locationTracker.start()
        applySaveTarget()
        configuredSpec = null
        reconfigure()
        syncRemote()
        refreshStorage()
        if (freeBytes in 0 until dev.procam.media.StorageInfo.LOW_BYTES)
            toast(txf("저장 공간이 {0}밖에 남지 않았습니다", dev.procam.media.StorageInfo.sizeText(freeBytes)), 4000)
        try { power?.addThermalStatusListener(thermalListener) } catch (_: Throwable) {}
        syncSoundTrigger()
    }

    fun onPause() {
        resumed = false
        meter.stop(); cancelMove()
        try { power?.removeThermalStatusListener(thermalListener) } catch (_: Throwable) {}
        soundTrigger.stop()
        steadyJob?.cancel(); steadyJob = null; waitingSteady = false
        syncRemote()
        locationTracker.stop()
        timerJob?.cancel(); countdown = 0
        stopInterval()
        stopBurst(); halfRelease(false)
        engine.close()
        configuredSpec = null
        activeSpec = null
    }

    override fun onCleared() {
        meter.stop()
        soundTrigger.stop()
        remote.release()
        maskerInst?.close()
        qrScanner.release()
        locationTracker.stop()
        micWatcher.stop()
        sensors?.unregisterListener(gyroListener)
        engine.release()
        renderer.release()
    }

    // ---------------- configuration
    private fun reconfigure() {
        if (!resumed) return
        val spec = buildSpec()
        // 셔터 각도 follows the frame rate
        manual = withAngle(manual, spec?.video?.fps)
        engine.updateSettings(manual, effPhoto, effVideo)
        if (spec == null) return
        if (spec != configuredSpec) {
            // Only a restart that changes what is on screen gets the veil (not e.g. a JPEG quality change).
            val prev = configuredSpec
            if (prev == null || prev.lens.id != spec.lens.id || prev.previewSize != spec.previewSize || prev.mode.isVideo != spec.mode.isVideo ||
                prev.cropRatio != spec.cropRatio || (prev.extension == null) != (spec.extension == null)) beginSwitch()
            configuredSpec = spec
            engine.configure(spec)
        }
        pushOverlays()
    }

    /** Lenses whose vendor extension session failed to open this run (fall back to our own processing). */
    private val extFailedIds = HashSet<String>()

    /** The maker's extension "AI 최대" would use right now (null = our own / ISP processing). */
    fun extensionFor(l: LensCaps, m: CaptureMode = mode): ExtCaps? {
        val photo = photoFor(m)
        val tweaks = tweaksFor(m)
        if (photo.processing != Processing.AI_MAX || l.id in extFailedIds || l.isPhysical) return null
        return when (m) {
            CaptureMode.AUTO_AI, CaptureMode.AUTO, CaptureMode.PHOTO -> if (photo.format == PhotoFormat.JPEG && !photo.hiRes && tweaks.bracket == Bracket.OFF) l.photoExtension else null
            CaptureMode.NIGHT -> l.nightExtension
            else -> null
        }
    }

    /** A spec whose photos go through the maker's extension: JPEG of the chosen aspect (centre-cropped if needed). */
    private fun extensionSpec(l: LensCaps, e: ExtCaps): SessionSpec {
        fun r(sz: Size) = sz.width.toFloat() / sz.height
        val want = photo.aspect.ratio
        val jpeg = e.jpegSizes.filter { abs(r(it) - want) / want < 0.02f }.maxByOrNull { it.width.toLong() * it.height }
            ?: e.jpegSizes.filter { abs(r(it) - 4f / 3f) < 0.03f }.maxByOrNull { it.width.toLong() * it.height }
            ?: e.jpegSizes.maxBy { it.width.toLong() * it.height }
        val jr = r(jpeg)
        val prev = e.previewSizes.filter { abs(r(it) - jr) / jr < 0.03f && it.width <= 1920 }.maxByOrNull { it.width.toLong() * it.height }
            ?: e.previewSizes.filter { it.width <= 1920 }.maxByOrNull { it.width.toLong() * it.height }
            ?: e.previewSizes.minBy { it.width.toLong() * it.height }
        val crop = want.takeIf { abs(jr - it) / it > 0.02f }
        return SessionSpec(l, mode, prev, jpeg, null, false, null, null, crop, extension = e.ext)
    }

    val aiExtensionActive: Boolean get() = activeSpec?.extension != null

    internal fun buildSpec(): SessionSpec? {
        val l = lens ?: return null
        extensionFor(l)?.let { return extensionSpec(l, it) }
        val photo = effPhoto
        val tweaks = effTweaks
        val video = effVideo
        return when (mode) {
            CaptureMode.NIGHT -> {
                // Night: always a YUV burst we merge ourselves (no RAW / hi-res), whatever the photo format says.
                val yuv = l.yuvSize(photo.aspect) ?: return null
                val r = yuv.width.toFloat() / yuv.height
                val crop = photo.aspect.ratio.takeIf { abs(r - it) / it > 0.02f }
                SessionSpec(l, mode, l.previewSize(r, 1920), null, null, false, null, yuv, crop)
            }
            CaptureMode.AUTO_AI, CaptureMode.AUTO, CaptureMode.PHOTO, CaptureMode.PROGRAM, CaptureMode.APERTURE, CaptureMode.SHUTTER,
            CaptureMode.MANUAL, CaptureMode.PRO, CaptureMode.SLR, CaptureMode.SNAP -> {
                val hiRes = photo.hiRes && l.hiResJpegSize() != null
                var jpeg = if (photo.format.jpeg) (if (hiRes) l.hiResJpegSize() else l.jpegSize(photo.aspect)) else null
                val raw = if (photo.format.raw && l.raw && !hiRes) l.rawSize() else null
                if (jpeg == null && raw == null) jpeg = l.jpegSize(photo.aspect)
                val ratio = jpeg?.let { it.width.toFloat() / it.height } ?: photo.aspect.ratio
                // Multi-frame merge replaces the ISP JPEG with a YUV burst we merge and encode ourselves.
                val yuv = if (tweaks.merge && tweaks.bracket == Bracket.OFF && photo.format == PhotoFormat.JPEG && !hiRes) l.yuvSize(photo.aspect) else null
                if (yuv != null) jpeg = null
                val ratio2 = yuv?.let { it.width.toFloat() / it.height } ?: ratio
                // No stream of the chosen aspect (e.g. 1:1): shoot the full 4:3 frame and centre-crop the photo.
                val crop = photo.aspect.ratio.takeIf { !hiRes && (jpeg != null || yuv != null) && abs(ratio2 - it) / it > 0.02f }
                SessionSpec(l, mode, l.previewSize(ratio2, 1920), jpeg, raw, hiRes, null, yuv, crop)
            }
            CaptureMode.VIDEO, CaptureMode.PRO_VIDEO -> {
                val modes = videoModes(l)
                if (modes.isEmpty()) return null
                val custom = video.customMbps * 1_000_000L
                val slow = if (video.speed == VideoSpeed.SLOW) slowOption(l) else null
                if (slow != null) {
                    val play = SlowMotion.playFps(video.fps)
                    val stretch = slow.fps / play.toFloat()
                    val mime = video.codec.mime
                    val w = slow.size.width; val h = slow.size.height
                    // the encoder spends its bits in real time, the clip plays them back over a longer time
                    val base = if (custom > 0) custom else VideoRecorder.bitrateFor(mime, w, h, play, video.bitrate.bitsPerPixel, false).toLong()
                    val cfg = VideoRecorder.Config(w, h, slow.fps, mime, VideoRecorder.clampBitrate(mime, w, h, (base * stretch).toLong()), false,
                        AudioInput.OFF, l.timestampRealtime, video.keyframeSec / stretch, stretch = stretch, playFps = play)
                    return SessionSpec(l, mode, if (slow.highSpeed) slow.size else l.previewSize(w.toFloat() / h, 1920), null, null, false,
                        VideoSpec(slow.size, slow.fps, direct = true, hdr10 = false, cfg, highSpeed = slow.highSpeed))
                }
                val vm = modes.firstOrNull { it.size.width == video.width && it.size.height == video.height } ?: modes.first()
                val lapse = video.speed == VideoSpeed.LAPSE
                val fps = vm.fps.filter { it <= (if (lapse) SlowMotion.playFps(video.fps) else video.fps) }.maxOrNull() ?: vm.fps.first()
                val hdr = video.hdr10 && l.hlg10 && !lapse
                // a LUT baked into the clip and a time-lapse are made on the GPU
                val direct = hdr || !video.filterInVideo && !lapse && !(assist.lut.isNotEmpty() && assist.lutInVideo)
                val mime = if (hdr) MediaFormat.MIMETYPE_VIDEO_HEVC else video.codec.mime
                val br = if (custom > 0) VideoRecorder.clampBitrate(mime, vm.size.width, vm.size.height, custom)
                    else VideoRecorder.bitrateFor(mime, vm.size.width, vm.size.height, fps, video.bitrate.bitsPerPixel, hdr)
                val preview = if (direct) l.previewSize(vm.size.width.toFloat() / vm.size.height, 1920) else vm.size
                val cfg = VideoRecorder.Config(vm.size.width, vm.size.height, fps, mime, br, hdr, if (lapse) AudioInput.OFF else video.audio, l.timestampRealtime, video.keyframeSec,
                    lapse = lapse, lapseSec = if (lapse) video.lapseSec else 1f)
                SessionSpec(l, mode, preview, null, null, false, VideoSpec(vm.size, fps, direct, hdr, cfg))
            }
        }
    }

    // ---------------- 슬로 모션
    private var slowKey: Any? = null
    private var slowList: List<SlowOption> = emptyList()
    /** Slow-motion choices of the lens in use that the phone's encoder can keep up with. */
    fun slowOptions(l: LensCaps? = lens): List<SlowOption> {
        if (l == null) return emptyList()
        val play = SlowMotion.playFps(video.fps)
        val key = listOf(l.id, l.parentId, play, effVideo.codec)
        if (key != slowKey) {
            slowList = SlowMotion.options(l, videoModes(l), play).filter { VideoRecorder.isSupported(effVideo.codec.mime, it.size.width, it.size.height, it.fps) }
            slowKey = key
        }
        return slowList
    }
    fun slowOption(l: LensCaps? = lens): SlowOption? = SlowMotion.pick(slowOptions(l), video.slowW, video.slowH, video.slowFps)

    // ---------------- 셔터 각도
    /** Exposure time from the shutter angle for the frame rate being filmed (unchanged when the shutter is set as a time). */
    private fun withAngle(m: ManualSettings, fps: Int? = activeSpec?.video?.fps): ManualSettings =
        if (!mode.isVideo || m.shutterAuto || m.shutterAngle <= 0f) m else m.copy(exposureNs = ShutterAngle.exposureNs(m.shutterAngle, fps ?: video.fps))

    // ---------------- 초점 · 줌 이동 (두 지점)
    var moveA by mutableStateOf<MovePoint?>(null); private set
    var moveB by mutableStateOf<MovePoint?>(null); private set
    var moveSec by mutableIntStateOf(3)
    /** A tool of the pro panel is open (its body covers part of the picture: the AE/AF key steps aside). */
    var proToolOpen by mutableStateOf(false)
    /** 0..1 while the camera glides, -1 when it stands still; [moveTarget] = where to. */
    var moveProgress by mutableFloatStateOf(-1f); private set
    var moveTarget by mutableStateOf(' '); private set
    private var moveJob: Job? = null
    private val canPullFocus: Boolean get() = (lens?.minFocusDiopters ?: 0f) > 0f
    fun storeMovePoint(a: Boolean) {
        cancelMove()
        val p = MovePoint(manual.zoom, if (manual.focus == FocusMode.MANUAL) manual.focusDiopters else liveInfo.focusDiopters)
        if (a) moveA = p else moveB = p
    }
    fun clearMovePoints() { cancelMove(); moveA = null; moveB = null }
    fun cancelMove() { moveJob?.cancel(); moveJob = null; moveProgress = -1f }
    fun startMove(toA: Boolean) {
        val to = (if (toA) moveA else moveB) ?: return
        cancelMove()
        val from = MovePoint(manual.zoom, if (manual.focus == FocusMode.MANUAL) manual.focusDiopters else liveInfo.focusDiopters)
        moveTarget = if (toA) 'A' else 'B'
        val total = moveSec * 1000f
        moveJob = viewModelScope.launch {
            val t0 = android.os.SystemClock.uptimeMillis()
            while (true) {
                val t = ((android.os.SystemClock.uptimeMillis() - t0) / total).coerceAtMost(1f)
                val p = MoveMath.at(from, to, t)
                moveProgress = t
                updateManual(if (canPullFocus) manual.copy(zoom = p.zoom, focus = FocusMode.MANUAL, focusDiopters = p.focus) else manual.copy(zoom = p.zoom))
                if (t >= 1f) break
                delay(33)
            }
            moveJob = null; moveProgress = -1f
        }
    }

    // ---------------- 가상 조리개 (virtual aperture for fixed-aperture lenses)
    /**
     * The current mode offers the virtual aperture: only the 전문 set's Av and M, on a lens with one fixed f-stop.
     * (The 일반 set — 사진 · 프로 — has no virtual aperture control and never applies one.)
     */
    val usesVirtual: Boolean get() = expertModes && (if (mode == CaptureMode.SLR) exposureProgram else mode) in VA_PRO_MODES && (lens?.apertures?.size ?: 0) <= 1
    /** Av always has an f-number; M has its own switch, off until turned on there. */
    val virtualFHere: Float get() = when (if (mode == CaptureMode.SLR) exposureProgram else mode) {
        CaptureMode.APERTURE -> virtualF.takeIf { it > 0f } ?: VirtualAperture.DEFAULT_F
        CaptureMode.MANUAL -> virtualFManual
        else -> 0f
    }
    /** f-number really applied now (0 = off, also while the model is still being fetched). */
    val activeVirtualF: Float get() = if (usesVirtual && vaState == VaState.READY) virtualFHere else 0f
    val virtualAvailable: Boolean get() = vaState != VaState.UNAVAILABLE

    fun updateVirtualF(f: Float) {
        if (mode == CaptureMode.MANUAL || mode == CaptureMode.SLR && exposureProgram == CaptureMode.MANUAL) { virtualFManual = f; prefs.virtualFManual = f } else { virtualF = f; prefs.virtualF = f }
        pushBokeh()
    }

    private fun prepareVa() {
        val m = masker
        if (m == null) { vaState = VaState.UNAVAILABLE; dropSlrAv(); return }
        engine.masker = m
        m.prepare { s ->
            vaState = s
            if (s == VaState.DOWNLOADING) toast(tx("가상 조리개 모델을 받는 중입니다 (Google Play 서비스, 한 번만)"))
            if (s == VaState.UNAVAILABLE) {
                toast(tx("이 기기에서는 가상 조리개를 쓸 수 없습니다 (Google Play 서비스 필요)"))
                if (mode == CaptureMode.APERTURE && !modeAvailable(mode)) changeMode(CaptureMode.mapTo(CaptureMode.PROGRAM, expertModes))
                dropSlrAv()
            }
            pushBokeh()
        }
    }

    private fun pushBokeh() {
        if (usesVirtual && virtualFHere > 0f && vaState == VaState.IDLE) prepareVa()
        val f = activeVirtualF
        engine.virtualF = f
        renderer.bokehRadius = VirtualAperture.radius(f, liveInfo.focusDiopters)
        val on = f > 0f
        if (renderer.segEnabled != on) {
            renderer.segEnabled = on
            if (!on) { renderer.setMask(null); vaSubject = true }
        }
    }

    // ---------------- user actions
    fun changeMode(m: CaptureMode) {
        if (recording || m == mode) return
        if (!modeAvailable(m)) { toast(tx("이 렌즈는 조리개가 고정이고 가상 조리개도 쓸 수 없어 Av 모드를 쓸 수 없습니다")); return }
        mode = m
        prefs.mode = m
        // Av on a fixed lens works through the virtual aperture, which then always has a value.
        if (m == CaptureMode.APERTURE && (lens?.apertures?.size ?: 0) <= 1 && virtualF <= 0f) {
            virtualF = VirtualAperture.DEFAULT_F; prefs.virtualF = virtualF
        }
        manual = manualFor(m, manual)
        tapShadows = 0f; tapAdjustVisible = false
        engine.updateTweaks(effTweaks, assist.shutterSound)
        if (!expertModes) showModeHint(m)
        peeking = false
        holdTutorial = if (m.holdView && !prefs.holdTutorialSeen(m)) m else null
        reconfigure()
    }

    /**
     * The exposure program in force: the mode itself, or for 프로 동영상 in the 전문 set the chosen P / Av / Tv / M
     * (Av needs a lens with more than one f-stop — video has no virtual aperture — and falls back to P otherwise).
     */
    val exposureProgram: CaptureMode get() = if (mode == CaptureMode.PRO_VIDEO && expertModes) {
        if (videoProgram == CaptureMode.APERTURE && !videoProgramAvailable(videoProgram)) CaptureMode.PROGRAM else videoProgram
    } else if (mode == CaptureMode.SLR) {
        if (slrProgram == CaptureMode.APERTURE && !modeAvailable(CaptureMode.APERTURE)) CaptureMode.PROGRAM else slrProgram
    } else mode
    /** The virtual aperture turned out unavailable: SLR's Av on a fixed lens falls back to P (and ▶ then skips Av). */
    private fun dropSlrAv() {
        if (slrProgram != CaptureMode.APERTURE || modeAvailable(CaptureMode.APERTURE)) return
        slrProgram = CaptureMode.PROGRAM; prefs.slrProgram = slrProgram
        if (mode == CaptureMode.SLR) updateManual(manualFor(mode, manual))
    }
    /** P / Av / Tv / M inside SLR mode (Av on a fixed lens through the virtual aperture, as in the 전문 set). */
    fun changeSlrProgram(p: CaptureMode) {
        if (p !in VIDEO_PROGRAMS || p == slrProgram) return
        if (!modeAvailable(p)) { toast(tx("이 렌즈는 조리개가 고정이고 가상 조리개도 쓸 수 없어 Av 모드를 쓸 수 없습니다")); return }
        slrProgram = p; prefs.slrProgram = p
        if (p == CaptureMode.APERTURE && (lens?.apertures?.size ?: 0) <= 1 && virtualF <= 0f) { virtualF = VirtualAperture.DEFAULT_F; prefs.virtualF = virtualF }
        if (mode == CaptureMode.SLR) { updateManual(manualFor(mode, manual)); pushBokeh() }
    }
    fun videoProgramAvailable(p: CaptureMode): Boolean = p != CaptureMode.APERTURE || (lens?.apertures?.size ?: 0) > 1
    fun changeVideoProgram(p: CaptureMode) {
        if (p !in VIDEO_PROGRAMS || p == videoProgram) return
        if (!videoProgramAvailable(p)) { toast(tx("이 렌즈는 조리개가 고정이라 동영상 Av를 쓸 수 없습니다 (가상 조리개는 사진 전용)")); return }
        videoProgram = p; prefs.videoProgram = p
        if (mode == CaptureMode.PRO_VIDEO) updateManual(manualFor(mode, manual))
    }

    // ---------------- shooting modes (일반 set / 전문 set: 스마트 · 일반 · P · Av · Tv · M)
    /** Modes on the bar / dial, in order. */
    val modes: List<CaptureMode> get() {
        val sk = dev.procam.ui.Themes.skin
        val snap = sk.snapOk(lab)
        return when {
            // RealCam 심플: only night · photo · video (+ 스냅샷 from 실험실), always the 일반 set (the 전문 set is greyed out there)
            sk == dev.procam.ui.Skin.SIMPLE -> listOfNotNull(CaptureMode.NIGHT, CaptureMode.PHOTO, if (snap) CaptureMode.SNAP else null, CaptureMode.VIDEO)
            // SLR on camera themes and RealCam PRO (전문 set), 스냅샷 on classic themes (both sets); 실험실 adds them elsewhere
            expertModes -> CaptureMode.EXPERT_SET.toMutableList().apply {
                if (snap) add(indexOf(CaptureMode.AUTO) + 1, CaptureMode.SNAP)
                if (sk.slrOk(lab)) add(indexOf(CaptureMode.MANUAL) + 1, CaptureMode.SLR)
            }
            snap -> CaptureMode.NORMAL_SET.toMutableList().apply { add(indexOf(CaptureMode.PHOTO) + 1, CaptureMode.SNAP) }
            else -> CaptureMode.NORMAL_SET
        }
    }

    /** The 전문 set is in use: chosen in settings, and not on RealCam 심플 (which keeps the choice for other themes). */
    val expertModes: Boolean get() = assist.expertModes && dev.procam.ui.Themes.skin != dev.procam.ui.Skin.SIMPLE
    /** RealCam 심플 has no 전문 set (the chip is greyed out). */
    val expertModesLocked: Boolean get() = dev.procam.ui.Themes.skin == dev.procam.ui.Skin.SIMPLE

    /** Switch between the 일반 and 전문 mode sets, landing on the closest mode of the new set. */
    fun setExpertModes(on: Boolean) {
        if (recording || expertModesLocked || on == assist.expertModes) return
        updateAssist(assist.copy(expertModes = on))
        val target = CaptureMode.mapTo(mode, on).let { if (modeAvailable(it)) it else CaptureMode.mapTo(CaptureMode.PROGRAM, on) }
            .let { if (it in modes) it else modes[1] }
        if (target != mode) changeMode(target)
    }
    /** Av needs a lens with more than one f-stop or the virtual aperture; every other mode always works. */
    fun modeAvailable(m: CaptureMode, l: LensCaps? = lens): Boolean =
        m != CaptureMode.APERTURE || (l?.apertures?.size ?: 0) > 1 || virtualAvailable

    /** Photo settings as [m] uses them: the auto modes choose the processing themselves. */
    fun photoFor(m: CaptureMode): PhotoSettings = when (m) {
        CaptureMode.AUTO_AI -> photo.copy(processing = Processing.AI_MAX, format = PhotoFormat.JPEG)
        CaptureMode.AUTO -> photo.copy(processing = Processing.STANDARD)
        else -> photo   // 사진 (일반 set) keeps the processing the user picked, as in 1.5
    }
    fun tweaksFor(m: CaptureMode): Tweaks = when (m) {
        CaptureMode.AUTO_AI -> tweaks.copy(merge = true, mergeFrames = maxOf(tweaks.mergeFrames, 8), bracket = Bracket.OFF)
        else -> tweaks
    }
    val effPhoto: PhotoSettings get() = photoFor(mode)
    val effTweaks: Tweaks get() = tweaksFor(mode)
    /** Bitrate is a pro-video choice; plain video always records at the "high" level. */
    val effVideo: VideoSettings get() = (if (mode == CaptureMode.VIDEO) video.copy(bitrate = BitrateLevel.HIGH, customMbps = 0) else video)
        .let { if (VideoRecorder.offers(it.codec)) it else it.copy(codec = VideoCodec.HEVC) }   // a shared preset may ask for AV1

    /** Short explanation shown for a moment after a mode change (touch bar), cleared by a timer. */
    var modeHint by mutableStateOf<CaptureMode?>(null); private set
    private var modeHintJob: Job? = null
    private fun showModeHint(m: CaptureMode) {
        modeHint = m
        modeHintJob?.cancel()
        modeHintJob = viewModelScope.launch { delay(2600); modeHint = null }
    }

    /** Manual values a mode starts with: what it lets you set is seeded from the current exposure. */
    private fun manualFor(m: CaptureMode, cur: ManualSettings): ManualSettings {
        val li = liveInfo
        val liveIso = if (li.iso > 0) li.iso else 100
        val liveExp = if (li.exposureNs > 0) li.exposureNs else 16_666_667L
        val base = cur.copy(meterIso = 0, meterExposureNs = 0L)
        val variable = (lens?.apertures?.size ?: 0) > 1
        val next = when (m) {
            CaptureMode.SLR -> return manualFor(if (slrProgram == CaptureMode.APERTURE && !modeAvailable(CaptureMode.APERTURE)) CaptureMode.PROGRAM else slrProgram, cur)
            CaptureMode.PROGRAM -> base.copy(shutterAuto = true, aperture = 0f)
            // fixed lens: the camera's own AE stays in charge, the f-number is the virtual aperture's
            CaptureMode.APERTURE -> base.copy(
                shutterAuto = true,
                aperture = if (!variable) 0f else if (cur.aperture > 0f) cur.aperture else lens?.apertures?.minOrNull() ?: 0f,
            )
            CaptureMode.SHUTTER -> base.copy(
                isoAuto = if (mode.isPro) cur.isoAuto else true,
                shutterAuto = false, exposureNs = if (!cur.shutterAuto) cur.exposureNs else liveExp, aperture = 0f,
            )
            // 1.5 프로: whatever was AUTO stays AUTO.
            CaptureMode.PRO -> base.copy(aperture = if (variable) cur.aperture else 0f)
            CaptureMode.MANUAL -> base.copy(
                isoAuto = false, iso = if (cur.isoAuto) liveIso else cur.iso,
                shutterAuto = false, exposureNs = if (cur.shutterAuto) liveExp else cur.exposureNs,
                aperture = if (variable) cur.aperture else 0f,
            )
            CaptureMode.PRO_VIDEO -> {
                val frame = 1_000_000_000L / video.fps.coerceAtLeast(1)
                when (if (expertModes) videoProgram else CaptureMode.PRO) {
                    CaptureMode.PROGRAM -> base.copy(shutterAuto = true, aperture = 0f)
                    CaptureMode.APERTURE -> base.copy(shutterAuto = true,
                        aperture = if (!variable) 0f else if (cur.aperture > 0f) cur.aperture else lens?.apertures?.minOrNull() ?: 0f)
                    CaptureMode.SHUTTER -> base.copy(shutterAuto = false, aperture = 0f,
                        exposureNs = (if (!cur.shutterAuto) cur.exposureNs else liveExp).coerceAtMost(frame))
                    // M (and the 일반 set): whatever was AUTO stays AUTO, as before.
                    else -> base.copy(aperture = if (variable) cur.aperture else 0f)
                }
            }
            else -> base.copy(isoAuto = true, shutterAuto = true, focus = FocusMode.CONTINUOUS, wb = WbMode.AUTO, ev = 0, aperture = 0f)
        }
        return seedMeter(next, li.aperture)
    }

    /**
     * Start the app's metering of a priority mode from the exposure on screen now, so fixing the shutter (S) or the ISO
     * (P) or changing the f-stop (A) keeps the picture as bright as it was; [meterStep] then follows the scene.
     */
    private fun seedMeter(m: ManualSettings, oldAperture: Float): ManualSettings {
        if (!m.appMetered) return m.copy(meterIso = 0, meterExposureNs = 0L)
        val l = lens ?: return m
        val li = liveInfo
        if (li.iso <= 0 || li.exposureNs <= 0) return m
        val isoR = l.isoRange ?: android.util.Range(50, 3200)
        val expR = l.exposureRange ?: android.util.Range(100_000L, 1_000_000_000L)
        var product = li.iso.toDouble() * li.exposureNs
        if (m.aperture > 0f && oldAperture > 0f) product *= (m.aperture / oldAperture).toDouble().let { it * it }
        return when {
            m.isoAuto && !m.shutterAuto -> m.copy(meterIso = (product / m.exposureNs).roundToInt().coerceIn(isoR.lower, isoR.upper), meterExposureNs = 0L)
            !m.isoAuto && m.shutterAuto -> m.copy(meterExposureNs = (product / m.iso).toLong().coerceIn(expR.lower, expR.upper), meterIso = 0)
            else -> m.copy(meterIso = li.iso, meterExposureNs = (product / li.iso).toLong().coerceIn(expR.lower, expR.upper))
        }
    }

    private var lastMeterAt = 0L

    /** App-side auto exposure for P / A / S (camera AE is off there): nudges the free value toward mid grey. */
    private fun meterStep() {
        val m = manual
        val l = lens ?: return
        if (!m.appMetered || m.aeLock || !mode.isPro || !l.manualSensor || activeSpec == null) return
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastMeterAt < 280) return
        lastMeterAt = now
        val isoR = l.isoRange ?: return
        val expR = l.exposureRange ?: return
        val curIso = if (m.isoAuto) (if (m.meterIso > 0) m.meterIso else liveInfo.iso) else m.iso
        val curExp = if (m.shutterAuto) (if (m.meterExposureNs > 0) m.meterExposureNs else liveInfo.exposureNs) else m.exposureNs
        if (curIso <= 0 || curExp <= 0) return
        val fps = activeSpec?.video?.fps
        // Video: never longer than one frame. Photo: auto shutter stops at 1/4 s (hand-held), A goes shutter-first to 1/60.
        val maxExp = if (fps != null) 1_000_000_000L / fps else minOf(expR.upper, 250_000_000L)
        val hand = if (fps != null) maxExp else minOf(maxExp, if (tweaks.maxShutterNs > 0) tweaks.maxShutterNs else 16_666_667L)
        val r = ExposureMath.meter(curIso, curExp, previewLuma, m.ev * l.evStep, m.isoAuto, m.shutterAuto,
            isoR.lower, isoR.upper, expR.lower, maxExp, hand) ?: return
        manual = m.copy(meterIso = if (m.isoAuto) r.first else 0, meterExposureNs = if (m.shutterAuto) r.second else 0L)
        engine.updateSettings(manual, effPhoto, effVideo)
    }

    fun selectLens(id: String, zoom: Float = 1f) {
        if (recording) {
            // While recording only the zoom of the current camera can change.
            if (id == lens?.id) updateManual(manual.copy(zoom = zoom))
            return
        }
        val l = lenses.firstOrNull { it.id == id } ?: return
        if (l.id != lens?.id) {
            lens = l
            clearMovePoints()
            prefs.lensId = id
            manual = manual.copy(zoom = zoom.coerceIn(l.zoomRange.lower, l.zoomRange.upper), focusDiopters = 0f,
                aperture = if (l.apertures.size > 1) manual.aperture else 0f, meterIso = 0, meterExposureNs = 0L)
            reconfigure()
        } else updateManual(manual.copy(zoom = zoom))
    }

    fun setSkin(s: dev.procam.ui.Skin) {
        dev.procam.ui.Themes.skin = s; prefs.skin = s
        if (mode !in modes && !recording) changeMode(modes[1])
    }
    fun previewShutterTone() = engine.previewTone(if (assist.skinSound) dev.procam.ui.Themes.skin.tone else dev.procam.camera.ShutterTone.SYSTEM)
    fun setShade(s: dev.procam.ui.Shade) { dev.procam.ui.Themes.shade = s; prefs.shade = s }

    // ---------------- launch animation, first-run guide, update notes
    var plainSettings by mutableStateOf(prefs.plainSettings); private set
    fun updatePlainSettings(on: Boolean) { plainSettings = on; prefs.plainSettings = on }
    var designGrid by mutableStateOf(prefs.designGrid); private set
    fun updateDesignGrid(on: Boolean) { designGrid = on; prefs.designGrid = on }
    var launchAnimation by mutableStateOf(prefs.launchAnimation); private set
    fun updateLaunchAnimation(on: Boolean) { launchAnimation = on; prefs.launchAnimation = on }

    /** What to show over the camera once: the guide (fresh install) or the update notes (updated app). */
    var intro by mutableStateOf(if (lockMode) null else computeIntro()); private set
    fun showIntro(kind: IntroKind) { intro = kind }
    fun dismissIntro() {
        val updated = intro == IntroKind.WHATS_NEW
        intro = null; prefs.seenVersion = appVersionCode()
        if (updated) offerLockCamera()   // used before there was a question about it
    }
    /** The first-run setup counts as seen as soon as it is shown (closing the app half-way does not bring it back). */
    fun markIntroSeen() { if (prefs.seenVersion < appVersionCode()) prefs.seenVersion = appVersionCode() }
    /** Setup page to open at once after its language step restarted RealCam (read once). */
    private var setupResumeAt: Int = if (lockMode) -1 else prefs.setupResume.also { if (it >= 0) prefs.setupResume = -1 }
    fun takeSetupResume(): Int { val p = setupResumeAt; setupResumeAt = -1; return p.coerceAtLeast(0) }
    /** Language picked in the setup: remember the page, then RealCam starts over in the new language there. */
    fun rememberSetupPage(page: Int) { prefs.setupResume = page }

    private fun computeIntro(): IntroKind? {
        val code = appVersionCode()
        val seen = prefs.seenVersion
        return when {
            prefs.setupResume >= 0 -> IntroKind.GUIDE
            seen >= code -> null
            seen == -1 && !prefs.hasOldData -> IntroKind.GUIDE
            else -> IntroKind.WHATS_NEW
        }
    }

    private fun appVersionCode(): Int = try {
        val app = getApplication<Application>()
        app.packageManager.getPackageInfo(app.packageName, 0).longVersionCode.toInt()
    } catch (_: Throwable) { 0 }

    fun flipCamera() {
        val cur = lens ?: return
        val target = if (cur.isFront) lenses.firstOrNull { it.id == "0" } ?: lenses.firstOrNull { !it.isFront }
        else lenses.firstOrNull { it.isFront }
        target?.let { selectLens(it.id, 1f) }
    }

    fun updateManual(m: ManualSettings) {
        val l = lens
        val old = manual
        var n = if (l != null) m.copy(zoom = m.zoom.coerceIn(l.zoomRange.lower, l.zoomRange.upper)) else m
        // a shutter time picked anywhere else (joystick, dial, RealConnect) ends the angle
        if (n.shutterAngle > 0f && n.shutterAngle == old.shutterAngle && n.exposureNs != old.exposureNs) n = n.copy(shutterAngle = 0f)
        n = withAngle(n)
        val exposureChanged = n.isoAuto != old.isoAuto || n.shutterAuto != old.shutterAuto || n.iso != old.iso ||
            n.exposureNs != old.exposureNs || n.aperture != old.aperture
        if (exposureChanged) n = seedMeter(n, if (old.aperture > 0f) old.aperture else liveInfo.aperture)
        manual = n
        engine.updateSettings(manual, effPhoto, effVideo)
        pushOverlays()
    }

    fun updateMark(m: dev.procam.camera.MarkSettings) { mark = m; prefs.saveMark(m); engine.mark = m }

    fun updatePhoto(p: PhotoSettings) {
        val locChanged = p.location != photo.location
        photo = p; prefs.savePhoto(p)
        if (locChanged) { if (p.location && resumed) locationTracker.start() else if (!p.location) locationTracker.stop() }
        reconfigure()
    }

    // ---------------- save folder / cloud
    private fun applySaveTarget() {
        val f = saveFolder
        // The folder must still be reachable (a USB stick may be unplugged, a permission revoked).
        val ok = f != null && getApplication<Application>().contentResolver.persistedUriPermissions.any { it.uri == f && it.isWritePermission }
        dev.procam.media.FolderSink.tree = if (ok) f else null
        dev.procam.media.FolderSink.target = saveTarget
        saveFolderName = if (ok && f != null) dev.procam.media.FolderSink.describe(getApplication(), f) else null
    }

    fun chooseSaveTarget(t: dev.procam.media.SaveTarget) { saveTarget = t; prefs.saveTarget = t; applySaveTarget() }

    /** Result of the system folder picker. */
    fun chooseSaveFolder(uri: Uri?) {
        if (uri == null) return
        val cr = getApplication<Application>().contentResolver
        try {
            cr.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        } catch (t: Throwable) { toast(txf("이 폴더에는 계속 저장할 수 없습니다 ({0})", t.message)); return }
        saveFolder?.takeIf { it != uri }?.let { old ->
            try { cr.releasePersistableUriPermission(old, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } catch (_: Throwable) {}
        }
        saveFolder = uri; prefs.saveFolder = uri.toString()
        if (saveTarget == dev.procam.media.SaveTarget.PHONE) { saveTarget = dev.procam.media.SaveTarget.BOTH; prefs.saveTarget = saveTarget }
        applySaveTarget()
    }

    // ---------------- QR codes
    fun dismissQr() { qrDismissed = qr?.copyText; qr = null }

    // ---------------- location tagging
    fun locationPermitted(): Boolean = locationTracker.hasPermission()
    fun updateVideo(v: VideoSettings) { if (recording) return; video = v; prefs.saveVideo(v); engine.gainDb = v.audioGainDb; pickMic(); reconfigure() }
    fun updateAssist(new: AssistSettings) {
        // what is baked into a clip cannot change in the middle of it
        val a = if (recording && assist.lutInVideo != new.lutInVideo || recording && assist.lutInVideo && assist.lut != new.lut)
            new.copy(lut = assist.lut, lutInVideo = assist.lutInVideo) else new
        val relut = mode.isVideo && (a.lut.isEmpty() != assist.lut.isEmpty() || a.lutInVideo != assist.lutInVideo)
        val reprobe = a.probeHiddenLenses != assist.probeHiddenLenses || a.usePhysicalLenses != assist.usePhysicalLenses
        val remode = a.forceUnlistedModes != assist.forceUnlistedModes
        assist = a; prefs.saveAssist(a); pushOverlays()
        engine.updateTweaks(effTweaks, a.shutterSound)
        if (reprobe) { reloadLenses(); configuredSpec = null; reconfigure() } else if (remode || relut) { slowKey = null; reconfigure() }
    }

    fun updateTweaks(t: Tweaks) {
        tweaks = t; prefs.saveTweaks(t)
        engine.updateTweaks(effTweaks, assist.shutterSound)
        reconfigure()
    }

    fun tweakShareText(): String = TweakCodec.shareText(tweaks)

    /** Merge is active for the next photo (shown in the UI). */
    val mergeActive: Boolean get() = !mode.isVideo && activeSpec?.yuvSize != null

    fun videoModes(l: LensCaps): List<VideoMode> = l.videoModes(assist.forceUnlistedModes)

    // ---------------- recording presets (유튜브, 릴스 · 숏츠 · 틱톡, user presets)
    var videoPresets by mutableStateOf(prefs.loadVideoPresets()); private set
    private fun storeVideoPresets(list: List<VideoPreset>) { videoPresets = list; prefs.saveVideoPresets(list) }
    /** The preset the current recording setup matches, if any. */
    val activeVideoPreset: VideoPreset? get() = videoPresets.firstOrNull { it.sameAs(mode == CaptureMode.PRO_VIDEO, video) }

    /**
     * Switches to the preset's mode and settings, fitted to this lens: the closest size it really offers, the frame
     * rate if available (else the next lower one), HDR only where the lens gives 10-bit.
     */
    fun applyVideoPreset(p: VideoPreset) {
        if (recording) { toast(tx("녹화 중에는 프리셋을 바꿀 수 없습니다")); return }
        val l = lens ?: return
        val modes = videoModes(l)
        val res = VideoRes.of(p.v.width, p.v.height) ?: VideoRes.FHD
        val aspect = VideoPick.aspectOf(p.v.width, p.v.height) ?: Aspect.R16_9
        val mo = VideoPick.pick(modes, res, aspect) { it.size.width to it.size.height }
        var v = p.v.copy(externalMic = video.externalMic)
        val notes = ArrayList<String>()
        if (mo != null) {
            if (mo.size.width != v.width || mo.size.height != v.height) notes += "${mo.size.width}×${mo.size.height}"
            val fps = if (v.fps in mo.fps) v.fps else mo.fps.filter { it <= v.fps }.maxOrNull() ?: mo.fps.first()
            if (fps != v.fps) notes += "${fps}fps"
            v = v.copy(width = mo.size.width, height = mo.size.height, fps = fps)
        }
        if (!VideoRecorder.offers(v.codec)) { v = v.copy(codec = VideoCodec.HEVC); notes += "HEVC" }
        if (v.speed == VideoSpeed.SLOW && slowOptions(l).isEmpty()) { v = v.copy(speed = VideoSpeed.NORMAL); notes += tx("보통 속도") }
        if (v.hdr10 && !l.hlg10) { v = v.copy(hdr10 = false); notes += tx("HDR 끔") }
        val target = if (p.pro) CaptureMode.PRO_VIDEO else CaptureMode.VIDEO
        if (mode != target) changeMode(target)
        updateVideo(v)
        toast(txf("「{0}」 적용", p.name) + if (notes.isEmpty()) "" else txf(" (이 렌즈에 맞춰 {0})", notes.joinToString(", ")))
    }

    /** Saves the current mode + video settings as a new preset. */
    fun saveVideoPreset(name: String) {
        val n = name.trim().take(40).ifBlank { txf("내 프리셋 {0}", videoPresets.count { !it.builtIn } + 1) }
        val p = VideoPreset(VideoPresets.newId(), n, mode == CaptureMode.PRO_VIDEO, video)
        storeVideoPresets(videoPresets + p)
        toast(txf("「{0}」 프리셋을 저장했습니다", n))
    }

    fun deleteVideoPreset(id: String) {
        val p = videoPresets.firstOrNull { it.id == id } ?: return
        storeVideoPresets(videoPresets.filterNot { it.id == id })
        toast(txf("「{0}」 삭제", p.name) + if (p.builtIn) tx(" · '기본 프리셋 복원'으로 되살릴 수 있습니다") else "")
    }

    fun restoreBuiltInVideoPresets() {
        val missing = VideoPresets.BUILT_INS.filter { b -> videoPresets.none { it.id == b.id } }
        if (missing.isEmpty()) { toast(tx("기본 프리셋이 모두 있습니다")); return }
        storeVideoPresets(missing + videoPresets)
        toast(txf("기본 프리셋 {0}개를 복원했습니다", missing.size))
    }

    fun videoPresetShareText(id: String): String? = videoPresets.firstOrNull { it.id == id }?.let { VideoPresets.shareText(it) }

    fun selectFilter(id: String) { filterId = id; prefs.filterId = id; pushFilter() }
    fun setIntensity(v: Float) { filterIntensity = v; prefs.filterIntensity = v; pushFilter() }

    fun presetById(id: String): FilterPreset? = FilterPresets.byId(id)
        ?: userPresets.firstOrNull { it.id == id }?.asPreset()
        ?: if (id == CUSTOM_ID) FilterPreset(CUSTOM_ID, tx("편집됨"), customParams, UserPreset.swatchFor(customParams), FilterCategory.MINE) else null

    val currentPreset: FilterPreset get() = presetById(filterId) ?: FilterPresets.ORIGINAL

    val effectiveFilter: FilterParams get() = editor?.draft ?: currentPreset.params.let { p ->
        if (tapShadows == 0f || mode.isPro) p else p.copy(shadows = (p.shadows + tapShadows * 0.7f).coerceIn(-1f, 1f))
    }
    private val effectiveIntensity: Float get() = if (editor != null) 1f else filterIntensity

    // ---------------- look editor & user presets
    fun openEditor() {
        val cur = currentPreset
        editor = EditorState(cur.params, if (userPresets.any { it.id == cur.id }) cur.id else null, cur.name)
        pushFilter()
    }

    fun updateDraft(p: FilterParams) { editor = editor?.copy(draft = p); pushFilter() }
    fun cancelEditor() { editor = null; pushFilter() }

    /** Keep the edit without naming it: it becomes the "편집됨" look. */
    fun applyDraft() {
        val e = editor ?: return
        customParams = e.draft; prefs.saveCustom(e.draft)
        editor = null
        filterIntensity = 1f; prefs.filterIntensity = 1f
        selectFilter(CUSTOM_ID)
    }

    /** Save the draft as a user preset; [overwrite] replaces the preset being edited. */
    fun saveDraft(name: String, overwrite: Boolean) {
        val e = editor ?: return
        val clean = name.trim().take(40).ifBlank { tx("내 프리셋") }
        val id = if (overwrite && e.editingId != null) e.editingId else PresetCodec.newId()
        val u = UserPreset(id, clean, e.draft)
        storeUserPresets(if (userPresets.any { it.id == id }) userPresets.map { if (it.id == id) u else it } else userPresets + u)
        editor = null
        filterIntensity = 1f; prefs.filterIntensity = 1f
        selectFilter(id)
        toast(txf("「{0}」 저장됨", clean))
    }

    fun deleteUserPreset(id: String) {
        storeUserPresets(userPresets.filterNot { it.id == id })
        if (filterId == id) selectFilter(FilterPresets.ORIGINAL.id)
    }

    fun duplicateToUser(id: String) {
        val p = presetById(id) ?: return
        val u = UserPreset(PresetCodec.newId(), (p.name + tx(" 사본")).take(40), p.params)
        storeUserPresets(userPresets + u)
        selectFilter(u.id)
    }

    private fun storeUserPresets(list: List<UserPreset>) { userPresets = list; prefs.saveUserPresets(list) }

    fun shareTextFor(id: String): String? = presetById(id)?.let { PresetCodec.shareText(it.name, it.params) }

    /** Imports a preset (or tweak config) code from arbitrary text. Returns true if something was imported. */
    fun importCode(text: String?): Boolean {
        if (text.isNullOrBlank()) { toast(tx("붙여넣을 코드가 없습니다")); return false }
        PresetCodec.parse(text)?.let { u ->
            val existing = userPresets.firstOrNull { PresetCodec.encodeParams(it.params) == PresetCodec.encodeParams(u.params) }
            if (existing != null) { selectFilter(existing.id); toast(txf("이미 있는 프리셋 「{0}」", existing.name)); return true }
            storeUserPresets(userPresets + u)
            selectFilter(u.id)
            toast(txf("「{0}」 프리셋을 가져왔습니다", u.name))
            return true
        }
        VideoPresets.parse(text)?.let { p ->
            val same = videoPresets.firstOrNull { it.sameAs(p.pro, p.v.copy(externalMic = video.externalMic)) }
            if (same != null) { toast(txf("이미 있는 녹화 프리셋 「{0}」", same.name)); return true }
            storeVideoPresets(videoPresets + p)
            toast(txf("「{0}」 녹화 프리셋을 가져왔습니다", p.name))
            return true
        }
        TweakCodec.parse(text)?.let { t ->
            updateTweaks(t)
            toast(tx("트윅 설정을 가져왔습니다"))
            return true
        }
        toast(tx("RawEye 코드가 아닙니다"))
        return false
    }

    private fun pushFilter() {
        renderer.params = effectiveFilter
        renderer.intensity = effectiveIntensity
    }

    private fun pushOverlays() {
        pushBokeh()
        renderer.overlays = Overlays(
            peaking = if (assist.peaking) assist.peakLevel.threshold else 0f,
            zebra = if (assist.zebra) assist.zebraLevel / 100f else 0f,
            peakR = assist.peakColor.r, peakG = assist.peakColor.g, peakB = assist.peakColor.b,
            falseColor = assist.falseColor,
            lut = if (mode.isVideo && assist.lut.isNotEmpty()) assist.lutAmount else 0f,
        )
        renderer.lutInRecording = mode.isVideo && assist.lutInVideo
        // (a clean recording normally skips the GPU; with a LUT or as a time-lapse it goes through it, still without the filter)
        renderer.filterInRecording = !mode.isVideo || video.filterInVideo
        pushLut()
        // Night mode reads the preview brightness from the histogram even when it is not shown.
        renderer.histogramEnabled = assist.histogram || mode == CaptureMode.NIGHT || manual.appMetered
        renderer.scanEnabled = photo.qrScan && mode.isAutoPhoto && lens?.isFront != true && editor == null
        if (!renderer.scanEnabled) qr = null
    }

    /** Last tapped focus point (normalised); the half-press shutter and the AE/AF button lock there. */
    var lastAf = 0.5f to 0.5f; private set
    fun tapFocus(nx: Float, ny: Float) {
        lastAf = nx to ny
        engine.focusAt(nx, ny, lock = false)
        if (!mode.isPro) pokeTapAdjust()
    }

    // ---------------- tap adjust (Pixel-style brightness + shadows after a tap)
    /** Changes on every tap / slider move; the UI hides the sliders a few seconds after the last change. */

    fun pokeTapAdjust() {
        tapAdjustVisible = true
        tapAdjustTick++
        tapHideJob?.cancel()
        tapHideJob = viewModelScope.launch { delay(4000); tapAdjustVisible = false }
    }

    /** Exposure compensation of the auto exposure, in stops. */
    val tapBrightnessEv: Float get() = manual.ev * (lens?.evStep ?: 1f)
    fun tapBrightnessRange(): ClosedFloatingPointRange<Float> {
        val l = lens ?: return 0f..0f
        return (l.evRange.lower * l.evStep)..(l.evRange.upper * l.evStep)
    }
    fun setTapBrightness(stops: Float) {
        val l = lens ?: return
        val steps = kotlin.math.round(stops / l.evStep).toInt().coerceIn(l.evRange.lower, l.evRange.upper)
        if (steps != manual.ev) updateManual(manual.copy(ev = steps))
        pokeTapAdjust()
    }
    fun changeTapShadows(v: Float) {
        tapShadows = v.coerceIn(-1f, 1f)
        pushFilter()
        pokeTapAdjust()
    }
    fun resetTapAdjust() {
        tapShadows = 0f
        if (manual.ev != 0) updateManual(manual.copy(ev = 0))
        pushFilter()
        pokeTapAdjust()
    }
    fun lockFocus(nx: Float, ny: Float) { lastAf = nx to ny; engine.focusAt(nx, ny, lock = true) }

    /** AE/AF button: locks focus and exposure at the last tapped point (centre at first), or releases the lock. */
    fun toggleAeAfLock() {
        if (focusLocked) clearFocusLock() else lockFocus(lastAf.first, lastAf.second)
    }
    fun clearFocusLock() = engine.clearFocusLock()

    fun pinchZoom(factor: Float) = zoomTo(currentRelativeZoom * factor, settle = false)

    // ---------------- volume-key shortcuts
    /** Handles a volume key press; false = leave it to the system (volume). */
    fun onVolumeKey(up: Boolean, repeat: Int): Boolean {
        val a = if (up) assist.volUp else assist.volDown
        if (a == KeyAction.SYSTEM) return false
        if (repeat > 0 && !a.repeats) return true
        when (a) {
            KeyAction.ZOOM_IN -> zoomTo(currentRelativeZoom * 1.06f, settle = false)
            KeyAction.ZOOM_OUT -> zoomTo(currentRelativeZoom / 1.06f, settle = false)
            KeyAction.SHUTTER -> onShutterPressed()
            KeyAction.NEXT_MODE, KeyAction.PREV_MODE -> if (!recording) {
                val list = modes.filter { modeAvailable(it) }
                val i = list.indexOf(mode)
                if (i >= 0 && list.size > 1) changeMode(list[(i + (if (a == KeyAction.NEXT_MODE) 1 else -1) + list.size) % list.size])
            }
            KeyAction.EV_UP, KeyAction.EV_DOWN -> if (repeat % 4 == 0) stepEv(a == KeyAction.EV_UP, announce = true)
            KeyAction.FLIP -> if (!recording) flipCamera()
            KeyAction.FLASH -> { cycleFlash(); toast(txf("플래시: {0}", manual.flash.label)) }
            KeyAction.SYSTEM -> Unit
        }
        return true
    }

    /** One exposure-compensation step up / down (volume keys, shutter joystick). */
    fun stepEv(up: Boolean, announce: Boolean) {
        val l = lens ?: return
        if (l.evRange.upper <= l.evRange.lower) return
        val ev = (manual.ev + if (up) 1 else -1).coerceIn(l.evRange.lower, l.evRange.upper)
        if (ev != manual.ev) updateManual(manual.copy(ev = ev))
        if (announce) toast(tx("노출 보정 %+.1f").format(ev * l.evStep))
    }

    /** Exposure compensation in EV for display. */
    val evValue: Float get() = manual.ev * (lens?.evStep ?: 0f)

    /** Key released: a zoom made with the keys settles on the best lens, like the end of a pinch. */
    fun onVolumeKeyUp(up: Boolean): Boolean {
        val a = if (up) assist.volUp else assist.volDown
        if (a == KeyAction.SYSTEM) return false
        if (a == KeyAction.ZOOM_IN || a == KeyAction.ZOOM_OUT) zoomTo(currentRelativeZoom, settle = true)
        return true
    }

    /** Flash button order: video = off / torch, screen flash = off / auto / on, else off → auto → on → torch. */
    fun cycleFlash() {
        val m = manual
        val next = if (mode.isVideo) {
            if (m.flash == FlashMode.TORCH) FlashMode.OFF else FlashMode.TORCH
        } else if (lens?.hasFlash != true) {
            when (m.flash) { FlashMode.OFF -> FlashMode.AUTO; FlashMode.AUTO -> FlashMode.ON; else -> FlashMode.OFF }
        } else FlashMode.entries[(m.flash.ordinal + 1) % FlashMode.entries.size]
        updateManual(m.copy(flash = next))
    }

    private fun covers(l: LensCaps, t: Float) =
        t >= l.relZoom * l.zoomRange.lower - 0.005f && t <= l.relZoom * l.zoomRange.upper + 0.005f

    /** Back cameras the zoom dial may hop between (physical sub-lenses are picked explicitly). */
    private fun dialLenses(): List<LensCaps> = lenses.filter { !it.isFront && !it.isPhysical }

    /** Range of the zoom dial in "relative" zoom (1 = main wide lens). */
    fun zoomLimits(): ClosedFloatingPointRange<Float> {
        val cur = lens ?: return 1f..1f
        val pool = if (cur.isFront || cur.isPhysical || recording) listOf(cur) else dialLenses().ifEmpty { listOf(cur) }
        return pool.minOf { it.relZoom * it.zoomRange.lower }..pool.maxOf { it.relZoom * it.zoomRange.upper }
    }

    /**
     * Continuous zoom to [rel] (relative to the main lens). While dragging ([settle] = false) it stays on the current
     * camera whenever that camera can reach the value (no session restart mid-gesture); on release ([settle] = true)
     * it moves to the longest lens that covers the value, e.g. 3.5× → the 3× telephoto instead of 1× digital crop.
     * A logical multi-camera (the S24 Ultra's ID 0) covers the whole range itself and switches optics in the HAL.
     */
    fun zoomTo(rel: Float, settle: Boolean) {
        val cur = lens ?: return
        val t = rel.coerceIn(zoomLimits())
        cancelMove()
        val locked = cur.isFront || cur.isPhysical || recording || (cur.logical && covers(cur, t))
        if (locked || (covers(cur, t) && !settle)) {
            val z = t / cur.relZoom
            if (abs(z - manual.zoom) > 0.0005f) updateManual(manual.copy(zoom = z))
            return
        }
        // Prefer the logical camera (it switches sensors internally without reopening); skip lenses that failed to start.
        val pool = dialLenses().filter { covers(it, t) && it.id !in failedLensIds }
        val best = pool.filter { it.logical }.minByOrNull { it.id.toIntOrNull() ?: 99 } ?: pool.maxByOrNull { it.relZoom } ?: cur
        if (best.id == cur.id) { updateManual(manual.copy(zoom = t / cur.relZoom)); return }
        selectLens(best.id, t / best.relZoom)
    }

    // ---------------- QuickTake (hold the shutter in photo mode)
    val quickTakeAvailable: Boolean get() = !mode.isVideo && mode != CaptureMode.NIGHT && !mode.holdView && countdown == 0

    // ---------------- shutter gestures (photo modes): hold / slide left · right · up
    /** Shutter hold and slides apply here (not in video or night mode, nor while a timer / interval / clip runs). */
    val shutterGestures: Boolean get() = !mode.isVideo && mode != CaptureMode.NIGHT && !mode.holdView && countdown == 0 && intervalJob == null && !recording

    private var burstJob: Job? = null
    /** Photos taken by the running burst (-1 = no burst). */
    var burstCount by mutableIntStateOf(-1); private set

    /** 연속 촬영: single plain captures back to back until [stopBurst] (max 200). */
    fun startBurst() {
        if (burstJob != null || !shutterGestures) return
        // a film body shoots a burst only on a motor drive: not while winding by hand, not past the end of the roll
        if (filmBlocked || windOn) { filmNudge(); return }
        val start = shutterTick
        burstCount = 0
        burstJob = viewModelScope.launch {
            val began = System.currentTimeMillis()
            while (isActive && shutterTick - start < 200 && !filmOut) {
                val tick = shutterTick
                engine.captureBurstFrame(deviceOrientation, effectiveFilter, effectiveIntensity)
                val w = System.currentTimeMillis()
                while (shutterTick == tick && System.currentTimeMillis() - w < 700) delay(15)
                burstCount = shutterTick - start
                if (burstCount == 0 && System.currentTimeMillis() - began > 1600) {
                    toast(tx("이 설정(AI 최대 등)에서는 연속 촬영을 할 수 없습니다"))
                    break
                }
                delay(30)
            }
            burstJob = null
            finishBurst()
        }
    }

    fun stopBurst() {
        burstJob?.cancel(); burstJob = null
        finishBurst()
    }

    private fun finishBurst() {
        val n = burstCount
        burstCount = -1
        if (n > 0) toast(txf("연속 촬영 {0}장", n))
    }

    /** Half-press (반셔터) is holding focus + exposure. */
    var halfPressed by mutableStateOf(false); private set
    private var halfLockedByUs = false

    fun halfPress() {
        if (halfPressed || !shutterGestures) return
        halfPressed = true
        halfLockedByUs = !focusLocked
        if (halfLockedByUs) lockFocus(lastAf.first, lastAf.second)
    }

    /** Releases the half-press: [shoot] = finger lifted on the shutter, false = slid off (cancel). */
    fun halfRelease(shoot: Boolean) {
        if (!halfPressed) return
        halfPressed = false
        if (shoot) onShutterPressed()
        if (halfLockedByUs) viewModelScope.launch {
            delay(if (shoot) 1500 else 0)
            if (!halfPressed) clearFocusLock()
        }
    }

    /** Slide action: a one-off 3 s self-timer shot (the photo timer setting stays as it is). */
    fun timerShot(sec: Int = 3) {
        if (countdown > 0 || mode.isVideo) return
        if (filmBlocked) { filmNudge(); return }
        timerJob = viewModelScope.launch {
            for (i in sec downTo 1) { countdown = i; delay(1000) }
            countdown = 0
            shoot()
        }
    }

    /** Slide action: QuickTake that keeps recording after the finger lifts (tap the shutter to stop). */
    fun startLockedQuickTake() {
        if (!quickTakeAvailable || recording) return
        startQuickTake()
        quickLocked = true
    }
    fun startQuickTake() {
        if (!quickTakeAvailable || recording) return
        quickLocked = false
        engine.startQuickTake(deviceOrientation)
    }
    fun lockQuickTake() { if (recording && !mode.isVideo) quickLocked = true }
    fun stopQuickTake() {
        quickLocked = false
        if (!mode.isVideo) engine.stopRecording()
    }

    fun onShutterPressed() {
        if (recording && !mode.isVideo) { stopQuickTake(); return }
        if (mode.isVideo) {
            if (recording) engine.stopRecording() else { meter.stop(); engine.startRecording(deviceOrientation) }
            return
        }
        if (countdown > 0) { timerJob?.cancel(); countdown = 0; return }
        if (steadyJob != null) { steadyJob?.cancel(); steadyJob = null; waitingSteady = false; toast(tx("흔들림 대기를 취소했습니다")); return }
        if (intervalJob != null) { stopInterval(); toast(txf("인터벌 촬영 중지 · {0}장", intervalDone)); return }
        if (filmBlocked) { filmNudge(); return }
        if (tweaks.intervalSec > 0) { startInterval(); return }
        val t = photo.timerSec
        if (t > 0) {
            timerJob = viewModelScope.launch {
                for (i in t downTo 1) { countdown = i; delay(1000) }
                countdown = 0
                shoot()
            }
        } else {
            steadyThen { shoot() }
        }
    }

    // ---------------- 🧪 흔들림이 멈추면 촬영 (lab.steadyShot)
    private var steadyJob: Job? = null
    /** The shutter was pressed and waits for the phone to hold still. */
    var waitingSteady by mutableStateOf(false); private set

    /** Runs [action] at once, or (lab on, gyroscope present) once the phone has been still for 250 ms — at most 3 s later. */
    private fun steadyThen(action: () -> Unit) {
        if (!lab.steadyShot || sensors?.getDefaultSensor(android.hardware.Sensor.TYPE_GYROSCOPE) == null || gyroFast < STEADY_RAD_S) { action(); return }
        steadyJob = viewModelScope.launch {
            waitingSteady = true
            toast(tx("흔들림이 멈추면 찍습니다 · 셔터를 다시 누르면 취소"), 1600)
            val start = android.os.SystemClock.elapsedRealtime()
            var calmSince = 0L
            while (true) {
                val now = android.os.SystemClock.elapsedRealtime()
                if (gyroFast < STEADY_RAD_S) { if (calmSince == 0L) calmSince = now; if (now - calmSince >= 250) break } else calmSince = 0L
                if (now - start > 3000) { toast(tx("흔들림이 멈추지 않아 그대로 찍었습니다")); break }
                delay(20)
            }
            waitingSteady = false; steadyJob = null
            action()
        }
    }

    // ---------------- 🧪 소리로 촬영 (lab.soundShutter)
    private val soundTrigger = dev.procam.media.SoundTrigger { main.post { onLoudSound() } }
    private var lastSoundShot = 0L
    private var soundFailNoted = false

    /** Listen only while the option is on, the camera is in front, in a photo mode and not recording. */
    private fun syncSoundTrigger() {
        val want = lab.soundShutter && resumed && !recording && !mode.isVideo
        if (!want) { if (soundTrigger.active) soundTrigger.stop(); return }
        if (soundTrigger.active) return
        if (soundTrigger.failed) {
            if (!soundFailNoted) { soundFailNoted = true; toast(tx("마이크를 열 수 없어 소리로 촬영을 쓸 수 없습니다")) }
            return
        }
        if (!soundTrigger.start(getApplication()) && !soundFailNoted) { soundFailNoted = true; toast(tx("마이크 권한이 없어 소리로 촬영을 쓸 수 없습니다")) }
    }

    private fun onLoudSound() {
        if (!lab.soundShutter || !resumed || recording || mode.isVideo) return
        if (countdown > 0 || intervalJob != null || steadyJob != null || nightProgress != null || filmBlocked) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastSoundShot < 3000) return          // the shutter sound itself must not take the next photo
        lastSoundShot = now
        toast(tx("소리를 듣고 찍었습니다"), 1200)
        onShutterPressed()
    }

    // ---------------- 남은 저장 공간
    /** Free bytes on the phone's storage (-1 = unknown). */
    var freeBytes by mutableLongStateOf(-1L); private set
    fun refreshStorage() { freeBytes = dev.procam.media.StorageInfo.freeBytes() }
    private fun checkStorage() {
        refreshStorage()
        if (recording && freeBytes in 0 until dev.procam.media.StorageInfo.STOP_BYTES) {
            if (mode.isVideo) engine.stopRecording() else stopQuickTake()
            toast(tx("저장 공간이 부족해 녹화를 멈추고 저장했습니다"), 5000)
        }
    }
    /** About how many more photos fit with the current size and format. */
    val photosLeft: Long get() {
        val spec = activeSpec
        val px = (spec?.jpegSize ?: spec?.rawSize)?.let { it.width.toLong() * it.height } ?: 12_000_000L
        val one = dev.procam.media.StorageInfo.photoBytes(px, photo.format, photo.jpegQuality)
        return if (freeBytes <= 0 || one <= 0) 0 else ((freeBytes - dev.procam.media.StorageInfo.STOP_BYTES).coerceAtLeast(0) / one)
    }
    /** Seconds of video that still fit with the current video settings (QuickTake / photo session: about FHD). */
    val videoSecondsLeft: Long get() {
        val br = activeSpec?.video?.recorder?.bitrate
            ?: VideoRecorder.bitrateFor(video.codec.mime, video.width, video.height, video.fps, video.bitrate.bitsPerPixel, false)
        val file = dev.procam.media.StorageInfo.videoSeconds(freeBytes, br)
        val r = activeSpec?.video?.recorder
        return if (r?.lapse == true) file * LapseMath.speedUp(r.lapseSec, r.playFps) else file
    }

    // ---------------- 발열 경고 (assist.heatWarn)
    private val power = app.getSystemService(android.os.PowerManager::class.java)
    private var lastHeatToast = 0L
    private val thermalListener = android.os.PowerManager.OnThermalStatusChangedListener { st -> main.post { onThermal(st) } }
    /** System thermal status (PowerManager.THERMAL_STATUS_*). */
    var thermal by mutableIntStateOf(0); private set
    private fun onThermal(st: Int) {
        thermal = st
        if (!assist.heatWarn) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (st >= android.os.PowerManager.THERMAL_STATUS_CRITICAL && recording) {
            if (mode.isVideo) engine.stopRecording() else stopQuickTake()
            toast(tx("휴대폰이 너무 뜨거워 녹화를 멈추고 저장했습니다. 잠시 식혀 주세요"), 6000)
            lastHeatToast = now
        } else if (st >= android.os.PowerManager.THERMAL_STATUS_SEVERE && now - lastHeatToast > 60_000) {
            toast(tx("휴대폰이 뜨겁습니다. 녹화·연속 촬영을 줄이고 잠시 식혀 주세요"), 5000)
            lastHeatToast = now
        }
    }

    // ---------------- 블루투스 리모컨 · 이어폰 버튼 (assist.remoteKeys)
    /** Media / headset keys press the shutter; the focus (half-press) key locks focus + exposure. false = not ours. */
    fun onRemoteKey(code: Int, down: Boolean, repeat: Int): Boolean {
        if (!assist.remoteKeys) return false
        return when (code) {
            android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, android.view.KeyEvent.KEYCODE_HEADSETHOOK,
            android.view.KeyEvent.KEYCODE_MEDIA_PLAY, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                if (down && repeat == 0) onShutterPressed()
                true
            }
            android.view.KeyEvent.KEYCODE_FOCUS -> {
                if (down && repeat == 0 && !focusLocked && !mode.isVideo) { focusKeyLocked = true; lockFocus(lastAf.first, lastAf.second) }
                if (!down && focusKeyLocked) { focusKeyLocked = false; viewModelScope.launch { delay(1500); clearFocusLock() } }
                true
            }
            else -> false
        }
    }

    private var focusKeyLocked = false

    // ---------------- 촬영자 정보 (EXIF Artist / Copyright, JPEG)
    fun updateOwner(artist: String, copyright: String) {
        photo = photo.copy(artist = artist, copyright = copyright); prefs.savePhoto(photo)
        engine.exifArtist = artist; engine.exifCopyright = copyright
    }

    /** 🧪 인터벌 중 화면 어둡게: CameraActivity dims the window while this is true and nobody touches the screen. */
    val dimForInterval: Boolean get() = lab.intervalDim && intervalDone >= 0

    // ---------------- interval shooting (time-lapse stills)
    private var intervalJob: Job? = null
    /** Photos taken in the running interval session (-1 = not running). */
    var intervalDone by mutableIntStateOf(-1); private set
    /** Seconds until the next interval photo. */
    var intervalNext by mutableIntStateOf(0); private set
    val intervalTotal: Int get() = tweaks.intervalCount

    /** Something is running that must not be cut off by 자동 종료 (recording, interval, timer, saving, a RealConnect viewer). */
    val busyForAutoOff: Boolean get() = recording || intervalDone >= 0 || countdown > 0 || processing > 0 || remoteViewer != null

    private fun startInterval() {
        val every = tweaks.intervalSec
        val total = tweaks.intervalCount
        intervalDone = 0
        intervalJob = viewModelScope.launch {
            while (total == 0 || intervalDone < total) {
                if (mode.isVideo || filmBlocked) break
                shoot()
                intervalDone++
                if (total != 0 && intervalDone >= total) break
                for (i in every downTo 1) { intervalNext = i; delay(1000) }
            }
            val n = intervalDone
            intervalJob = null; intervalDone = -1; intervalNext = 0
            toast(txf("인터벌 촬영 완료 · {0}장", n))
        }
    }

    fun stopInterval() {
        intervalJob?.cancel(); intervalJob = null
        intervalDone = -1; intervalNext = 0
    }

    private fun shoot() {
        if (!mode.isVideo && filmBlocked) { filmNudge(); return }
        if (mode == CaptureMode.NIGHT) {
            if (nightProgress != null) return
            engine.captureNight(deviceOrientation, effectiveFilter, effectiveIntensity, onTripod, photo.nightBright, previewLuma)
        } else if (wantsScreenFlash()) {
            // Front camera: light the face with a white screen at full brightness, let AE settle on it, then shoot.
            screenFlash = true
            viewModelScope.launch {
                delay(650)
                val tick = shutterTick
                engine.capture(deviceOrientation, effectiveFilter, effectiveIntensity)
                val start = System.currentTimeMillis()
                while (shutterTick == tick && System.currentTimeMillis() - start < 2500) delay(30)
                delay(if (yuvMerge) 700 else 250)
                screenFlash = false
            }
        } else {
            engine.capture(deviceOrientation, effectiveFilter, effectiveIntensity)
        }
    }

    val screenFlashAvailable: Boolean get() = lens?.let { it.isFront && !it.hasFlash } == true && !mode.isVideo && photo.screenFlash
    private fun wantsScreenFlash(): Boolean = screenFlashAvailable && when (manual.flash) {
        FlashMode.ON -> true
        FlashMode.AUTO -> liveInfo.iso >= 800 || previewLuma < 0.12f
        else -> false
    }
    private val yuvMerge: Boolean get() = activeSpec?.yuvSize != null

    // ---------------- 초기화 (설정 › 정보 · 초기화)
    fun resetShooting() {
        if (recording) return
        prefs.removeShooting()
        photo = prefs.loadPhoto(); video = prefs.loadVideo(); tweaks = prefs.loadTweaks()
        filterId = prefs.filterId; filterIntensity = prefs.filterIntensity; customParams = prefs.loadCustom()
        virtualF = prefs.virtualF; virtualFPhoto = prefs.virtualFPhoto; virtualFManual = prefs.virtualFManual
        videoProgram = prefs.videoProgram
        slrProgram = prefs.slrProgram
        manual = manualFor(mode, ManualSettings(zoom = manual.zoom))
        engine.updateTweaks(effTweaks, assist.shutterSound)
        pushFilter(); pushBokeh(); pickMic()
        reconfigure()
        toast(tx("촬영 설정을 초기화했습니다"))
    }
    fun resetPresets() {
        prefs.removePresets()
        userPresets = prefs.loadUserPresets(); videoPresets = prefs.loadVideoPresets()
        if (presetById(filterId) == null) selectFilter(FilterPresets.ORIGINAL.id) else pushFilter()
        toast(tx("프리셋을 초기화했습니다"))
    }
    /** Everything back to a fresh install; the app restarts so every screen reads the defaults. */
    fun resetAll(restart: () -> Unit) {
        if (recording) return
        SystemLabs.restoreAll(getApplication())   // 실험실 시스템 값: put the phone's own values back before the switches are forgotten
        LockCamera.setEnabled(getApplication(), false)
        prefs.clearAll()
        restart()
    }

    fun toast(msg: String, ms: Long = 2600) {
        message = msg
        toastJob?.cancel()
        toastJob = viewModelScope.launch { delay(ms); message = null }
    }

    fun deviceInfo(): String = lenses.joinToString("\n\n") { it.describe() }

    // ---------------- zoom stops (0.6x / 1x / 2x / 3x / 5x / 10x)
    /** The camera was picked by id (a physical sub-lens or a hidden id): fixed field of view, no lens switching. */
    val lensFixed: Boolean get() = lens?.let { !it.isFront && (it.isPhysical || it.hidden) } == true

    /** Fields of view for the lens picker: ultra-wide … telephoto, independent of the camera currently open. */
    fun focalStops(): List<FocalStop> {
        val backs = lenses.filter { !it.isFront && !it.isPhysical && !it.hidden }.ifEmpty { lenses.filter { !it.isFront && !it.isPhysical } }
        if (backs.isEmpty()) return emptyList()
        val minRel = backs.minOf { it.relZoom * it.zoomRange.lower }
        val maxRel = backs.maxOf { it.relZoom * it.zoomRange.upper }
        val mainMm = lenses.filter { !it.isFront }.minByOrNull { abs(it.relZoom - 1f) }?.equivFocal?.takeIf { it > 0f } ?: 24f
        val optics = lenses.filter { !it.isFront }.map { it.relZoom }
        return (listOf((minRel * 10).toInt() / 10f) + listOf(1f, 2f, 3f, 5f, 10f))
            .filter { it >= minRel - 0.01f && it <= maxRel + 0.01f }.distinct().sorted()
            .map { t ->
                val optical = optics.any { abs(it - t) / t < 0.1f }
                FocalStop(
                    t, LensCaps.fmtZoom(t),
                    when { t < 0.9f -> tx("초광각"); t < 1.5f -> tx("광각"); else -> tx("망원") } + if (optical) "" else tx(" (크롭)"),
                    (mainMm * t).roundToInt(), optical,
                )
            }
    }

    /** 35 mm-equivalent focal length of the main (1×) back lens. */
    val mainMm: Float get() = lenses.filter { !it.isFront }.minByOrNull { abs(it.relZoom - 1f) }?.equivFocal?.takeIf { it > 0f } ?: 24f

    /** Relative zoom [rel] as a 35 mm-equivalent focal length (front camera: its own focal length). */
    fun mmOf(rel: Float): Int = (if (lens?.isFront == true) (lens?.equivFocal ?: 24f) * rel / (lens?.relZoom ?: 1f) else mainMm * rel).roundToInt()
    /** Relative zoom of a 35 mm-equivalent focal length (inverse of [mmOf], without its rounding: the 50 key lands on 50, not 51). */
    fun relOfMm(mm: Int): Float = if (mm == mmOf(1f)) 1f   // the lens's own key stays exactly 1× (22 on a 22.4 mm main)
        else mm / (if (lens?.isFront == true) (lens?.equivFocal ?: 24f) / (lens?.relZoom ?: 1f) else mainMm).coerceAtLeast(1f)

    /** Field of view [t] through the automatic lens system (leaves a physical / hidden id or the front camera). */
    fun pickFocal(t: Float) {
        if (recording) return
        val pool = dialLenses().filter { covers(it, t) && it.id !in failedLensIds }
        val best = pool.filter { it.logical && !it.hidden }.minByOrNull { it.id.toIntOrNull() ?: 99 }
            ?: pool.filter { !it.hidden }.maxByOrNull { it.relZoom } ?: pool.maxByOrNull { it.relZoom } ?: return
        selectLens(best.id, t / best.relZoom)
    }

    fun zoomStops(): List<ZoomStop> {
        val cur = lens ?: return emptyList()
        if (cur.isFront) {
            val r = cur.zoomRange
            return listOfNotNull(
                if (r.lower < 0.95f) ZoomStop(LensCaps.fmtZoom(r.lower), cur.id, r.lower, r.lower) else null,
                ZoomStop("1", cur.id, 1f, 1f),
            )
        }
        // Physical sub-lenses are chosen explicitly in settings; the zoom buttons use real camera ids.
        if (cur.isPhysical) return listOf(ZoomStop(cur.shortName.removeSuffix("x"), cur.id, 1f, cur.relZoom))
        val backs = lenses.filter { !it.isFront && !it.isPhysical }
        if (backs.isEmpty()) return emptyList()
        val minRel = backs.minOf { it.relZoom * it.zoomRange.lower }
        val maxRel = backs.maxOf { it.relZoom * it.zoomRange.upper }
        val targets = (listOf((minRel * 10).toInt() / 10f) + listOf(1f, 2f, 3f, 5f, 10f))
            .filter { it >= minRel - 0.01f && it <= maxRel + 0.01f }.distinct().sorted()
        return targets.mapNotNull { t ->
            fun ok(l: LensCaps) = t >= l.relZoom * l.zoomRange.lower - 0.01f && t <= l.relZoom * l.zoomRange.upper + 0.01f
            val chosen = when {
                cur.logical && ok(cur) -> cur
                else -> backs.firstOrNull { abs(it.relZoom - t) / t < 0.1f && ok(it) }
                    ?: (if (ok(cur)) cur else null)
                    ?: backs.filter { ok(it) && it.relZoom <= t + 0.01f }.maxByOrNull { it.relZoom }
            } ?: return@mapNotNull null
            ZoomStop(LensCaps.fmtZoom(t), chosen.id, t / chosen.relZoom, t)
        }
    }

    companion object {
        const val CUSTOM_ID = "custom"
        /** 🧪 흔들림이 멈추면 촬영: the phone counts as steady below this turn rate (rad/s, fast gyro average). */
        const val STEADY_RAD_S = 0.05f
    }

    val currentRelativeZoom: Float get() = (lens?.relZoom ?: 1f) * manual.zoom

    /** 엑스퍼트 theme, photo modes, not recording: digital zoom becomes a bright-line frame ([dev.procam.camera.FrameZoom]). */
    val frameZoomAllowed: Boolean get() = lab.frameZoom && dev.procam.ui.Themes.skin == dev.procam.ui.Skin.EXPERT && mode.isStill && !recording
    /**
     * Frames stop at the next optical lens (in the current lens's zoom; 0 = frames off): the S24 Ultra's 75 key is past the
     * 3× telephoto, so it really zooms there and the still comes from the telephoto instead of a crop of the wide sensor.
     */
    val frameLimit: Float get() {
        val l = lens ?: return 0f
        if (!frameZoomAllowed) return 0f
        // listed back lenses + the logical camera's own lenses (the S24 Ultra's telephoto is only inside camera 0)
        val optics = lenses.filter { !it.isFront }.map { it.relZoom } + lenses.flatMap { c -> c.subMm.map { it / mainMm } }
        val next = optics.filter { it > l.relZoom * 1.05f }.minOrNull() ?: return Float.POSITIVE_INFINITY
        return next / l.relZoom
    }
    /** The photo's zoom over the lens's own view while the frame is shown (null = the picture itself is zoomed). */
    val frameZoom: Float? get() {
        val l = lens ?: return null
        return manual.zoom.takeIf { dev.procam.camera.FrameZoom.framed(frameLimit, l.isFront, l.equivFocal, it) }
    }

    // ---------------- 실험실
    fun updateLab(l: LabSettings) {
        if (l.soundShutter && !lab.soundShutter) { soundTrigger.failed = false; soundFailNoted = false }
        lab = l; prefs.saveLab(l)
        syncSoundTrigger()
        if (!recording && mode !in modes) changeMode(modes[1])
        if (!l.labPresets && currentPreset.category == FilterCategory.LAB) selectFilter(FilterPresets.ORIGINAL.id)
    }

    /** Bumped when the system labs were put back, so the Labs page re-reads the saved / current values. */
    var sysLabTick by mutableIntStateOf(0); private set
    /** 실험실 › 모두 되돌리기: the four system-side labs off and every value RealCam saved written back. */
    fun revertSystemLabs() {
        updateLab(lab.copy(maxBright = false, perfHold = false, sysAnim = false, sysDnd = false))
        val ok = SystemLabs.restoreAll(getApplication())
        sysLabTick++
        toast(if (ok) tx("시스템 값을 모두 원래대로 되돌렸습니다") else tx("일부 값을 되돌리지 못했습니다. 실험실의 안내대로 직접 되돌려 주세요"), 4000)
    }

    // ---------------- 실험실 film (classic themes): roll count, winding, developing
    /** Shots on the roll in the camera (kept across launches). */
    var filmShots by mutableIntStateOf(prefs.filmShots); private set
    /** The next frame is wound on (false = wind before the next shot). */
    var filmWound by mutableStateOf(prefs.filmWound); private set
    /** Film change running (0 → 1): the crank / swipe in progress; the frame counter runs back with it. */
    var filmChange by mutableFloatStateOf(0f); private set
    /** Bumped when a blocked shutter is pressed, so the film control can shake and the hint show again. */
    var filmNudgeTick by mutableIntStateOf(0); private set
    val filmOn: Boolean get() = lab.filmRoll && dev.procam.ui.Themes.skin.filmBody
    val windOn: Boolean get() = lab.filmWind && dev.procam.ui.Themes.skin.filmBody
    /** Frames on a roll: half frame twice as many, the instant camera an 8-shot pack. */
    val rollSize: Int get() = when (dev.procam.ui.Themes.skin) {
        dev.procam.ui.Skin.INSTANT -> 8
        dev.procam.ui.Skin.HALF -> lab.rollSize * 2
        else -> lab.rollSize
    }
    /** The roll is finished: change the film before the next photo. Winding is never asked for then (they never overlap). */
    val filmOut: Boolean get() = filmOn && filmShots >= rollSize && !mode.isVideo
    /** The last photo is not wound on yet. */
    val needsWind: Boolean get() = windOn && !filmWound && !filmOut && !mode.isVideo
    val filmBlocked: Boolean get() = filmOut || needsWind
    /** 현상 기다리기: the gallery thumbnail stays hidden until the roll is finished. */
    val thumbHidden: Boolean get() = lab.develop && filmOn && !filmOut
    /** What the classic frame counters show: the roll's count while the roll is on (running back during a change). */
    val filmCounter: Int get() = if (filmOn) kotlin.math.round(filmShots * (1f - filmChange)).toInt() else shutterTick

    fun windFilm() { if (!filmWound) { filmWound = true; prefs.filmWound = true } }
    fun setFilmChangeProgress(p: Float) { if (filmOut) filmChange = p.coerceIn(0f, 1f) }
    /** New roll / pack in: count back to 0, the first frame ready. */
    fun loadNewFilm() {
        filmShots = 0; prefs.filmShots = 0
        filmWound = true; prefs.filmWound = true
        filmChange = 0f
        toast(txf("새 필름 · {0}장", rollSize))
    }
    fun filmNudge() {
        filmNudgeTick++
        toast(if (filmOut) tx("필름을 갈아주세요") else tx("필름을 감아주세요"))
    }
    internal fun onFilmShot() {
        if (mode.isVideo || recording) return
        if (filmOn) { filmShots++; prefs.filmShots = filmShots }
        if (windOn && !filmOut) { filmWound = false; prefs.filmWound = false }
    }

    // ---------------- gallery thumbnail
    private fun loadThumb(uri: Uri) {
        val session = lockSession
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                try { getApplication<Application>().contentResolver.loadThumbnail(uri, Size(256, 256), null) } catch (_: Throwable) { null }
            }
            if (bmp != null && session == lockSession) lastThumb = bmp
        }
    }
}

/** Modes whose 조리개 control becomes the virtual aperture on a fixed-aperture lens. */
private val VA_PRO_MODES = setOf(CaptureMode.APERTURE, CaptureMode.MANUAL)
