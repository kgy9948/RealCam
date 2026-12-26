package dev.procam.ui


import dev.procam.UpdateCheck
import dev.procam.SystemLabs
import dev.procam.tx
import dev.procam.txf
import dev.procam.media.SaveTarget

import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CloudUpload

import androidx.compose.material.icons.filled.FolderOpen

import androidx.compose.material.icons.filled.SdStorage

import androidx.activity.result.contract.ActivityResultContracts

import androidx.activity.compose.rememberLauncherForActivityResult

import android.Manifest

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import kotlin.math.abs
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.ScrollState
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Palette
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import android.media.MediaActionSound
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.procam.CameraViewModel
import dev.procam.camera.FrameStyle
import dev.procam.camera.MarkKind
import dev.procam.camera.StrapStyle
import dev.procam.camera.WmStyle
import dev.procam.camera.WmText
import dev.procam.camera.*
import kotlinx.coroutines.delay
import dev.procam.media.VideoRecorder

internal enum class Page(val title: String, val icon: ImageVector, val short: String) {
    PHOTO(tx("사진"), Icons.Filled.PhotoCamera, tx("사진")),
    VIDEO(tx("동영상"), Icons.Filled.Videocam, tx("동영상")),
    STORAGE(tx("저장 위치 · 클라우드"), Icons.Filled.SdStorage, tx("저장")),
    TWEAK(tx("트윅 · 합성"), Icons.Filled.Tune, tx("트윅")),
    ASSIST(tx("촬영 보조"), Icons.Filled.GridOn, tx("보조")),
    LENS(tx("렌즈"), Icons.Filled.CameraAlt, tx("렌즈")),
    REMOTE("RealConnect", Icons.Filled.Cast, tx("커넥트")),
    INFO(tx("정보 · 초기화"), Icons.Filled.Info, tx("정보")),
    DESIGN(tx("디자인"), Icons.Filled.Palette, tx("디자인")),
    LABS(tx("실험실"), Icons.Filled.Science, tx("실험실")),   // right after the theme page (on request); every item off by default
}

@Composable
fun SettingsScreen(vm: CameraViewModel, safe: NaturalInsets, onClose: () -> Unit) {
    var page by remember { mutableStateOf<Page?>(null) }
    // One scroll position per page, owned here so a re-layout (rotation, page animation) never throws a page back to the top.
    val scrolls = remember { HashMap<Page?, ScrollState>() }
    val fling = rememberFrameSafeFling()
    val frame = if (vm.plainSettings) SetFrame.PLAIN else Themes.skin.setFrame
    val pages = Page.entries
    CompositionLocalProvider(LocalSetFrame provides frame, LocalChipStyle provides frame.chips) {
    BoxWithConstraints(
        Modifier.fillMaxSize().frameBackground(frame).testTag("settingsRoot")
            // be the hit target so nothing reaches the viewfinder underneath, without taking part in the scroll gesture
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Final) } }
            .padding(start = safe.left, end = safe.right, bottom = safe.bottom),
    ) {
        val wide = maxWidth >= WIDE
        // Tab and two-pane frames have no separate first page to go back to: back closes settings.
        val tabs = frame.tabbed
        val twoPane = wide && (frame == SetFrame.WIN || frame == SetFrame.GNOME || frame == SetFrame.HUD || frame == SetFrame.GLASSPANE)
        val back = { if (page != null && !tabs && !twoPane) page = null else onClose() }
        BackHandler { back() }

        @Composable
        fun body(p: Page?, maxW: Dp = 560.dp, list: Boolean = true) {
            // cap the reading width so landscape (and tablets) keep a compact, centred column
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = maxW).fillMaxSize().testTag("settingsScroll").trackFling(fling)
                    .verticalScroll(scrolls.getOrPut(p) { ScrollState(0) }, flingBehavior = fling).padding(bottom = 40.dp)) {
                    if (p == null) { UpdateBanner(); FrameSwitch(vm) }
                    when (p) {
                        null -> Home(vm, frame, list) { page = it }
                        Page.PHOTO -> PhotoPage(vm)
                        Page.VIDEO -> VideoPage(vm)
                        Page.STORAGE -> StoragePage(vm)
                        Page.TWEAK -> TweakPage(vm)
                        Page.ASSIST -> AssistPage(vm)
                        Page.LENS -> LensPage(vm)
                        Page.INFO -> InfoPage(vm)
                        Page.DESIGN -> DesignPage(vm)
                        Page.LABS -> LabsPage(vm)
                        Page.REMOTE -> RemotePage(vm)
                    }
                }
            }
        }

        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.height(safe.top))
            FrameBar(frame, page?.title, (page?.ordinal ?: -1) + 1, back)
            when {
                tabs && frame == SetFrame.BOTTOMTABS -> Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f)) { body(page, list = false) }
                    FrameTabs(frame, pages, page, vertical = false) { page = it }
                }
                tabs && (frame == SetFrame.RAIL || frame == SetFrame.LETTERS || frame == SetFrame.SIDEMENU || wide) -> Row(Modifier.fillMaxSize()) {
                    FrameTabs(frame, pages, page, vertical = true) { page = it }
                    Box(Modifier.weight(1f)) { body(page, list = false) }
                }
                tabs -> {
                    FrameTabs(frame, pages, page, vertical = false) { page = it }
                    body(page, list = false)
                }
                twoPane -> Row(Modifier.fillMaxSize()) {
                    // navigation pane: the first page with its page list, the chosen page beside it
                    Box(Modifier.width(300.dp).fillMaxHeight()) {
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                            UpdateBanner()
                            FrameSwitch(vm)
                            FramePageList(frame, pages, { pageSummary(vm, it) }, page) { page = it }
                        }
                    }
                    Box(Modifier.weight(1f)) { body(page ?: Page.PHOTO) }
                }
                else -> AnimatedContent(
                    targetState = page,
                    transitionSpec = {
                        val forward = targetState != null
                        (slideInHorizontally { if (forward) it / 4 else -it / 4 } + fadeIn()) togetherWith
                            (slideOutHorizontally { if (forward) -it / 4 else it / 4 } + fadeOut())
                    },
                    label = "settings",
                ) { p -> body(p) }
            }
        }
    }
    }
}

// ------------------------------------------------------------------ home

internal fun pageSummary(vm: CameraViewModel, page: Page): String {
    val p = vm.photo
    val v = vm.video
    val a = vm.assist
    return when (page) {
        Page.PHOTO -> listOfNotNull(p.format.label, p.aspect.label, if (p.hiRes) tx("초고해상도") else null, p.processing.label,
            if (vm.mark.active) vm.mark.kind.label else null).joinToString(" · ")
        Page.VIDEO -> listOfNotNull(vm.activeVideoPreset?.name, resLabel(v.width, v.height).substringBefore(' '), dev.procam.camera.VideoPick.aspectOf(v.width, v.height)?.label, "${v.fps}fps", v.codec.label.substringBefore(' '),
            if (v.speed != dev.procam.camera.VideoSpeed.NORMAL) v.speed.label else null,
            if (v.hdr10) "HLG" else null, if (v.tone != ToneProfile.STANDARD) v.tone.label else null).joinToString(" · ")
        Page.TWEAK -> vm.tweaks.let { t ->
            listOfNotNull(if (t.merge) txf("합성 {0}장", t.mergeFrames) else tx("합성 끔"), if (t.merge && t.hdrEv > 0f) "HDR -${t.hdrEv}EV" else null,
                if (t.toneMap != ToneMapTweak.DEFAULT) t.toneMap.label else null).joinToString(" · ")
        }
        Page.ASSIST -> listOfNotNull(if (a.grid) tx("격자") else null, if (a.level) (if (a.levelPitch) tx("수평·수직계") else tx("수평계")) else null, if (a.histogram) tx("히스토그램") else null,
            if (a.peaking) tx("피킹") else null, if (a.zebra) tx("제브라") else null,
            if (a.falseColor) tx("폴스 컬러") else null, if (a.safeArea) tx("안전 영역") else null,
            if (a.frameGuide != dev.procam.camera.FrameGuide.NONE) a.frameGuide.label else null, if (!a.shutterSound) tx("무음") else null).joinToString(" · ").ifEmpty { tx("모두 끔") }
        Page.LENS -> txf("{0}개 렌즈", vm.lenses.size) + (vm.lens?.let { " · " + it.shortName } ?: "")
        Page.LABS -> vm.lab.let { l ->
            listOfNotNull(if (l.forceSnap) tx("스냅샷") else null, if (l.forceSlr) "SLR" else null, if (l.frameZoom) tx("프레임 줌") else null,
                if (l.filmRoll) txf("필름 {0}장", l.rollSize) else null, if (l.filmWind) tx("와인딩") else null, if (l.develop) tx("현상") else null,
                if (l.labPresets) tx("실험실 필터") else null, if (l.steadyShot) tx("흔들림 대기") else null,
                if (l.soundShutter) tx("소리로 촬영") else null, if (l.intervalDim) tx("인터벌 어둡게") else null, if (a.probeHiddenLenses) tx("숨김 ID") else null,
                if (a.forceUnlistedModes) tx("강제 모드") else null).joinToString(" · ").ifEmpty { tx("모두 끔") }
        }
        Page.INFO -> vm.lens?.longName ?: ""
        Page.REMOTE -> when {
            !vm.remoteEnabled -> tx("꺼짐 · 다른 기기를 뷰파인더로 쓰기")
            vm.remoteViewer != null -> txf("연결됨 · {0}", vm.remoteViewer)
            else -> txf("연결 대기 중 · 코드 {0}", vm.remoteCode)
        }
        Page.DESIGN -> Themes.skin.label + " · " + (if (Themes.skin.darkOnly) tx("다크") else Themes.shade.label) + (if (vm.launchAnimation) tx(" · 시작 애니메이션") else "")
        Page.STORAGE -> if (vm.saveTarget == dev.procam.media.SaveTarget.PHONE || vm.saveFolderName == null) tx("휴대폰 (DCIM/RawEye)")
            else "${vm.saveTarget.label} · ${vm.saveFolderName}"
    }
}

@Composable
private fun Home(vm: CameraViewModel, frame: SetFrame, list: Boolean, open: (Page) -> Unit) {
    val a = vm.assist
    // 일반/전문 mode set lives at the very top of settings (no switch button on the camera screen)
    Group {
        Choice(tx("촬영 모드 구성"), if (vm.expertModesLocked) tx("RawEye 심플 테마는 야간 · 사진 · 동영상만 쓰는 일반 모드 전용입니다. 전문 모드는 다른 테마에서 고를 수 있습니다 (고른 구성은 그대로 기억합니다).")
            else if (a.expertModes) tx("스마트 · 일반 · 프로그램(P) · 조리개 수동(Av) · 셔터 스피드 수동(Tv) · 프로(M) + 야간 · 동영상 · 프로 동영상. 미러리스 · DSLR 카메라처럼 모드 다이얼을 돌려 바꿉니다 (돌리면 설명 카드 → 그대로 두거나 화면 탭).")
            else tx("야간 · 사진 · 동영상 · 프로 · 프로 동영상. 휴대폰 기본 카메라처럼 셔터 위 모드 바를 탭하거나 좌우로 밉니다.") +
            if (vm.recording) tx(" (녹화 중에는 바꿀 수 없습니다)") else "") {
            Chip(tx("일반 모드"), !vm.expertModes, enabled = !vm.recording) { vm.setExpertModes(false) }
            Chip(tx("전문 모드"), vm.expertModes, enabled = !vm.recording && !vm.expertModesLocked) { vm.setExpertModes(true) }
        }
    }
    if (list) {
        Spacer(Modifier.height(12.dp))
        FramePageList(frame, Page.entries, { pageSummary(vm, it) }) { open(it) }
    }
    SmallNote(tx("기본 촬영은 장면 인식·AI 보정 없이 정렬 + 평균 같은 수학적 처리만 씁니다. 스마트 촬영·AI 최대·가상 조리개(피사체 분리)를 고를 때만 제조사 AI나 기기 안 학습 모델을 씁니다."),
        Modifier.padding(top = 10.dp, start = 6.dp, end = 6.dp))
}

// ------------------------------------------------------------------ pages

