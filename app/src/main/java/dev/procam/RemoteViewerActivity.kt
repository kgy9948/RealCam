package dev.procam

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.procam.remote.RemoteClient
import dev.procam.remote.RemoteFinder
import dev.procam.remote.RemoteProto
import org.json.JSONObject

/**
 * RealConnect, viewer side: shows another phone's RealCam preview and controls it over the local network.
 * A separate activity so the camera of this device is closed meanwhile and the screen may rotate (tablets).
 */
class RemoteViewerActivity : ComponentActivity() {
    /** A scanned / passed pairing link waiting to be connected. */
    private var link by mutableStateOf<String?>(null)
    private var viewer: RemoteViewerModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBars.setup(window)
        SystemBars.icons(window, false)   // RealConnect is always dark behind the bars
        applyBars()
        Prefs(this).applyTheme()   // RealConnect is drawn in this device's theme
        if (savedInstanceState == null) link = intent?.getStringExtra(EXTRA_LINK)
        setContent {
            val pal = dev.procam.ui.Themes.p
            MaterialTheme(colorScheme = darkColorScheme(primary = pal.accent, secondary = pal.accent)) {
                val model: RemoteViewerModel = viewModel()
                viewer = model
                val l = link
                androidx.compose.runtime.LaunchedEffect(l) { if (l != null) { model.connectLink(l); link = null } }
                dev.procam.ui.RemoteViewerScreen(model, onClose = { finish() }, onCamera = { keepViewerOnly -> toCamera(keepViewerOnly) })
            }
        }
        FreeDroidWarn.korean = { !L.en }
        FreeDroidWarn.attach(this, savedInstanceState, { dev.procam.ui.warnColors() }, { link == null && viewer?.status == RemoteViewerModel.Status.IDLE }, intent?.getBooleanExtra(CameraActivity.EXTRA_ICON, false) == true)
    }

    private fun applyBars() = Prefs(this).loadAssist().let { SystemBars.apply(window, it.hideStatusBar, it.hideNavBar) }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyBars()
    }

    override fun onResume() {
        super.onResume()
        applyBars()
        // 정보 · 업데이트 tab: a newer release shows a dot on the gear; installing continues after "allow" in Settings
        UpdateCheck.check(this)
        UpdateInstall.onResume(this)
    }

    override fun onStart() {
        super.onStart()
        LockCamera.fullAppWasInFront = false
    }

    override fun onStop() {
        super.onStop()
        if (!isFinishing && LockCamera.lockedOrOff(this)) LockCamera.fullAppWasInFront = true
    }

    /** 촬영 모드로 전환: back to (or into) the camera; [keepViewerOnly] false also stops opening straight into RealConnect. */
    private fun toCamera(keepViewerOnly: Boolean) {
        if (!keepViewerOnly) Prefs(this).viewerOnly = false
        startActivity(Intent(this, CameraActivity::class.java).putExtra(CameraActivity.EXTRA_CAMERA, true)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_LINK)?.let { link = it }
    }

    companion object {
        const val EXTRA_LINK = "dev.procam.remote.LINK"

        fun open(ctx: Context, link: String?, icon: Boolean = false) = LockCamera.guard(ctx) {
            val i = Intent(ctx, RemoteViewerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (link != null) i.putExtra(EXTRA_LINK, link)
            i.putExtra(CameraActivity.EXTRA_ICON, icon)
            if (ctx !is android.app.Activity) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
        }
    }
}

/** RealConnect 화질: long side of the preview frames and their JPEG quality. */
enum class RcQuality(val label: String, val note: String, val long: Int, val q: Int) {
    LOW(tx("절약"), tx("640px · 약 0.5~1 Mbps"), 640, 55),
    MID(tx("보통"), tx("960px · 약 1~3 Mbps"), 960, 72),
    HIGH(tx("고화질"), tx("1280px · 약 3~6 Mbps"), 1280, 85),
}
/** Preview frame rates the viewer can ask for. */
val RC_FPS = listOf(10, 15, 24, 30)
/** Review time after a shot, in seconds (0 = off, −1 = until tapped). */
val RC_REVIEW = listOf(0, 2, 4, -1)
/** 촬영 시 이 기기에 저장. */
enum class RcSave(val label: String, val note: String) {
    OFF(tx("저장 안 함"), tx("사진은 카메라 폰에만 저장됩니다")),
    PREVIEW(tx("미리보기 크기"), tx("긴 변 2048px JPEG를 이 기기의 Pictures/RealConnect에 저장")),
    ORIGINAL(tx("원본"), tx("카메라 폰에 저장된 JPEG를 그대로 받아 Pictures/RealConnect에 저장 (RAW는 미리보기 크기)")),
}

