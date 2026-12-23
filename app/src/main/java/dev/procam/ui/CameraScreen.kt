package dev.procam.ui


import dev.procam.tx
import dev.procam.txf
import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.AutoAwesomeMotion
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Camera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.filled.Lock
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Text
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import dev.procam.CameraViewModel
import dev.procam.camera.Aspect
import dev.procam.camera.Bracket
import dev.procam.camera.AudioInput
import dev.procam.camera.CaptureMode
import dev.procam.camera.Processing
import dev.procam.camera.FlashMode
import dev.procam.camera.LensCaps
import dev.procam.camera.ShutterHold
import dev.procam.camera.ShutterSwipe
import dev.procam.camera.PhotoFormat
import dev.procam.camera.Stabilization
import dev.procam.camera.ToneProfile
import dev.procam.camera.VideoCodec
import dev.procam.camera.VideoPick
import dev.procam.camera.VideoRes
import dev.procam.camera.VideoMode
import dev.procam.camera.BitrateLevel
import dev.procam.media.VideoRecorder
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.shadow
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import kotlinx.coroutines.delay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import dev.procam.ZoomStop
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.abs
import kotlin.math.max

private enum class Panel { NONE, QUICK, FILTER }

@Composable
fun CameraScreen(vm: CameraViewModel, orientationOverride: Int? = null) {
    ProvideKoreanText { CameraScreenContent(vm, orientationOverride) }
}

/** The skin's typeface and chip style for camera-screen content; settings / editor go back to the defaults. */
@Composable
fun SkinText(on: Boolean, content: @Composable () -> Unit) {
    val base = LocalTextStyle.current
    CompositionLocalProvider(
        LocalTextStyle provides base.copy(fontFamily = if (on) Themes.p.font else null),
        LocalChipStyle provides if (on) Themes.skin.chipStyle else ChipStyle.PILL,
        content = content,
    )
}

@Composable
private fun CameraScreenContent(vm: CameraViewModel, orientationOverride: Int?) {
    val motion = rememberMotion { vm.deviceOrientation = it }
    orientationOverride?.let { motion.orientation = it }
    // 화면 방향 lock (자동 / 세로 / 가로 / 테마를 따라감)
    val orient = lockedOrientation(vm.orientLock, motion.orientation)
    val rot by animatedIconRotation(orient)
    // Panels and sheets are laid out for the way the phone is held (real landscape layout, not just rotated icons).
    val frame = frameRotation(orient)
    val fa = rememberFrameAnim(frame)
    var panel by remember { mutableStateOf(Panel.NONE) }
    var showSettings by remember { mutableStateOf(false) }

    // Keep every control clear of the punch-hole camera, even though the status bar is hidden.
    val density = LocalDensity.current
    // (the window turns with the phone; NaturalFrame gives the insets at the phone's own top and bottom edges)
    val safe = LocalNaturalInsets.current ?: with(density) {
        NaturalInsets(max(WindowInsets.displayCutout.getTop(density), WindowInsets.statusBars.getTop(density)).toDp(),
            WindowInsets.navigationBars.getBottom(density).toDp())
    }
    val topInset = safe.top
    val bottomInset = safe.bottom

    var lensPicker by remember { mutableStateOf(false) }
    val dial = remember { DialState() }
    val spec = vm.activeSpec
    val sensorRotated = (vm.lens?.sensorOrientation ?: 90) % 180 != 0
    val aspect = spec?.previewSize?.let { if (sensorRotated) it.height.toFloat() / it.width else it.width.toFloat() / it.height }
        ?: if (vm.mode.isVideo) 9f / 16f else 3f / 4f
    val tall = aspect < 0.7f
    // Photo aspect the sensor can't stream (1:1): show the 4:3 preview masked to the saved crop.
    val cropDisplay = spec?.cropRatio?.let { r -> if (sensorRotated) 1f / r else r }?.takeIf { abs(it - aspect) / aspect > 0.02f }

    // Landscape centres the picture; slide it there instead of jumping. A square (1:1) frame is centred in portrait
    // too: pinned to the top it left a tall empty band under it and looked pushed to one side.
    val square = (cropDisplay ?: aspect) > 0.9f && (cropDisplay ?: aspect) < 1.1f
    val previewBias by animateFloatAsState(if (tall || frame != 0 || square) 0f else -1f, tween(320, easing = FastOutSlowInEasing), label = "previewBias")
    // Aspect changes (4:3 ↔ 16:9 ↔ 1:1, photo ↔ video) glide instead of snapping; the veil hides the stream restart.
    val aspectAnim by animateFloatAsState(aspect, tween(300, easing = FastOutSlowInEasing), label = "aspect")
    val skin = Themes.skin
    val ctx = LocalContext.current
    val onSettings = { dev.procam.LockCamera.inApp(ctx, dev.procam.LockCamera.SETTINGS) { showSettings = true; panel = Panel.NONE } }
    LaunchedEffect(vm.settingsAsked) { if (vm.settingsAsked) { vm.settingsAsked = false; showSettings = true; panel = Panel.NONE } }
    val onQuick = { panel = if (panel == Panel.QUICK) Panel.NONE else Panel.QUICK; lensPicker = false }
    val onFilter = { panel = if (panel == Panel.FILTER) Panel.NONE else Panel.FILTER }
    val qspec = quickSpec(vm, skin.quickExtras) { panel = Panel.FILTER }
    val behind = if (skin.family == SkinFamily.CLASSIC) Themes.p.plate else ScreenBg
    val lightBehind = if (showSettings) !Themes.dark else behind.luminance() > 0.5f && !vm.viewerOpen
    androidx.compose.runtime.SideEffect { dev.procam.SystemBars.lightBehind = lightBehind }
    Box(Modifier.fillMaxSize().background(behind)) {
      SkinText(true) {
        // left / right: a status or navigation bar shown while the phone is held sideways
        Column(Modifier.fillMaxSize().padding(start = safe.left, end = safe.right)) {
            Spacer(Modifier.height(topInset))
            if (skin == Skin.STANDARD) TopBar(vm, rot, panel, landscape = frame != 0, onSettings = onSettings, onQuick = onQuick, onFilter = onFilter)
            else SkinTopBar(skin, vm, rot, panel == Panel.QUICK, onSettings, onQuick, onFilter)
            Box(
                Modifier.weight(1f).fillMaxWidth(),
                // Landscape: centre the picture so a square / 4:3 frame sits in the middle of the held phone, with the
                // rotated zoom bar and panels (laid out over this whole box) lined up on it.
                contentAlignment = androidx.compose.ui.BiasAlignment(0f, previewBias),
            ) {
                Box(Modifier.aspectRatio(aspectAnim)) {
                    Viewfinder(vm)
                    SwitchVeil(vm.switching)
                    if (cropDisplay != null) CropMask(cropDisplay)
                    SkinViewfinderDecor(skin)
                    if (skin == Skin.EXPERT) vm.frameZoom?.let { ExpertZoomFrame(it, vm.mmOf(vm.currentRelativeZoom), cropDisplay) }
                    ViewfinderOverlays(vm, motion, frame, cropDisplay) { if (panel == Panel.QUICK) panel = Panel.NONE; lensPicker = false }
                }
                // SLR / 스냅샷: shooting info instead of the picture, until the shutter is held
                if (vm.mode.holdView && !vm.peeking && vm.editor == null) HoldInfoScreen(vm, landscape = frame != 0, Modifier.matchParentSize().rotateLayout(fa))
                Box(Modifier.matchParentSize().rotateLayout(fa)) {
                    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                        if (lensPicker) LensPicker(vm) { lensPicker = false }
                        if (!lensPicker && panel == Panel.NONE && vm.editor == null) {
                            androidx.compose.animation.AnimatedVisibility(
                                visible = vm.tapAdjustVisible && !vm.mode.isPro && vm.nightProgress == null,
                                enter = fadeIn(), exit = fadeOut(),
                            ) { SkinTapAdjust(vm, setOf(HintPlace.BOTTOM)) }
                            vm.qr?.let { QrChip(vm, it) }
                            SkinNightHint(vm, setOf(HintPlace.BOTTOM, HintPlace.BOTTOM_START, HintPlace.BOTTOM_END))
                        }
                        val bottomQuick = panel == Panel.QUICK && skin.quickAtBottom && !lensPicker
                        if (bottomQuick) SkinQuickPanel(skin, qspec)
                        SkinZoom(skin, vm) { lensPicker = !lensPicker; panel = Panel.NONE }
                        when {
                            lensPicker -> Unit
                            vm.editor != null -> Unit
                            bottomQuick -> Unit
                            panel == Panel.FILTER -> FilterStrip(vm) { dev.procam.LockCamera.inApp(ctx, null) { vm.openEditor() } }
                            vm.mode.isPro && !vm.mode.holdView -> ProPanel(vm, 0f, landscape = frame != 0)
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = panel == Panel.QUICK && !skin.quickAtBottom && !lensPicker,
                        modifier = if (skin == Skin.VERDICT) Modifier.matchParentSize() else Modifier.align(Alignment.TopCenter),
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically(),
                    ) { SkinQuickPanel(skin, qspec, if (skin == Skin.VERDICT) Modifier.fillMaxSize() else Modifier) }
                    if (!lensPicker && panel == Panel.NONE && vm.editor == null)
                        SkinFloatingHints(vm, vm.tapAdjustVisible && !vm.mode.isPro && vm.nightProgress == null)
                    ModeHint(vm, panel == Panel.NONE && !lensPicker && !skin.usesModeDial(vm.expertModes)
                        && !(vm.tapAdjustVisible && adjustSpec(skin).place == HintPlace.TOP), Modifier.align(Alignment.TopCenter).padding(top = 52.dp))
                    DialCard(vm, dial)
                    // 실험실 film (classic themes): change the roll / wind on
                    if (vm.editor == null) FilmLabOverlay(vm, skin, Modifier.matchParentSize())
                }
            }
            if (skin == Skin.STANDARD) BottomBar(vm, rot, bottomInset, dial)
            else SkinBottomBar(skin, vm, rot, bottomInset, dial, onQuick)
        }
      }

        if (vm.editor != null) {
            val touch = remember { TouchFlag() }
            val ef = rememberSettledFrame(frame, touch)
            Box(Modifier.fillMaxSize().trackTouch(touch).rotateLayout(rememberFrameAnim(ef))) { SkinText(false) { val i = safe.turned(ef); Box(Modifier.fillMaxSize().padding(i.left, if (ef == 0) 0.dp else i.top, i.right, i.bottom)) { LookEditor(vm) }; if (i.bottom > 0.dp) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(i.bottom).background(ScreenBg)) } }
        }
        if (vm.screenFlash) ScreenFlash()
        Box(Modifier.fillMaxSize().rotateLayout(fa)) {
            vm.holdTutorial?.let { m -> HoldTutorial(m, Modifier.align(Alignment.Center)) { vm.dismissHoldTutorial() } }
            vm.nightProgress?.let { NightRing(it, Modifier.align(Alignment.Center)) }
            if (vm.countdown > 0) {
                Text(
                    "${vm.countdown}", color = Color.White, fontSize = 110.sp, fontWeight = FontWeight.Light,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            if (vm.intervalDone >= 0) {
                val total = vm.intervalTotal
                Text(
                    txf("인터벌 {0}", vm.intervalDone) + (if (total > 0) "/$total" else "") + tx("장") + if (vm.intervalNext > 0) txf(" · 다음 {0}초", vm.intervalNext) else "",
                    color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 96.dp).clip(RoundedCornerShape(50))
                        .background(Color(0xCCD32F2F)).padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
            // the dial card explains the pointed-at mode itself; a toast on top of it would cover its text
            vm.message?.takeIf { dial.pending == null }?.let { msg ->
                Text(
                    keepAll(msg), color = Ink, fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.Center).padding(36.dp).clip(RoundedCornerShape(16.dp))
                        .background(PanelBg).padding(horizontal = 16.dp, vertical = 11.dp),
                )
            }
        }
        if (showSettings) {
            // Settings follow the phone, but only once it is held still and no finger is on the screen:
            // a wobble while scrolling must not flip the page mid-gesture.
            val touch = remember { TouchFlag() }
            val sf = rememberSettledFrame(frame, touch)
            Box(Modifier.fillMaxSize().trackTouch(touch).rotateLayout(rememberFrameAnim(sf))) {
                SkinText(false) { SettingsScreen(vm, safe.turned(sf).let { it.copy(top = if (sf == 0) it.top else maxOf(it.top, 8.dp)) }) { showSettings = false } }
            }
        }
        if (vm.viewerOpen) {
            val touch = remember { TouchFlag() }
            val vf = rememberSettledFrame(frame, touch)
            Box(Modifier.fillMaxSize().trackTouch(touch).rotateLayout(rememberFrameAnim(vf))) {
                // sideways the photo keeps running under the camera hole, but never under a bar that is shown
                val i = safe.turned(vf)
                Box(Modifier.fillMaxSize().background(ScreenBg).padding(if (vf == 90) 0.dp else i.left, i.top, if (vf == -90) 0.dp else i.right, i.bottom)) {
                    SkinText(false) { PhotoViewer(vm) }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ viewfinder

@Composable
private fun Viewfinder(vm: CameraViewModel) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            // A TextureView (not a SurfaceView): it is drawn as part of the window, so it turns with the app's
            // counter-rotated frame when the window rotates with the phone. (Robolectric cannot draw one: SurfaceView there.)
            if (android.os.Build.FINGERPRINT == "robolectric") android.view.SurfaceView(ctx) else
            android.view.TextureView(ctx).apply {
                surfaceTextureListener = object : android.view.TextureView.SurfaceTextureListener {
                    var surface: android.view.Surface? = null
                    override fun onSurfaceTextureAvailable(st: android.graphics.SurfaceTexture, w: Int, h: Int) {
                        val s = android.view.Surface(st)
                        surface = s
                        vm.renderer.setDisplaySurface(s, w, h)
                    }
                    override fun onSurfaceTextureSizeChanged(st: android.graphics.SurfaceTexture, w: Int, h: Int) {
                        surface?.let { vm.renderer.setDisplaySurface(it, w, h) }
                    }
                    override fun onSurfaceTextureDestroyed(st: android.graphics.SurfaceTexture): Boolean {
                        vm.renderer.setDisplaySurface(null, 0, 0)
                        surface?.release(); surface = null
                        return true
                    }
                    override fun onSurfaceTextureUpdated(st: android.graphics.SurfaceTexture) {}
                }
            }
        },
    )
}

@Composable
private fun CropMask(ratio: Float) {
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        val boxRatio = size.width / size.height
        if (ratio > boxRatio) {
            val h = size.width / ratio
            val bar = (size.height - h) / 2f
            drawRect(ScreenBg, size = androidx.compose.ui.geometry.Size(size.width, bar))
            drawRect(ScreenBg, topLeft = Offset(0f, size.height - bar), size = androidx.compose.ui.geometry.Size(size.width, bar))
        } else {
            val w = size.height * ratio
            val bar = (size.width - w) / 2f
            drawRect(ScreenBg, size = androidx.compose.ui.geometry.Size(bar, size.height))
            drawRect(ScreenBg, topLeft = Offset(size.width - bar, 0f), size = androidx.compose.ui.geometry.Size(bar, size.height))
        }
    }
}

@Composable
private fun ViewfinderOverlays(vm: CameraViewModel, motion: Motion, frame: Int, crop: Float?, onTouch: () -> Unit) {
    var focusPos by remember { mutableStateOf<Offset?>(null) }
    var focusKey by remember { mutableIntStateOf(0) }
    var boxSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val flash = remember { Animatable(0f) }
    LaunchedEffect(vm.shutterTick) {
        if (vm.shutterTick > 0) { flash.snapTo(0.75f); flash.animateTo(0f, tween(240)) }
    }
    Box(
        Modifier.fillMaxSize()
            .then(Modifier.onSizeChanged { boxSize = it })
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { p ->
                        onTouch()
                        focusPos = p; focusKey++
                        vm.tapFocus(p.x / size.width, p.y / size.height)
                    },
                    onLongPress = { p ->
                        focusPos = p; focusKey++
                        vm.lockFocus(p.x / size.width, p.y / size.height)
                    },
                    onDoubleTap = { vm.flipCamera() },
                )
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, _, zoom, _ -> if (zoom != 1f) vm.pinchZoom(zoom) }
            },
    ) {
        if (vm.assist.grid) {
            if (crop != null) Box(Modifier.align(Alignment.Center).aspectRatio(crop)) { GridOverlay(type = vm.assist.gridType) } else GridOverlay(type = vm.assist.gridType)
        }
        if (vm.assist.safeArea) {
            if (crop != null) Box(Modifier.align(Alignment.Center).aspectRatio(crop)) { SafeAreaOverlay() } else SafeAreaOverlay()
        }
        val guide = vm.assist.frameGuide
        if (guide != dev.procam.camera.FrameGuide.NONE) {
            val side = vm.deviceOrientation == 90 || vm.deviceOrientation == 270
            if (crop != null) Box(Modifier.align(Alignment.Center).aspectRatio(crop)) { FrameGuideOverlay(guide.ratio, side) }
            else FrameGuideOverlay(guide.ratio, side)
        }
        if (vm.assist.level) LevelOverlay(motion, pitchLevel = vm.assist.levelPitch)
        focusPos?.let { FocusRing(it.x, it.y, vm.focusLocked, focusKey) }
        if (flash.value > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = flash.value)))
        Box(Modifier.matchParentSize().rotateLayout(rememberFrameAnim(frame))) {
            ViewfinderInfo(vm)
            // 프로 동영상 sideways: the taller panel and the zoom reach the middle, so the key sits above them (beside the read-outs)
            val up = frame != 0 && vm.mode == CaptureMode.PRO_VIDEO
            val beside = up && (vm.assist.histogram || vm.assist.audioMeter || vm.assist.statusStrip || vm.assist.timecode != dev.procam.camera.TimecodeMode.OFF)
            if (vm.assist.aeafButton && vm.editor == null && !vm.proToolOpen) AeAfButton(vm,
                Modifier.align(androidx.compose.ui.BiasAlignment(-1f, if (up) -0.32f else 0f)).padding(start = if (beside) 152.dp else 10.dp)) {
                // show the ring where it locks (the viewfinder's own, unrotated coordinates)
                if (boxSize.width > 0) { focusPos = Offset(vm.lastAf.first * boxSize.width, vm.lastAf.second * boxSize.height); focusKey++ }
            }
        }
    }
}