@Composable
private fun PhotoPage(vm: CameraViewModel) {
    val p = vm.photo
    val lens = vm.lens
    Header(tx("저장"))
    Group {
        Choice(tx("형식")) {
            PhotoFormat.entries.forEach { f -> Chip(f.label, p.format == f, enabled = !f.raw || lens?.raw == true) { vm.updatePhoto(p.copy(format = f)) } }
        }
        Divider()
        Choice(
            tx("화면비"),
            when {
                p.aspect == Aspect.R1_1 && p.hiRes -> tx("초고해상도는 4:3으로만 저장됩니다")
                vm.activeSpec?.cropRatio != null -> tx("센서가 이 비율을 직접 지원하지 않아 4:3 중앙을 잘라 저장합니다 (RAW는 4:3 원본)")
                else -> null
            },
        ) { Aspect.entries.forEach { a -> Chip(a.label, p.aspect == a) { vm.updatePhoto(p.copy(aspect = a)) } } }
        Divider()
        val hi = lens?.hiResJpegSize()
        Toggle(
            tx("초고해상도 (센서 전체 화소)"),
            if (hi != null) txf("{0}×{1} · {2}MP · 줌·RAW·필터 제한", hi.width, hi.height, hi.width.toLong() * hi.height / 1_000_000) else tx("이 렌즈는 전체 화소 모드를 앱에 노출하지 않음"),
            p.hiRes && hi != null, hi != null,
        ) { vm.updatePhoto(p.copy(hiRes = it)) }
        Divider()
        Box(Modifier.padding(vertical = 6.dp)) {
            LabeledSlider(tx("JPEG 품질"), p.jpegQuality.toFloat(), 80f..100f, "${p.jpegQuality}") { vm.updatePhoto(p.copy(jpegQuality = it.toInt())) }
        }
    }
    Header(tx("처리"))
    Group {
        val l = vm.lens
        val ext = l?.let { vm.extensionFor(it, CaptureMode.PHOTO) }
        val note = if (p.processing != Processing.AI_MAX || l == null) null else when {
            ext != null -> txf("이 렌즈: 삼성 카메라 확장 '{0}'로 촬영 (여러 장 합성 + AI 노이즈 제거·디테일). 야간 모드는 '야간' 확장", ExtCaps.name(ext.ext)) +
                (if (l.nightExtension != null) tx("을 씁니다.") else tx("이 없어 RawEye 야간 합성을 씁니다.")) + tx(" 셔터 후 처리에 1–3초 걸립니다.")
            l.extensions.isEmpty() -> tx("이 렌즈는 제조사 AI 처리를 앱에 열어 주지 않습니다 → ISP 노이즈 제거·샤프닝·렌즈 보정을 최고 단계로, 합성 사진은 프레임마다 ISP 노이즈 제거 후 합성합니다.")
            p.format != PhotoFormat.JPEG -> tx("RAW가 켜져 있으면 제조사 AI 처리를 쓸 수 없습니다(JPEG만 지원) → ISP 최고 단계로 처리합니다.")
            p.hiRes -> tx("초고해상도에서는 제조사 AI 처리를 쓸 수 없습니다 → ISP 최고 단계로 처리합니다.")
            else -> tx("제조사 AI 처리를 열지 못했습니다 → ISP 최고 단계로 처리합니다.")
        }
        ProcessingChoice(p.processing, note) { vm.updatePhoto(p.copy(processing = it)) }
    }
    MarkSection(vm)
    Header(tx("편의 기능"))
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.values.any { it }) vm.updatePhoto(vm.photo.copy(location = true))
        else vm.toast(tx("위치 권한이 없어 위치 정보를 저장할 수 없습니다"))
    }
    Group {
        Toggle(
            tx("위치 정보 저장"),
            if (p.location) (if (vm.hasFix) tx("사진·동영상에 촬영 위치(GPS)를 기록합니다 · 위치 확인됨") else tx("사진·동영상에 촬영 위치(GPS)를 기록합니다 · 위치 찾는 중"))
            else tx("사진을 공유하면 위치도 함께 전달될 수 있습니다"),
            p.location, true,
        ) { on ->
            if (!on) vm.updatePhoto(p.copy(location = false))
            else if (vm.locationPermitted()) vm.updatePhoto(p.copy(location = true))
            else askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
        Divider()
        Toggle(tx("QR 코드 인식"), tx("사진 모드에서 QR 코드를 비추면 링크·텍스트를 띄웁니다"), p.qrScan, true) { vm.updatePhoto(p.copy(qrScan = it)) }
        Divider()
        Toggle(tx("전면 사진 좌우 반전"), tx("미리보기에서 보이던 그대로(거울처럼) 저장합니다"), p.frontMirror, true) { vm.updatePhoto(p.copy(frontMirror = it)) }
        Divider()
        Toggle(tx("전면 화면 플래시"), tx("전면 카메라에서 플래시를 켜면 화면을 하얗게 밝혀 얼굴을 비춥니다"), p.screenFlash, true) { vm.updatePhoto(p.copy(screenFlash = it)) }
    }
    Header(tx("촬영자 정보 (EXIF)"))
    Group {
        MarkText(tx("촬영자"), tx("예: 홍길동"), p.artist, "exifArtist") { vm.updateOwner(it, vm.photo.copyright) }
        MarkText(tx("저작권"), tx("예: © 2026 홍길동"), p.copyright, "exifCopyright") { vm.updateOwner(vm.photo.artist, it) }
        Spacer(Modifier.height(6.dp))
    }
    SmallNote(tx("적어 두면 JPEG 사진의 EXIF(Artist · Copyright)에 들어가 사진 앱 · 라이트룸 등에서 보입니다. 비워 두면 넣지 않습니다. 촬영 설정 초기화에도 지워지지 않습니다."),
        Modifier.padding(top = 6.dp, start = 6.dp, end = 6.dp))
    Text(
        keepAll(tx("사진 모드에서 셔터를 길게 누르면 바로 동영상이 촬영되고(QuickTake), 누른 채 오른쪽 자물쇠로 밀면 손을 떼도 계속 촬영됩니다. 화면을 탭하면 밝기·그림자 슬라이더가 나타납니다.")),
        color = TextDim, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
    )
}

/** 사진 꾸미기: 일반 · 워터마크(일반/커스텀) · 스트랩 · 프레임, each with several designs and a live preview. */
@Composable
private fun MarkSection(vm: CameraViewModel) {
    val m = vm.mark
    Header(tx("사진 꾸미기"))
    Group {
        MarkPreview(m)
        Choice(tx("종류"), when (m.kind) {
            MarkKind.NONE -> tx("사진을 그대로 저장합니다")
            MarkKind.WATERMARK -> tx("사진 위에 글자를 얹습니다")
            MarkKind.STRAP -> tx("사진 아래에 촬영 정보 띠를 붙입니다")
            MarkKind.FRAME -> tx("사진을 액자처럼 여백 안에 넣고 아래에 정보를 적습니다")
        }) { MarkKind.entries.forEach { k -> Chip(k.label, m.kind == k) { vm.updateMark(m.copy(kind = k)) } } }
        when (m.kind) {
            MarkKind.WATERMARK -> {
                Divider()
                Choice(tx("워터마크 내용"), if (m.wmText == WmText.INFO) tx("기기 이름 · 촬영 정보 · 날짜") else tx("직접 쓴 문구")) {
                    WmText.entries.forEach { t -> Chip(t.label, m.wmText == t) { vm.updateMark(m.copy(wmText = t)) } }
                }
                if (m.wmText == WmText.CUSTOM) MarkText(tx("워터마크 문구"), tx("예: © 홍길동 2026"), m.customText, "markCustom") { vm.updateMark(vm.mark.copy(customText = it)) }
                Divider()
                Choice(tx("디자인")) { WmStyle.entries.forEach { st -> Chip(st.label, m.wmStyle == st) { vm.updateMark(m.copy(wmStyle = st)) } } }
            }
            MarkKind.STRAP -> {
                Divider()
                Choice(tx("디자인")) { StrapStyle.entries.forEach { st -> Chip(st.label, m.strap == st) { vm.updateMark(m.copy(strap = st)) } } }
            }
            MarkKind.FRAME -> {
                Divider()
                Choice(tx("디자인")) { FrameStyle.entries.forEach { st -> Chip(st.label, m.frame == st) { vm.updateMark(m.copy(frame = st)) } } }
                if (m.frame == FrameStyle.INSTANT) MarkText(tx("인화지 문구"), tx("비우면 촬영 날짜"), m.customText, "markCaption") { vm.updateMark(vm.mark.copy(customText = it)) }
            }
            MarkKind.NONE -> Unit
        }
        if (m.active) {
            Divider()
            MarkText(tx("기기 이름"), txf("비우면 {0}", android.os.Build.MODEL), m.deviceName, "markDevice") { vm.updateMark(vm.mark.copy(deviceName = it)) }
            if (m.kind != MarkKind.WATERMARK) {
                Divider()
                Toggle(tx("RawEye 글자"), tx("띠·액자에 작은 RawEye 글자를 넣습니다"), m.brand, true) { vm.updateMark(m.copy(brand = it)) }
            }
            Divider()
            Toggle(tx("날짜·시간"), tx("촬영 날짜와 시각을 함께 적습니다"), m.date, true) { vm.updateMark(m.copy(date = it)) }
        }
    }
    if (m.active) Text(
        keepAll(tx("JPEG 사진에만 적용됩니다 (RAW·동영상은 그대로). 꾸민 사진은 똑바로 세운 방향으로 저장되고, 2600만 화소보다 큰 사진(초고해상도 등)은 가로·세로를 1/2 또는 1/4로 줄여 꾸밉니다.")),
        color = TextDim, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
    )
}

@Composable
private fun MarkText(title: String, hint: String, value: String, tag: String, onChange: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        Text(title, color = Ink, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
        androidx.compose.material3.OutlinedTextField(
            value = value, onValueChange = { onChange(it.replace('\n', ' ').take(40)) }, singleLine = true,
            placeholder = { Text(hint, color = TextDim) },
            colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                focusedTextColor = Ink, unfocusedTextColor = Ink,
                focusedBorderColor = Accent, unfocusedBorderColor = Hairline, cursorColor = Accent,
            ),
            modifier = Modifier.fillMaxWidth().testTag(tag),
        )
    }
}