/** A picture of the camera phone's RealCam folder, as RealConnect received it. */
data class RemoteShot(val id: String, val video: Boolean, val name: String, val taken: Long, val bmp: Bitmap)

/** Viewer state: discovery list, connection, latest frame and camera state. */
class RemoteViewerModel(app: Application) : AndroidViewModel(app), dev.procam.ui.InfoLink {
    enum class Status { IDLE, CONNECTING, CONNECTED }

    private val main = Handler(Looper.getMainLooper())
    private val prefs = Prefs(app)

    var status by mutableStateOf(Status.IDLE); private set
    var error by mutableStateOf<String?>(null); private set
    /** The camera phone runs another RealCam version: who should update (shown over the picture until closed). */
    var versionNote by mutableStateOf<String?>(null); private set
    /** True when it is this device that is older (the note then offers the download). */
    var selfOlder by mutableStateOf(false); private set
    fun closeVersionNote() { versionNote = null }
    /** Which phone should update, from the camera phone's RealCam version ("" = 1.0.4 or older). */
    /** The connected camera phone's RealCam version ("" = 1.0.4 or older, null = not connected yet). */
    var cameraVersion by mutableStateOf<String?>(null); private set
    internal fun applyCameraVersion(version: String) {
        cameraVersion = version
        val mine = dev.procam.UpdateCheck.current
        selfOlder = mine.isNotBlank() && RemoteProto.olderApp(mine, version)
        versionNote = when {
            mine.isBlank() -> null
            RemoteProto.olderApp(version, mine) ->
                txf("카메라 폰의 RawEye({0})이 이 기기({1})보다 이전 버전입니다. 카메라 폰에서 설정 › 정보 › 업데이트로 최신 버전을 받으세요.",
                    version.ifBlank { tx("1.0.4 이하") }, mine)
            selfOlder -> txf("이 기기의 RawEye({0})이 카메라 폰({1})보다 이전 버전입니다. 최신 버전으로 업데이트하세요.", mine, version)
            else -> null
        }
    }
    override var cameraName by mutableStateOf(""); private set
    var frame by mutableStateOf<Bitmap?>(null); private set
    var frameAt by mutableStateOf(0L); private set
    var state by mutableStateOf<JSONObject?>(null); private set
    var found by mutableStateOf<List<RemoteFinder.Found>>(emptyList()); private set
    /** The last camera connected to (for one-tap reconnect). */
    var last by mutableStateOf(prefs.remoteLast?.let { RemoteProto.Link.parse(it) }); private set

    private var pending: RemoteProto.Link? = null

    // ---- RealConnect settings of this (viewer) device
    var quality by mutableStateOf(prefs.rcQuality); private set
    var fps by mutableIntStateOf(prefs.rcFps); private set
    var save by mutableStateOf(prefs.rcSave); private set
    var reviewSec by mutableIntStateOf(prefs.rcReview); private set
    var saver by mutableStateOf(prefs.rcSaver); private set
    var reconnect by mutableStateOf(prefs.rcReconnect); private set
    var keepOn by mutableStateOf(prefs.rcKeepOn); private set
    var viewerOnly by mutableStateOf(prefs.viewerOnly); private set
    fun updateQuality(q: RcQuality) { quality = q; prefs.rcQuality = q; pushStream() }
    fun updateFps(f: Int) { fps = f; prefs.rcFps = f; pushStream() }
    fun updateSave(v: RcSave) { save = v; prefs.rcSave = v; pushReview() }
    fun updateReview(sec: Int) { reviewSec = sec; prefs.rcReview = sec; pushReview() }
    fun updateSaver(on: Boolean) { saver = on; prefs.rcSaver = on; pushStream() }
    fun updateReconnect(on: Boolean) { reconnect = on; prefs.rcReconnect = on }
    fun updateKeepOn(on: Boolean) { keepOn = on; prefs.rcKeepOn = on }