/** Round AE/AF lock key on the viewfinder edge: tap locks focus + exposure at the last tapped point, tap again frees it. */
@Composable
private fun AeAfButton(vm: CameraViewModel, modifier: Modifier, onLocked: () -> Unit) {
    val on = vm.focusLocked
    Column(
        modifier.size(46.dp).clip(CircleShape).background(if (on) Accent else Color.Black.copy(alpha = 0.42f))
            .border(1.dp, if (on) Accent else Color.White.copy(alpha = 0.55f), CircleShape)
            .clickable { val locking = !on; vm.toggleAeAfLock(); if (locking) onLocked() }
            .testTag("aeafButton").semantics { contentDescription = if (on) tx("AE/AF 잠금 해제") else tx("AE/AF 잠금") },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(if (on) Icons.Filled.Lock else Icons.Filled.LockOpen, null, tint = if (on) OnAccent else Color.White, modifier = Modifier.size(14.dp))
        Text("AE/AF", color = if (on) OnAccent else Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.ViewfinderInfo(vm: CameraViewModel) {
        Column(Modifier.align(Alignment.TopStart).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (vm.assist.histogram) HistogramView(vm.histogram, Modifier.fillMaxWidth(0.33f).wrapContentWidth(Alignment.Start))   // a narrow picture: beside the read-out
            MonitorBlock(vm)
        }
        // the read-out on the right makes room when the recording / speed badge is in the middle
        val special = vm.mode.isVideo && vm.activeSpec != null && vm.altSpeed
        val badge = vm.recording || special || vm.mode.isVideo && vm.recordingMic != null
        if (vm.assist.falseColor) FalseColorLegend(Modifier.align(Alignment.TopEnd).padding(top = if (badge) 80.dp else 44.dp, end = 10.dp))

        Column(Modifier.align(Alignment.TopCenter).padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (vm.recording) RecordingBadge(vm)
            else if (special) SpeedBadge(vm)
            else if (vm.mode.isVideo && vm.recordingMic != null) {
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(GlassBg).padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Mic, null, tint = Color.White, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(dev.procam.media.MicWatcher.kind(vm.recordingMic!!.type) + tx(" 마이크"), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
            if (vm.focusLocked) {
                Text(
                    tx("AE/AF 잠금"), color = OnAccent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(50)).background(Accent)
                        .clickable { vm.clearFocusLock() }.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
        }

        if ((vm.mode.isPro || vm.mode.isVideo) && !Themes.skin.ownReadout) {
            val li = vm.liveInfo
            val parts = buildList {
                if (li.iso > 0) add("ISO ${li.iso}")
                if (li.exposureNs > 0) add(LensCaps.fmtShutter(li.exposureNs))
                if (li.aperture > 0) add("f/${li.aperture}")
                if (li.kelvin > 0) add("${li.kelvin}K")
                vm.activeSpec?.video?.let { v -> add("${v.recorder.bitrate / 1_000_000}Mbps") }
            }
            if (parts.isNotEmpty()) {
                Text(
                    parts.joinToString("   "), color = Color.White.copy(alpha = 0.9f), fontSize = 10.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = if (badge) 46.dp else 10.dp, end = 10.dp).clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.4f)).padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
}

@Composable
private fun RecordingBadge(vm: CameraViewModel) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(vm.recording) { while (vm.recording) { now = System.currentTimeMillis(); delay(250) } }
    val sec = vm.recordedMs(now) / 1000
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(if (vm.recordPaused) Color(0xE6555A63) else Color(0xE6D32F2F))
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (vm.recordPaused) Icon(Icons.Filled.Pause, tx("일시정지됨"), tint = Color.White, modifier = Modifier.size(12.dp))
        else Box(Modifier.size(7.dp).clip(CircleShape).background(Color.White))
        Spacer(Modifier.width(7.dp))
        Text("%02d:%02d:%02d".format(sec / 3600, (sec / 60) % 60, sec % 60), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        val special = vm.mode.isVideo && vm.altSpeed
        if (special) {
            // slow motion / time-lapse: how long the finished clip is
            val clip = vm.clipMs(now) / 1000
            Text(" → %d:%02d".format(clip / 60, clip % 60), color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        if (vm.video.audio != AudioInput.OFF && !special) {
            Spacer(Modifier.width(8.dp))
            val lvl = (vm.audioLevel * 4f).coerceIn(0f, 1f)
            Box(Modifier.size(width = 36.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.3f))) {
                Box(Modifier.fillMaxSize().padding(end = (36f * (1f - lvl)).dp).background(if (lvl > 0.9f) Color(0xFFFFEB3B) else Color.White))
            }
            if (vm.recordingMic != null) {
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Filled.Mic, tx("외부 마이크"), tint = Color.White, modifier = Modifier.size(14.dp))
            }
        }
        // 남은 저장 공간: shown once less than 30 minutes of video fit
        val left = vm.videoSecondsLeft
        if (vm.freeBytes >= 0 && left < 30 * 60) {
            Spacer(Modifier.width(8.dp))
            Text(txf("남은 {0}", dev.procam.media.StorageInfo.durationText(left)), color = Color(0xFFFFEB3B), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

// ------------------------------------------------------------------ top bar & quick panel

@Composable
private fun TopBar(vm: CameraViewModel, rot: Float, panel: Panel, landscape: Boolean, onSettings: () -> Unit, onQuick: () -> Unit, onFilter: () -> Unit) {
    val lens = vm.lens
    val m = vm.manual
    Row(
        Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UpdateDot(inset = 7.dp) { RoundIcon(Icons.Outlined.Settings, rot, desc = tx("설정"), onClick = onSettings) }
        Spacer(Modifier.weight(1f))
        if (lens?.hasFlash == true || vm.screenFlashAvailable) {
            val icon = when (m.flash) {
                FlashMode.OFF -> Icons.Filled.FlashOff
                FlashMode.AUTO -> Icons.Filled.FlashAuto
                FlashMode.ON -> Icons.Filled.FlashOn
                FlashMode.TORCH -> Icons.Filled.FlashlightOn
            }
            RoundIcon(icon, rot, active = m.flash != FlashMode.OFF, desc = tx("플래시")) { vm.cycleFlash() }
            Spacer(Modifier.width(6.dp))
        }
        // One summary pill instead of a row of chips; tap it for the quick panel.
        val open = panel == Panel.QUICK
        val arrow by animateFloatAsState(if (open) 180f else 0f, label = "arrow")
        // Pill (portrait) <-> icon (landscape): cross-fade and resize instead of popping.
        androidx.compose.animation.AnimatedContent(
            landscape, label = "quickPill",
            transitionSpec = { (fadeIn(tween(220, delayMillis = 90)) togetherWith fadeOut(tween(120))) using androidx.compose.animation.SizeTransform(clip = false) },
        ) { land ->
            if (land) {
                RoundIcon(Icons.Filled.Tune, rot, selected = open, desc = tx("빠른 설정"), onClick = onQuick)
            } else Row(
                Modifier.clip(RoundedCornerShape(50)).background(if (open) Ink.copy(alpha = 0.16f) else Chip)
                    .clickable(onClick = onQuick).testTag("skinQuick").padding(start = 14.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(quickSummary(vm), color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Icon(Icons.Filled.KeyboardArrowDown, null, tint = Ink, modifier = Modifier.size(18.dp).rotate(arrow))
            }
        }
        Spacer(Modifier.weight(1f))
        val filterActive = vm.filterId != "original"
        RoundIcon(Icons.Outlined.AutoAwesomeMotion, rot, active = filterActive, selected = panel == Panel.FILTER, desc = tx("필터"), onClick = onFilter)
    }
}

private fun quickSummary(vm: CameraViewModel): String {
    val lens = vm.lens
    val m = vm.mode
    return when {
        m == CaptureMode.NIGHT -> listOfNotNull(
            vm.photo.aspect.label, if (vm.photo.nightBright) tx("밝게") else tx("자연스럽게"),
            if (vm.photo.timerSec > 0) "${vm.photo.timerSec}s" else null,
        ).joinToString("  ·  ")
        !m.isVideo -> {
            val p = vm.effPhoto
            listOfNotNull(
                p.aspect.label,
                when (p.format) { PhotoFormat.JPEG -> "JPEG"; PhotoFormat.RAW_JPEG -> "RAW+J"; PhotoFormat.RAW -> "RAW" },
                if (p.hiRes) lens?.hiResJpegSize()?.let { "${it.width.toLong() * it.height / 1_000_000}MP" } else null,
                if (p.timerSec > 0) "${p.timerSec}s" else null,
                if (vm.mergeActive) txf("합성 {0}", vm.effTweaks.mergeFrames) else null,
                if (vm.aiExtensionActive || m == CaptureMode.AUTO_AI) "AI" else null,
                if (vm.effTweaks.bracket != Bracket.OFF) "BKT" else null,
                if (vm.tweaks.intervalSec > 0) txf("인터벌 {0}s", vm.tweaks.intervalSec) else null,
                if (vm.usesVirtual && vm.virtualFHere > 0f) tx("가상 ") + dev.procam.camera.VirtualAperture.label(vm.virtualFHere) else null,
            ).joinToString("  ·  ")
        }
        else -> {
            val v = vm.activeSpec?.video
            val s = vm.video
            val w = v?.size?.width ?: s.width
            val h = v?.size?.height ?: s.height
            listOfNotNull(
                VideoRes.of(w, h)?.label ?: resLabel(w, h).substringBefore(' '),
                VideoPick.aspectOf(w, h)?.label,
                "${v?.fps ?: s.fps}",
                if (m == CaptureMode.PRO_VIDEO) v?.let { "${it.recorder.bitrate / 1_000_000}M" } else null,
                if (v?.hdr10 == true) "HLG" else null,
                if (s.tone != ToneProfile.STANDARD && v?.hdr10 != true) s.tone.label.uppercase() else null,
            ).joinToString("  ·  ")
        }
    }
}

/** Sets resolution + aspect (keeping the frame rate when that size has it). */
fun pickVideo(vm: CameraViewModel, modes: List<VideoMode>, res: VideoRes, aspect: Aspect) {
    val mo = VideoPick.pick(modes, res, aspect) { it.size.width to it.size.height } ?: return
    val v = vm.video
    val fps = if (v.fps in mo.fps) v.fps else mo.fps.filter { it <= v.fps }.maxOrNull() ?: mo.fps.first()
    vm.updateVideo(v.copy(width = mo.size.width, height = mo.size.height, fps = fps))
}

/** The video size choice as (resolutions, aspects at the current resolution, current mode). */
class VideoChoice(vm: CameraViewModel) {
    val modes: List<VideoMode> = vm.lens?.let { vm.videoModes(it) }.orEmpty()
    private val size: (VideoMode) -> Pair<Int, Int> = { it.size.width to it.size.height }
    private val v = vm.video
    val cur: VideoMode? = VideoPick.pick(modes, VideoRes.of(v.width, v.height) ?: VideoRes.R4K, VideoPick.aspectOf(v.width, v.height) ?: Aspect.R16_9, size)
    val res: VideoRes = cur?.let { VideoRes.of(it.size.width, it.size.height) } ?: VideoRes.R4K
    val aspect: Aspect = cur?.let { VideoPick.aspectOf(it.size.width, it.size.height) } ?: Aspect.R16_9
    val resolutions: List<VideoRes> = VideoPick.resolutions(modes, size)
    val aspects: List<Aspect> = VideoPick.aspects(modes, res, size)
    /** Every size of this resolution was only forced (not advertised by the camera). */
    fun forced(r: VideoRes): Boolean = modes.filter { VideoRes.of(it.size.width, it.size.height) == r }.all { it.forcedFps.size == it.fps.size }
}

/** Aspects in picker order (all shown; the ones this resolution lacks are greyed out). */
val VIDEO_ASPECTS = listOf(Aspect.R16_9, Aspect.R4_3, Aspect.R1_1)

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun QuickRow(label: String, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = TextDim, fontSize = 12.sp, maxLines = 1, softWrap = false,
            modifier = Modifier.padding(start = 16.dp, end = 8.dp).widthIn(min = 46.dp))
        // Wraps instead of running off the panel edge ("RAW(DNG" was cut at large font sizes).
        androidx.compose.foundation.layout.FlowRow(
            Modifier.weight(1f).padding(end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) { content() }
    }
}

@Composable
private fun RoundIcon(icon: ImageVector, rot: Float, active: Boolean = false, selected: Boolean = false, desc: String? = null, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(if (selected) Ink.copy(alpha = 0.16f) else Color.Transparent).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, desc, tint = if (active) Accent else Ink, modifier = Modifier.size(22.dp).rotate(rot))
    }
}

// ------------------------------------------------------------------ zoom

/** One octave (×2) of zoom per this much finger travel on the dial. */
private const val OCTAVE_DP = 88f

/**
 * Zoom bar: tap a stop to jump (0.6 / 1 / 2 / 3 / 5 / 10×), drag sideways anywhere on the bar for a continuous
 * zoom dial (log scale, haptic tick at every stop), long-press to open the lens picker.
 */
enum class ZoomStyle { PILL, CIRCLES, IOS, TONAL, MM, RULER, RING, LCD }

/** Styles that always show the ruler (no buttons): taps on it jump to the nearest stop. */
private val ZoomStyle.alwaysRuler: Boolean get() = this == ZoomStyle.RULER || this == ZoomStyle.RING || this == ZoomStyle.LCD

@Composable
fun ZoomRow(vm: CameraViewModel, style: ZoomStyle = ZoomStyle.PILL, onLensPicker: () -> Unit) {
    val stops = vm.zoomStops()
    if (stops.isEmpty()) return
    val cur = vm.currentRelativeZoom
    val active = stops.lastOrNull { cur >= it.relative - 0.01f } ?: stops.first()
    var dialing by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var lastMove by remember { mutableLongStateOf(0L) }
    LaunchedEffect(dragging, lastMove) {
        if (dialing && !dragging) { delay(1400); dialing = false }
    }
    val haptic = LocalHapticFeedback.current
    var outer by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val centers = remember { mutableStateMapOf<Int, Float>() }
    val octavePx = with(LocalDensity.current) { OCTAVE_DP.dp.toPx() }

    Box(
        Modifier.fillMaxWidth().height(56.dp).testTag("zoomBar")
            .onGloballyPositioned { outer = it }
            .pointerInput(stops) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startZoom = vm.currentRelativeZoom
                    val outcome = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        var r = "up"
                        while (true) {
                            val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            if (abs(c.position.x - down.position.x) > viewConfiguration.touchSlop) { r = "drag"; break }
                        }
                        r
                    }
                    when (outcome) {
                        null -> {   // long press
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            dialing = false
                            onLensPicker()
                            while (true) {
                                val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                c.consume()
                                if (!c.pressed) break
                            }
                        }
                        "up" -> {
                            if (dialing) dialing = false
                            else if (style.alwaysRuler) {
                                // tap on the ruler: the stop nearest the touched value, or the lens picker at the centre / LCD
                                val cx = size.width / 2f
                                val z = startZoom * 2.0.pow(((down.position.x - cx) / octavePx).toDouble()).toFloat()
                                val near = stops.minByOrNull { abs(log2(it.relative) - log2(z)) }
                                if (style == ZoomStyle.LCD || abs(down.position.x - cx) < 34.dp.toPx() || near == null || abs(log2(near.relative) - log2(z)) > 0.3f) onLensPicker()
                                else vm.selectLens(near.lensId, near.zoom)
                            } else {
                                val hit = centers.minByOrNull { abs(it.value - down.position.x) }
                                if (hit != null && abs(hit.value - down.position.x) < 30.dp.toPx()) {
                                    when (hit.key) {
                                        LENS_BUTTON -> onLensPicker()
                                        AUTO_BUTTON -> vm.pickFocal(vm.currentRelativeZoom)
                                        else -> stops.getOrNull(hit.key)?.let { st -> vm.selectLens(st.lensId, st.zoom) }
                                    }
                                }
                            }
                        }
                        else -> {   // drag: continuous dial
                            dialing = true; dragging = true
                            var last = startZoom
                            while (true) {
                                val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed) break
                                c.consume()
                                val dx = c.position.x - down.position.x
                                val z = (startZoom * 2.0.pow((-dx / octavePx).toDouble()).toFloat()).coerceIn(vm.zoomLimits())
                                if (stops.any { (last - it.relative) * (z - it.relative) < 0f }) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                last = z
                                vm.zoomTo(z, settle = false)
                                lastMove = System.nanoTime()
                            }
                            dragging = false
                            vm.zoomTo(vm.currentRelativeZoom, settle = true)
                            lastMove = System.nanoTime()
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val mm = style == ZoomStyle.MM || style == ZoomStyle.RULER || style == ZoomStyle.RING
        if (dialing || style.alwaysRuler) {
            ZoomDial(cur, vm.zoomLimits(), stops, octavePx, style, if (mm) { r -> "${vm.mmOf(r)}" } else null)
        } else {
            val pillShape = when (style) { ZoomStyle.MM -> RoundedCornerShape(3.dp); ZoomStyle.TONAL -> RoundedCornerShape(20.dp); else -> RoundedCornerShape(50) }
            Row(
                Modifier.clip(pillShape).background(when (style) {
                    ZoomStyle.CIRCLES, ZoomStyle.IOS -> Color.Transparent
                    ZoomStyle.TONAL -> Themes.p.plate.copy(alpha = 0.92f)
                    ZoomStyle.MM -> Color.Black.copy(alpha = 0.7f)
                    else -> GlassBg
                }).then(if (style == ZoomStyle.MM) Modifier.border(1.dp, Color.White.copy(alpha = 0.3f), pillShape) else Modifier).padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(if (style == ZoomStyle.CIRCLES || style == ZoomStyle.IOS) 8.dp else 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                stops.forEachIndexed { i, s ->
                    val sel = s == active
                    val label = when {
                        mm && sel && abs(cur - s.relative) > 0.05f -> "${vm.mmOf(cur)}mm"
                        mm -> "${vm.mmOf(s.relative)}" + if (sel) "mm" else ""
                        sel && abs(cur - s.relative) > 0.05f -> LensCaps.fmtZoom(cur) + "×"
                        sel -> s.label + "×"
                        else -> s.label
                    }
                    val (bg, ink) = when (style) {
                        ZoomStyle.CIRCLES -> (if (sel) Color.White else Color.Black.copy(alpha = 0.5f)) to (if (sel) Color.Black else Color.White)
                        ZoomStyle.IOS -> Color.Black.copy(alpha = 0.55f) to (if (sel) Themes.p.accent.let { if (Themes.dark) it else Color(0xFFFFD60A) } else Color.White)
                        ZoomStyle.TONAL -> (if (sel) Themes.p.chipSel else Color.Transparent) to (if (sel) Themes.p.chipSelInk else Ink)
                        ZoomStyle.MM -> (if (sel) Accent else Color.Transparent) to (if (sel) OnAccent else Color.White)
                        else -> (if (sel) Color.White.copy(alpha = 0.14f) else Color.Transparent) to (if (sel) Accent else Color.White.copy(alpha = 0.9f))
                    }
                    val shape = when (style) { ZoomStyle.MM -> RoundedCornerShape(2.dp); ZoomStyle.TONAL -> RoundedCornerShape(16.dp); else -> CircleShape }
                    val boxSize = when (style) {
                        ZoomStyle.IOS -> if (sel) 38.dp else 30.dp
                        ZoomStyle.MM -> 40.dp
                        else -> if (sel) 42.dp else 36.dp
                    }
                    Box(
                        Modifier.size(width = if (style == ZoomStyle.MM || style == ZoomStyle.TONAL) boxSize + 8.dp else boxSize, height = boxSize).clip(shape)
                            .background(bg)
                            .onGloballyPositioned { c ->
                                outer?.takeIf { it.isAttached }?.let { o ->
                                    centers[i] = o.localPositionOf(c, Offset(c.size.width / 2f, c.size.height / 2f)).x
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, color = ink, fontSize = if (sel) 12.sp else 11.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    }
                }
                // A camera picked by id cannot zoom or switch: offer the way back to the automatic lens system.
                if (vm.lensFixed) Box(
                    Modifier.height(36.dp).clip(RoundedCornerShape(50)).background(Accent.copy(alpha = 0.18f))
                        .padding(horizontal = 10.dp).testTag("lensAuto")
                        .semantics { role = Role.Button; onClick { vm.pickFocal(vm.currentRelativeZoom); true } }
                        .onGloballyPositioned { c ->
                            outer?.takeIf { it.isAttached }?.let { o -> centers[AUTO_BUTTON] = o.localPositionOf(c, Offset(c.size.width / 2f, c.size.height / 2f)).x }
                        },
                    contentAlignment = Alignment.Center,
                ) { Text(tx("자동"), color = Accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                // Lens picker button (also: long-press the bar).
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).testTag("lensButton")
                        .semantics { role = Role.Button; contentDescription = tx("렌즈 선택"); onClick { onLensPicker(); true } }
                        .onGloballyPositioned { c ->
                            outer?.takeIf { it.isAttached }?.let { o -> centers[LENS_BUTTON] = o.localPositionOf(c, Offset(c.size.width / 2f, c.size.height / 2f)).x }
                        },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.Camera, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(18.dp)) }
            }
        }
    }
}

private const val LENS_BUTTON = -1
private const val AUTO_BUTTON = -2

/** Log-scale ruler centred on the current zoom; labelled at the zoom stops. */
@Composable
private fun ZoomDial(cur: Float, limits: ClosedFloatingPointRange<Float>, stops: List<ZoomStop>, octavePx: Float,
                     style: ZoomStyle = ZoomStyle.PILL, mmLabel: ((Float) -> String)? = null) {
    val tm = rememberTextMeasurer()
    val p = Themes.p
    val tick = when (style) { ZoomStyle.RING -> Color(0xFFF3E7CF); ZoomStyle.LCD -> p.lcdInk; else -> Color.White }
    val labelStyle = TextStyle(color = tick, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
        fontFamily = if (style == ZoomStyle.LCD) androidx.compose.ui.text.font.FontFamily.Monospace else null)
    val bgMod = when (style) {
        ZoomStyle.RULER -> Modifier.background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))))
        ZoomStyle.RING -> Modifier.clip(RoundedCornerShape(6.dp)).background(Brush.verticalGradient(listOf(Color(0xFF1C140E), Color(0xFF4A3828), Color(0xFF1C140E))))
            .border(1.dp, Color(0xFFC9A777).copy(alpha = 0.6f), RoundedCornerShape(6.dp))
        ZoomStyle.LCD -> Modifier.clip(RoundedCornerShape(4.dp)).background(p.lcd).border(2.dp, p.plate, RoundedCornerShape(4.dp))
        else -> Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.5f))
    }
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp).fillMaxHeight().then(bgMod),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            if (style == ZoomStyle.RING) {
                // knurled grip moving with the zoom
                val gap = 6.dp.toPx()
                var x = ((-log2(cur) * octavePx) % gap + gap) % gap
                while (x < size.width) { drawLine(Color.Black.copy(alpha = 0.45f), Offset(x, 0f), Offset(x, size.height * 0.3f), 2f); x += gap }
            }
            val cx = size.width / 2f
            val lc = log2(cur)
            fun xOf(v: Float) = cx + (log2(v) - lc) * octavePx
            val steps = 10
            val first = floor(log2(limits.start) * steps).toInt()
            val last = ceil(log2(limits.endInclusive) * steps).toInt()
            for (k in first..last) {
                val v = 2f.pow(k / steps.toFloat())
                if (v < limits.start - 1e-3f || v > limits.endInclusive + 1e-3f) continue
                val x = xOf(v)
                if (x < 0f || x > size.width) continue
                val fade = (1f - abs(x - cx) / cx).coerceIn(0.15f, 1f)
                drawLine(tick.copy(alpha = 0.45f * fade), Offset(x, size.height * 0.62f), Offset(x, size.height * 0.8f), 1.dp.toPx())
            }
            for (s in stops) {
                val x = xOf(s.relative)
                if (x < -20f || x > size.width + 20f) continue
                val fade = (1f - abs(x - cx) / cx).coerceIn(0.2f, 1f)
                drawLine(tick.copy(alpha = fade), Offset(x, size.height * 0.56f), Offset(x, size.height * 0.84f), 1.5.dp.toPx())
                val t = tm.measure(mmLabel?.invoke(s.relative) ?: s.label, labelStyle)
                // keep clear of the current value ("1.9×") printed above the centre line
                if (abs(x - cx) > t.size.width / 2f + 26.dp.toPx()) {
                    drawText(t, topLeft = Offset(x - t.size.width / 2f, size.height * 0.12f), alpha = fade)
                }
            }
            drawLine(if (style == ZoomStyle.LCD) tick else Accent, Offset(cx, size.height * 0.5f), Offset(cx, size.height * 0.9f), 2.5.dp.toPx(), cap = StrokeCap.Round)
        }
        Text(
            (mmLabel?.invoke(cur)?.let { "${it}mm" } ?: (LensCaps.fmtZoom(cur) + "×")), color = if (style == ZoomStyle.LCD) tick else Accent,
            fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = if (style == ZoomStyle.LCD) androidx.compose.ui.text.font.FontFamily.Monospace else null,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 5.dp),
        )
    }
}