@Composable
private fun VideoPage(vm: CameraViewModel) {
    val v = vm.video
    val lens = vm.lens
    val vc = VideoChoice(vm)
    val cur = vc.cur
    VideoPresetSection(vm)
    Header(tx("화질"))
    Group {
        Choice(tx("해상도"), cur?.let { "${it.size.width}×${it.size.height}" }) {
            vc.resolutions.forEach { r -> Chip(r.label + if (vc.forced(r)) " ⚠" else "", r == vc.res) { pickVideo(vm, vc.modes, r, vc.aspect) } }
        }
        Divider()
        Choice(tx("비율"), tx("이 해상도에 없는 비율은 흐리게 표시됩니다")) {
            VIDEO_ASPECTS.forEach { a -> Chip(a.label, a == vc.aspect, enabled = a in vc.aspects) { pickVideo(vm, vc.modes, vc.res, a) } }
        }
        Divider()
        Choice(tx("프레임")) {
            cur?.fps?.forEach { f ->
                val forced = f in cur.forcedFps
                val ok = forced || VideoRecorder.isSupported(v.codec.mime, cur.size.width, cur.size.height, f)
                Chip("${f}fps" + if (forced) " ⚠" else "", v.fps == f, enabled = ok) { vm.updateVideo(v.copy(fps = f)) }
            }
        }
        Divider()
        Choice(tx("코덱")) { VideoCodec.entries.filter { VideoRecorder.offers(it) }.forEach { c -> Chip(c.label, v.codec == c, enabled = !v.hdr10 || c == VideoCodec.HEVC) { vm.updateVideo(v.copy(codec = c)) } } }
        Divider()
        Choice(tx("비트레이트 (프로 동영상 전용)"), tx("일반 동영상 모드는 항상 '높음'으로 기록합니다")) {
            BitrateLevel.entries.forEach { b ->
                val mbps = cur?.let { VideoRecorder.bitrateFor(v.codec.mime, it.size.width, it.size.height, v.fps, b.bitsPerPixel, v.hdr10) / 1_000_000 } ?: 0
                Chip(if (mbps > 0) "${b.label} ${mbps}M" else b.label, v.customMbps == 0 && v.bitrate == b) { vm.updateVideo(v.copy(bitrate = b, customMbps = 0)) }
            }
            Chip(tx("직접"), v.customMbps > 0) {
                val now = cur?.let { VideoRecorder.bitrateFor(v.codec.mime, it.size.width, it.size.height, v.fps, v.bitrate.bitsPerPixel, v.hdr10) / 1_000_000 } ?: 50
                if (v.customMbps == 0) vm.updateVideo(v.copy(customMbps = now.coerceIn(CUSTOM_MBPS)))
            }
        }
        if (v.customMbps > 0) {
            // the session is rebuilt once, when the finger lifts
            var drag by remember(v.customMbps) { mutableStateOf(v.customMbps) }
            LaunchedEffect(drag) { if (drag != v.customMbps) { delay(350); vm.updateVideo(vm.video.copy(customMbps = drag)) } }
            Box(Modifier.padding(bottom = 6.dp)) {
                LabeledSlider(tx("비트레이트"), drag.toFloat(), CUSTOM_MBPS.first.toFloat()..CUSTOM_MBPS.last.toFloat(), "$drag Mbps") { drag = it.toInt() }
            }
            val real = cur?.let { VideoRecorder.clampBitrate(v.codec.mime, it.size.width, it.size.height, v.customMbps * 1_000_000L) / 1_000_000 }
            if (real != null && real < v.customMbps) SmallNote(txf("이 기기의 인코더는 {0}Mbps까지 기록합니다.", real))
        }
        Divider()
        Choice(tx("키프레임 간격"), tx("짧을수록 편집·탐색이 정확하고, 길수록 같은 비트레이트에서 화질이 좋아지고 파일이 작아집니다 (기본 카메라는 고정)")) {
            listOf(0.5f to tx("0.5초"), 1f to tx("1초"), 2f to tx("2초"), 5f to tx("5초")).forEach { (k, l) ->
                Chip(l, v.keyframeSec == k) { vm.updateVideo(v.copy(keyframeSec = k)) }
            }
        }
    }
    Header(tx("촬영 속도"))
    Group { Choice(tx("속도"), speedNote(vm)) { SpeedChips(vm) } }
    Header(tx("색 · 다이내믹 레인지"))
    Group {
        Toggle("10-bit HDR (HLG)", if (lens?.hlg10 == true) tx("BT.2020 · HEVC Main10 · 센서 원본 경로") else tx("이 렌즈는 10-bit 출력을 앱에 제공하지 않음"),
            v.hdr10 && lens?.hlg10 == true, lens?.hlg10 == true) { vm.updateVideo(v.copy(hdr10 = it, codec = if (it) VideoCodec.HEVC else v.codec)) }
        Divider()
        Choice(tx("톤 프로파일"), if (lens?.toneCurveSupported == true) v.tone.desc else tx("이 렌즈는 톤커브 제어를 노출하지 않음")) {
            ToneProfile.entries.forEach { t ->
                Chip(t.label, v.tone == t, enabled = t == ToneProfile.STANDARD || lens?.toneCurveSupported == true) { vm.updateVideo(v.copy(tone = t)) }
            }
        }
        Divider()
        Toggle(tx("영상에 필터 적용"), tx("끄면 카메라 → 인코더 직결 ‘클린’ 경로 (필터는 미리보기만)"), v.filterInVideo, !v.hdr10) { vm.updateVideo(v.copy(filterInVideo = it)) }
        Divider()
        Choice("LUT", lutNote(vm)) { LutChips(vm, manage = true) }
        if (vm.assist.lut.isNotEmpty()) Box(Modifier.padding(bottom = 6.dp)) {
            LabeledSlider(tx("LUT 세기"), vm.assist.lutAmount * 100f, 10f..100f, "${(vm.assist.lutAmount * 100).toInt()}%") { vm.updateAssist(vm.assist.copy(lutAmount = it.toInt() / 100f)) }
        }
    }
    Header(tx("안정화 · 오디오"))
    Group {
        Choice(tx("손떨림 보정")) {
            Stabilization.entries.forEach { s ->
                Chip(s.label, v.stabilization == s, enabled = s != Stabilization.PREVIEW || lens?.previewStabilization == true) { vm.updateVideo(v.copy(stabilization = s)) }
            }
        }
        Divider()
        Choice(tx("오디오"), tx("48kHz 스테레오 · AAC 320kbps")) { AudioInput.entries.forEach { a -> Chip(a.label, v.audio == a) { vm.updateVideo(v.copy(audio = a)) } } }
        Divider()
        val mics = vm.externalMics
        val micNote = when {
            mics.isEmpty() -> tx("연결된 외부 마이크 없음 · USB-C 마이크, 유선 이어폰 마이크, 블루투스 헤드셋을 연결하면 자동으로 감지합니다")
            vm.recordingMic != null -> tx("녹음에 사용: ") + dev.procam.media.MicWatcher.describe(vm.recordingMic!!) +
                if (dev.procam.media.MicWatcher.isBluetooth(vm.recordingMic!!.type)) tx(" · 블루투스는 통화 음질(16kHz 모노)입니다") else ""
            else -> tx("감지됨: ") + mics.joinToString(", ") { dev.procam.media.MicWatcher.describe(it) } + tx(" · 지금은 내장 마이크로 녹음합니다")
        }
        Choice(tx("외부 마이크"), micNote) {
            ExternalMic.entries.forEach { m -> Chip(m.label, v.externalMic == m) { vm.updateVideo(v.copy(externalMic = m)) } }
        }
        Divider()
        AudioControls(vm, inputs = false)
    }
    Header(tx("타임코드"))
    Group {
        val mode = vm.assist.timecode
        Choice(tx("타임코드"), when (mode) {
            TimecodeMode.OFF -> tx("켜면 녹화 화면에 보이고, 편집 프로그램이 읽을 수 있게 파일에도 기록합니다.")
            TimecodeMode.CLOCK -> tx("찍은 시각으로 시작합니다. 여러 대로 찍은 영상을 맞출 때 좋습니다.")
            TimecodeMode.RUN -> txf("클립마다 이어집니다. 다음 클립은 {0}부터 시작합니다.", vm.timecodeText(System.currentTimeMillis()))
        }) {
            TimecodeMode.entries.forEach { t -> Chip(t.label, mode == t, enabled = !vm.recording) { vm.updateAssist(vm.assist.copy(timecode = t)) } }
            if (mode == TimecodeMode.RUN) Chip(tx("0부터 다시"), false, enabled = !vm.recording && vm.timecodeRunMs > 0) { vm.resetTimecodeRun() }
        }
    }
    Header(tx("처리"))
    Group {
        ProcessingChoice(v.processing, if (v.processing == Processing.AI_MAX) tx("녹화에 ISP 노이즈 제거·샤프닝·렌즈 보정을 최고 단계로 적용합니다 (동영상에는 제조사 AI 확장이 없습니다)") else null) {
            vm.updateVideo(v.copy(processing = it))
        }
    }
}

private val CUSTOM_MBPS = 5..300

/** 녹화 프리셋: apply, share, delete, save the current setup, paste a shared one, restore the built-ins. */
@Composable
private fun VideoPresetSection(vm: CameraViewModel) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var name by remember { mutableStateOf("") }
    val active = vm.activeVideoPreset
    Header(tx("녹화 프리셋"))
    Group {
        vm.videoPresets.forEachIndexed { i, p ->
            if (i > 0) Divider()
            Column(Modifier.fillMaxWidth().testTag("videoPreset").padding(vertical = 10.dp)) {
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(p.name, color = if (p == active) Accent else Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f, fill = false))
                    if (p.builtIn) Text(tx("  기본"), color = TextDim, fontSize = 11.sp)
                    if (p == active) Text(tx("  · 사용 중"), color = Accent, fontSize = 11.sp)
                }
                Text(keepAll(p.summary), color = TextDim, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp))
                if (p.note.isNotBlank()) Text(keepAll(p.note), color = TextDim, fontSize = 11.sp, lineHeight = 15.sp, modifier = Modifier.padding(horizontal = 16.dp))
                ChipRow(Modifier.padding(start = 2.dp, top = 4.dp)) {
                    Chip(tx("적용"), p == active, enabled = !vm.recording) { vm.applyVideoPreset(p) }
                    Chip(tx("공유"), false) { vm.videoPresetShareText(p.id)?.let { shareText(ctx, it, tx("녹화 프리셋 공유")) } }
                    Chip(tx("삭제"), false) { vm.deleteVideoPreset(p.id) }
                }
            }
        }
        if (vm.videoPresets.isEmpty()) SmallNote(tx("프리셋이 없습니다. 아래에서 현재 설정을 저장하거나 기본 프리셋을 복원하세요."))
        Divider()
        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
            Text(tx("현재 설정을 프리셋으로 저장"), color = Ink, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 16.dp))
            Text(keepAll(txf("지금 모드({0})와 해상도·비율·프레임·코덱·비트레이트·HDR·손떨림·톤·오디오·처리·키프레임을 저장합니다.", if (vm.mode == CaptureMode.PRO_VIDEO) tx("프로 동영상") else tx("동영상"))),
                color = TextDim, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.OutlinedTextField(
                    value = name, onValueChange = { name = it.take(40) }, singleLine = true,
                    placeholder = { Text(tx("프리셋 이름"), color = TextDim) },
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Ink, unfocusedTextColor = Ink,
                        focusedBorderColor = Accent, unfocusedBorderColor = Hairline, cursorColor = Accent,
                    ),
                    modifier = Modifier.weight(1f).testTag("presetName"),
                )
                Spacer(Modifier.width(8.dp))
                Chip(tx("저장"), true, enabled = vm.mode.isVideo) { vm.saveVideoPreset(name); name = "" }
            }
            if (!vm.mode.isVideo) SmallNote(tx("동영상이나 프로 동영상 모드에서 저장할 수 있습니다."))
        }
        Divider()
        ChipRow(Modifier.padding(vertical = 8.dp)) {
            Chip(tx("붙여넣어 가져오기"), false) { vm.importCode(clipboard.getText()?.text) }
            Chip(tx("기본 프리셋 복원"), false) { vm.restoreBuiltInVideoPresets() }
        }
    }
}

/** One way to open the camera over the lock screen, in three numbered steps. */
@Composable
private fun LockWay(title: String, vararg steps: String) {
    Text(keepAll(title), color = Ink, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp))
    steps.forEachIndexed { i, l ->
        Row(Modifier.padding(top = 4.dp)) {
            Text("${i + 1}", color = Accent, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.width(16.dp))
            Text(keepAll(l), color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
}

/** 잠금 화면에서 쓰기: the switch, the tile, and how it opens on which phones. */
@Composable
private fun LockCameraSection(vm: CameraViewModel) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Header(tx("잠금 화면"))
    Group {
        Box(Modifier.testTag("lockCamera")) {
            Toggle(tx("잠금 화면에서 쓰기"),
                tx("휴대폰을 잠근 채로 RawEye를 열어 사진과 동영상을 찍습니다. 이번에 찍은 것만 볼 수 있고, 예전 사진 · 공유 · 설정 · RealConnect · 링크는 잠금을 풀어야 열립니다. 화면이 꺼지면 카메라가 닫히고 찍은 목록도 비워집니다(파일은 그대로 남습니다)"),
                vm.lockCamera, true) { vm.updateLockCamera(it) }
        }
        if (vm.lockCamera) {
            Divider()
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).testTag("lockGuide")) {
                Text(tx("여는 방법"), color = Ink, fontSize = 15.sp)
                LockWay(tx("빠른 설정 타일 (어느 휴대폰에서나)"),
                    tx("아래 [빠른 설정에 타일 추가]를 누릅니다"), tx("잠금 화면에서 맨 위를 쓸어내립니다"), tx("RawEye 타일을 누릅니다"))
                LockWay(tx("갤럭시: 측면 버튼 두 번"),
                    tx("휴대폰 설정 › 유용한 기능 › 측면 버튼을 엽니다"), tx("'두 번 누르기'를 켜고 앱 목록에서 RawEye를 고릅니다"), tx("잠근 채로 측면 버튼을 두 번 누릅니다"))
                LockWay(tx("갤럭시: 잠금 화면 바로가기 (One UI 6부터)"),
                    tx("잠금 화면을 길게 누르고 잠금을 풉니다"), tx("아래쪽 바로가기를 누르고 RawEye를 고른 뒤 '완료'를 누릅니다"), tx("잠근 채로 바로가기를 밀어서 엽니다"))
                LockWay(tx("그 밖의 휴대폰: 전원 버튼 두 번"),
                    tx("잠근 채로 전원 버튼을 두 번 누릅니다"), tx("카메라 앱을 물으면 잠금을 풀고 RawEye와 '항상'을 고릅니다"), tx("다음부터는 잠근 채로 바로 열립니다"))
                Text(tx("알아 두세요"), color = Ink, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp))
                listOf(
                    tx("삼성 카메라로 정해진 바로가기는 RawEye가 스스로 바꿀 수 없습니다. 위 순서로 직접 바꿔야 하고, 메뉴 이름은 One UI 버전마다 조금 다릅니다."),
                    tx("바로가기 목록에서 RawEye가 '잠금 해제 필요' 아래에 있거나 휴대폰이 그래도 잠금 해제를 물으면, 그 휴대폰이 정한 규칙이라 앱이 바꿀 수 없습니다. 이때는 타일을 쓰세요."),
                    tx("카메라 앱이 둘 이상이면 '항상'을 고르기 전까지 전원 버튼 두 번이 잠금 해제를 물을 수 있습니다."),
                ).forEach { l ->
                    Row(Modifier.padding(top = 6.dp)) {
                        Text("•", color = Accent, fontSize = 12.sp, modifier = Modifier.padding(end = 8.dp))
                        Text(keepAll(l), color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
                    }
                }
            }
            ChipRow(Modifier.padding(start = 2.dp, bottom = 10.dp)) {
                Chip(tx("빠른 설정에 타일 추가"), false) {
                    dev.procam.LockCamera.addTile(ctx) { ok -> vm.toast(if (ok) tx("빠른 설정에 RawEye 타일이 있습니다") else tx("타일을 추가하지 않았습니다. 빠른 설정의 편집 화면에서도 추가할 수 있습니다")) }
                }
            }
        }
    }
}

