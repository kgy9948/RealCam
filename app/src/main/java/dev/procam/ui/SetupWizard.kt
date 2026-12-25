package dev.procam.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.procam.CameraViewModel
import dev.procam.L
import dev.procam.camera.KeyPreset
import dev.procam.camera.LabSettings
import dev.procam.camera.PhotoFormat
import dev.procam.camera.ShutterHold
import dev.procam.media.SaveTarget
import dev.procam.media.StorageInfo
import dev.procam.media.VideoRecorder
import dev.procam.tx
import dev.procam.txf
import kotlinx.coroutines.launch

/*
 * 처음 설정 (first-run setup): shown once on a fresh install (IntroKind.GUIDE), re-opened from 설정 › 디자인 › 시작 or
 * 설정 › 정보 › 처음 설정 다시. Every step only changes something when the user picks it, so skipping through leaves the
 * app's defaults as they are. 건너뛰기 closes it at any step; it counts as seen as soon as it is shown.
 */

private class SetupStep(val title: String, val tag: String, val body: @Composable () -> Unit)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SetupWizard(vm: CameraViewModel, bodyMax: Dp, sheetW: Dp) {
    LaunchedEffect(Unit) { vm.markIntroSeen() }
    val ctx = LocalContext.current
    val resumes = rememberResumeCount()
    val startAt = remember { vm.takeSetupResume() }
    var pageNow by remember { mutableIntStateOf(startAt) }
    val steps = listOf(
        SetupStep(tx("RawEye에 오신 걸 환영해요"), "welcome") { WelcomeStep(vm) { pageNow } },
        SetupStep(tx("테마 · 밝기"), "look") { LookStep(vm) },
        SetupStep(tx("권한"), "perm") { PermissionStep(vm, resumes) },
        SetupStep(tx("잠금 화면에서 바로 찍기"), "lock") { LockStep(vm) },
        SetupStep(tx("촬영 모드 구성"), "modes") { ModesStep(vm) },
        SetupStep(tx("사진 형식 · 셔터음"), "photo") { PhotoStep(vm) },
        SetupStep(tx("셔터 꾹 누르기"), "hold") { HoldStep(vm) },
        SetupStep(tx("동영상 화질"), "video") { VideoStep(vm) },
        SetupStep(tx("저장 위치"), "storage") { StorageStep(vm) },
        SetupStep(tx("리모컨 셔터 · 원격"), "remote") { RemoteStep(vm) },
        SetupStep(tx("렌즈 · 시작 애니메이션"), "lens") { LensStep(vm) },
        SetupStep(tx("실험실"), "labs") { LabsStep(vm) },
        SetupStep(tx("준비됐어요"), "done") { DoneStep(vm, ctx) },
    )
    val state = rememberPagerState(initialPage = startAt.coerceIn(0, steps.size - 1)) { steps.size }
    LaunchedEffect(state.currentPage) { pageNow = state.currentPage; if (steps[pageNow].tag == "lock") vm.lockQuestionSeen() }
    val scope = rememberCoroutineScope()
    Column(
        Modifier.padding(16.dp).widthIn(max = sheetW).fillMaxWidth().clip(RoundedCornerShape(CardRadius)).background(SheetBg)
            .border(1.dp, Hairline, RoundedCornerShape(CardRadius)).padding(vertical = 16.dp).testTag("setupWizard"),
    ) {
        HorizontalPager(state, Modifier.fillMaxWidth().height(bodyMax), verticalAlignment = Alignment.Top) { i ->
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).testTag("setup_" + steps[i].tag)) {
                Text("${i + 1} / ${steps.size}", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(steps[i].title, color = Ink, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))
                steps[i].body()
                Spacer(Modifier.height(8.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.Center) {
            repeat(steps.size) { i ->
                Box(Modifier.padding(3.dp).size(if (i == state.currentPage) 18.dp else 6.dp, 6.dp).clip(CircleShape)
                    .background(if (i == state.currentPage) Accent else Ink.copy(alpha = 0.2f)))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            val last = state.currentPage == steps.size - 1
            if (!last) SheetButton(tx("건너뛰기"), primary = false) { vm.dismissIntro() }
            Spacer(Modifier.weight(1f))
            if (state.currentPage > 0) SheetButton(tx("이전"), primary = false) { scope.launch { state.animateScrollToPage(state.currentPage - 1) } }
            Spacer(Modifier.width(4.dp))
            SheetButton(if (last) tx("시작하기") else tx("다음"), primary = true) {
                if (last) vm.dismissIntro() else scope.launch { state.animateScrollToPage(state.currentPage + 1) }
            }
        }
    }
}

// ------------------------------------------------------------------ steps

@Composable
private fun WelcomeStep(vm: CameraViewModel, page: () -> Int) {
    val ctx = LocalContext.current
    Bullets(
        tx("필요한 것만 차례로 골라 주세요. 어느 단계든 건너뛸 수 있고, 고르지 않은 것은 기본값 그대로예요"),
        tx("모두 나중에 설정에서 바꿀 수 있고, 이 안내는 설정 › 처음 설정 다시로 언제든 다시 열 수 있어요"),
        tx("화면을 탭하면 초점·밝기, 길게 누르면 AE/AF 잠금"),
        tx("두 번 탭하면 전면 ↔ 후면, 두 손가락으로 벌리면 확대"),
    )
    StepLabel("언어 · Language", tx("바꾸면 RawEye가 새 언어로 다시 시작하고 이 단계로 돌아옵니다."))
    var lang by remember { mutableIntStateOf(L.choice(ctx)) }
    ChipRow(Modifier.padding(start = 0.dp)) {
        listOf(L.FOLLOW to tx("휴대폰 설정"), L.KO to "한국어", L.EN to "English").forEach { (v, label) ->
            Box(Modifier.testTag("setupLang_$v")) {
                Chip(label, lang == v, enabled = !vm.recording) {
                    if (v != lang) {
                        lang = v
                        ctx.getSharedPreferences("procam", Context.MODE_PRIVATE).edit().putInt(L.PREF, v).commit()
                        // labels are read once per process: start over in the new language, back on this step
                        if (android.os.Build.FINGERPRINT != "robolectric") {
                            vm.rememberSetupPage(page())
                            ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.component?.let { c ->
                                ctx.startActivity(Intent.makeRestartActivityTask(c))
                            }
                            Runtime.getRuntime().exit(0)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LookStep(vm: CameraViewModel) {
    Note(txf("촬영 화면의 구성과 설정 화면이 테마마다 달라요. 설정 › 디자인에서 카메라 · 클래식 · 데스크톱 계열까지 {0}가지 중에서 언제든 바꿀 수 있어요.", Skin.entries.size))
    Spacer(Modifier.height(12.dp))
    listOf(
        Triple(Skin.STANDARD, tx("일반 · 스탠다드"), tx("RawEye 기본 구성 · 요약 알약 상단바 · 필요한 기능이 모두 화면에")),
        Triple(Skin.SIMPLE, tx("라이트 · RawEye 심플"), tx("야간 · 사진 · 동영상만 · 큰 셔터 · 가장 단순하고 가벼운 화면")),
        Triple(Skin.PRO, tx("프로 · RawEye PRO"), tx("노출 HUD · 미니 히스토그램 · 눈금 줌 · 항상 다크")),
    ).forEachIndexed { i, (skin, title, desc) ->
        if (i > 0) Spacer(Modifier.height(8.dp))
        ThemeCard(skin, title, desc, Themes.skin == skin) { vm.setSkin(skin) }
    }
    val camera = Themes.skin.darkOnly
    StepLabel(tx("라이트 / 다크"), if (camera) tx("이 테마는 항상 다크입니다.") else tx("'시스템 따라'는 휴대폰이 다크 모드면 다크, 아니면 라이트를 씁니다."))
    ChipRow { Shade.entries.forEach { sh -> Chip(sh.label, !camera && Themes.shade == sh, enabled = !camera) { vm.setShade(sh) } } }
}

@Composable
private fun PermissionStep(vm: CameraViewModel, resumes: Int) {
    val ctx = LocalContext.current
    val act = ctx as? Activity
    fun has(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
    var asked by remember { mutableIntStateOf(0) }
    var micBlocked by remember { mutableStateOf(false) }
    var locBlocked by remember { mutableStateOf(false) }
    val mic = remember(resumes, asked) { has(Manifest.permission.RECORD_AUDIO) }
    val loc = remember(resumes, asked) { vm.locationPermitted() }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        asked++
        micBlocked = !ok && act?.shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO) == false
    }
    val askLoc = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        asked++
        if (res.values.any { it }) vm.updatePhoto(vm.photo.copy(location = true))
        else locBlocked = act?.shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION) == false
    }
    Note(tx("RawEye는 아래 권한을 이 기기 안에서만 씁니다. 사진 · 영상은 휴대폰의 DCIM/RawEye(또는 고른 폴더)에만 저장되고 어디로도 보내지 않아요."))
    Spacer(Modifier.height(12.dp))
    PermCard(tx("카메라"), tx("사진과 동영상을 찍습니다. RawEye를 쓰려면 꼭 필요해요."), true, "permCamera", null) {}
    Spacer(Modifier.height(8.dp))
    PermCard(
        tx("마이크"),
        tx("동영상의 소리를 녹음합니다. 실험실의 '소리로 촬영'도 마이크로 듣습니다(녹음 · 저장하지 않음). 허용하지 않아도 사진은 찍을 수 있어요."),
        mic, "permMic", if (micBlocked) tx("설정에서 허용") else tx("허용"),
    ) { if (micBlocked) openAppDetails(ctx) else askMic.launch(Manifest.permission.RECORD_AUDIO) }
    Spacer(Modifier.height(8.dp))
    PermCard(
        tx("위치 (선택)"),
        tx("켜면 사진 · 동영상에 촬영 위치(GPS)를 기록합니다. 기본은 꺼짐이에요. 사진을 공유하면 위치도 함께 전달될 수 있어요."),
        loc, "permLocation", if (locBlocked) tx("설정에서 허용") else tx("허용"),
    ) { if (locBlocked) openAppDetails(ctx) else askLoc.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }
    Spacer(Modifier.height(4.dp))
    val p = vm.photo
    SetupSwitch(tx("사진 · 동영상에 위치 저장"), if (loc) tx("위치 권한 있음") else tx("켜면 위치 권한을 묻습니다"), p.location, "setupLocation") { on ->
        if (!on) vm.updatePhoto(p.copy(location = false))
        else if (vm.locationPermitted()) vm.updatePhoto(p.copy(location = true))
        else if (locBlocked) openAppDetails(ctx)
        else askLoc.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
}

@Composable
private fun LockStep(vm: CameraViewModel) {
    SetupSwitch(tx("잠금 화면에서 쓰기"), if (vm.lockCamera) tx("켜짐. 여는 방법은 설정 › 촬영 보조 › 잠금 화면에 있어요") else tx("꺼짐. 잠금 화면에서 열면 먼저 잠금을 풀어야 해요"),
        vm.lockCamera, "setupLock") { vm.updateLockCamera(it) }
    Spacer(Modifier.height(8.dp))
    LockFacts()
}

@Composable
private fun ModesStep(vm: CameraViewModel) {
    Note(tx("나중에 설정 맨 위 '촬영 모드 구성'에서 바꿀 수 있어요."))
    Spacer(Modifier.height(12.dp))
    StyleCard(tx("일반 모드"), tx("야간 · 사진 · 동영상 · 프로 · 프로 동영상. 휴대폰 기본 카메라처럼 셔터 위 모드 바를 탭하거나 좌우로 밀어서 바꿉니다."), !vm.expertModes) {
        vm.setExpertModes(false)
    }
    Spacer(Modifier.height(10.dp))
    StyleCard(tx("전문 모드"), if (vm.expertModesLocked) tx("RawEye 심플 테마에서는 쓸 수 없습니다. 다른 테마를 고르면 선택할 수 있어요.")
        else tx("스마트 · 일반 · 프로그램(P) · 조리개 수동(Av) · 셔터 스피드 수동(Tv) · 프로(M) + 야간 · 동영상. 미러리스 · DSLR 카메라처럼 모드 다이얼을 돌려 바꿉니다."),
        vm.expertModes, enabled = !vm.expertModesLocked) {
        vm.setExpertModes(true)
    }
}

@Composable
private fun PhotoStep(vm: CameraViewModel) {
    val p = vm.photo
    val rawOk = vm.lens?.raw == true
    Note(tx("사진을 어떤 파일로 저장할지 고릅니다. 화면비 · 화질 · 초고해상도는 설정 › 사진에서."))
    StepLabel(tx("사진 형식"), null)
    ChipRow {
        PhotoFormat.entries.forEach { f ->
            Box(Modifier.testTag("setupFormat_" + f.name)) {
                Chip(f.label + if (f == PhotoFormat.JPEG) tx(" (기본)") else "", p.format == f, enabled = !f.raw || rawOk) { vm.updatePhoto(p.copy(format = f)) }
            }
        }
    }
    Note(when (p.format) {
        PhotoFormat.JPEG -> tx("어디서나 열리는 JPEG. 필터 · 사진 꾸미기 · 촬영자 정보(EXIF)가 들어갑니다.")
        PhotoFormat.RAW_JPEG -> tx("보정용 DNG 원본과 JPEG를 함께 저장합니다. 파일이 크고, 필터 · 꾸미기는 JPEG에만 들어갑니다.")
        PhotoFormat.RAW -> tx("센서 그대로의 DNG만 저장합니다. 보정 앱에서 현상해야 하고, 필터 · 꾸미기는 들어가지 않습니다.")
    } + if (!rawOk) " " + tx("지금 렌즈는 RAW를 앱에 제공하지 않아 JPEG만 고를 수 있어요.") else "", dim = true)
    StepLabel(tx("셔터음"), null)
    val a = vm.assist
    val regional = remember { try { android.media.MediaActionSound.mustPlayShutterSound() } catch (_: Throwable) { false } }
    SetupSwitch(tx("셔터음 · 녹화음"),
        if (regional) tx("이 기기의 지역 설정은 셔터음을 권장합니다(국내 규격). 끄면 RawEye가 소리를 재생하지 않습니다.")
        else tx("끄면 촬영·녹화 시작/종료 소리를 내지 않습니다"),
        a.shutterSound, "setupShutterSound") { vm.updateAssist(a.copy(shutterSound = it)) }
    if (a.shutterSound) {
        SetupSwitch(tx("테마별 셔터음"), txf("지금 테마: {0} · {1}. 끄면 휴대폰 기본 셔터음.", Themes.skin.label, Themes.skin.tone.label),
            a.skinSound, "setupSkinSound") { vm.updateAssist(a.copy(skinSound = it)) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { Chip(tx("들어보기"), false) { vm.previewShutterTone() } }
    }
}

@Composable
private fun HoldStep(vm: CameraViewModel) {
    Note(tx("셔터를 길게 눌렀을 때 할 일이에요. 설정 › 촬영 보조에서 바꿀 수 있어요."))
    Spacer(Modifier.height(12.dp))
    listOf(ShutterHold.NONE, ShutterHold.QUICKTAKE, ShutterHold.BURST, ShutterHold.JOYSTICK, ShutterHold.HALF_PRESS).forEachIndexed { i, h ->
        if (i > 0) Spacer(Modifier.height(8.dp))
        StyleCard(if (h == ShutterHold.NONE) tx("끔 (기본)") else h.label, h.desc, vm.assist.shutterHold == h) {
            vm.updateAssist(vm.assist.copy(shutterHold = h))
        }
    }
}

@Composable
private fun VideoStep(vm: CameraViewModel) {
    val v = vm.video
    val vc = VideoChoice(vm)
    val cur = vc.cur
    Note(tx("동영상 모드의 기본 화질이에요. 코덱 · 비트레이트 · 10-bit HDR · 손떨림 보정 · 녹화 프리셋은 설정 › 동영상에서."))
    if (vc.modes.isEmpty()) { Note(tx("카메라가 열리면 고를 수 있어요."), dim = true); return }
    StepLabel(tx("해상도"), cur?.let { "${it.size.width}×${it.size.height}" })
    ChipRow { vc.resolutions.forEach { r -> Chip(r.label + if (vc.forced(r)) " ⚠" else "", r == vc.res) { pickVideo(vm, vc.modes, r, vc.aspect) } } }
    StepLabel(tx("비율"), null)
    ChipRow { VIDEO_ASPECTS.forEach { a -> Chip(a.label, a == vc.aspect, enabled = a in vc.aspects) { pickVideo(vm, vc.modes, vc.res, a) } } }
    StepLabel(tx("프레임"), tx("60fps는 움직임이 부드럽고, 30fps는 파일이 작고 어두운 곳에 강해요."))
    ChipRow {
        cur?.fps?.forEach { f ->
            val forced = f in cur.forcedFps
            val ok = forced || VideoRecorder.isSupported(v.codec.mime, cur.size.width, cur.size.height, f)
            Chip("${f}fps" + if (forced) " ⚠" else "", v.fps == f, enabled = ok) { vm.updateVideo(v.copy(fps = f)) }
        }
    }
}

@Composable
private fun StorageStep(vm: CameraViewModel) {
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { vm.chooseSaveFolder(it) }
    LaunchedEffect(Unit) { vm.refreshStorage() }
    val free = vm.freeBytes
    Note(tx("기본은 휴대폰의 DCIM/RawEye라 갤러리에 바로 보여요. USB 메모리 · SD카드 · 폴더를 제공하는 클라우드 앱에 복사하거나 옮길 수도 있어요."))
    if (free >= 0) Note(txf("휴대폰 저장 공간 {0} 남음", StorageInfo.sizeText(free)), dim = true)
    StepLabel(tx("저장 위치"), when {
        vm.saveFolderName == null -> tx("폴더를 고르기 전에는 휴대폰에만 저장됩니다.")
        vm.saveTarget == SaveTarget.PHONE -> tx("DCIM/RawEye에만 저장합니다 (갤러리에 바로 표시)")
        vm.saveTarget == SaveTarget.BOTH -> tx("DCIM/RawEye에 저장하고, 같은 파일을 선택한 폴더에도 복사합니다")
        else -> tx("선택한 폴더로 옮깁니다. 복사가 확인되면 휴대폰 사본은 지웁니다 (실패하면 휴대폰에 남김)")
    })
    ChipRow { SaveTarget.entries.forEach { t -> Chip(t.label, vm.saveTarget == t, enabled = t == SaveTarget.PHONE || vm.saveFolderName != null) { vm.chooseSaveTarget(t) } } }
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(vm.saveFolderName?.let { txf("현재: {0}", it) } ?: tx("고른 폴더 없음"), color = TextDim, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Chip(if (vm.saveFolderName == null) tx("폴더 선택") else tx("폴더 바꾸기"), false) {
            try { pick.launch(null) } catch (_: Throwable) { vm.toast(tx("폴더 선택 화면을 열 수 없습니다")) }
        }
    }
}

@Composable
private fun RemoteStep(vm: CameraViewModel) {
    val a = vm.assist
    SetupSwitch(tx("블루투스 리모컨 · 이어폰 버튼"),
        tx("블루투스 셔터 리모컨 · 셀카봉 · 이어폰의 재생/일시정지 버튼으로 촬영 · 녹화합니다. 반셔터(초점) 키는 초점 · 노출을 잠급니다. 켜 두면 RawEye가 앞에 있는 동안 음악 재생 버튼이 셔터가 됩니다."),
        a.remoteKeys, "setupRemoteKeys") { vm.updateAssist(a.copy(remoteKeys = it)) }
    StepLabel(tx("볼륨 키"), tx("볼륨 키를 보내는 리모컨도 이 설정을 따릅니다. 위 · 아래를 따로 정하려면 설정 › 촬영 보조."))
    ChipRow {
        KeyPreset.entries.forEach { k ->
            Chip(k.label + if (k == KeyPreset.ZOOM) tx(" (기본)") else "", a.volUp == k.up && a.volDown == k.down) { vm.updateAssist(a.copy(volUp = k.up, volDown = k.down)) }
        }
    }
    StepLabel("RealConnect", null)
    Note(tx("다른 휴대폰 · 태블릿의 RawEye를 이 카메라의 모니터와 리모컨으로 쓸 수 있어요 (같은 Wi-Fi · 핫스폿, 4자리 코드나 QR로 연결). 설정 › RealConnect에서 켭니다."))
}

@Composable
private fun LensStep(vm: CameraViewModel) {
    Note(tx("논리 카메라 안의 초광각 · 망원 센서를 따로 열어 렌즈 목록에서 직접 고를 수 있어요. 설정 › 실험실 › 제한 해제에서 바꿀 수 있어요."))
    Spacer(Modifier.height(12.dp))
    StyleCard(tx("켬"), tx("렌즈 목록에 센서가 하나씩 따로 나옵니다. 렌즈마다 수동 설정 범위가 넓어질 수 있지만, 렌즈를 바꿀 때 잠깐 끊깁니다."), vm.assist.usePhysicalLenses) {
        vm.updateAssist(vm.assist.copy(usePhysicalLenses = true))
    }
    Spacer(Modifier.height(10.dp))
    StyleCard(tx("끔"), tx("휴대폰이 알려 주는 카메라만 씁니다. 줌 버튼으로 렌즈가 매끄럽게 바뀝니다."), !vm.assist.usePhysicalLenses) {
        vm.updateAssist(vm.assist.copy(usePhysicalLenses = false))
    }
    Spacer(Modifier.height(10.dp))
    SetupSwitch(tx("시작 애니메이션"), tx("앱을 켤 때 테마마다 다른 시작 애니메이션이 나와요. 탭하면 건너뜁니다."), vm.launchAnimation, "setupLaunchAnim") { vm.updateLaunchAnimation(it) }
}

@Composable
private fun LabsStep(vm: CameraViewModel) {
    val l = vm.lab
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0x33FFB300))
            .border(1.dp, Color(0x99FFB300), RoundedCornerShape(10.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("⚠", color = Color(0xFFFFB300), fontSize = 18.sp, modifier = Modifier.padding(end = 10.dp))
        Text(keepAll(tx("실험 기능은 불안정하거나 예고 없이 바뀌거나 빠질 수 있습니다. 문제가 생기면 끄세요.")), color = Ink, fontSize = 13.sp, lineHeight = 18.sp)
    }
    Spacer(Modifier.height(6.dp))
    Note(tx("모두 처음에는 꺼져 있어요. 그대로 두고 넘어가도 됩니다."), dim = true)
    SetupSwitch("🧪 " + tx("흔들림이 멈추면 촬영"), tx("셔터를 누르면 휴대폰이 멈추기를 기다렸다가(최대 3초) 찍습니다."), l.steadyShot, "setupLabSteady") { vm.updateLab(vm.lab.copy(steadyShot = it)) }
    SetupSwitch("🧪 " + tx("소리로 촬영"), tx("사진 모드에서 박수 · 큰 소리로 셔터를 누릅니다(마이크 사용, 녹음하지 않음)."), l.soundShutter, "setupLabSound") { vm.updateLab(vm.lab.copy(soundShutter = it)) }
    SetupSwitch("🧪 " + tx("인터벌 중 화면 어둡게"), tx("인터벌 촬영 중 5초간 손대지 않으면 화면을 어둡게 합니다."), l.intervalDim, "setupLabDim") { vm.updateLab(vm.lab.copy(intervalDim = it)) }
    SetupSwitch("🧪 " + tx("뷰파인더 최대 밝기"), tx("RawEye 창만 최대 밝기로(휴대폰 밝기 설정은 그대로). 배터리 · 발열이 늘어요."), l.maxBright, "setupLabBright") { vm.updateLab(vm.lab.copy(maxBright = it)) }
    SetupSwitch("🧪 " + tx("녹화 중 성능 유지 · 발열 예보"), tx("긴 녹화에서 열 때문에 갑자기 느려지는 일을 줄이고, 성능 제한이 예상되면 알려 줍니다."), l.perfHold, "setupLabPerf") { vm.updateLab(vm.lab.copy(perfHold = it)) }
    StepLabel(tx("시스템 튜닝"), tx("휴대폰의 시스템 설정을 잠시 바꾸는 실험입니다. 켜면 먼저 경고가 열리고, 무엇을 바꾸는지 · 되돌리는 법 · 필요한 권한을 확인한 뒤에 켜집니다."))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Chip.copy(alpha = 0.5f))) {
        SysAnimLabToggle(vm)
        SysDndLabToggle(vm)
    }
    Spacer(Modifier.height(8.dp))
    Note(tx("필름 카메라 체험 · 모드 강제 사용 · 제한 해제 같은 나머지 실험과 '모두 되돌리기'는 설정 › 실험실에 있어요."), dim = true)
}

@Composable
private fun DoneStep(vm: CameraViewModel, ctx: Context) {
    val on = tx("켬")
    val off = tx("끔")
    val a = vm.assist
    val lang = when (L.choice(ctx)) { L.KO -> "한국어"; L.EN -> "English"; else -> tx("휴대폰 설정") }
    val skin = Themes.skin
    val keys = KeyPreset.entries.firstOrNull { a.volUp == it.up && a.volDown == it.down }?.label ?: tx("직접 지정")
    val l = vm.lab
    val labsOn = listOf(l.steadyShot, l.soundShutter, l.intervalDim, l.maxBright, l.perfHold, l.sysAnim, l.sysDnd, l.frameZoom,
        l.forceSnap, l.forceSlr, l.filmRoll, l.filmWind, l.develop, l.labPresets).count { it }
    val v = vm.video
    val rows = listOf(
        tx("언어") to lang,
        tx("테마") to skin.label + " · " + (if (skin.darkOnly) tx("항상 다크") else Themes.shade.label),
        tx("잠금 화면에서 쓰기") to if (vm.lockCamera) on else off,
        tx("촬영 모드") to if (vm.expertModes) tx("전문 모드") else tx("일반 모드"),
        tx("사진 형식") to vm.photo.format.label,
        tx("위치 저장") to if (vm.photo.location) on else off,
        tx("셔터음") to if (a.shutterSound) on else off,
        tx("셔터 꾹 누르기") to if (a.shutterHold == ShutterHold.NONE) off else a.shutterHold.label,
        tx("동영상") to "${v.width}×${v.height} · ${v.fps}fps",
        tx("저장 위치") to vm.saveTarget.label,
        tx("리모컨 · 볼륨 키") to (if (a.remoteKeys) on else off) + " · " + keys,
        tx("실험실") to if (labsOn == 0 || l == LabSettings(rollSize = l.rollSize)) tx("모두 꺼짐") else txf("{0}개 켜짐", labsOn),
    )
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Chip).padding(horizontal = 14.dp, vertical = 8.dp).testTag("setupSummary")) {
        rows.forEach { (k, value) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(k, color = TextDim, fontSize = 13.sp, modifier = Modifier.weight(0.42f))
                Text(value, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(0.58f))
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Note(tx("모두 설정에서 언제든 바꿀 수 있어요. 이 안내는 설정 › 디자인 › 시작 또는 설정 › 정보의 '처음 설정 다시'로 다시 열 수 있어요."))
}

// ------------------------------------------------------------------ small parts

@Composable
private fun Note(text: String, dim: Boolean = false) {
    Text(keepAll(text), color = if (dim) TextDim else Ink.copy(alpha = 0.85f), fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(vertical = 2.dp))
}

@Composable
private fun StepLabel(title: String, sub: String?) {
    Spacer(Modifier.height(14.dp))
    Text(title, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    if (sub != null) Text(keepAll(sub), color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun SetupSwitch(title: String, desc: String, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onChange(!checked) }.padding(vertical = 8.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = Ink, fontSize = 15.sp)
            Text(keepAll(desc), color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
        }
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Accent, checkedThumbColor = OnAccent, uncheckedTrackColor = Chip))
    }
}

/** One permission: what it is for, whether it is given, and a key to ask for it (none for the camera, asked before). */
@Composable
private fun PermCard(title: String, why: String, granted: Boolean, tag: String, action: String?, onAsk: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Chip).padding(14.dp).testTag(tag)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (granted) Text("✓ " + tx("허용됨"), color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            else if (action != null) Chip(action, true) { onAsk() }
        }
        Spacer(Modifier.height(3.dp))
        Text(keepAll(why), color = TextDim, fontSize = 12.sp, lineHeight = 17.sp)
    }
}

/** Counts the activity's resumes: permissions are given on other screens, so look again when RealCam comes back. */
@Composable
private fun rememberResumeCount(): Int {
    var n by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) n++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return n
}

private fun openAppDetails(ctx: Context) {
    val i = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", ctx.packageName, null))
    try { ctx.startActivity(i) } catch (_: Throwable) {}
}