/**
 * Lens picker: big cards per field of view (ultra-wide … telephoto) that go through the automatic lens system, the
 * front camera, and — folded away under "카메라 직접 선택" — every camera id (physical sub-lenses, hidden ids).
 */
@Composable
private fun LensPicker(vm: CameraViewModel, onClose: () -> Unit) {
    val cur = vm.lens
    var advanced by remember { mutableStateOf(vm.lensFixed) }
    Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 460.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(PanelBg)
                .heightIn(max = 380.dp).frameSafeVerticalScroll(rememberScrollState()).padding(vertical = 6.dp).testTag("lensPicker"),
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tx("렌즈 선택"), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(tx("닫기"), color = TextDim, fontSize = 13.sp,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClose).padding(horizontal = 12.dp, vertical = 10.dp))
            }
            if (vm.recording) SmallNote(tx("녹화 중에는 렌즈를 바꿀 수 없습니다"))
            if (vm.lensFixed && cur != null) Row(
                Modifier.padding(horizontal = 12.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(Accent.copy(alpha = 0.12f)).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(keepAll(txf("ID {0}을(를) 직접 쓰는 중이라 줌·렌즈 전환이 되지 않습니다", cur.id)), color = Ink, fontSize = 12.sp,
                    lineHeight = 16.sp, modifier = Modifier.weight(1f).padding(end = 8.dp))
                Chip(tx("자동으로"), true, enabled = !vm.recording) { vm.pickFocal(cur.relZoom); onClose() }
            }
            Text(tx("화각"), color = TextDim, fontSize = 11.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 16.dp, top = 6.dp, bottom = 4.dp))
            val stops = vm.focalStops()
            val zoom = vm.currentRelativeZoom
            val activeT = if (cur == null || cur.isFront || vm.lensFixed) null else stops.lastOrNull { zoom >= it.relative - 0.01f }?.relative
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                stops.forEach { st ->
                    LensCard(st.label + "×", st.name, "${st.mm}mm", st.relative == activeT, !vm.recording, "focal_${st.label}") {
                        vm.pickFocal(st.relative); onClose()
                    }
                }
                vm.lenses.firstOrNull { it.isFront }?.let { f ->
                    LensCard(tx("전면"), tx("셀피"), "${f.equivFocal.roundToInt()}mm", cur?.isFront == true, !vm.recording, "focal_front") {
                        if (cur?.isFront != true) vm.flipCamera(); onClose()
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().clickable { advanced = !advanced }.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tx("카메라 직접 선택 (고급)"), color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Icon(Icons.Filled.KeyboardArrowDown, null, tint = TextDim, modifier = Modifier.size(20.dp).rotate(if (advanced) 180f else 0f))
            }
            if (advanced) {
                val groups = listOf(tx("후면") to vm.lenses.filter { !it.isFront }, tx("전면") to vm.lenses.filter { it.isFront })
                for ((title, list) in groups) {
                    if (list.isEmpty()) continue
                    Text(title, color = TextDim, fontSize = 11.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 16.dp, top = 2.dp, bottom = 2.dp))
                    list.forEach { l ->
                        val sel = l.id == cur?.id
                        val parts = l.longName.split(" · ")
                        Row(
                            Modifier.fillMaxWidth().clickable(enabled = !vm.recording) { vm.selectLens(l.id); onClose() }
                                .background(if (sel) Chip else Color.Transparent)
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(l.shortName, color = if (sel) Accent else Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, softWrap = false, modifier = Modifier.widthIn(min = 52.dp).padding(end = 8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(parts.first(), color = Ink, fontSize = 13.sp)
                                val extra = parts.drop(1).joinToString(" · ") + if (l.isPhysical || l.hidden) tx(" · 고정 화각(줌 안 됨)") else ""
                                if (extra.isNotBlank()) Text(keepAll(extra), color = TextDim, fontSize = 11.sp, lineHeight = 15.sp)
                            }
                            if (sel) Icon(Icons.Filled.Check, null, tint = Accent, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                SmallNote(tx("물리 렌즈 · 숨김 ID는 설정 → 렌즈 · 제한 해제에서 켜고 끕니다."), Modifier.padding(top = 2.dp))
            }
            SmallNote(tx("배율 바 오른쪽 렌즈 버튼이나 배율 바를 꾹 눌러 이 화면을 엽니다. 배율 바를 옆으로 밀면 연속 줌."),
                Modifier.padding(top = 2.dp, bottom = 4.dp))
        }
    }
}

@Composable
private fun LensCard(big: String, name: String, mm: String, selected: Boolean, enabled: Boolean, tag: String, onClick: () -> Unit) {
    Column(
        Modifier.width(78.dp).clip(RoundedCornerShape(16.dp))
            .background(if (selected) Accent.copy(alpha = 0.18f) else Chip)
            .border(1.5.dp, if (selected) Accent else Color.Transparent, RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick).testTag(tag)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(big, color = if (selected) Accent else Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        Text(name, color = Ink, fontSize = 11.sp, maxLines = 2, lineHeight = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 4.dp))
        Text(mm, color = TextDim, fontSize = 10.sp, maxLines = 1)
    }
}

// ------------------------------------------------------------------ bottom bar

@Composable
private fun BottomBar(vm: CameraViewModel, rot: Float, bottomInset: Dp, dial: DialState) {
    Column(Modifier.fillMaxWidth().background(ScreenBg).padding(bottom = bottomInset + 10.dp)) {
        Box(Modifier.fillMaxWidth()) {
            if (vm.expertModes) SkinModeDial(vm, dial) else ModeCarousel(vm)
        }
        ShutterRow(vm, rot)
    }
}

/**
 * Phone-style mode bar: the selected mode always slides to the centre (9 modes no longer fit one screen width).
 * Tap a name, or swipe the bar left / right for the next mode.
 */
enum class ModeStripStyle { DOT, PILL, CAPS }

@Composable
fun ModeCarousel(vm: CameraViewModel, style: ModeStripStyle = ModeStripStyle.DOT) {
    val modes = vm.modes
    val centers = remember(modes) { mutableStateMapOf<Int, Float>() }
    val sel = modes.indexOf(vm.mode)
    val cur by rememberUpdatedState(vm.mode)
    val swipePx = with(LocalDensity.current) { 36.dp.toPx() }
    BoxWithConstraints(
        Modifier.fillMaxWidth().clipToBounds().padding(vertical = 10.dp)
            .pointerInput(Unit) {
                var acc = 0f
                detectHorizontalDragGestures(
                    onDragStart = { acc = 0f },
                    onDragEnd = {
                        if (abs(acc) > swipePx) {
                            val dir = if (acc < 0) 1 else -1
                            var i = modes.indexOf(cur) + dir
                            while (i in modes.indices && !vm.modeAvailable(modes[i])) i += dir
                            if (i in modes.indices) vm.changeMode(modes[i])
                        }
                    },
                ) { _, dx -> acc += dx }
            },
    ) {
        val half = constraints.maxWidth / 2f
        val target = centers[sel]?.let { half - it }
        val off = remember(modes) { Animatable(0f) }
        var placed by remember(modes) { mutableStateOf(false) }
        LaunchedEffect(target) {
            if (target == null) return@LaunchedEffect
            if (!placed) { off.snapTo(target); placed = true }
            else off.animateTo(target, spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow))
        }
        Row(
            Modifier.wrapContentWidth(Alignment.Start, unbounded = true)
                .offset { IntOffset(off.value.roundToInt(), 0) }
                .graphicsLayer { alpha = if (placed) 1f else 0f },
        ) {
            modes.forEachIndexed { i, m ->
                val selected = vm.mode == m
                val ok = vm.modeAvailable(m)
                Column(
                    Modifier.onGloballyPositioned { c -> centers[i] = c.positionInParent().x + c.size.width / 2f }
                        .clip(RoundedCornerShape(if (style == ModeStripStyle.PILL) 50 else 10))
                        .background(if (style == ModeStripStyle.PILL && selected) Themes.p.chip.copy(alpha = 1f) else Color.Transparent)
                        .clickable(enabled = !vm.recording && ok) { vm.changeMode(m) }
                        .padding(horizontal = 12.dp, vertical = if (style == ModeStripStyle.PILL) 7.dp else 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val c by androidx.compose.animation.animateColorAsState(
                        when {
                            selected -> Ink
                            vm.recording || !ok -> Ink.copy(alpha = 0.22f)
                            else -> Ink.copy(alpha = 0.55f)
                        }, tween(220), label = "modeInk",
                    )
                    Text(m.label, color = if (style == ModeStripStyle.CAPS && selected) Accent else c, fontSize = 13.sp,
                        fontWeight = if (selected || style == ModeStripStyle.CAPS) FontWeight.SemiBold else FontWeight.Medium,
                        letterSpacing = if (style == ModeStripStyle.CAPS) 1.2.sp else androidx.compose.ui.unit.TextUnit.Unspecified, maxLines = 1)
                    if (style == ModeStripStyle.DOT) {
                        Spacer(Modifier.height(4.dp))
                        Box(Modifier.size(4.dp).clip(CircleShape).background(if (selected) Accent else Color.Transparent))
                    }
                }
            }
        }
    }
}

/** Shared between the dial (bottom bar) and its description card (over the viewfinder). */
class DialState {
    /** Mode the dial points at but that is not chosen yet (null = the dial rests on the current mode). */
    var pending by mutableStateOf<CaptureMode?>(null)
    /** 0..1 while waiting to choose [pending] by itself. */
    var progress by mutableFloatStateOf(0f)
    var dragging by mutableStateOf(false)
}

internal const val DIAL_DWELL_MS = 1400

/** Chooses what the dial points at (or springs back when that mode can't be used here). */
internal fun commitDial(vm: CameraViewModel, dial: DialState) {
    val p = dial.pending ?: return
    dial.pending = null
    dial.progress = 0f
    if (vm.modeAvailable(p)) vm.changeMode(p)
}

/**
 * Mirrorless / DSLR-style mode dial (전문 set), seen from behind the camera: the top of a knurled wheel with the mode letters
 * printed round its rim and a fixed index mark. Swipe to turn it, read the card about the mode it points at, then
 * leave it there (chosen after a moment) or tap the screen to choose at once.
 */
@Composable
fun ModeDial(vm: CameraViewModel, dial: DialState, detent: Boolean = false) {
    val modes = vm.modes
    val density = LocalDensity.current
    val stepDeg = 24f                              // angle between two modes on the rim
    val sel = modes.indexOf(vm.mode).coerceAtLeast(0)
    val pos = remember(modes) { Animatable(sel.toFloat()) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val curMode by rememberUpdatedState(vm.mode)
    val recording by rememberUpdatedState(vm.recording)
    val dragPxPerStep = with(density) { 58.dp.toPx() }
    var dialMoveAt by remember { mutableStateOf(0L) }
    var dialUpAt by remember { mutableStateOf(0L) }

    // Rest on the current mode whenever nothing is pending (after choosing, or after springing back).
    LaunchedEffect(vm.mode, dial.pending, dial.dragging, modes) {
        if (dial.pending == null && !dial.dragging) pos.animateTo(modes.indexOf(vm.mode).coerceAtLeast(0).toFloat(), spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow))
    }
    // Leave it on a mode for a moment = choose it.
    LaunchedEffect(dial.pending) {
        val p = dial.pending ?: run { dial.progress = 0f; return@LaunchedEffect }
        val start = withFrameMillis { it }
        while (true) {
            val t = withFrameMillis { it } - start
            dial.progress = (t / DIAL_DWELL_MS.toFloat()).coerceAtMost(1f)
            if (t >= DIAL_DWELL_MS) break
        }
        if (dial.pending == p) {
            if (vm.modeAvailable(p)) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            commitDial(vm, dial)
        }
    }

    fun point(idx: Int) {
        val m = modes[idx.coerceIn(0, modes.size - 1)]
        val next = if (m == curMode) null else m
        if (next != dial.pending) {
            dial.pending = next
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)   // detent click
        }
    }

    BoxWithConstraints(
        Modifier.fillMaxWidth().height(84.dp).clipToBounds().testTag("modeDial")
            .pointerInput(modes) {
                // Sees the lift before the drag handler does: a thumb that rested before lifting must not coast on.
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        e.changes.firstOrNull { !it.pressed && it.previousPressed }?.let { dialUpAt = it.uptimeMillis }
                    }
                }
            }
            .pointerInput(modes) {
                // Turned like a real wheel: it follows the thumb, keeps spinning after a flick and settles on a detent.
                val vt = androidx.compose.ui.input.pointer.util.VelocityTracker()
                var startIdx = 0
                detectHorizontalDragGestures(
                    onDragStart = { if (!recording) dial.dragging = true; vt.resetTracking(); startIdx = pos.value.roundToInt() },
                    onDragEnd = {
                        dial.dragging = false
                        if (detent) {
                            // one notch per swipe, no coasting
                            val d = pos.value - startIdx
                            val target = (startIdx + if (abs(d) > 0.25f) (if (d > 0) 1 else -1) else 0).coerceIn(0, modes.size - 1)
                            point(target)
                            scope.launch { pos.animateTo(target.toFloat(), spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium)) }
                            return@detectHorizontalDragGestures
                        }
                        // a flick only if the thumb was still moving when it let go
                        val v = if (dialUpAt - dialMoveAt > 90L) 0f else vt.calculateVelocity().x
                        val target = (pos.value - v / dragPxPerStep * 0.18f).roundToInt().coerceIn(0, modes.size - 1)
                        point(target)
                        scope.launch { pos.animateTo(target.toFloat(), spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow), initialVelocity = -v / dragPxPerStep) }
                    },
                    onDragCancel = { dial.dragging = false },
                ) { change, dx ->
                    if (recording) return@detectHorizontalDragGestures
                    change.consume()
                    vt.addPosition(change.uptimeMillis, change.position)
                    dialMoveAt = change.uptimeMillis
                    var v = (pos.value - dx / dragPxPerStep).coerceIn(-0.3f, modes.size - 0.7f)
                    if (detent) v = v.coerceIn(startIdx - 1f, startIdx + 1f)
                    scope.launch { pos.snapTo(v) }
                    point(v.roundToInt())
                }
            }
            .pointerInput(modes) {
                // tap either side of the index = one click that way
                detectTapGestures { o ->
                    if (recording) return@detectTapGestures
                    val cur = (dial.pending?.let { modes.indexOf(it) } ?: modes.indexOf(curMode)).coerceAtLeast(0)
                    val third = size.width / 3f
                    val n = when { o.x < third -> cur - 1; o.x > 2 * third -> cur + 1; else -> { commitDial(vm, dial); return@detectTapGestures } }
                        .coerceIn(0, modes.size - 1)
                    point(n)
                    scope.launch { pos.animateTo(n.toFloat(), spring(dampingRatio = 0.7f)) }
                }
            },
    ) {
        val w = constraints.maxWidth.toFloat()
        val radius = w * 0.78f                      // big wheel: only its top shows
        val top = with(density) { 14.dp.toPx() }
        val centre = Offset(w / 2f, top + radius)
        val ink = Ink
        val accent = Accent
        val rim = ScreenBg
        val dark = Themes.dark
        val measurer = rememberTextMeasurer()
        val photoIcon = androidx.compose.ui.graphics.vector.rememberVectorPainter(PhotoModeIcon)
        Canvas(Modifier.fillMaxSize()) {
            // wheel face: metal-ish band with a highlight on the top edge
            val face = androidx.compose.ui.graphics.Brush.verticalGradient(
                if (dark) listOf(Color(0xFF3A3B40), Color(0xFF1C1D20), rim) else listOf(Color(0xFFE9E9EC), Color(0xFFC9C9CF), rim),
                startY = top, endY = size.height,
            )
            drawCircle(face, radius, centre)
            drawCircle(ink.copy(alpha = 0.25f), radius, centre, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f))
            // knurling: fine ridges every 4° that turn with the wheel
            val rot = -pos.value * stepDeg
            var k = -60
            while (k <= 60) {
                val ang = Math.toRadians((k * 4f + rot % 4f).toDouble())
                val sx = centre.x + (radius - 2f) * kotlin.math.sin(ang).toFloat()
                val sy = centre.y - (radius - 2f) * kotlin.math.cos(ang).toFloat()
                val ex = centre.x + (radius - 14f) * kotlin.math.sin(ang).toFloat()
                val ey = centre.y - (radius - 14f) * kotlin.math.cos(ang).toFloat()
                val fade = (1f - abs(k) / 60f)
                drawLine(ink.copy(alpha = 0.18f * fade), Offset(sx, sy), Offset(ex, ey), 2f)
                k++
            }
            // mode letters printed on the rim
            modes.forEachIndexed { i, m ->
                val deg = (i - pos.value) * stepDeg
                if (abs(deg) > 70f) return@forEachIndexed
                val ang = Math.toRadians(deg.toDouble())
                val r = radius - 40f * density.density / 2.6f - 30f
                val px = centre.x + r * kotlin.math.sin(ang).toFloat()
                val py = centre.y - r * kotlin.math.cos(ang).toFloat()
                val ok = vm.modeAvailable(m)
                val centred = abs(deg) < stepDeg / 2f
                val style = TextStyle(
                    fontSize = if (m.glyph.length > 2) 14.sp else 19.sp, fontWeight = FontWeight.Bold,
                    color = when { !ok -> ink.copy(alpha = 0.25f); centred -> accent; else -> ink.copy(alpha = 0.85f - abs(deg) / 140f) },
                )
                rotate(deg, Offset(px, py)) { drawModeGlyph(m, Offset(px, py), style, measurer, photoIcon) }
            }
            // fixed index mark above the wheel
            val tri = androidx.compose.ui.graphics.Path().apply {
                moveTo(w / 2f - 10f, 0f); lineTo(w / 2f + 10f, 0f); lineTo(w / 2f, top - 1f); close()
            }
            drawPath(tri, accent)
        }
        // Name of the mode under the index mark (tap = choose / show the card).
        val shown = dial.pending ?: vm.mode
        Text(
            shown.title, color = Ink.copy(alpha = 0.9f), fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).clip(RoundedCornerShape(50))
                .background(ScreenBg.copy(alpha = 0.7f)).padding(horizontal = 10.dp, vertical = 2.dp),
        )
    }
}