@Composable
private fun AssistPage(vm: CameraViewModel) {
    val a = vm.assist
    Header(tx("화면"))
    Group {
        Toggle(tx("격자"), null, a.grid, true) { vm.updateAssist(a.copy(grid = it)) }
        if (a.grid) Choice(tx("격자 모양")) { GridType.entries.forEach { g -> Chip(g.label, a.gridType == g) { vm.updateAssist(a.copy(gridType = g)) } } }
        Divider()
        Toggle(tx("안전 영역"), tx("90% · 80% 틀과 가운데 표시. TV나 앱 화면에서 가장자리가 잘려도 보이는 범위입니다"), a.safeArea, true) { vm.updateAssist(a.copy(safeArea = it)) }
        Divider()
        Toggle(tx("수평계"), tx("세로·가로 모두 지원 · 수평이면 초록색"), a.level, true) { vm.updateAssist(a.copy(level = it)) }
        Divider()
        Toggle(tx("수직계"), tx("앞뒤 기울기 점(똑바로 세우면 초록) · 바닥을 내려찍을 때는 십자 두 개가 겹치면 노란색"), a.levelPitch && a.level, a.level) {
            vm.updateAssist(a.copy(levelPitch = it))
        }
        Divider()
        Toggle(tx("히스토그램"), tx("RGB + 휘도 · 클리핑 경고"), a.histogram, true) { vm.updateAssist(a.copy(histogram = it)) }
        Divider()
        Choice(tx("화면비 가이드"), tx("찍힐 화면 위에 영화(2.39:1 · 1.85:1) · 인스타그램(4:5 · 1:1) · 쇼츠(9:16) 비율의 틀을 그리고 바깥을 어둡게 합니다. 휴대폰을 눕히면 틀도 함께 돕니다. 파일은 자르지 않습니다.")) {
            dev.procam.camera.FrameGuide.entries.forEach { g -> Chip(g.label, a.frameGuide == g) { vm.updateAssist(a.copy(frameGuide = g)) } }
        }
        Divider()
        Toggle(tx("AE/AF 잠금 버튼"), tx("화면 왼쪽 버튼으로 마지막에 탭한 곳(처음엔 가운데)에 초점·노출을 고정합니다. 화면을 길게 눌러도 잠깁니다"), a.aeafButton, true) { vm.updateAssist(a.copy(aeafButton = it)) }
        Divider()
        Choice(tx("자동 종료"), tx("아무 조작이 없으면 RawEye를 닫아 배터리를 아낍니다. 동영상 녹화·인터벌·타이머·저장 중이거나 RealConnect 뷰어가 연결돼 있으면 닫지 않습니다")) {
            listOf(3, 5, 10, 0).forEach { m ->
                Chip(if (m == 0) tx("꺼짐") else txf("{0}분", m) + if (m == 5) tx(" (기본)") else "", a.autoOffMin == m) { vm.updateAssist(a.copy(autoOffMin = m)) }
            }
        }
        Divider()
        Toggle(tx("발열 경고"), tx("휴대폰이 뜨거워지면 알려 주고, 시스템이 앱을 강제로 줄이기 직전(위험 단계)에는 녹화를 멈추고 파일을 안전하게 저장합니다"),
            a.heatWarn, true) { vm.updateAssist(a.copy(heatWarn = it)) }
    }
    LockCameraSection(vm)
    Header(tx("노출 · 초점"))
    Group {
        Toggle(tx("포커스 피킹"), tx("초점이 맞은 윤곽을 색으로 표시"), a.peaking, true) { vm.updateAssist(a.copy(peaking = it)) }
        if (a.peaking) {
            Choice(tx("피킹 색")) { PeakColor.entries.forEach { c -> Chip(c.label, a.peakColor == c) { vm.updateAssist(a.copy(peakColor = c)) } } }
            Choice(tx("피킹 감도"), tx("높을수록 옅은 윤곽까지 표시합니다")) { PeakLevel.entries.forEach { l -> Chip(l.label, a.peakLevel == l) { vm.updateAssist(a.copy(peakLevel = l)) } } }
        }
        Divider()
        Toggle(tx("폴스 컬러"), tx("밝기를 색으로 나눠 노출을 읽습니다. 화면에만 보이고 파일에는 남지 않습니다"), a.falseColor, true) { vm.updateAssist(a.copy(falseColor = it)) }
        Divider()
        Toggle(tx("제브라"), tx("기준 밝기를 넘는 영역에 줄무늬"), a.zebra, true) { vm.updateAssist(a.copy(zebra = it)) }
        if (a.zebra) {
            Box(Modifier.padding(bottom = 6.dp)) {
                LabeledSlider(tx("제브라 기준"), a.zebraLevel.toFloat(), 70f..100f, "${a.zebraLevel}%") { vm.updateAssist(a.copy(zebraLevel = it.toInt())) }
            }
        }
    }
    Header(tx("녹화 화면"))
    Group {
        Toggle(tx("오디오 미터"), tx("동영상 모드에서 좌우 마이크 크기를 보여 줍니다. 노랑은 -18dB, 빨강은 -6dB부터입니다"), a.audioMeter, true) { vm.updateAssist(a.copy(audioMeter = it)) }
        Divider()
        Toggle(tx("상태 표시"), tx("동영상 모드에서 남은 공간과 녹화 시간, 배터리 잔량과 온도, 발열을 보여 줍니다"), a.statusStrip, true) { vm.updateAssist(a.copy(statusStrip = it)) }
    }
    Header(tx("조작 · 소리"))
    Group {
        val preset = KeyPreset.entries.firstOrNull { it.up == a.volUp && it.down == a.volDown }
        Choice(tx("볼륨 키 단축키"), tx("위·아래 키에 각각 동작을 정합니다. 줌과 EV는 누르고 있으면 계속 바뀝니다. 카메라 키는 항상 촬영입니다.") +
            (if (preset == null) tx(" (직접 설정)") else "")) {
            KeyPreset.entries.forEach { p -> Chip(p.label, preset == p) { vm.updateAssist(a.copy(volUp = p.up, volDown = p.down)) } }
        }
        Choice(tx("볼륨 위 (+)")) {
            KeyAction.entries.forEach { k -> Chip(k.label, a.volUp == k) { vm.updateAssist(a.copy(volUp = k)) } }
        }
        Choice(tx("볼륨 아래 (−)")) {
            KeyAction.entries.forEach { k -> Chip(k.label, a.volDown == k) { vm.updateAssist(a.copy(volDown = k)) } }
        }
        Divider()
        Toggle(tx("블루투스 리모컨 · 이어폰 버튼"), tx("블루투스 셔터 리모컨 · 셀카봉 · 이어폰의 재생/일시정지 버튼으로 촬영 · 녹화합니다(볼륨 키를 보내는 리모컨은 위 볼륨 키 설정을 따릅니다). 반셔터(초점) 키가 있으면 초점 · 노출을 잠급니다. 켜 두면 RawEye가 앞에 있는 동안 음악 재생 버튼이 셔터가 됩니다."),
            a.remoteKeys, true) { vm.updateAssist(a.copy(remoteKeys = it)) }
        Divider()
        Choice(tx("셔터 꾹 누르기"), a.shutterHold.desc + tx(". 사진 모드들에서 동작합니다 (동영상 · 야간 제외).")) {
            ShutterHold.entries.forEach { h -> Chip(h.label, a.shutterHold == h) { vm.updateAssist(a.copy(shutterHold = h)) } }
        }
        if (a.shutterHold == ShutterHold.JOYSTICK) {
            Choice(tx("조이스틱 위·아래"), tx("위로 밀면 값이 커지고(확대 · 밝게 · 가까이 · 높은 K), 아래로 밀면 작아집니다. ISO · 셔터 속도 · 초점 · 색온도는 프로 모드들에서만 움직입니다.")) {
                JoyAxis.entries.forEach { j -> Chip(j.label, a.joyVertical == j) { vm.updateAssist(a.copy(joyVertical = j)) } }
            }
            Choice(tx("조이스틱 좌·우"), tx("오른쪽으로 밀면 늘고, 왼쪽으로 밀면 줄어듭니다.")) {
                JoyAxis.entries.forEach { j -> Chip(j.label, a.joyHorizontal == j) { vm.updateAssist(a.copy(joyHorizontal = j)) } }
            }
        }
        Choice(tx("셔터 왼쪽으로 밀기"), tx("갤러리 쪽. 기본은 없음(셔터가 움직이지 않는 보통 버튼). 연속 촬영 · 줌은 손을 뗄 때까지 이어집니다.")) {
            ShutterSwipe.entries.forEach { w -> Chip(w.label, a.swipeLeft == w) { vm.updateAssist(a.copy(swipeLeft = w)) } }
        }
        Choice(tx("셔터 오른쪽으로 밀기"), tx("전·후면 전환 버튼 쪽. 동영상 고정 녹화는 셔터를 다시 누르면 멈춥니다.")) {
            ShutterSwipe.entries.forEach { w -> Chip(w.label, a.swipeRight == w) { vm.updateAssist(a.copy(swipeRight = w)) } }
        }
        Choice(tx("셔터 위로 밀기"), tx("화면 쪽. 밀어서 줌은 위로 갈수록 확대, 내리면 축소.")) {
            ShutterSwipe.entries.forEach { w -> Chip(w.label, a.swipeUp == w) { vm.updateAssist(a.copy(swipeUp = w)) } }
        }
        Divider()
        val regional = remember { try { MediaActionSound.mustPlayShutterSound() } catch (_: Throwable) { false } }
        Toggle(
            tx("셔터음 · 녹화음"),
            if (regional) tx("이 기기의 지역 설정은 셔터음을 권장합니다(국내 규격). 끄면 RawEye가 소리를 재생하지 않습니다.")
            else tx("끄면 촬영·녹화 시작/종료 소리를 내지 않습니다"),
            a.shutterSound, true,
        ) { vm.updateAssist(a.copy(shutterSound = it)) }
        if (a.shutterSound) {
            Toggle(
                tx("테마별 셔터음"),
                txf("지금 스킨: {0} · {1}. 끄면 휴대폰 기본 셔터음.", Themes.skin.label, Themes.skin.tone.label) +
                    if (regional) tx(" 무음·진동일 때는 국내 규격에 따라 기본 셔터음으로 바뀝니다.") else "",
                a.skinSound, true,
            ) { vm.updateAssist(a.copy(skinSound = it)) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.End) {
                Chip(tx("들어보기"), false) { vm.previewShutterTone() }
            }
        }
    }
}

@Composable
private fun TweakPage(vm: CameraViewModel) {
    val t = vm.tweaks
    val lens = vm.lens
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    fun set(n: Tweaks) = vm.updateTweaks(n)
    Header(tx("멀티프레임 합성 (HDR+ 방식)"))
    Group {
        val jpegOnly = vm.photo.format == PhotoFormat.JPEG && !vm.photo.hiRes
        Toggle(
            tx("멀티프레임 합성"),
            if (jpegOnly) tx("셔터 한 번에 여러 장을 찍어 정렬·평균 → 노이즈 감소 + HDR. AI 없음")
            else tx("JPEG · 기본 화소에서만 동작 (현재 RAW 또는 초고해상도 선택됨)") +
                if (t.bracket != Bracket.OFF) tx(" · 브라케팅을 켜면 쉬어 갑니다") else "",
            t.merge, true,
        ) { set(t.copy(merge = it)) }
        Divider()
        Choice(tx("프레임 수"), tx("많을수록 깨끗하지만 저장이 느려지고 메모리를 더 씁니다")) {
            listOf(4, 6, 8, 12, 15).forEach { n -> Chip(txf("{0}장", n), t.mergeFrames == n, enabled = t.merge) { set(t.copy(mergeFrames = n)) } }
        }
        Divider()
        Choice(tx("HDR 언더 노출"), tx("어둡게 찍어 하이라이트를 지키고 합성 후 섀도를 되살립니다 (자동 노출일 때)")) {
            listOf(0f to tx("끔"), 0.7f to "-0.7EV", 1f to "-1EV", 1.5f to "-1.5EV", 2f to "-2EV").forEach { (ev, l) ->
                Chip(l, t.hdrEv == ev, enabled = t.merge) { set(t.copy(hdrEv = ev)) }
            }
        }
        Divider()
        Choice(tx("고스트 제거"), tx("움직이는 피사체가 겹쳐 보이지 않도록 다른 프레임을 버리는 기준")) {
            Deghost.entries.forEach { d -> Chip(d.label, t.deghost == d, enabled = t.merge) { set(t.copy(deghost = d)) } }
        }
        Divider()
        Toggle(tx("합성 전 ISP 노이즈 제거"), tx("보통 끔 – 합성 자체가 노이즈를 줄이고 디테일은 보존"), t.ispNrBeforeMerge, t.merge) { set(t.copy(ispNrBeforeMerge = it)) }
    }
    Header(tx("촬영 방식"))
    Group {
        Choice(tx("브라케팅"), when {
            t.bracket.evSteps.isNotEmpty() -> tx("셔터 한 번에 노출을 바꿔 가며 따로 저장 · Lightroom 등에서 HDR 병합용 (RAW를 켜면 DNG도 함께)")
            t.bracket.focusSteps > 0 -> tx("가까운 곳 → 무한대로 초점을 옮겨 가며 따로 저장 · 접사 포커스 스태킹용 (삼각대 권장)")
            else -> tx("노출 또는 초점을 바꿔 여러 장을 한 번에 · 켜 두면 멀티프레임 합성·AI 최대 대신 동작합니다")
        }) {
            Bracket.entries.forEach { br ->
                val ok = br == Bracket.OFF || (br.evSteps.isNotEmpty() && lens?.manualSensor != false) ||
                    (br.focusSteps > 0 && (lens?.minFocusDiopters ?: 1f) > 0f)
                Chip(br.label, t.bracket == br, enabled = ok) { set(t.copy(bracket = br)) }
            }
        }
        Divider()
        Choice(tx("인터벌 촬영"), if (t.intervalSec > 0) txf("셔터를 누르면 {0}초마다 자동 촬영 · 셔터를 다시 누르면 멈춤 (타임랩스용)", t.intervalSec) else tx("정해진 간격으로 자동 촬영 (사진 · 프로 · 야간 모드)")) {
            listOf(0 to tx("끔"), 2 to tx("2초"), 5 to tx("5초"), 10 to tx("10초"), 30 to tx("30초"), 60 to tx("1분")).forEach { (sec, l) ->
                Chip(l, t.intervalSec == sec) { set(t.copy(intervalSec = sec)) }
            }
        }
        if (t.intervalSec > 0) {
            Divider()
            Choice(tx("촬영 횟수")) {
                listOf(0 to tx("무제한"), 10 to tx("10장"), 30 to tx("30장"), 100 to tx("100장"), 300 to tx("300장")).forEach { (n, l) ->
                    Chip(l, t.intervalCount == n) { set(t.copy(intervalCount = n)) }
                }
            }
        }
    }
    Header(tx("ISP 블록 (Camera2)"))
    Group {
        IspChoice(tx("렌즈 셰이딩 보정"), tx("끄면 주변부 어두움(비네팅)·색 얼룩이 그대로 남습니다"), lens?.shadingModes, t.shading) { set(t.copy(shading = it)) }
        Divider()
        IspChoice(tx("핫픽셀 보정"), tx("장노출에서 생기는 밝은 점 제거"), lens?.hotPixelModes, t.hotPixel) { set(t.copy(hotPixel = it)) }
        Divider()
        IspChoice(tx("색수차 보정"), tx("윤곽의 보라·초록 테두리 제거"), lens?.aberrationModes, t.aberration) { set(t.copy(aberration = it)) }
        Divider()
        IspChoice(tx("왜곡 보정"), tx("초광각의 휘어짐 보정 (끄면 원본 화각)"), lens?.distortionModes, t.distortion) { set(t.copy(distortion = it)) }
    }
    Header(tx("노출 · 톤"))
    Group {
        Choice(tx("플리커 방지"), tx("형광등·LED 깜빡임 대응 – 한국 전원은 60Hz")) {
            Antibanding.entries.forEach { a -> Chip(a.label, t.antibanding == a) { set(t.copy(antibanding = a)) } }
        }
        Divider()
        Choice(tx("톤 커브"), t.toneMap.desc) { ToneMapTweak.entries.forEach { m -> Chip(m.label, t.toneMap == m) { set(t.copy(toneMap = m)) } } }
        Divider()
        Toggle(tx("저조도 미리보기"), tx("어두운 곳에서 사진 뷰파인더를 15fps까지 낮춰 더 밝고 깨끗하게"), t.lowLightPreview, true) { set(t.copy(lowLightPreview = it)) }
        Divider()
        val sensor = lens?.manualSensor != false
        Choice(tx("자동 ISO 상한"), if (sensor) tx("자동 노출이 이 감도를 넘지 않게 합니다 – 대신 셔터가 길어집니다 (최대 1/4초)") else tx("이 렌즈는 수동 센서 제어를 노출하지 않음")) {
            listOf(0 to tx("없음"), 400 to "400", 800 to "800", 1600 to "1600", 3200 to "3200").forEach { (n, l) ->
                Chip(l, t.isoCap == n, enabled = sensor) { set(t.copy(isoCap = n)) }
            }
        }
        Divider()
        Choice(tx("최저 셔터 속도"), if (sensor) tx("자동 노출이 이보다 느린 셔터를 쓰지 않게 합니다 – 움직이는 피사체·아이를 선명하게 (대신 ISO 상승)") else tx("이 렌즈는 수동 센서 제어를 노출하지 않음")) {
            listOf(0L to tx("자동"), 1_000_000_000L / 30 to "1/30", 1_000_000_000L / 60 to "1/60", 1_000_000_000L / 125 to "1/125", 1_000_000_000L / 250 to "1/250", 1_000_000_000L / 500 to "1/500").forEach { (ns, l) ->
                Chip(l, t.maxShutterNs == ns, enabled = sensor) { set(t.copy(maxShutterNs = ns)) }
            }
        }
    }
    Header(tx("설정 공유"))
    Group {
        ChipRow(Modifier.padding(vertical = 8.dp)) {
            Chip(tx("트윅 공유"), false) { shareText(ctx, vm.tweakShareText(), tx("트윅 설정 공유")) }
            Chip(tx("붙여넣어 가져오기"), false) { vm.importCode(clipboard.getText()?.text) }
            Chip(tx("기본값"), false) { set(Tweaks()) }
        }
    }
    SmallNote(tx("GCam 설정(XML)처럼 트윅 조합을 코드로 주고받을 수 있습니다. 기기가 지원하지 않는 항목은 회색으로 표시되고 적용되지 않습니다."),
        Modifier.padding(top = 10.dp, start = 6.dp, end = 6.dp))
}