    // ---- RealConnect 실험실 (this viewer only, all off by default)
    var labPeak by mutableStateOf(prefs.rcLab("peak")); private set
    var labZebra by mutableStateOf(prefs.rcLab("zebra")); private set
    var labHist by mutableStateOf(prefs.rcLab("hist")); private set
    var labGrid by mutableStateOf(prefs.rcLab("grid")); private set
    var labMirror by mutableStateOf(prefs.rcLab("mirror")); private set
    var labPinch by mutableStateOf(prefs.rcLab("pinch")); private set
    var labBuzz by mutableStateOf(prefs.rcLab("buzz")); private set
    /** 원격 인터벌 촬영: seconds between shots (0 = off); started from the live screen. */
    var labInterval by mutableIntStateOf(prefs.rcLabInterval); private set
    fun updateLab(key: String, on: Boolean) {
        prefs.setRcLab(key, on)
        when (key) {
            "peak" -> labPeak = on; "zebra" -> labZebra = on; "hist" -> labHist = on; "grid" -> labGrid = on
            "mirror" -> labMirror = on; "pinch" -> labPinch = on; "buzz" -> labBuzz = on
        }
        if (!labPeak && !labZebra) overlay = null
        if (!labHist) histogram = null
    }
    fun updateLabInterval(sec: Int) {
        labInterval = sec; prefs.rcLabInterval = sec
        if (sec == 0) stopInterval()
    }
    fun labsOff() {
        listOf("peak", "zebra", "hist", "grid", "mirror", "pinch", "buzz").forEach { updateLab(it, false) }
        updateLabInterval(0)
    }
    val labCount: Int get() = listOf(labPeak, labZebra, labHist, labGrid, labMirror, labPinch, labBuzz, labInterval > 0).count { it }