/** What the dial points at: name, what it does, and the "leave it / tap to choose" countdown. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.DialCard(vm: CameraViewModel, dial: DialState) {
    val shown = dial.pending
    var last by remember { mutableStateOf<CaptureMode?>(null) }
    if (shown != null) last = shown
    androidx.compose.animation.AnimatedVisibility(
        visible = shown != null,
        modifier = Modifier.matchParentSize(),
        enter = fadeIn(tween(140)), exit = fadeOut(tween(220)),
    ) {
        val m = last ?: return@AnimatedVisibility
        val ok = vm.modeAvailable(m)
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f))
                .pointerInput(Unit) { detectTapGestures { commitDial(vm, dial) } },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier.padding(horizontal = 28.dp).widthIn(max = 380.dp).clip(RoundedCornerShape(CardRadius)).background(PanelBg)
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                androidx.compose.animation.AnimatedContent(m, label = "dialGlyph",
                    transitionSpec = { (fadeIn(tween(160)) togetherWith fadeOut(tween(100))) }) { mm ->
                    Box(Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)).background(if (ok) Accent else Chip), contentAlignment = Alignment.Center) {
                        ModeGlyph(mm, if (ok) OnAccent else TextDim, if (mm.glyph.length > 2) 20.sp else 30.sp)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(m.title, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(6.dp))
                Text(keepAll(m.desc), color = TextDim, fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)
                if (!ok) {
                    Spacer(Modifier.height(8.dp))
                    val f = vm.lens?.apertures?.firstOrNull()
                    Text(keepAll(tx("이 렌즈는 조리개가 고정") + (if (f != null) "(f/$f)" else "") + tx("이고 가상 조리개(Google Play 서비스)도 쓸 수 없어 선택할 수 없습니다. 다이얼이 제자리로 돌아갑니다.")),
                        color = Color(0xFFFF8A65), fontSize = 12.sp, lineHeight = 16.sp, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(14.dp))
                Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Ink.copy(alpha = 0.12f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(dial.progress).background(if (ok) Accent else TextDim))
                }
                Spacer(Modifier.height(8.dp))
                Text(if (ok) tx("그대로 두면 선택돼요 · 화면을 탭하면 바로 선택") else tx("잠시 후 원래 모드로 돌아갑니다"),
                    color = TextDim, fontSize = 11.sp, textAlign = TextAlign.Center)
            }
        }
    }
}

/** Touch bar: a short line about the mode just chosen. */
@Composable
private fun ModeHint(vm: CameraViewModel, enabled: Boolean, modifier: Modifier) {
    var last by remember { mutableStateOf<CaptureMode?>(null) }
    vm.modeHint?.let { last = it }
    androidx.compose.animation.AnimatedVisibility(
        visible = vm.modeHint != null && enabled, modifier = modifier,
        enter = fadeIn(tween(160)) + androidx.compose.animation.slideInVertically(tween(220)) { -it / 3 },
        exit = fadeOut(tween(260)),
    ) {
        val m = last ?: return@AnimatedVisibility
        Column(
            Modifier.padding(horizontal = 24.dp).widthIn(max = 360.dp).clip(RoundedCornerShape(16.dp)).background(GlassBg)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(m.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(keepAll(m.desc), color = Color.White.copy(alpha = 0.82f), fontSize = 11.sp, lineHeight = 15.sp, textAlign = TextAlign.Center)
        }
    }
}

/** Dark veil while the camera restarts for another lens / aspect / mode, so the old frame never stretches or jumps. */
@Composable
private fun SwitchVeil(switching: Boolean) {
    val a by animateFloatAsState(if (switching) 1f else 0f, if (switching) tween(110) else tween(260, delayMillis = 60), label = "veil")
    if (a > 0f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = a }.background(Color.Black))
}