@Composable
private fun IspChoice(title: String, sub: String, avail: IntArray?, cur: IspBlock, onPick: (IspBlock) -> Unit) {
    val a = avail ?: intArrayOf()
    Choice(title, if (a.isEmpty()) txf("{0} · 이 렌즈는 제어를 노출하지 않음", sub) else sub) {
        IspBlock.entries.forEach { b ->
            val ok = when (b) { IspBlock.DEFAULT -> true; IspBlock.OFF -> a.contains(0); IspBlock.HIGH -> a.any { it == 1 || it == 2 } }
            Chip(b.label, cur == b, enabled = ok) { onPick(b) }
        }
    }
}

@Composable
private fun LensPage(vm: CameraViewModel) {
    val a = vm.assist
    val cur = vm.lens
    Header(tx("렌즈 선택"))
    Group {
        if (vm.lenses.isEmpty()) {
            Text(tx("카메라를 찾지 못했습니다"), color = Ink, fontSize = 15.sp, modifier = Modifier.padding(start = 16.dp, top = 14.dp, end = 16.dp))
            vm.lensErrors.take(6).forEach { SmallNote(it) }
            ChipRow(Modifier.padding(vertical = 8.dp)) { Chip(tx("다시 찾기"), true) { vm.reloadLenses(); vm.onResume() } }
        }
        vm.lenses.forEachIndexed { i, l ->
            if (i > 0) Divider()
            Row(
                Modifier.fillMaxWidth().clickable { vm.selectLens(l.id) }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(l.shortName, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.width(52.dp))
                Text(keepAll(l.longName), color = TextDim, fontSize = 12.sp, modifier = Modifier.weight(1f))
                if (l.id == cur?.id) Icon(Icons.Filled.Check, null, tint = Accent, modifier = Modifier.size(20.dp))
            }
        }
    }
    SmallNote(tx("숨은 렌즈 강제 표시 · 물리 렌즈 · 미공개 해상도처럼 제한을 푸는 옵션은 설정 › 실험실로 옮겼습니다."),
        Modifier.padding(top = 10.dp, start = 6.dp, end = 6.dp))
}

@Composable
private fun LabsPage(vm: CameraViewModel) {
    val l = vm.lab
    val a = vm.assist
    val sk = Themes.skin
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp).clip(RoundedCornerShape(10.dp))
            .background(Color(0x33FFB300)).border(1.dp, Color(0x99FFB300), RoundedCornerShape(10.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("⚠", color = Color(0xFFFFB300), fontSize = 18.sp, modifier = Modifier.padding(end = 10.dp))
        Text(keepAll(tx("실험 기능은 불안정하거나 예고 없이 바뀌거나 빠질 수 있습니다. 문제가 생기면 끄세요.")), color = Ink, fontSize = 13.sp, lineHeight = 18.sp)
    }
    SmallNote(tx("실험 중인 기믹과 제한을 푸는 옵션입니다. 모든 항목은 처음에 꺼져 있고, 켜도 사진 파일에는 영향이 없습니다(필터 프리셋 제외)."),
        Modifier.padding(top = 4.dp, start = 6.dp, end = 6.dp))

    Header(tx("프리셋"))
    Group {
        Choice(tx("한 번에 켜기"), tx("필름 카메라 체험: 클래식 테마에서 24장 롤 · 필름 감기 · 현상 기다리기를 함께 켭니다.")) {
            Chip(tx("필름 카메라 체험"), l.filmRoll && l.filmWind && l.develop) {
                vm.updateLab(l.copy(filmRoll = true, rollSize = 24, filmWind = true, develop = true))
            }
            Chip(tx("모드 모두 열기"), l.forceSnap && l.forceSlr) { vm.updateLab(l.copy(forceSnap = true, forceSlr = true)) }
            Chip(tx("모두 끄기"), l == dev.procam.camera.LabSettings(rollSize = l.rollSize)) {
                vm.updateLab(dev.procam.camera.LabSettings(rollSize = l.rollSize))
            }
        }
    }

    Header(tx("새 실험"))
    Group {
        Toggle("🧪 " + tx("흔들림이 멈추면 촬영"),
            tx("셔터를 누르면 자이로 센서로 휴대폰이 멈추기를 기다렸다가(최대 3초) 찍습니다. 손떨림 사진이 줄어듭니다. 기다리는 동안 셔터를 다시 누르면 취소. 볼륨 키 · 리모컨 촬영에도 적용되고, 타이머 · 인터벌 · 동영상은 제외."),
            l.steadyShot, true) { vm.updateLab(l.copy(steadyShot = it)) }
        Divider()
        Toggle("🧪 " + tx("소리로 촬영"),
            tx("사진 모드에서 박수 · 큰 소리가 나면 셔터를 누릅니다(3초에 한 번). 듣는 동안 마이크를 쓰므로 상단에 마이크 표시가 켜지고 배터리를 조금 더 씁니다. 소리는 녹음 · 저장하지 않습니다. 시끄러운 곳에서는 잘못 찍힐 수 있습니다."),
            l.soundShutter, true) { vm.updateLab(l.copy(soundShutter = it)) }
        Divider()
        Toggle("🧪 " + tx("인터벌 중 화면 어둡게"),
            tx("인터벌 촬영이 도는 동안 5초간 손대지 않으면 화면 밝기를 최저로 내려 배터리와 발열을 줄입니다. 화면을 누르면 다시 밝아집니다. 사진에는 영향이 없습니다."),
            l.intervalDim, true) { vm.updateLab(l.copy(intervalDim = it)) }
        Divider()
        Toggle("🧪 " + tx("뷰파인더 최대 밝기"),
            tx("RawEye가 화면에 있는 동안 이 앱 창만 최대 밝기로 띄워 햇빛 아래서도 구도 · 초점이 잘 보입니다. 휴대폰의 밝기 설정 값은 바꾸지 않고, 나가면 원래 밝기로 돌아갑니다. 배터리 · 발열이 늘고, 휴대폰이 뜨거워지면(심각 단계) 저절로 원래 밝기로 내려갑니다."),
            l.maxBright, true) { vm.updateLab(l.copy(maxBright = it)) }
        Divider()
        val ctx = LocalContext.current
        val sustained = remember { ctx.getSystemService(android.os.PowerManager::class.java)?.isSustainedPerformanceModeSupported == true }
        Toggle("🧪 " + tx("녹화 중 성능 유지 · 발열 예보"),
            tx("녹화하는 동안 Android에 '지속 성능 모드'를 요청해 CPU · GPU를 최고 속도 대신 오래 버틸 수 있는 속도로 고정합니다. 긴 녹화에서 열 때문에 갑자기 느려지며 프레임이 끊기는 일이 줄어듭니다. 10초마다 발열 예보를 보고 30초 안에 성능 제한이 예상되면 알려 줍니다. 녹화가 끝나거나 앱을 나가면 저절로 풀리고, 바뀌어 남는 설정은 없습니다.") + "\n" +
                if (sustained) tx("이 휴대폰: 지속 성능 모드 지원") else tx("이 휴대폰은 지속 성능 모드를 지원하지 않아 발열 예보만 동작합니다"),
            l.perfHold, true) { vm.updateLab(l.copy(perfHold = it)) }
    }

    SystemLabsSection(vm)

    Header(tx("촬영 모드"))
    Group {
        Toggle("🧪 " + tx("스냅샷 모드 강제 사용"),
            tx("스냅샷이 없는 테마에도 스냅샷 모드(촬영 정보만 보이다가 셔터를 누르고 있는 동안만 화면이 보이는 자동 노출 모드)를 넣습니다. 일반·전문 세트 모두. 카메라 테마 계열은 스냅샷을 쓸 수 없습니다."),
            l.forceSnap, true) { vm.updateLab(l.copy(forceSnap = it)) }
        Divider()
        Toggle("🧪 " + tx("SLR 모드 강제 사용"),
            tx("SLR이 없는 테마의 전문 세트에 SLR 모드(P · Av · Tv · M)를 넣습니다. 클래식 테마 계열은 SLR을 쓸 수 없고, RawEye 심플은 전문 세트가 없어 쓸 수 없습니다."),
            l.forceSlr, true) { vm.updateLab(l.copy(forceSlr = it)) }
    }
    SmallNote(keepAll(txf("지금 테마 '{0}': ", sk.label) + listOf(
        tx("스냅샷 ") + when { sk.hasSnap -> tx("기본 포함"); !sk.snapForceable -> tx("사용 불가 (카메라 테마)"); l.forceSnap -> tx("실험실로 켜짐"); else -> tx("꺼짐") },
        "SLR " + when { sk.hasSlr -> tx("기본 포함"); !sk.slrForceable -> if (sk == Skin.SIMPLE) tx("사용 불가 (전문 세트 없음)") else tx("사용 불가 (클래식 테마)"); l.forceSlr -> tx("실험실로 켜짐"); else -> tx("꺼짐") } +
            if ((sk.hasSlr || l.forceSlr && sk.slrForceable) && !vm.expertModes) tx(" · 전문 세트에서 보입니다") else "",
    ).joinToString(" · ")), Modifier.padding(top = 6.dp, start = 6.dp, end = 6.dp))

    Header(tx("엑스퍼트 테마"))
    Group {
        Toggle("🧪 " + tx("화각 프레임 줌"),
            tx("엑스퍼트 테마에서 디지털 줌을 하면 화면은 넓게 둔 채 28 · 35 · 50 · 75mm 화각 프레임선만 그립니다(사진은 그 화각으로 저장). 다음 광학 렌즈 앞까지만, 동영상은 제외. 끄면 화면이 그대로 확대됩니다."),
            l.frameZoom, true) { vm.updateLab(l.copy(frameZoom = it)) }
    }

    Header(tx("필름 카메라 (클래식 테마)"))
    Group {
        Toggle("🧪 " + tx("필름 컷 수 제한"),
            tx("한 롤에 찍을 수 있는 장수를 정합니다. 다 찍으면 '필름을 갈아주세요'가 나오고 셔터가 잠깁니다. 모드 다이얼이 있는 테마(파인드 · 프리즘 · 메탈)는 다이얼을 크랭크처럼 돌려 되감고, 나머지(실루엣 · 하프 · 세라믹 · 인스턴트)는 밀어서 새 필름을 넣습니다. 카운터가 0으로 돌아갑니다."),
            l.filmRoll, true) { vm.updateLab(l.copy(filmRoll = it)) }
        if (l.filmRoll) {
            Divider()
            Choice(tx("롤 크기"), tx("하프는 두 배(하프 프레임), 인스턴트는 언제나 8장 팩입니다.")) {
                listOf(12, 24, 36).forEach { n -> Chip(txf("{0}장", n), l.rollSize == n) { vm.updateLab(l.copy(rollSize = n)) } }
            }
            Divider()
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (sk.filmBody) txf("지금 롤: {0} / {1}장", vm.filmShots, vm.rollSize) else txf("지금 롤: {0}장 찍음 (클래식 테마에서만 셉니다)", vm.filmShots),
                    color = Ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Chip(tx("새 필름 넣기"), false) { vm.loadNewFilm() }
            }
        }
        Divider()
        Toggle("🧪 " + tx("필름 감기 (와인딩)"),
            tx("한 장 찍을 때마다 필름을 감아야 다음 사진을 찍을 수 있습니다. 파인드 · 프리즘 · 메탈은 레버, 실루엣 · 하프는 썸휠, 세라믹은 ADV 스위치, 인스턴트는 나온 사진을 뽑습니다. 롤을 다 찍었을 때는 감기 대신 필름 교체만 나옵니다(둘이 겹치지 않음). 감는 동안 연속 촬영은 쓸 수 없습니다."),
            l.filmWind, true) { vm.updateLab(l.copy(filmWind = it)) }
        Divider()
        Toggle("🧪 " + tx("현상 기다리기"),
            tx("롤을 다 찍을 때까지 갤러리 버튼에 방금 찍은 사진이 보이지 않습니다(필름 컷 수 제한이 켜져 있어야 함). 사진은 그대로 저장됩니다."),
            l.develop, l.filmRoll) { vm.updateLab(l.copy(develop = it)) }
    }
    if (!sk.filmBody) SmallNote(tx("필름 기능은 클래식 테마 계열(실루엣 · 파인드 · 세라믹 · 프리즘 · 메탈 · 하프 · 인스턴트)에서만 동작합니다."),
        Modifier.padding(top = 6.dp, start = 6.dp, end = 6.dp))

    Header(tx("필터"))
    Group {
        Toggle("🧪 " + tx("실험실 필터 프리셋"), tx("필터 목록에 '실험실' 묶음을 더합니다: 만료 필름 · 크로스 프로세스 · 2스톱 증감 · 적외선 흉내 · 셀레늄 토닝."),
            l.labPresets, true) { vm.updateLab(l.copy(labPresets = it)) }
    }

    Header(tx("제한 해제"))
    Group {
        Toggle("🧪 " + tx("숨겨진 카메라 ID 탐색"), tx("OS 목록에 없는 카메라 ID 0–63을 직접 조회해, 지원 목록에 없는 렌즈도 강제로 표시합니다"), a.probeHiddenLenses, true) {
            vm.updateAssist(a.copy(probeHiddenLenses = it))
        }
        Divider()
        Toggle("🧪 " + tx("미공개 해상도·프레임 강제 시도"), tx("8K30 · 4K60/120 · FHD240 등 기기가 광고하는 최대치보다 높은 설정을 요청합니다 (⚠ 표시, 기기가 거부할 수 있음)"), a.forceUnlistedModes, true) {
            vm.updateAssist(a.copy(forceUnlistedModes = it))
        }
        Divider()
        Toggle("🧪 " + tx("물리 렌즈 직접 사용"), tx("논리 카메라 안에 숨겨진 초광각·망원 센서를 직접 스트리밍 (렌즈 페이지 목록에서 선택). 1.0.3까지의 기본 동작(렌즈 목록 · 줌 키)이라 이 항목만 처음부터 켜져 있습니다."), a.usePhysicalLenses, true) {
            vm.updateAssist(a.copy(usePhysicalLenses = it))
        }
    }
    SmallNote(
        tx("삼성은 일부 기능을 자사 카메라 앱에만 허용하도록 펌웨어(카메라 HAL)에서 막아 둡니다. ") +
            tx("이 제한은 루팅 없이 앱이 바꿀 수 있는 시스템 설정이 아니며, 루팅은 Knox 퓨즈를 영구히 끊어 ") +
            tx("삼성 페이·보안 폴더·보증에 영향을 줍니다. 위 옵션은 루팅 없이 열 수 있는 모든 경로입니다."),
        Modifier.padding(top = 10.dp, start = 6.dp, end = 6.dp),
    )
}

