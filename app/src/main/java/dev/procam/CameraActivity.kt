package dev.procam

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.KeyEvent
import android.view.Surface
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.procam.ui.CameraScreen

/** The full camera app. Never declared for the lock screen: everything from outside comes in through [MainActivity]. */
open class CameraActivity : ComponentActivity() {
    companion object {
        /** Open the camera even when this device is set to start in RealConnect. */
        const val EXTRA_CAMERA = "dev.procam.CAMERA"
        /** Started with the app icon (and not by a button, the lock screen, another app or shared text): only then the notice of [FreeDroidWarn]. */
        const val EXTRA_ICON = "dev.procam.ICON"
        /** The panels swing round in ~450 ms (rememberFrameAnim); the window turns after that. */
        const val WINDOW_TURN_DELAY_MS = 500L
    }

    protected var vm: CameraViewModel? = null
        private set
    /** The camera over the lock screen ([LockCameraActivity]). */
    protected open val lockMode: Boolean get() = false
    /** Page asked for by the lock-screen camera after the unlock ([LockCamera.EXTRA_OPEN]). */
    private var pendingOpen by mutableStateOf<String?>(null)
    /** Text shared to RealCam (a preset / tweak code from a messenger) waiting for the view model. */
    private var pendingImport: String? = null
    /** Opened after an unlock that could have been spared: ask once whether 잠금 화면에서 쓰기 should be on ([LockCamera.EXTRA_ASK]). */
    private var pendingAsk by mutableStateOf(false)
    /** Another app or a button asked for the video camera ([LockCamera.EXTRA_VIDEO]). */
    private var pendingVideo by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); AfterUpdate.korean = { tx("다시 시도") == "다시 시도" }; AfterUpdate.seen(this)
        dev.procam.camera.CameraEngine.installExtensionCrashGuard()
        if (savedInstanceState == null && !lockMode) { pendingImport = sharedText(intent); pendingOpen = intent.getStringExtra(LockCamera.EXTRA_OPEN); pendingAsk = intent.getBooleanExtra(LockCamera.EXTRA_ASK, false) }
        if (savedInstanceState == null) pendingVideo = intent.getBooleanExtra(LockCamera.EXTRA_VIDEO, false)
        // RealConnect 전용: this device is only a monitor / remote — open straight into RealConnect
        if (!lockMode && savedInstanceState == null && pendingImport == null && !intent.getBooleanExtra(EXTRA_CAMERA, false) && Prefs(this).viewerOnly) {
            RemoteViewerActivity.open(this, null, intent.getBooleanExtra(EXTRA_ICON, false))
            finish()
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // The window turns with the phone (screenshots come out the way it is held) while NaturalFrame keeps drawing the
        // app in the portrait frame: a seamless rotation means nothing visible jumps or cross-fades when it turns.
        window.attributes = window.attributes.apply { rotationAnimation = WindowManager.LayoutParams.ROTATION_ANIMATION_SEAMLESS }
        SystemBars.setup(window)
        val prefs = Prefs(this)
        applyBars()
        prefs.applyTheme()
        dev.procam.ui.Themes.systemDark = isNightMode()
        // Logo sting only on a real start (not after rotation / process restore), and only if not turned off.
        val playSplash = savedInstanceState == null && prefs.launchAnimation && prefs.setupResume < 0   // not when the setup restarted for its language
        // A fresh install (nothing seen, no old settings) gets the long intro; later starts the short aperture opening.
        val firstRun = !lockMode && prefs.seenVersion == -1 && !prefs.hasOldData
        setContent {
            val sysDark = androidx.compose.foundation.isSystemInDarkTheme()
            androidx.compose.runtime.LaunchedEffect(sysDark) { dev.procam.ui.Themes.systemDark = sysDark }
            val dark = dev.procam.ui.Themes.dark
            val pal = dev.procam.ui.Themes.p
            val lightBars = SystemBars.lightBehind
            SideEffect { SystemBars.icons(window, lightBars) }
            val scheme = if (dark) darkColorScheme(primary = pal.accent, onPrimary = pal.onAccent, secondary = pal.accent, background = pal.screen, surface = pal.card)
            else lightColorScheme(primary = pal.accent, onPrimary = pal.onAccent, secondary = pal.accent, background = pal.screen, surface = pal.card)
            MaterialTheme(colorScheme = scheme) {
                var granted by remember { mutableStateOf(hasPermission(Manifest.permission.CAMERA)) }
                // After two refusals Android stops showing the dialog (the request returns "denied" at once):
                // the button then opens the app's settings page instead of doing nothing.
                var blocked by remember { mutableStateOf(false) }
                val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
                    granted = res[Manifest.permission.CAMERA] == true || hasPermission(Manifest.permission.CAMERA)
                    blocked = !granted && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
                }
                // back from the settings page with the permission given
                val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
                androidx.compose.runtime.DisposableEffect(owner) {
                    val obs = LifecycleEventObserver { _, e ->
                        if (e == Lifecycle.Event.ON_RESUME && !granted && hasPermission(Manifest.permission.CAMERA)) granted = true
                    }
                    owner.lifecycle.addObserver(obs)
                    onDispose { owner.lifecycle.removeObserver(obs) }
                }
                LaunchedEffect(Unit) {
                    // over the lock screen Android shows no permission window: PermissionScreen asks to unlock instead
                    if (!lockMode && (!granted || !hasPermission(Manifest.permission.RECORD_AUDIO))) {
                        launcher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                    }
                }
                var splash by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(playSplash) }
                dev.procam.ui.NaturalFrame {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
                    if (granted) {
                        val model: CameraViewModel = if (lockMode) viewModel(initializer = { CameraViewModel(application, true) }) else viewModel()
                        vm = model
                        LaunchedEffect(model) { pendingImport?.let { model.importCode(it) }; pendingImport = null }
                        LaunchedEffect(pendingOpen) {
                            when (pendingOpen) {
                                LockCamera.SETTINGS -> model.settingsAsked = true
                                LockCamera.GALLERY -> dev.procam.ui.onGalleryButton(this@CameraActivity, model)
                            }
                            pendingOpen = null
                        }
                        LaunchedEffect(pendingAsk) { if (pendingAsk) { model.offerLockCamera(); pendingAsk = false } }
                        LaunchedEffect(pendingVideo) { if (pendingVideo) { model.toVideoMode(); pendingVideo = false } }
                        // 실험실 2차: system / window labs follow the switches, the recording and the heat
                        LaunchedEffect(model) {
                            androidx.compose.runtime.snapshotFlow {
                                Triple(model.lab, model.recording, model.thermal >= android.os.PowerManager.THERMAL_STATUS_SEVERE)
                            }.collect { syncLabs() }
                        }
                        // 알림바 / 내비게이션 바 숨기기: at once when a switch changes
                        LaunchedEffect(model.assist.hideStatusBar, model.assist.hideNavBar) { applyBars() }
                        LifecycleBinding(model)
                        // 화면 방향: lock the window too, so system screenshots match what is on screen
                        val lock = model.orientLock
                        // 자동 회전: the app turns its panels from its own orientation reading, and the window follows
                        // only once that animation is over. A window turn is seamless but holds the app's drawing until
                        // the turn is in place (~70 ms), which showed as a hitch when it fell in the middle of the panels
                        // swinging round. Holding the phone upside down keeps the window upright, as the panels do.
                        val held = model.deviceOrientation
                        val firstTurn = remember { booleanArrayOf(true) }
                        val windowTurn = model.assist.windowTurn
                        LaunchedEffect(lock, held, windowTurn) {
                            val first = firstTurn[0]
                            firstTurn[0] = false
                            requestedOrientation = when (lock) {
                                dev.procam.camera.ScreenOrient.PORTRAIT -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                dev.procam.camera.ScreenOrient.LANDSCAPE -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                else -> {
                                    // at start keep the side the window already took (the reading may still be the default 0)
                                    if (!windowTurn) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT   // the app turns inside a portrait window
                                    else if (first) windowOrientationNow()
                                    else { kotlinx.coroutines.delay(WINDOW_TURN_DELAY_MS); windowOrientationFor(held) }
                                }
                            }
                        }
                        CameraScreen(model)
                        if (!splash && !lockMode) {
                            dev.procam.ui.IntroOverlay(model)
                            dev.procam.ui.LockOfferOverlay(model)
                        }
                    } else if (lockMode) {
                        LockPermissionScreen { LockCamera.inApp(this@CameraActivity, null) {} }
                    } else {
                        PermissionScreen(
                            blocked = blocked,
                            onRequest = {
                                if (blocked) openAppSettings()
                                else launcher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                            },
                            onViewer = { Prefs(this@CameraActivity).viewerOnly = true; RemoteViewerActivity.open(this@CameraActivity, null) },
                        )
                    }
                    if (splash) dev.procam.ui.LaunchSplash(firstRun) { splash = false }
                    SideEffect { opening = splash || !granted }
                }
                }
            }
        }
        if (!lockMode) { FreeDroidWarn.korean = { !L.en }; FreeDroidWarn.attach(this, savedInstanceState, { dev.procam.ui.warnColors() }, ::warnReady, intent.getBooleanExtra(EXTRA_ICON, false)) }
    }

    /** The logo or the permission page is still up: the notice about Android developer verification waits. */
    private var opening = true
    private fun warnReady(): Boolean { val m = vm ?: return false; return !opening && m.intro == null && !m.lockOffer && !m.recording && !m.settingsAsked }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        FreeDroidWarn.newIntent(this, intent, intent.getBooleanExtra(EXTRA_ICON, false))
        if (intent.getBooleanExtra(LockCamera.EXTRA_VIDEO, false)) pendingVideo = true
        if (lockMode) return
        if (intent.getBooleanExtra(LockCamera.EXTRA_ASK, false)) pendingAsk = true
        intent.getStringExtra(LockCamera.EXTRA_OPEN)?.let { pendingOpen = it }
        val text = sharedText(intent) ?: return
        vm?.importCode(text) ?: run { pendingImport = text }
    }

    private fun sharedText(i: Intent?): String? =
        if (i?.action == Intent.ACTION_SEND) i.getStringExtra(Intent.EXTRA_TEXT) else null

    private fun isNightMode(): Boolean =
        (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES

    /** The fixed window orientation for an OrientationEventListener reading (0 / 90 / 180 / 270, clockwise turn). */
    private fun windowOrientationFor(held: Int): Int = when (held) {
        90 -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE   // left side up → display ROTATION_270
        270 -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE          // right side up → display ROTATION_90
        else -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }

    /** The fixed window orientation matching the way the window is turned right now. */
    @Suppress("DEPRECATION")
    private fun windowOrientationNow(): Int = when ((display ?: windowManager.defaultDisplay)?.rotation) {
        Surface.ROTATION_90 -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        Surface.ROTATION_270 -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
        else -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }

    private fun openAppSettings() {
        val i = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", packageName, null))
        try { startActivity(i) } catch (_: Throwable) {}
    }

    private fun hasPermission(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    // ---------------- 자동 종료: close after N minutes with no touch / key (assist.autoOffMin, 0 = never)
    private var lastInput = android.os.SystemClock.uptimeMillis()
    private val idleHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val idleCheck = object : Runnable {
        override fun run() {
            checkIdle(android.os.SystemClock.uptimeMillis())
            idleHandler.postDelayed(this, 10_000)
        }
    }

    /** Touches and keys (volume / camera keys too) count as use. */
    override fun onUserInteraction() {
        super.onUserInteraction()
        lastInput = android.os.SystemClock.uptimeMillis()
        if (dimmed) setDim(false)
    }

    // ---------------- 🧪 인터벌 중 화면 어둡게 (lab.intervalDim): 5 s after the last touch while interval shooting runs
    private var dimmed = false
    private var dimBefore = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
    private val dimCheck = object : Runnable {
        override fun run() {
            val want = vm?.dimForInterval == true && android.os.SystemClock.uptimeMillis() - lastInput > 5_000
            if (want != dimmed) setDim(want)
            checkHeadroom()
            idleHandler.postDelayed(this, 1_000)
        }
    }
    private fun setDim(on: Boolean) {
        val lp = window.attributes
        if (on) { dimBefore = lp.screenBrightness; lp.screenBrightness = 0.01f } else lp.screenBrightness = dimBefore
        window.attributes = lp
        dimmed = on
    }

    // ---------------- 실험실 2차 (SystemLabs + window-only labs)
    /** RealCam's window is on screen (onStart → onStop). System values are only changed while this is true. */
    private var foreground = false
    private var brightOn = false
    private var perfOn = false
    private var headroomTicks = 0
    private var lastHeadroomToast = 0L
    private val power by lazy { getSystemService(android.os.PowerManager::class.java) }

    /** Lines the system and the window up with the lab switches; safe to call any time. */
    private fun syncLabs() {
        val m = vm
        val lab = m?.lab ?: Prefs(this).loadLab()
        val rec = m?.recording == true
        SystemLabs.sync(this, lab.sysAnim, lab.sysDnd, foreground, rec)
        // 🧪 뷰파인더 최대 밝기: this window only; gives way when the phone is hot
        val bright = lab.maxBright && foreground && (m?.thermal ?: 0) < android.os.PowerManager.THERMAL_STATUS_SEVERE
        if (bright != brightOn) setBright(bright)
        // 🧪 녹화 중 성능 유지: sustained performance mode while recording (devices that support it)
        val perf = lab.perfHold && foreground && rec && power?.isSustainedPerformanceModeSupported == true
        if (perf != perfOn) { perfOn = perf; try { window.setSustainedPerformanceMode(perf) } catch (_: Throwable) {} }
    }

    private fun setBright(on: Boolean) {
        brightOn = on
        val v = if (on) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        if (dimmed) { dimBefore = v; return }   // the interval dimming puts this back when it ends
        val lp = window.attributes
        lp.screenBrightness = v
        window.attributes = lp
    }

    /** 🧪 발열 예보: every 10 s while recording, warn when the system expects throttling within 30 s. */
    private fun checkHeadroom() {
        val m = vm ?: return
        if (!m.lab.perfHold || !m.recording) { headroomTicks = 0; return }
        if (++headroomTicks % 10 != 0) return
        val h = try { power?.getThermalHeadroom(30) ?: Float.NaN } catch (_: Throwable) { Float.NaN }
        val now = android.os.SystemClock.elapsedRealtime()
        if (!h.isNaN() && h >= 0.95f && now - lastHeadroomToast > 120_000) {
            lastHeadroomToast = now
            m.toast(tx("30초 안에 발열로 성능이 제한될 수 있습니다. 녹화가 끊기기 전에 잠시 식혀 주세요"), 5000)
        }
    }

    override fun onStart() {
        super.onStart()
        foreground = true
        if (!lockMode) LockCamera.fullAppWasInFront = false
        syncLabs()
    }

    override fun onStop() {
        foreground = false
        syncLabs()   // every system value back the moment RealCam leaves the screen
        if (!lockMode && !isFinishing && LockCamera.lockedOrOff(this)) LockCamera.fullAppWasInFront = true
        super.onStop()
    }

    private fun checkIdle(now: Long) {
        val model = vm ?: return
        val minutes = model.assist.autoOffMin
        if (minutes <= 0 || isFinishing) return
        // recording / interval / timer / saving / a RealConnect viewer: never cut off, and count again from when it ends
        if (model.busyForAutoOff) { lastInput = now; return }
        if (now - lastInput >= minutes * 60_000L) {
            android.widget.Toast.makeText(this, txf("{0}분 동안 조작이 없어 RawEye를 닫았습니다", minutes), android.widget.Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun applyBars() {
        val a = vm?.assist ?: Prefs(this).loadAssist()
        SystemBars.apply(window, a.hideStatusBar, a.hideNavBar)
    }

    /** Back in front (a dialog, the notification shade or another app went away): hidden bars must be hidden again. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyBars()
    }

    override fun onResume() {
        super.onResume()
        applyBars()
        if (!lockMode) { UpdateCheck.check(this); UpdateInstall.onResume(this) }
        lastInput = android.os.SystemClock.uptimeMillis()
        idleHandler.removeCallbacks(idleCheck)
        idleHandler.postDelayed(idleCheck, 10_000)
        idleHandler.removeCallbacks(dimCheck)
        idleHandler.postDelayed(dimCheck, 1_000)
    }

    override fun onPause() {
        idleHandler.removeCallbacks(idleCheck)
        idleHandler.removeCallbacks(dimCheck)
        if (dimmed) setDim(false)
        super.onPause()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val model = vm
        if (model != null) {
            when (keyCode) {
                KeyEvent.KEYCODE_CAMERA -> { if (event.repeatCount == 0) model.onShutterPressed(); return true }
                KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN ->
                    if (model.onVolumeKey(keyCode == KeyEvent.KEYCODE_VOLUME_UP, event.repeatCount)) return true
                else -> if (model.onRemoteKey(keyCode, true, event.repeatCount)) return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        val model = vm
        if (model != null && (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) &&
            model.onVolumeKeyUp(keyCode == KeyEvent.KEYCODE_VOLUME_UP)) return true
        if (model != null && model.onRemoteKey(keyCode, false, 0)) return true
        return super.onKeyUp(keyCode, event)
    }
}

@Composable
private fun LifecycleBinding(model: CameraViewModel) {
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, model) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> model.onResume()
                Lifecycle.Event.ON_PAUSE -> model.onPause()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
}

/** No camera permission yet and the phone is locked: unlock first, the full app then asks. */
@Composable
private fun LockPermissionScreen(onUnlock: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(dev.procam.ui.ScreenBg).padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("RawEye", color = dev.procam.ui.Ink, fontSize = 32.sp)
        Spacer(Modifier.height(16.dp))
        Text(tx("카메라 권한이 아직 없습니다.\n휴대폰 잠금을 해제한 뒤 권한을 허용하면 잠금 화면에서도 찍을 수 있습니다."),
            color = dev.procam.ui.TextDim, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onUnlock, modifier = Modifier.testTag("lockPermButton")) { Text(tx("잠금 해제하고 허용")) }
    }
}

@Composable
private fun PermissionScreen(blocked: Boolean, onRequest: () -> Unit, onViewer: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(dev.procam.ui.ScreenBg).padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("RawEye", color = dev.procam.ui.Ink, fontSize = 32.sp)
        Spacer(Modifier.height(16.dp))
        Text(
            tx("카메라와 마이크 권한이 필요합니다.\n사진·영상은 기기의 DCIM/RawEye 폴더에만 저장됩니다."),
            color = dev.procam.ui.TextDim, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        if (blocked) {
            Text(
                tx("권한 요청이 두 번 거절되어 더 이상 창이 뜨지 않습니다.\n설정 › 권한에서 카메라와 마이크를 허용해 주세요."),
                color = dev.procam.ui.TextDim, textAlign = TextAlign.Center, fontSize = 13.sp,
            )
            Spacer(Modifier.height(16.dp))
        }
        Button(onClick = onRequest, modifier = Modifier.testTag("permButton")) { Text(if (blocked) tx("설정에서 권한 허용") else tx("권한 허용")) }
        Spacer(Modifier.height(12.dp))
        // a tablet used only as a monitor for another phone's RealCam needs no camera permission
        androidx.compose.material3.TextButton(onClick = onViewer) { Text(tx("이 기기를 RealConnect 뷰어로만 쓰기"), color = dev.procam.ui.TextDim) }
    }
}