@Composable
private fun ShutterRow(vm: CameraViewModel, rot: Float) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        GalleryButton(vm, rot, GalleryLook.ROUNDED)
        ShutterButton(vm, rot, ShutterFace.RING)
        FlipButton(vm, rot, FlipLook.CIRCLE)
    }
}

enum class GalleryLook { ROUNDED, CIRCLE, SQUARE, PLAY, PRINT, CHUNKY }
enum class FlipLook { CIRCLE, TONAL, SQUARE, WHEEL, CHUNKY }

/** Last photo (tap: open, hold: share) — or, while recording a clip, pause / resume. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun GalleryButton(vm: CameraViewModel, rot: Float, look: GalleryLook, size: Dp = 50.dp) {
    val ctx = LocalContext.current
    val p = Themes.p
    val shape: androidx.compose.ui.graphics.Shape = when (look) {
        GalleryLook.CIRCLE -> CircleShape
        GalleryLook.SQUARE -> RoundedCornerShape(8.dp)
        GalleryLook.PLAY -> RoundedCornerShape(p.radius.dp)
        GalleryLook.PRINT -> RoundedCornerShape(2.dp)
        GalleryLook.CHUNKY -> RoundedCornerShape(12.dp)
        GalleryLook.ROUNDED -> RoundedCornerShape(14.dp)
    }
    if (vm.recording && vm.mode.isVideo) Box(
        Modifier.size(size).clip(shape).background(Chip).testTag("pause").clickable { vm.togglePause() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(if (vm.recordPaused) Icons.Filled.FiberManualRecord else Icons.Filled.Pause,
            if (vm.recordPaused) tx("녹화 계속") else tx("일시정지"),
            tint = if (vm.recordPaused) Color(0xFFE5393B) else Ink, modifier = Modifier.size(24.dp).rotate(rot))
        return
    }
    val base = when (look) {
        GalleryLook.PRINT -> Modifier.size(size).rotate(rot - 6f).background(Color(0xFFF8F3EA), shape).padding(4.dp).padding(bottom = 6.dp)
        GalleryLook.PLAY -> Modifier.size(size).rotate(rot).clip(shape).background(p.plate).border(1.dp, Hairline, shape)
        GalleryLook.CHUNKY -> Modifier.size(size).rotate(rot).shadow(3.dp, shape).clip(shape).background(p.plate)
        else -> Modifier.size(size).rotate(rot).clip(shape).background(Chip)
    }
    Box(
        base.clip(shape).testTag("gallery")
            .combinedClickable(
                enabled = !vm.recording,
                onLongClick = { if (!vm.thumbHidden) vm.lastUri?.let { shareMedia(ctx, it) } },
                onLongClickLabel = tx("클라우드·앱으로 보내기"),
            ) {
                // 실험실 현상 기다리기: nothing to look at until the roll is finished
                if (vm.thumbHidden) vm.toast(txf("현상 중 · 이 롤을 다 찍으면 볼 수 있습니다 ({0}/{1})", vm.filmShots, vm.rollSize))
                // 설정 › 저장 › 갤러리 버튼: the gallery app (default) or the latest shot (RealCam viewer or another app)
                else onGalleryButton(ctx, vm)
            },
        contentAlignment = Alignment.Center,
    ) {
        val t = if (vm.thumbHidden) null else vm.lastThumb
        when {
            vm.thumbHidden -> Column(Modifier.fillMaxSize().padding(2.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                val ink = if (look == GalleryLook.PRINT) Color(0xFF6B5A48) else Ink
                val fit = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
                Text("${vm.filmShots}/${vm.rollSize}", style = fit.copy(color = ink, fontSize = 11.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold), maxLines = 1, softWrap = false)
                Text(tx("현상 중"), style = fit.copy(color = if (look == GalleryLook.PRINT) ink else TextDim, fontSize = 8.sp, lineHeight = 9.sp), maxLines = 1, softWrap = false)
            }
            look == GalleryLook.PLAY || look == GalleryLook.CHUNKY ->
                // camera-style playback key; the last shot shows faintly behind the ▶
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (t != null) Image(t.asImageBitmap(), null, contentScale = ContentScale.Crop, alpha = 0.35f, modifier = Modifier.fillMaxSize())
                    Icon(Icons.Filled.PlayArrow, tx("재생 · 방금 찍은 사진"),
                        tint = if (Themes.skin == Skin.VERDICT) Color(0xFF4FA3FF) else Ink, modifier = Modifier.size(26.dp))
                }
            t != null -> Image(t.asImageBitmap(), tx("방금 찍은 사진"), contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else -> Icon(Icons.Outlined.PhotoLibrary, tx("갤러리"), tint = if (look == GalleryLook.PRINT) Color(0xFF6B5A48) else Ink, modifier = Modifier.size(24.dp))
        }
        if (vm.processing > 0) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Accent, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
            }
        }
    }
}

/** Front / back switch — or, during QuickTake, the lock the shutter slides onto. */
@Composable
fun FlipButton(vm: CameraViewModel, rot: Float, look: FlipLook, size: Dp = 50.dp) {
    val p = Themes.p
    val shape: androidx.compose.ui.graphics.Shape = when (look) {
        FlipLook.TONAL -> RoundedCornerShape(18.dp)
        FlipLook.SQUARE -> RoundedCornerShape(p.radius.dp)
        FlipLook.CHUNKY -> RoundedCornerShape(12.dp)
        else -> CircleShape
    }
    val mod = when (look) {
        FlipLook.TONAL -> Modifier.size(size).clip(shape).background(p.plate)
        FlipLook.SQUARE -> Modifier.size(size).clip(shape).background(p.plate).border(1.dp, Hairline, shape)
        FlipLook.CHUNKY -> Modifier.size(size).shadow(3.dp, shape).clip(shape).background(p.plate)
        FlipLook.WHEEL -> Modifier.size(width = size * 0.62f, height = size * 1.25f).clip(RoundedCornerShape(8.dp)).drawBehind {
            // film-advance thumbwheel: ridged brass drum
            drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color(0xFF6E5233), Color(0xFFD9B98A), Color(0xFF6E5233))))
            var y = 3.dp.toPx()
            while (y < size.toPx() * 1.25f) {
                drawLine(Color(0x66000000), Offset(0f, y), Offset(this.size.width, y), 1.5.dp.toPx())
                y += 5.dp.toPx()
            }
        }
        FlipLook.CIRCLE -> Modifier.size(size).clip(shape).background(Chip)
    }
    Box(
        mod.clickable(enabled = !vm.recording) { vm.flipCamera() }.testTag("flip"),
        contentAlignment = Alignment.Center,
    ) {
        val tint = if (look == FlipLook.WHEEL) Color(0xFF2A1E15) else if (vm.recording) Ink.copy(alpha = 0.3f) else Ink
        if (vm.recording && !vm.mode.isVideo && !vm.quickLocked) {
            // QuickTake: slide the shutter here to keep recording hands-free.
            Icon(Icons.Filled.Lock, tx("녹화 고정"), tint = if (look == FlipLook.WHEEL) tint else Ink, modifier = Modifier.size(22.dp).rotate(rot))
        } else {
            Icon(Icons.Filled.Cameraswitch, tx("카메라 전환"), tint = tint, modifier = Modifier.size(if (look == FlipLook.WHEEL) 18.dp else 24.dp).rotate(rot))
        }
    }
}