/** 실험실 2차 › 시스템 튜닝: labs that change Android settings for a while (SystemLabs), each behind a warning box. */
@Composable
private fun SystemLabsSection(vm: CameraViewModel) {
    val l = vm.lab
    val ctx = LocalContext.current
    Header(tx("시스템 튜닝"))
    SmallNote(tx("휴대폰의 시스템 설정을 잠시 바꿔 촬영에 이득을 보는 실험입니다. 켤 때 무엇을 바꾸는지 보여 주고, 바꾸기 전 값을 저장해 두었다가 끄면 그대로 되돌립니다. RawEye를 지우기 전에는 아래 '모두 되돌리기'를 누르세요."),
        Modifier.padding(bottom = 6.dp, start = 6.dp, end = 6.dp))
    Group {
        SysAnimLabToggle(vm)
        Divider()
        SysDndLabToggle(vm)
        Divider()
        // 모두 되돌리기: what RealCam is holding right now (re-read shortly after every change) + the restore key
        val status by androidx.compose.runtime.produceState("", l, vm.recording, vm.sysLabTick) {
            kotlinx.coroutines.delay(300)
            val parts = mutableListOf<String>()
            SystemLabs.animSaved(ctx)?.let { v -> parts += txf("애니메이션 배율 (원래 값 {0} · {1} 보관 중)", v[0] ?: tx("없음"), v[1] ?: tx("없음")) }
            SystemLabs.dndSaved(ctx)?.let { parts += tx("방해 금지 (원래: 모두 허용, 녹화가 끝나면 되돌림)") }
            value = if (parts.isEmpty()) tx("지금 RawEye가 바꿔 둔 시스템 값: 없음") else txf("지금 RawEye가 바꿔 둔 시스템 값: {0}", parts.joinToString(" · "))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                Text(tx("모두 되돌리기"), color = Ink, fontSize = 15.sp)
                Text(keepAll(tx("시스템 튜닝 · 밝기 · 성능 실험을 모두 끄고, RawEye가 저장해 둔 원래 값을 그대로 써 넣습니다.") + " " + status),
                    color = TextDim, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.testTag("sysLabStatus"))
            }
            Text(tx("되돌리기"), color = OnAccent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Accent).clickable { vm.revertSystemLabs() }
                    .testTag("sysLabRevert").padding(horizontal = 16.dp, vertical = 8.dp))
        }
    }
}

/** 🧪 화면 전환 애니메이션 끄기 with its warning box (also used by the first-run setup). */
@Composable
internal fun SysAnimLabToggle(vm: CameraViewModel) {
    val l = vm.lab
    val ctx = LocalContext.current
    val clip = androidx.compose.ui.platform.LocalClipboardManager.current
    SysLabToggle(
        "🧪 " + tx("화면 전환 애니메이션 끄기"),
        tx("RawEye가 화면에 있는 동안 시스템 창 · 전환 애니메이션을 꺼서 갤러리 · 공유 창 · 권한 창 · 키보드가 바로 열립니다. 나가면 원래 값으로 되돌립니다. ⚠ 시스템 설정 변경 · PC의 adb 권한 필요."),
        l.sysAnim, "labSysAnim",
        changes = { SystemLabs.animNow(ctx).let { v ->
            txf("Settings.Global › window_animation_scale(창 애니메이션 배율) · transition_animation_scale(전환 애니메이션 배율)을 RawEye가 화면에 있는 동안만 0으로 바꿉니다. 지금 값: {0} · {1}. 바꾸기 전 값을 저장해 두었다가 RawEye를 나가거나 이 기능을 끄면 그대로 되돌립니다.",
                v[0] ?: tx("없음"), v[1] ?: tx("없음"))
        } },
        risks = tx("RawEye가 강제 종료되면 0으로 남을 수 있습니다(다음에 RawEye를 열거나 닫을 때 되돌림). 그동안 다른 앱의 창 전환도 애니메이션 없이 바로 바뀝니다. RawEye를 지우기 전에는 꼭 끄세요. 지운 뒤에는 앱이 되돌릴 수 없습니다."),
        undo = tx("이 스위치 끄기 · 실험실 › 모두 되돌리기 · 설정 › 개발자 옵션 › 창 애니메이션 배율 / 전환 애니메이션 배율을 1x로 · 또는 PC에서 adb shell settings put global window_animation_scale 1 (transition_animation_scale도 같이)."),
        ready = { SystemLabs.canWriteSecure(ctx) },
        need = {
            Text(keepAll(tx("이 기능은 보안 설정 쓰기 권한(WRITE_SECURE_SETTINGS)이 필요하고, Android는 이 권한을 앱 화면에서 줄 수 없습니다. USB 디버깅을 켠 휴대폰을 PC에 연결해 아래 명령을 한 번 실행한 뒤 다시 켜 주세요. 권한을 거두려면 grant 대신 revoke.")),
                color = Ink, fontSize = 12.sp, lineHeight = 16.sp)
            Text(SystemLabs.ADB_GRANT, color = Ink, fontSize = 11.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                modifier = Modifier.padding(vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Chip).padding(8.dp))
            Chip(tx("명령 복사"), false) {
                clip.setText(androidx.compose.ui.text.AnnotatedString(SystemLabs.ADB_GRANT))
                vm.toast(tx("명령을 복사했습니다"))
            }
        },
    ) { vm.updateLab(vm.lab.copy(sysAnim = it)) }
}

/** 🧪 녹화 중 방해 금지 with its warning box (also used by the first-run setup). */
@Composable
internal fun SysDndLabToggle(vm: CameraViewModel) {
    val l = vm.lab
    val ctx = LocalContext.current
    SysLabToggle(
        "🧪 " + tx("녹화 중 방해 금지"),
        tx("녹화하는 동안만 방해 금지(중요 알림만)를 켜서 알림음 · 진동 · 팝업이 영상과 소리에 섞이지 않게 합니다. 녹화가 끝나면 원래대로. ⚠ 시스템 설정 변경 · 방해 금지 접근 권한 필요."),
        l.sysDnd, "labSysDnd",
        changes = { tx("알림 정책(NotificationManager)의 방해 금지 필터를 녹화하는 동안만 '모두 허용'(INTERRUPTION_FILTER_ALL) → '중요 알림만'(INTERRUPTION_FILTER_PRIORITY)으로 바꿉니다. 휴대폰의 방해 금지 예외(즐겨찾기 연락처 · 알람 등)는 그대로 따릅니다. 이미 방해 금지가 켜져 있으면 건드리지 않습니다. 바꾸기 전 상태를 저장해 두고 녹화를 멈추면 되돌립니다.") },
        risks = tx("녹화 중에 온 알림 · 전화를 놓칠 수 있습니다(예외로 둔 것 제외). RawEye가 녹화 중 강제 종료되면 방해 금지가 켜진 채 남을 수 있습니다(다음에 RawEye를 열거나 닫을 때 되돌림). 녹화 중에 직접 방해 금지를 바꾸면 그 설정을 존중해 되돌리지 않습니다."),
        undo = tx("녹화를 멈추면 저절로 · 이 스위치 끄기 · 실험실 › 모두 되돌리기 · 빠른 설정 패널에서 방해 금지 끄기. 권한은 설정 › 알림 › 방해 금지 접근 권한에서 RawEye를 끄면 거둡니다."),
        ready = { SystemLabs.hasDndAccess(ctx) },
        need = {
            Text(keepAll(tx("방해 금지를 바꾸려면 RawEye에 방해 금지 접근 권한을 줘야 합니다. 아래 버튼으로 시스템 화면을 열어 RawEye를 허용하고 돌아오세요.")),
                color = Ink, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(bottom = 6.dp))
            Chip(tx("권한 화면 열기"), false) {
                try { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) } catch (_: Throwable) {}
            }
        },
    ) { vm.updateLab(vm.lab.copy(sysDnd = it)) }
}

/**
 * A lab switch that changes system settings: turning it on first opens a warning box in place (what changes, what can go
 * wrong, how to undo, the permission it needs) and only [onChange]`(true)` after '이해했고 켭니다'. Turning it off is immediate.
 */