    /** Focus peaking / zebra overlay (same orientation as [frame]) and the 64-bin luma histogram. */
    var overlay by mutableStateOf<Bitmap?>(null); private set
    var histogram by mutableStateOf<IntArray?>(null); private set
    private val analyzing = java.util.concurrent.atomic.AtomicBoolean(false)
    private val analyzer = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "RawEye-viewer-analysis").apply { isDaemon = true } }
    /** Works on the newest frame only: a frame that arrives while the last one is still being looked at is skipped. */
    private fun analyze(bmp: Bitmap) {
        val peak = labPeak; val zebra = labZebra; val hist = labHist
        if (!peak && !zebra && !hist) return
        if (!analyzing.compareAndSet(false, true)) return
        analyzer.execute {
            try {
                val r = dev.procam.remote.FrameAnalysis.run(bmp, peak, zebra, hist)
                post { if (labPeak || labZebra) overlay = r.overlay; if (labHist) histogram = r.hist }
            } catch (_: Throwable) {
            } finally { analyzing.set(false) }
        }
    }

    /** Tests: the analysis of [bmp] right away (the real one runs off the main thread on each frame). */
    internal fun analyzeNowForTest(bmp: Bitmap) {
        val r = dev.procam.remote.FrameAnalysis.run(bmp, labPeak, labZebra, labHist)
        overlay = r.overlay; histogram = r.hist
    }

    var intervalOn by mutableStateOf(false); private set
    var intervalShots by mutableIntStateOf(0); private set
    private val intervalTick = object : Runnable {
        override fun run() {
            if (!intervalOn || status != Status.CONNECTED || labInterval <= 0) { intervalOn = false; return }
            // a video mode's shutter would start / stop recording: wait instead
            if (state?.optBoolean("video") != true && state?.optBoolean("busy") != true) { send("shutter"); intervalShots++ }
            main.postDelayed(this, labInterval * 1000L)
        }
    }
    fun toggleInterval() {
        if (intervalOn) { stopInterval(); return }
        if (labInterval <= 0 || status != Status.CONNECTED) return
        intervalOn = true; intervalShots = 0
        main.post(intervalTick)
    }
    private fun stopInterval() { intervalOn = false; main.removeCallbacks(intervalTick) }

    private fun buzz() {
        runCatching {
            val v = getApplication<Application>().getSystemService(android.os.VibratorManager::class.java)?.defaultVibrator ?: return
            v.vibrate(android.os.VibrationEffect.createWaveform(longArrayOf(0, 180, 120, 180, 120, 380), -1))
        }
    }
    fun updateViewerOnly(on: Boolean) { viewerOnly = on; prefs.viewerOnly = on }
    fun updateSkin(s: dev.procam.ui.Skin) { dev.procam.ui.Themes.skin = s; prefs.skin = s }
    fun forgetLast() { prefs.remoteLast = null; last = null }

    /** Whether the current DISP screen shows the live picture (the camera then stops sending it, if [saver]). */
    private var liveWanted = true
    fun setLiveWanted(on: Boolean) { if (on != liveWanted) { liveWanted = on; pushStream() } }
    private fun pushStream() {
        if (status != Status.CONNECTED) return
        send("stream", null, mapOf("q" to quality.q, "long" to quality.long, "fps" to fps, "live" to (liveWanted || !saver)))
    }
    private fun pushReview() {
        if (status != Status.CONNECTED) return
        send("review", when { save == RcSave.ORIGINAL -> "full"; save == RcSave.PREVIEW || reviewSec != 0 -> "preview"; else -> "off" })
    }

    // ---- the shot just taken (review), what was saved here, the link's rate
    var shot by mutableStateOf<RemoteShot?>(null); private set
    var shotSavedAs by mutableStateOf<String?>(null); private set
    var savedCount by mutableIntStateOf(0); private set
    fun closeReview() { shot = null }
    var rateKbps by mutableIntStateOf(0); private set
    var rateFps by mutableIntStateOf(0); private set
    var connectedAt by mutableLongStateOf(0L); private set
    val host: String? get() = client.connectedHost
    var reconnecting by mutableStateOf(false); private set
    private var tries = 0
    private var lastBytes = 0L
    private var lastFrames = 0L
    private val rateTick = object : Runnable {
        override fun run() {
            if (status != Status.CONNECTED) return
            val b = client.bytesIn.get(); val f = client.framesIn.get()
            rateKbps = ((b - lastBytes) * 8 / 1000).toInt(); rateFps = (f - lastFrames).toInt()
            lastBytes = b; lastFrames = f
            main.postDelayed(this, 1000)
        }
    }

    /** Writes a received shot to this device's Pictures/RealConnect (no storage permission needed for own files). */
    private fun saveShot(name: String, data: ByteArray, at: Int): String? = try {
        val cr = getApplication<Application>().contentResolver
        val file = "RC_" + name.replace(Regex("[^A-Za-z0-9_.-]"), "_")
        val v = android.content.ContentValues().apply {
            put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, file)
            put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/RealConnect")
            put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = cr.insert(android.provider.MediaStore.Images.Media.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY), v)
        if (uri == null) null else {
            cr.openOutputStream(uri)?.use { it.write(data, at, data.size - at) }
            v.clear(); v.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0); cr.update(uri, v, null, null)
            "Pictures/RealConnect/$file"
        }
    } catch (_: Throwable) { null }

    // RealConnect gallery (DISP → 최근 사진)
    var gallery by mutableStateOf<List<RemoteShot>>(emptyList()); private set
    var galleryTotal by mutableStateOf(-1); private set
    var galleryLoading by mutableStateOf(false); private set
    var big by mutableStateOf<RemoteShot?>(null); private set
    fun requestGallery() { gallery = emptyList(); galleryTotal = -1; galleryLoading = true; send("gallery") }
    fun openShot(s: RemoteShot) { big = s; send("photo", s.id) }
    fun closeShot() { big = null }

    private val client: RemoteClient = RemoteClient(object : RemoteClient.Listener {
        override fun onConnected(cameraName: String) = post {
            this@RemoteViewerModel.cameraName = cameraName
            status = Status.CONNECTED
            error = null
            reconnecting = false; tries = 0
            connectedAt = System.currentTimeMillis()
            lastBytes = client.bytesIn.get(); lastFrames = client.framesIn.get()
            main.removeCallbacks(rateTick); main.postDelayed(rateTick, 1000)
            pushStream(); pushReview()
            pending?.let { l ->
                val saved = l.copy(name = cameraName)
                prefs.remoteLast = saved.toUri()
                last = saved
            }
        }
        override fun onCameraVersion(version: String) = post { applyCameraVersion(version) }
        override fun onFrame(bmp: Bitmap) = post { frame = bmp; frameAt = android.os.SystemClock.uptimeMillis(); analyze(bmp) }
        override fun onState(state: JSONObject) = post { this@RemoteViewerModel.state = state }
        override fun onThumb(meta: JSONObject, bmp: Bitmap?) = post {
            val n = meta.optInt("n")
            if (meta.optBoolean("big")) { if (bmp != null) big = RemoteShot(meta.optString("id"), meta.optBoolean("video"), meta.optString("name"), meta.optLong("taken"), bmp); return@post }
            galleryTotal = n
            if (bmp == null) { galleryLoading = false; return@post }
            val shot = RemoteShot(meta.optString("id"), meta.optBoolean("video"), meta.optString("name"), meta.optLong("taken"), bmp)
            gallery = (gallery.filter { it.id != shot.id } + shot).sortedByDescending { it.taken }
            if (gallery.size >= n) galleryLoading = false
        }
        override fun onShot(meta: JSONObject, data: ByteArray, at: Int) {
            val name = meta.optString("name").ifBlank { "RawEye_${System.currentTimeMillis()}.jpg" }
            val saved = if (save != RcSave.OFF) saveShot(name, data, at) else null
            val bmp = if (reviewSec != 0) try {
                val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeByteArray(data, at, data.size - at, o)
                var k = 1
                while (maxOf(o.outWidth, o.outHeight) / (k * 2) >= 1600) k *= 2
                android.graphics.BitmapFactory.decodeByteArray(data, at, data.size - at, android.graphics.BitmapFactory.Options().apply { inSampleSize = k })
            } catch (_: Throwable) { null } else null
            post {
                if (saved != null) { shotSavedAs = saved; savedCount++ }
                if (bmp != null) shot = RemoteShot("shot", false, name, meta.optLong("taken"), bmp)
            }
        }
        override fun onClosed(why: String?) = post {
            val wasUp = status == Status.CONNECTED || reconnecting
            if (why != null && status == Status.CONNECTED && labBuzz) buzz()
            stopInterval()
            status = Status.IDLE
            frame = null
            overlay = null; histogram = null
            state = null
            main.removeCallbacks(rateTick)
            if (why != null) error = why
            // 자동 재연결: a dropped Wi-Fi link is tried again a few times
            val l = pending
            if (why != null && reconnect && wasUp && l != null && tries < 5) {
                tries++
                reconnecting = true
                error = txf("연결이 끊겨 다시 연결하는 중… ({0}/5)", tries)
                main.postDelayed({ if (reconnecting) connect(l.hosts, l.port, l.code, l.name) }, 2000L)
            } else reconnecting = false
        }
    })

    private val finder = RemoteFinder(app) { list -> post { found = list } }

    private fun post(block: () -> Unit) { main.post(block) }

    fun startDiscovery() = finder.start()
    fun stopDiscovery() = finder.stop()

    fun connect(hosts: List<String>, port: Int, code: String, name: String = "") {
        if (!RemoteProto.validCode(code)) { error = tx("코드는 숫자 4자리입니다"); return }
        client.close()
        pending = RemoteProto.Link(hosts, port, code, name)
        status = Status.CONNECTING
        error = null
        client.connect(hosts, port, code, android.os.Build.MODEL ?: tx("뷰어"))
    }

    fun connectLink(text: String) {
        val l = RemoteProto.Link.parse(text) ?: run { error = tx("RealConnect QR 코드가 아닙니다"); return }
        connect(l.hosts, l.port, l.code, l.name)
    }

    /** "192.168.0.10" or "192.168.0.10:48620". */
    fun connectManual(address: String, code: String) {
        val a = address.trim()
        val host = if (a.count { it == ':' } == 1) a.substringBefore(':') else a
        val port = if (a.count { it == ':' } == 1) a.substringAfter(':').toIntOrNull() ?: -1 else RemoteProto.DEFAULT_PORT
        if (host.isBlank() || port !in 1..65535) { error = tx("주소 형식: 192.168.0.10 또는 192.168.0.10:48620"); return }
        connect(listOf(host), port, code)
    }

    fun disconnect() {
        reconnecting = false; tries = 0
        main.removeCallbacks(rateTick)
        client.close(); status = Status.IDLE; frame = null; state = null
    }

    fun clearError() { error = null }

    override fun send(c: String, v: Any?) = send(c, v, emptyMap())
    fun send(c: String) = send(c, null, emptyMap())
    fun send(c: String, v: Any?, extra: Map<String, Any>) {
        val o = JSONObject().put("c", c)
        if (v != null) o.put("v", v)
        extra.forEach { (k, x) -> o.put(k, x) }
        client.send(o)
    }

    internal fun shotForTest(s: RemoteShot?, savedAs: String?) { shot = s; shotSavedAs = savedAs; if (savedAs != null) savedCount++ }
    internal fun rateForTest(kbps: Int, fps: Int) { rateKbps = kbps; rateFps = fps; connectedAt = System.currentTimeMillis() - 125_000 }

    internal fun galleryForTest(items: List<RemoteShot>) { gallery = items; galleryTotal = items.size; galleryLoading = false }

    /** Snapshot-test hook: look connected to [name] with [state] and [frame] (or, with [connected] false, list [found]). */
    internal fun showForTest(name: String, state: JSONObject?, frame: Bitmap?, connected: Boolean, found: List<RemoteFinder.Found> = emptyList(), error: String? = null) {
        cameraName = name; this.state = state; this.frame = frame; frameAt = android.os.SystemClock.uptimeMillis()
        status = if (connected) Status.CONNECTED else Status.IDLE
        this.found = found; this.error = error
    }

    override fun onCleared() {
        main.removeCallbacksAndMessages(null)
        finder.release()
        client.release()
    }
}