/** How the shutter itself is drawn (the gestures are the same everywhere). */
enum class ShutterFace { RING, IOS, PIXEL, SILVER, RUBBER, MINIMAL, BRASS, THREADED, OVAL, HUD, GLOSS, PILL, CHROME, FLUENT, DISC, INSTANT, GLASSY, NEX, ATELIER }

/**
 * The shutter: tap = the mode's shutter; in photo modes hold / slide left · right · up do what 설정 › 촬영 보조 says
 * (QuickTake, burst, joystick, half-press …). [face] is only the look.
 */
@Composable
fun ShutterButton(vm: CameraViewModel, rot: Float, face: ShutterFace) {
    run {
        val video = vm.mode.isVideo
        val quick = vm.recording && !video   // QuickTake running
        var pressed by remember { mutableStateOf(false) }
        var drag by remember { mutableStateOf(Offset.Zero) }
        /** What the shutter is doing right now (shown above it), null = nothing special. */
        var gesture by remember { mutableStateOf<String?>(null) }
        /** Joystick deflection (-1..1 per axis, y down) while the shutter is held as a joystick. */
        var joy by remember { mutableStateOf(Offset.Zero) }
        // read inside the gesture loop, which is started once: it must see the current holding angle, not the first one
        val rotNow by androidx.compose.runtime.rememberUpdatedState(rot)
        // The shutter springs back to its place when let go.
        val shown by androidx.compose.animation.core.animateOffsetAsState(
            drag, if (pressed) androidx.compose.animation.core.snap() else spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium), label = "knob",
        )
        // Joystick: rate control — the further from the centre, the faster the chosen controls change (설정 › 촬영 보조).
        LaunchedEffect(gesture == "joy") {
            if (gesture != "joy") return@LaunchedEffect
            val drive = JoyDrive()
            var last = 0L
            while (true) {
                val now = androidx.compose.runtime.withFrameNanos { it }
                val dt = if (last == 0L) 0f else (now - last) / 1e9f
                last = now
                val j = joy
                drive.drive(vm, vm.assist.joyVertical, -j.y, dt)
                drive.drive(vm, vm.assist.joyHorizontal, j.x, dt)
            }
        }
        val haptic = LocalHapticFeedback.current
        val scale by animateFloatAsState(if (pressed && !quick) 0.9f else 1f, label = "shutter")
        val innerSize by animateFloatAsState(if (vm.recording && (video || vm.quickLocked)) 26f else if (quick) 44f else 62f, label = "inner")
        val corner by animateFloatAsState(if (vm.recording && (video || vm.quickLocked)) 7f else 31f, label = "corner")
        val pill = face == ShutterFace.OVAL || face == ShutterFace.PILL
        val faceShape: androidx.compose.ui.graphics.Shape = if (pill) RoundedCornerShape(50) else CircleShape
        val faceW = when (face) { ShutterFace.OVAL -> 112.dp; ShutterFace.PILL -> 116.dp; else -> 78.dp }
        val faceH = when (face) { ShutterFace.OVAL -> 64.dp; ShutterFace.PILL -> 58.dp; else -> 78.dp }
        val alert = quick || vm.burstCount >= 0
        val ringColor = when {
            alert -> Color(0xFFE5393B)
            vm.halfPressed -> Accent
            face == ShutterFace.PIXEL -> Themes.p.shutterRing
            face == ShutterFace.RING || face == ShutterFace.IOS || face == ShutterFace.MINIMAL || face == ShutterFace.HUD || face == ShutterFace.FLUENT -> Themes.p.shutterRing
            else -> Color.Transparent
        }
        val ringW = when { alert || vm.halfPressed -> 3.dp; face == ShutterFace.PIXEL -> 6.dp; face == ShutterFace.IOS -> 5.dp
            face == ShutterFace.MINIMAL -> 1.5.dp; face == ShutterFace.HUD -> 2.dp; face == ShutterFace.FLUENT -> 4.dp; else -> 3.dp }
        Box(
            Modifier.size(width = faceW, height = faceH).drawBehind {
                // joystick base: a ring the shutter moves inside, with the axis meanings
                if (gesture == "joy") {
                    val r = 52.dp.toPx() + size.minDimension / 2f
                    drawCircle(Color.Black.copy(alpha = 0.55f), r)
                    drawCircle(Color.White.copy(alpha = 0.35f), r, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
                }
            }
                // The finger is read on this fixed base, not on the moving knob: reading it on the knob (which slides and
                // shrinks under the finger) fed its own movement back in, so the joystick jumped.
                .pointerInput(Unit) {
                    // Tap = the mode's shutter. Photo modes: hold and slides (left / right / up) do what 설정 › 촬영 보조 says.
                    awaitEachGesture { try {
                        val down = awaitFirstDown()
                        pressed = true
                        if (vm.mode.holdView && vm.countdown == 0 && !vm.recording) {
                            // SLR / 스냅샷: look while held, shoot on release; a push across the phone's short side
                            // (left / right held upright, up / down held sideways — the x axis of this unturned bar) cancels.
                            var lastT = down.uptimeMillis   // event time: also right under test clocks
                            val cancelPx = 44.dp.toPx()
                            val reach = 56.dp.toPx()
                            var cancelled = false
                            vm.setPeek(true)
                            gesture = "peek"
                            while (true) {
                                val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                lastT = c.uptimeMillis
                                if (!c.pressed) break
                                val d = c.position - down.position
                                drag = Offset(d.x.coerceIn(-reach, reach), 0f)
                                if (!cancelled && abs(d.x) > cancelPx) {
                                    cancelled = true
                                    gesture = "peekCancel"
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                c.consume()
                            }
                            val held = lastT - down.uptimeMillis
                            when {
                                cancelled -> vm.toast(tx("촬영 취소"))
                                held < 250L -> vm.toast(tx("셔터를 꾹 누르고 있다가 떼면 찍힙니다"))
                                else -> vm.onShutterPressed()
                            }
                            vm.setPeek(false)
                            return@awaitEachGesture
                        }
                        if (!vm.shutterGestures) {
                            val up = waitForUpOrCancellation()
                            pressed = false
                            if (up != null) { up.consume(); vm.onShutterPressed() }
                            return@awaitEachGesture
                        }
                        val a = vm.assist
                        val slop = 22.dp.toPx()
                        val reach = 56.dp.toPx()
                        // Follows the finger until it lifts; returns how far it went from the start.
                        suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.follow(onMove: (Offset) -> Unit = {}): Offset {
                            var last = Offset.Zero
                            while (true) {
                                val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed) break
                                last = c.position - down.position
                                onMove(last)
                                c.consume()
                            }
                            return last
                        }
                        var outcome = 0   // 0 = held, 1 = tap, 2 = cancelled, 3 = slid
                        var slide = Offset.Zero
                        var drift = Offset.Zero   // where the finger is when the hold starts (the joystick's centre)
                        withTimeoutOrNull(380L) {
                            while (true) {
                                val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                if (c == null) { outcome = 2; break }
                                if (!c.pressed) { outcome = 1; break }
                                val d = c.position - down.position
                                drift = d
                                if (d.getDistance() > slop) { slide = d; outcome = 3; c.consume(); break }
                            }
                        }
                        when (outcome) {
                            1 -> { pressed = false; vm.onShutterPressed(); return@awaitEachGesture }
                            2 -> { pressed = false; return@awaitEachGesture }
                        }
                        val horizontal = abs(slide.x) >= abs(slide.y)
                        val action = if (outcome != 3) ShutterSwipe.NONE else when {
                            horizontal -> if (slide.x < 0) a.swipeLeft else a.swipeRight
                            slide.y < 0 -> a.swipeUp
                            else -> ShutterSwipe.NONE
                        }
                        // A slide in a direction that has no job is just a press that moved a little: the shutter stays
                        // put (no joystick feel) and lifting the finger near it takes the picture, like a plain button.
                        if (outcome == 3 && action == ShutterSwipe.NONE) {
                            val end = follow()
                            if (end.getDistance() <= 70.dp.toPx()) vm.onShutterPressed()
                            return@awaitEachGesture
                        }
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (outcome == 3) {
                            // The shutter slides along the gesture's axis, a little way.
                            fun place(d: Offset) {
                                drag = if (horizontal) Offset(d.x.coerceIn(-reach, reach), 0f) else Offset(0f, d.y.coerceIn(-reach, 0f))
                            }
                            place(slide)
                            when (action) {
                                ShutterSwipe.BURST -> { gesture = "burst"; vm.startBurst(); follow(::place); vm.stopBurst() }
                                ShutterSwipe.VIDEO -> { gesture = "video"; vm.startLockedQuickTake(); follow(::place) }
                                ShutterSwipe.TIMER -> { gesture = "timer"; vm.timerShot(3); follow(::place) }
                                ShutterSwipe.FLIP -> { gesture = "flip"; vm.flipCamera(); follow(::place) }
                                ShutterSwipe.ZOOM -> {
                                    gesture = "zoom"
                                    val start = vm.currentRelativeZoom
                                    val octave = 90.dp.toPx()
                                    val zoomBy = { d: Offset ->
                                        place(d)
                                        val along = if (horizontal) (if (slide.x < 0) -d.x else d.x) else -d.y
                                        vm.zoomTo((start * 2f.pow((along - slop) / octave)).coerceIn(vm.zoomLimits()), settle = false)
                                    }
                                    zoomBy(slide)
                                    follow(zoomBy)
                                    vm.zoomTo(vm.currentRelativeZoom, settle = true)
                                }
                                ShutterSwipe.NONE -> Unit
                            }
                        } else when (a.shutterHold) {
                            ShutterHold.QUICKTAKE -> {
                                vm.startQuickTake()
                                val lockPx = 84.dp.toPx()
                                follow { d ->
                                    if (!vm.quickLocked) {
                                        drag = Offset(d.x.coerceIn(0f, lockPx), 0f)
                                        if (d.x >= lockPx) vm.lockQuickTake()
                                    }
                                }
                                if (!vm.quickLocked) vm.stopQuickTake()
                            }
                            ShutterHold.JOYSTICK -> {
                                gesture = "joy"
                                val radius = 52.dp.toPx()
                                // The shutter sits close to the bottom edge, so a short push toward it counts as a full push.
                                val downReach = 24.dp.toPx()
                                // Held sideways the user's "up" is a screen side: turn the push into the held phone's frame.
                                val th = Math.toRadians(rotNow.toDouble())
                                val cs = kotlin.math.cos(th).toFloat()
                                val sn = kotlin.math.sin(th).toFloat()
                                follow { raw ->
                                    val d = raw - drift   // centred where the hold started: no jump when it switches on
                                    val n = Offset(d.x / radius, d.y / (if (d.y > 0f) downReach else radius))
                                    val len = n.getDistance()
                                    val nn = if (len > 1f) n / len else n
                                    drag = Offset(nn.x * radius, nn.y * (if (nn.y > 0f) downReach else radius))
                                    joy = Offset(nn.x * cs + nn.y * sn, -nn.x * sn + nn.y * cs)
                                }
                                joy = Offset.Zero
                                vm.zoomTo(vm.currentRelativeZoom, settle = true)
                            }
                            ShutterHold.BURST -> { gesture = "burst"; vm.startBurst(); follow(); vm.stopBurst() }
                            ShutterHold.HALF_PRESS -> {
                                gesture = "half"
                                vm.halfPress()
                                val end = follow { d -> if (d.getDistance() > 70.dp.toPx()) gesture = "halfCancel" else gesture = "half" }
                                vm.halfRelease(shoot = end.getDistance() <= 70.dp.toPx())
                            }
                            ShutterHold.NONE -> { follow(); vm.onShutterPressed() }
                        }
                    } finally {
                        // Always back to rest — also when the gesture is cut off (system gesture, pointer cancelled).
                        pressed = false
                        drag = Offset.Zero
                        joy = Offset.Zero
                        gesture = null
                    } }
                },
            contentAlignment = Alignment.Center,
        ) {
        Box(
            Modifier.size(width = faceW, height = faceH).offset { IntOffset(shown.x.roundToInt(), shown.y.roundToInt()) }.scale(scale)
                .clip(faceShape).border(ringW, ringColor, faceShape)
                .testTag("shutter")
                .semantics { role = Role.Button; contentDescription = tx("셔터"); onClick { vm.onShutterPressed(); true } },
            contentAlignment = Alignment.Center,
        ) {
            ShutterFaceArt(face, video || quick, night = vm.mode == CaptureMode.NIGHT, rot = rot)
            if (video || quick || face == ShutterFace.RING || face == ShutterFace.IOS || face == ShutterFace.PIXEL || face == ShutterFace.HUD) {
                val fill = if (video || quick) Color(0xFFE5393B) else Themes.p.shutterFill
                val sz = when {
                    face == ShutterFace.PIXEL && !(video || quick) -> innerSize - 6f
                    face == ShutterFace.HUD && !(video || quick) -> innerSize - 12f
                    pill -> innerSize * 0.62f
                    else -> innerSize
                }
                Box(Modifier.size(sz.dp).clip(RoundedCornerShape(corner.dp)).background(fill))
            }
            if (vm.mode == CaptureMode.NIGHT) Icon(Icons.Filled.NightsStay, null,
                tint = if (face == ShutterFace.FLUENT) Themes.p.onAccent else if (face == ShutterFace.GLOSS) Color.White else Color(0xFF8A8F99),
                modifier = Modifier.size(26.dp).rotate(rot))
        }
            val label = when (gesture) {
                "burst" -> tx("연속 촬영 ") + maxOf(vm.burstCount, 0) + tx("장")
                "video" -> tx("동영상 녹화 고정")
                "timer" -> tx("3초 타이머")
                "flip" -> tx("전·후면 전환")
                "zoom" -> LensCaps.fmtZoom(vm.currentRelativeZoom) + "×"
                "joy" -> joyLabel(vm)
                "half" -> tx("초점·노출 잠금 · 떼면 촬영")
                "halfCancel" -> tx("여기서 떼면 취소")
                "peek" -> tx("떼면 촬영 · 옆으로 밀면 취소")
                "peekCancel" -> tx("취소됨 · 손을 떼세요")
                else -> null
            }
            if (label != null) Text(
                label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false,
                modifier = Modifier.align(Alignment.TopCenter)
                    // above the joystick ring, or above the shutter wherever it has slid
                    .offset { IntOffset(0, if (gesture == "joy") (-90).dp.roundToPx() else (-34).dp.roundToPx() + minOf(0f, shown.y).roundToInt()) }
                    .wrapContentWidth(unbounded = true).rotate(rot)
                    .clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("shutterHint"),
            )
        }

    }
}