@Composable
private fun SysLabToggle(
    title: String, sub: String, checked: Boolean, tag: String,
    changes: () -> String, risks: String, undo: String,
    ready: () -> Boolean, need: @Composable () -> Unit,
    onChange: (Boolean) -> Unit,
) {
    var asking by remember { mutableStateOf(false) }
    // permissions are given in other screens: look again whenever RealCam comes back
    var resumes by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) resumes++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    Box(Modifier.testTag(tag)) {
        Toggle(title, sub, checked, true) { on -> if (on) asking = !asking else { asking = false; onChange(false) } }
    }
    if (asking && !checked) {
        val ok = remember(resumes, asking) { ready() }
        val warn = Color(0xFFFFB300)
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(10.dp))
                .background(Color(0x26FFB300)).border(1.dp, Color(0x99FFB300), RoundedCornerShape(10.dp)).padding(12.dp).testTag(tag + "Warn"),
        ) {
            Text("⚠ " + tx("시스템 설정을 바꾸는 실험입니다"), color = warn, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            listOf(tx("바꾸는 값") to changes(), tx("생길 수 있는 문제") to risks, tx("되돌리는 법") to undo).forEach { (h, b) ->
                Text(h, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                Text(keepAll(b), color = Ink.copy(alpha = 0.85f), fontSize = 12.sp, lineHeight = 16.sp)
            }
            if (!ok) Column(Modifier.padding(top = 10.dp)) {
                Text(tx("필요한 권한"), color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                need()
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text(tx("취소"), color = Ink, fontSize = 14.sp, modifier = Modifier.clip(RoundedCornerShape(50)).clickable { asking = false }
                    .testTag(tag + "Cancel").padding(horizontal = 14.dp, vertical = 8.dp))
                Text(tx("이해했고 켭니다"), color = if (ok) OnAccent else TextDim, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (ok) Accent else Chip)
                        .clickable(enabled = ok) { if (ready()) { asking = false; onChange(true) } }
                        .testTag(tag + "Ok").padding(horizontal = 16.dp, vertical = 8.dp))
            }
        }
    }
}

@Composable
private fun DesignPage(vm: CameraViewModel) {
    Header("언어 · Language")
    Group {
        val ctx = LocalContext.current
        var lang by remember { androidx.compose.runtime.mutableIntStateOf(dev.procam.L.choice(ctx)) }
        Choice(tx("앱 언어"), tx("바꾸면 RawEye가 다시 시작됩니다.")) {
            listOf(dev.procam.L.FOLLOW to tx("휴대폰 설정"), dev.procam.L.KO to "한국어", dev.procam.L.EN to "English").forEach { (v, label) ->
                Box(Modifier.testTag("lang_$v")) {
                    Chip(label, lang == v, enabled = !vm.recording) {
                        if (v != lang) {
                            lang = v
                            ctx.getSharedPreferences("procam", android.content.Context.MODE_PRIVATE).edit().putInt(dev.procam.L.PREF, v).commit()
                            // Every label (enum labels, built-in names) is read once per process: start over in the new language.
                            if (android.os.Build.FINGERPRINT != "robolectric") {
                                ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.component?.let { c ->
                                    ctx.startActivity(android.content.Intent.makeRestartActivityTask(c))
                                }
                                Runtime.getRuntime().exit(0)
                            }
                        }
                    }
                }
            }
        }
    }
    Header(tx("밝기"))
    Group {
        val camera = Themes.skin.darkOnly
        Choice(tx("라이트 / 다크")) {
            Shade.entries.forEach { sh -> Chip(sh.label, !camera && Themes.shade == sh, enabled = !camera) { vm.setShade(sh) } }
        }
        SmallNote(
            if (camera) tx("카메라 계열 테마는 항상 다크입니다 (어두운 곳에서 눈부심 없이 쓰는 실제 카메라 화면처럼).")
            else tx("'시스템 따라'는 휴대폰이 다크 모드면 다크, 아니면 라이트를 씁니다."),
            Modifier.padding(bottom = 8.dp),
        )
    }
    Header(tx("시스템 바"))
    Group {
        Toggle(tx("알림바 숨기기"), tx("시계 · 배터리가 있는 위쪽 줄. 숨기면 그 자리까지 화면을 넓게 씁니다. 가장자리에서 쓸어내리면 잠깐 나타납니다."), vm.assist.hideStatusBar, true) {
            vm.updateAssist(vm.assist.copy(hideStatusBar = it))
        }
        Divider()
        Toggle(tx("내비게이션 바 숨기기"), tx("뒤로 · 홈 단추나 제스처 줄. 숨기면 그 자리까지 조작부가 내려옵니다. 가장자리에서 쓸어올리면 잠깐 나타납니다."), vm.assist.hideNavBar, true) {
            vm.updateAssist(vm.assist.copy(hideNavBar = it))
        }
    }
    SmallNote(tx("테마마다 색뿐 아니라 촬영 화면의 구성(상단바, 줌, 모드 선택, 셔터, 빠른 메뉴), 시작 애니메이션, 셔터음, 설정 화면의 틀이 달라집니다. 설정 맨 위 버튼으로 RawEye 일반 설정 화면을 볼 수도 있습니다."),
        Modifier.padding(top = 8.dp, start = 6.dp, end = 6.dp))
    // (not ChipRow: it fills the width, which squeezed the label to nothing and stacked it one letter per line)
    Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 16.dp, top = 10.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(tx("테마 보기"), color = TextDim, fontSize = 12.sp, maxLines = 1, modifier = Modifier.weight(1f))
        Chip(tx("목록"), !vm.designGrid) { vm.updateDesignGrid(false) }
        Chip(tx("격자"), vm.designGrid) { vm.updateDesignGrid(true) }
    }
    for (fam in SkinFamily.entries) {
        Header(fam.label + " UI")
        SmallNote(fam.note, Modifier.padding(start = 6.dp, bottom = 4.dp))
        if (vm.designGrid) { SkinGrid(vm, Skin.entries.filter { it.family == fam }); continue }
        Group {
            Skin.entries.filter { it.family == fam }.forEachIndexed { i, t ->
                if (i > 0) Divider()
                val pal = paletteOf(t, t.darkOnly || Themes.dark)
                val active = Themes.skin == t
                Row(
                    Modifier.fillMaxWidth().clickable { vm.setSkin(t) }.padding(horizontal = 16.dp, vertical = 11.dp)
                        .testTag("skin_" + t.name),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SkinThumb(t, pal)
                    Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
                        Text(t.label, color = Ink, fontSize = 15.sp)
                        Text(keepAll(t.note), color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
                        Text(keepAll(t.modeNote), color = Accent, fontSize = 11.sp, lineHeight = 15.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                    if (active) Icon(Icons.Filled.Check, null, tint = Accent, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
    Header(tx("화면 방향"))
    Group {
        Choice(tx("앱 화면 방향"), tx("자동 회전은 폰을 돌리는 대로, 고정은 폰을 어떻게 들어도 그 방향으로 그립니다. 사진·동영상의 방향은 언제나 폰을 실제로 든 방향을 따릅니다.")) {
            dev.procam.camera.ScreenOrient.entries.forEach { o -> Chip(o.label, vm.screenOrient == o) { vm.updateScreenOrient(o) } }
        }
        if (vm.orientLock == dev.procam.camera.ScreenOrient.AUTO) {
            Divider()
            Toggle(tx("창도 함께 회전"), tx("켜면 시스템 캡처·화면 녹화가 폰을 든 방향으로 저장됩니다(버튼이 다 돈 뒤 화면 전체가 한 번 더 돕니다). 끄면 창은 세로에 고정되고 앱 안에서만 돌아 회전이 더 매끄럽지만, 가로로 든 캡처는 옆으로 누워 저장됩니다."), vm.assist.windowTurn, true) {
                vm.updateAssist(vm.assist.copy(windowTurn = it))
            }
        }
        if (vm.screenOrient == dev.procam.camera.ScreenOrient.THEME) {
            Divider()
            val sk = Themes.skin
            val land = vm.skinLandscape(sk)
            Choice(txf("'{0}' 테마의 방향", sk.label), tx("테마마다 따로 기억합니다. 카메라·클래식 테마는 가로, 휴대폰·RawEye·PC 테마와 하프는 세로가 기본입니다.")) {
                Chip(tx("세로"), !land) { vm.setSkinLandscape(sk, false) }
                Chip(tx("가로"), land) { vm.setSkinLandscape(sk, true) }
            }
        }
    }
    Header(tx("시작"))
    Group {
        Toggle(tx("시작 애니메이션"), tx("앱을 켤 때 조리개가 열리며 카메라가 나타납니다(1초 이내, 처음 설치했을 때만 약 3초 인트로). 탭하면 건너뜁니다."), vm.launchAnimation, true) { vm.updateLaunchAnimation(it) }
        Divider()
        SetupAgainRow(vm)
        Divider()
        Row(Modifier.fillMaxWidth().clickable { vm.showIntro(dev.procam.IntroKind.WHATS_NEW) }.padding(16.dp)) { Text(txf("업데이트 내역 ({0})", dev.procam.ui.RELEASE_NOTES.first().version), color = Ink, fontSize = 15.sp) }
    }
    SmallNote(tx("뷰파인더 위에 그려지는 배율 바·수평계·히스토그램은 사진 위에서 잘 보이도록 모든 테마에서 어두운 유리 스타일을 유지합니다."),
        Modifier.padding(top = 10.dp, start = 6.dp, end = 6.dp))
}

/** The skins of one family as cards: big preview, name, tick on the current one. Columns follow the width. */
@Composable
private fun SkinGrid(vm: CameraViewModel, skins: List<Skin>) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        val cols = (maxWidth / 150.dp).toInt().coerceIn(2, 5)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            skins.chunked(cols).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { t ->
                        val active = Themes.skin == t
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(CardRadius)).background(CardBg)
                                .border(if (active) 2.dp else 0.5.dp, if (active) Accent else Hairline, RoundedCornerShape(CardRadius))
                                .clickable { vm.setSkin(t) }.testTag("skin_" + t.name).padding(8.dp),
                        ) {
                            SkinThumb(t, paletteOf(t, t.darkOnly || Themes.dark), Modifier.fillMaxWidth().aspectRatio(1.32f))
                            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(t.label, color = Ink, fontSize = 13.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                if (active) Icon(Icons.Filled.Check, null, tint = Accent, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun RemotePage(vm: CameraViewModel) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Header(tx("이 폰을 카메라로"))
    Group {
        Toggle(
            tx("RealConnect 허용"),
            tx("같은 Wi-Fi(또는 이 폰의 핫스폿)에 있는 다른 휴대폰·태블릿의 RawEye가 이 카메라 화면을 보고 촬영·설정을 조작할 수 있습니다. RawEye가 화면에 켜져 있는 동안만 연결을 받습니다."),
            vm.remoteEnabled, true,
        ) { vm.updateRemoteEnabled(it) }
        if (vm.remoteEnabled) {
            Divider()
            // the link (address + port) is only known once the server is up: re-read it when the port changes
            val link = remember(vm.remotePort, vm.remoteCode) { vm.remoteLink() }
            val qr = remember(link) { link?.let { dev.procam.remote.qrBitmap(it.toUri(), 480)?.asImageBitmap() } }
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (qr != null) {
                    androidx.compose.foundation.Image(qr, tx("연결 QR 코드"), Modifier.size(132.dp).clip(RoundedCornerShape(10.dp)).testTag("remoteQr"))
                    Spacer(Modifier.width(16.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(tx("연결 코드"), color = TextDim, fontSize = 12.sp)
                    Text(vm.remoteCode.toCharArray().joinToString(" "), color = Ink, fontSize = 30.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("remoteCode"))
                    Text(
                        when {
                            vm.remoteViewer != null -> txf("연결됨: {0}", vm.remoteViewer) +
                                (vm.remoteViewerVersion?.let { v -> vm.remoteVersionNote(vm.remoteViewer ?: "", v) }?.let { "\n" + it } ?: "")
                            link == null -> tx("Wi-Fi 또는 핫스폿에 연결되어 있지 않습니다")
                            else -> txf("대기 중 · {0}:{1}", link.hosts.first(), link.port)
                        },
                        color = if (vm.remoteViewer != null) Accent else TextDim, fontSize = 12.sp, lineHeight = 16.sp,
                    )
                }
            }
            Divider()
            Choice(tx("코드 · 연결")) {
                Chip(tx("새 코드 만들기"), false) { vm.newRemoteCode() }
                if (vm.remoteViewer != null) Chip(tx("연결 끊기"), false) { vm.disconnectRemoteViewer() }
            }
        }
    }
    SmallNote(tx("뷰어 기기에서 RawEye → 설정 → RealConnect → '카메라 폰에 연결'을 누르면 같은 네트워크의 카메라가 목록에 뜹니다. 고른 뒤 위 4자리 코드를 넣으세요. 또는 뷰어 기기의 RawEye 카메라로 위 QR 코드를 비추고 '연결'을 누르면 바로 붙습니다."),
        Modifier.padding(top = 8.dp))
    Header(tx("이 기기를 뷰파인더로"))
    Group {
        Row(
            Modifier.fillMaxWidth().clickable { dev.procam.RemoteViewerActivity.open(ctx, null) }.padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("remoteViewerOpen"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(tx("카메라 폰에 연결"), color = Ink, fontSize = 15.sp)
                Text(tx("다른 폰의 RawEye 화면을 이 기기에서 보고 셔터·모드·줌·ISO·셔터 스피드·WB·초점 등을 조작합니다. 태블릿은 가로로도 쓸 수 있습니다."),
                    color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
            }
            Icon(Icons.Filled.ChevronRight, null, tint = TextDim)
        }
    }
    SmallNote(tx("보안: 로컬 네트워크(사설 주소)에서 오는 연결만 받고, 코드는 네트워크로 보내지 않고 확인만 합니다(틀리면 5번 뒤 1분 차단). 화면 영상과 조작 명령은 암호화하지 않으므로 카페·공항 같은 공용 Wi-Fi에서는 쓰지 말고, 집 Wi-Fi나 이 폰의 핫스폿에서 쓰세요. 연결된 동안에는 배터리와 발열이 늘어납니다."),
        Modifier.padding(top = 8.dp))
}

@Composable
private fun InfoPage(vm: CameraViewModel) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Header(tx("업데이트"))
    Group {
        Toggle(tx("새 버전 알림"), tx("GitHub의 RawEye 릴리스를 6시간마다 확인해, 새 버전이 있으면 설정 버튼에 빨간 점을 표시합니다. 앱이나 기기 정보는 보내지 않습니다."),
            UpdateCheck.enabled, true) { UpdateCheck.setEnabled(ctx, it) }
        Divider()
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                when {
                    UpdateCheck.available -> txf("지금 {0} · 새 버전 {1}", UpdateCheck.current, UpdateCheck.latest ?: "")
                    UpdateCheck.latest != null -> txf("지금 {0} · 최신 버전입니다", UpdateCheck.current)
                    else -> txf("지금 {0}", UpdateCheck.current)
                },
                color = Ink, fontSize = 14.sp, modifier = Modifier.weight(1f).testTag("updateStatus"),
            )
            if (UpdateCheck.available) { UpdateInstallKey(); Spacer(Modifier.width(6.dp)) }
            Text(tx("지금 확인"), color = Themes.p.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable(enabled = UpdateCheck.enabled) { UpdateCheck.check(ctx, force = true) }
                    .padding(horizontal = 12.dp, vertical = 6.dp))
        }
    }
    Header(dev.procam.FreeDroidWarn.t("Android 개발자 확인", "Android developer verification"))
    Group {
        Column(Modifier.fillMaxWidth().clickable { dev.procam.FreeDroidWarn.again(ctx) { warnColors() } }.padding(horizontal = 16.dp, vertical = 12.dp).testTag("warnAgain")) {
            Text(dev.procam.FreeDroidWarn.t("안내 다시 보기", "Show the notice again"), color = Ink, fontSize = 15.sp)
            Text(keepAll(dev.procam.FreeDroidWarn.creditText()), color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
    Header(tx("처음 설정"))
    Group { SetupAgainRow(vm) }
    Header(tx("초기화"))
    Group {
        ResetRow(tx("촬영 설정 초기화"), tx("사진·동영상·트윅·필터·노출 값(ISO·셔터·조리개·가상 조리개)을 처음 상태로. 프리셋과 앱 설정(테마·보조 기능·저장 위치)은 그대로."),
            tx("초기화"), "resetShooting", enabled = !vm.recording) { vm.resetShooting() }
        Divider()
        ResetRow(tx("프리셋 초기화"), tx("직접 만든 필터 프리셋을 지우고 녹화 프리셋을 기본(유튜브 · 릴스/숏츠/틱톡)으로 되돌립니다."),
            tx("초기화"), "resetPresets") { vm.resetPresets() }
        Divider()
        ResetRow(tx("모든 설정 초기화"), tx("RawEye를 처음 설치한 상태로 되돌리고 앱을 다시 시작합니다 (처음 설정 화면이 다시 나옵니다). 찍은 사진·동영상은 지워지지 않습니다."),
            tx("모두 초기화"), "resetAll", danger = true, enabled = !vm.recording) {
            vm.resetAll {
                ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.component?.let { c ->
                    ctx.startActivity(android.content.Intent.makeRestartActivityTask(c))
                }
                Runtime.getRuntime().exit(0)
            }
        }
    }
    Header(tx("기기 카메라 정보"))
    Group {
        // One fact per line: the " · "-joined dump wrapped mid-item ("RAW:" / "true") on narrow screens.
        Text(
            vm.deviceInfo().replace(" · ", "\n"), color = Ink.copy(alpha = 0.85f), fontSize = 12.sp, lineHeight = 17.sp,
            modifier = Modifier.padding(14.dp),
        )
    }
}

// ------------------------------------------------------------------ building blocks

/** A reset action that asks once, in place: the row opens a "정말?" line with 취소 / [action]. */
@Composable
private fun ResetRow(title: String, sub: String, action: String, tag: String, danger: Boolean = false, enabled: Boolean = true, onConfirm: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    val red = Color(0xFFD93025)
    Column(Modifier.fillMaxWidth().clickable(enabled = enabled) { asking = !asking }.testTag(tag).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(title, color = if (!enabled) TextDim else if (danger) red else Ink, fontSize = 15.sp)
        Text(keepAll(sub), color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
        if (asking) Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(keepAll(tx("되돌릴 수 없습니다. 진행할까요?")), color = Ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(tx("취소"), color = Ink, fontSize = 14.sp, modifier = Modifier.clip(RoundedCornerShape(50)).clickable { asking = false }
                .padding(horizontal = 14.dp, vertical = 8.dp))
            Text(action, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (danger) red else Accent)
                    .clickable { asking = false; onConfirm() }.testTag(tag + "Ok").padding(horizontal = 16.dp, vertical = 8.dp))
        }
    }
}

fun resLabel(w: Int, h: Int): String {
    val tag = when {
        w >= 7680 -> "8K"
        w >= 3840 -> "4K"
        w >= 2560 -> "QHD"
        w >= 1920 -> "FHD"
        w >= 1280 -> "HD"
        else -> "SD"
    }
    return "$tag ${w}×$h"
}

@Composable
private fun StoragePage(vm: CameraViewModel) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { vm.chooseSaveFolder(it) }
    val a = vm.assist
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.refreshStorage() }
    Header(tx("남은 공간"))
    Group {
        val free = vm.freeBytes
        val low = free in 0 until dev.procam.media.StorageInfo.LOW_BYTES
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(txf("휴대폰 저장 공간 {0} 남음", dev.procam.media.StorageInfo.sizeText(free)), color = if (low) Color(0xFFE57373) else Ink, fontSize = 15.sp)
            if (free >= 0) Text(
                keepAll(txf("지금 설정으로 사진 약 {0}장 · 동영상 약 {1}", "%,d".format(vm.photosLeft), dev.procam.media.StorageInfo.durationText(vm.videoSecondsLeft))),
                color = TextDim, fontSize = 12.sp, lineHeight = 16.sp,
            )
        }
    }
    SmallNote(tx("어림값입니다(사진 크기는 장면마다 다릅니다). 1GB보다 적으면 카메라를 열 때 알려 주고, 녹화 중 300MB 아래로 내려가면 녹화를 멈추고 저장합니다. 녹화 중 남은 시간이 30분보다 적으면 녹화 표시 옆에 보입니다."),
        Modifier.padding(top = 6.dp))
    Header(tx("갤러리 버튼"))
    Group {
        Choice(tx("누르면"), a.galleryTap.desc) {
            dev.procam.camera.GalleryTap.entries.forEach { g -> Chip(g.label + if (g == dev.procam.camera.GalleryTap.APP) tx(" (기본)") else "", a.galleryTap == g) { vm.updateAssist(a.copy(galleryTap = g)) } }
        }
        Divider()
        Choice(tx("사진 열기"), a.photoOpen.desc) {
            dev.procam.camera.PhotoOpen.entries.forEach { o -> Chip(o.label, a.photoOpen == o) { vm.updateAssist(a.copy(photoOpen = o)) } }
        }
    }
    SmallNote(tx("길게 누르면 마지막 사진을 다른 앱·클라우드로 보냅니다. RawEye 뷰어는 테마마다 모양이 다르고, 이 휴대폰에 RawEye가 저장한 사진(DCIM/RawEye)를 보여 줍니다."),
        Modifier.padding(top = 6.dp))
    Header(tx("저장할 곳"))
    Group {
        Choice(
            tx("저장 위치"),
            when {
                vm.saveFolderName == null -> tx("먼저 아래에서 폴더를 고르세요. 그 전에는 휴대폰(DCIM/RawEye)에만 저장됩니다.")
                vm.saveTarget == SaveTarget.PHONE -> tx("DCIM/RawEye에만 저장합니다 (갤러리에 바로 표시)")
                vm.saveTarget == SaveTarget.BOTH -> tx("DCIM/RawEye에 저장하고, 같은 파일을 선택한 폴더에도 복사합니다")
                else -> tx("선택한 폴더로 옮깁니다. 복사가 확인되면 휴대폰 사본은 지웁니다 (실패하면 휴대폰에 남김)")
            },
        ) {
            SaveTarget.entries.forEach { t -> Chip(t.label, vm.saveTarget == t, enabled = t == SaveTarget.PHONE || vm.saveFolderName != null) { vm.chooseSaveTarget(t) } }
        }
        Divider()
        Row(
            Modifier.fillMaxWidth().clickable { try { pick.launch(null) } catch (_: Throwable) { vm.toast(tx("폴더 선택 화면을 열 수 없습니다")) } }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(if (vm.saveFolderName == null) tx("폴더 선택") else tx("폴더 바꾸기"), color = Ink, fontSize = 15.sp)
                Text(vm.saveFolderName?.let { txf("현재: {0}", it) } ?: tx("USB 메모리, SD카드, 폴더를 제공하는 클라우드 앱"), color = TextDim, fontSize = 12.sp)
            }
            Icon(Icons.Filled.FolderOpen, null, tint = Ink)
        }
    }
    SmallNote(tx("시스템 폴더 선택 화면에 나오는 저장소라면 어디든 고를 수 있습니다: USB-C 메모리(OTG), SD카드, 그리고 폴더 선택을 지원하는 클라우드 앱. 사진(합성·RAW 포함), 동영상, QuickTake가 모두 복사되고 EXIF·위치 정보도 그대로입니다."),
        Modifier.padding(top = 8.dp))
    Header(tx("클라우드"))
    Group {
        Row(
            Modifier.fillMaxWidth().clickable(enabled = vm.lastUri != null) { vm.lastUri?.let { shareMedia(ctx, it) } }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(tx("방금 찍은 사진·영상 보내기"), color = if (vm.lastUri != null) Ink else TextDim, fontSize = 15.sp)
                Text(tx("Google Drive, OneDrive, Dropbox 등 '보내기'를 받는 앱에 바로 저장 · 촬영 화면에서 갤러리 버튼을 길게 눌러도 됩니다"),
                    color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
            }
            Icon(Icons.Filled.CloudUpload, null, tint = Ink)
        }
    }
    SmallNote(tx("자동 백업: RawEye는 DCIM/RawEye에 저장하므로 Google 포토(기기 폴더 백업), 삼성 클라우드·OneDrive 갤러리 동기화 같은 앱에서 이 폴더 백업을 켜면 찍는 대로 클라우드에 올라갑니다. Google Drive처럼 폴더 선택 화면에 나오지 않는 클라우드는 이 방법이나 '보내기'를 쓰세요."),
        Modifier.padding(top = 8.dp))
}

/** 설정 › '처음 설정 다시': opens the first-run setup again (nothing changes until something is picked). */
@Composable
private fun SetupAgainRow(vm: CameraViewModel) {
    Column(Modifier.fillMaxWidth().clickable { vm.showIntro(dev.procam.IntroKind.GUIDE) }.padding(horizontal = 16.dp, vertical = 12.dp).testTag("setupAgain")) {
        Text(tx("처음 설정 다시"), color = Ink, fontSize = 15.sp)
        Text(keepAll(tx("언어 · 테마 · 권한 · 사진 형식 · 동영상 화질 · 저장 위치 · 셔터음 · 리모컨 · 실험실을 차례로 다시 고릅니다. 고르지 않은 것은 그대로입니다.")),
            color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
    }
}

@Composable
private fun Header(t: String) = FrameHeader(t)

@Composable
private fun Group(content: @Composable () -> Unit) = FrameGroup(content)

@Composable
private fun Divider() = FrameDivider()

@Composable
private fun Choice(title: String, sub: String? = null, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(title, color = Ink, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 16.dp))
        if (sub != null) Text(keepAll(sub), color = TextDim, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp))
        Spacer(Modifier.height(6.dp))
        ChipRow(Modifier.padding(start = 2.dp)) { content() }
    }
}

@Composable
private fun Toggle(title: String, sub: String?, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = if (enabled) Ink else TextDim, fontSize = 15.sp)
            if (sub != null) Text(keepAll(sub), color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
        }
        Switch(
            checked = checked, onCheckedChange = onChange, enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = OnAccent, checkedTrackColor = Accent, checkedBorderColor = Accent,
                uncheckedThumbColor = TextDim, uncheckedTrackColor = Chip, uncheckedBorderColor = if (Themes.dark) Color.Transparent else TextDim,
            ),
        )
    }
}

@Composable
private fun ProcessingChoice(cur: Processing, note: String? = null, onPick: (Processing) -> Unit) {
    Choice(tx("처리 강도"), note ?: cur.desc) { Processing.entries.forEach { pr -> Chip(pr.label, cur == pr) { onPick(pr) } } }
}