/** Whether a finger is currently on a screen (read by [rememberSettledFrame]). */
class TouchFlag { @Volatile var down = false }

/** Watches touches without consuming them. */
private fun Modifier.trackTouch(t: TouchFlag): Modifier = this.pointerInput(t) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            t.down = e.changes.any { it.pressed }
        }
    }
}

/** [frame] once it has held for a moment and the screen is not being touched (timed on the frame clock). */
@Composable
private fun rememberSettledFrame(frame: Int, touch: TouchFlag): Int {
    var settled by remember { mutableStateOf(frame) }
    LaunchedEffect(frame) {
        if (frame == settled) return@LaunchedEffect
        val start = androidx.compose.runtime.withFrameMillis { it }
        while (true) {
            val now = androidx.compose.runtime.withFrameMillis { it }
            if (now - start >= 350 && !touch.down) break
        }
        settled = frame
    }
    return settled
}

// ------------------------------------------------------------------ QR codes

@Composable
private fun QrChip(vm: CameraViewModel, info: dev.procam.media.QrText.Info) {
    val ctx = LocalContext.current
    val icon = when (info.kind) {
        dev.procam.media.QrText.Kind.LINK -> Icons.Filled.Link
        dev.procam.media.QrText.Kind.WIFI -> Icons.Filled.Wifi
        dev.procam.media.QrText.Kind.PHONE -> Icons.Filled.Call
        dev.procam.media.QrText.Kind.EMAIL -> Icons.Filled.Email
        dev.procam.media.QrText.Kind.MAP -> Icons.Filled.Place
        dev.procam.media.QrText.Kind.TEXT -> Icons.Filled.QrCode2
        dev.procam.media.QrText.Kind.REMOTE -> Icons.Filled.Cast
    }
    val action = when {
        info.kind == dev.procam.media.QrText.Kind.REMOTE -> tx("연결")
        info.openUri != null -> tx("열기")
        info.kind == dev.procam.media.QrText.Kind.WIFI -> tx("암호 복사")
        else -> tx("복사")
    }
    Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 6.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier.clip(RoundedCornerShape(50)).background(Color.White).testTag("qrChip")
                .clickable { dev.procam.LockCamera.guard(ctx) {
                    val u = info.openUri
                    if (info.kind == dev.procam.media.QrText.Kind.REMOTE) {
                        dev.procam.RemoteViewerActivity.open(ctx, info.copyText)
                    } else if (u != null) {
                        try {
                            ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (_: Throwable) { vm.toast(tx("열 수 있는 앱이 없습니다")) }
                    } else {
                        val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
                        cm?.setPrimaryClip(android.content.ClipData.newPlainText("QR", info.copyText))
                        vm.toast(tx("복사했습니다"))
                    }
                    vm.dismissQr()
                } }
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = Color(0xFF1A73E8), modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(info.title, color = Color(0xFF202124), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 190.dp))
            Spacer(Modifier.width(8.dp))
            Text(action, color = Color(0xFF1A73E8), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            Box(Modifier.size(30.dp).clip(CircleShape).clickable { vm.dismissQr() }, contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Close, tx("닫기"), tint = Color(0xFF5F6368), modifier = Modifier.size(16.dp))
            }
        }
    }
}

// ------------------------------------------------------------------ front screen flash

/** Warm white full screen at maximum brightness: the front camera's flash. */
@Composable
private fun ScreenFlash() {
    val act = LocalContext.current as? android.app.Activity
    DisposableEffect(act) {
        val w = act?.window
        val before = w?.attributes?.screenBrightness ?: -1f
        w?.attributes = w?.attributes?.apply { screenBrightness = 1f }
        onDispose { w?.attributes = w?.attributes?.apply { screenBrightness = before } }
    }
    Box(Modifier.fillMaxSize().background(Color(0xFFFFF6E8)).testTag("screenFlash"))
}

// ------------------------------------------------------------------ night mode

/** Countdown ring while the night burst is being exposed. */
@Composable
private fun NightRing(p: CameraViewModel.NightProgress, modifier: Modifier) {
    val frac = p.done.toFloat() / p.total
    val remain = ((p.plan.totalMs * (1f - frac)) / 1000f).let { kotlin.math.ceil(it).toInt() }.coerceAtLeast(0)
    val anim by animateFloatAsState(frac, label = "night")
    Column(modifier.clip(RoundedCornerShape(24.dp)).background(GlassBg).padding(horizontal = 22.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val st = androidx.compose.ui.graphics.drawscope.Stroke(5.dp.toPx(), cap = StrokeCap.Round)
                drawArc(Color.White.copy(alpha = 0.2f), 0f, 360f, false, style = st)
                drawArc(Color(0xFFFFD54F), -90f, 360f * anim, false, style = st)
            }
            Text(if (remain > 0) "$remain" else "", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Light)
        }
        Spacer(Modifier.height(8.dp))
        Text(tx("움직이지 마세요"), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Text(txf("{0}/{1}장", p.done, p.total), color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
    }
}

/** First time in SLR / 스냅샷: how the hold-to-look shutter works. */
@Composable
private fun HoldTutorial(m: CaptureMode, modifier: Modifier = Modifier, onDone: () -> Unit) {
    val slr = m == CaptureMode.SLR
    val lines = buildList {
        add(if (slr) tx("옛 SLR 카메라처럼 평소에는 촬영 정보만 보입니다. 뷰파인더를 들여다보듯 셔터를 꾹 누르고 있는 동안만 실시간 화면이 나옵니다.")
            else tx("옛 필름 똑딱이처럼 평소에는 촬영 정보만 보입니다. 셔터를 꾹 누르고 있는 동안만 실시간 화면이 나옵니다."))
        add(tx("손을 떼면 찍힙니다. 짧게 톡 누르면 찍히지 않아요."))
        add(tx("누른 채로 셔터를 옆으로 밀면 취소됩니다 (세로로 들면 좌·우, 가로로 들면 위·아래)."))
        add(if (slr) tx("값을 누르고 ◀ ▶로 바꿉니다. '모드'에서 P · Av · Tv · M을 고르세요.")
            else tx("노출은 자동입니다. EV와 플래시를 누르고 ◀ ▶로 바꿉니다."))
        add(tx("줌 버튼과 렌즈 버튼은 그대로 쓸 수 있습니다."))
    }
    Column(
        modifier.padding(24.dp).widthIn(max = 420.dp).clip(RoundedCornerShape(18.dp)).background(PanelBg)
            .pointerInput(Unit) { detectTapGestures { } }.padding(20.dp).testTag("holdTutorial"),
    ) {
        Text(m.title, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        lines.forEach { l ->
            Row(Modifier.padding(vertical = 3.dp)) {
                Text("•", color = Accent, fontSize = 13.sp, modifier = Modifier.padding(end = 8.dp))
                Text(keepAll(l), color = Ink, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(tx("확인"), color = Themes.p.onAccent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Accent).clickable(onClick = onDone).padding(vertical = 10.dp).testTag("holdTutorialOk"))
    }
}
