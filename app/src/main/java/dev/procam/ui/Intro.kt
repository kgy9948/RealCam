package dev.procam.ui


import dev.procam.tx
import dev.procam.txf
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.procam.CameraViewModel
import dev.procam.IntroKind
import dev.procam.camera.CaptureMode
import dev.procam.camera.ShutterHold
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

// ------------------------------------------------------------------ release notes

data class ReleaseNote(val version: String, val date: String, val items: List<String>)

/** Newest first. The first entry is what the update sheet shows. */
val RELEASE_NOTES = listOf(
    ReleaseNote(
        "1.2.0", "2026-12-18",
        listOf(
            tx("실험실 › 시스템 튜닝 (모두 기본 꺼짐, 켤 때 경고 · 원래 값 백업): 화면 전환 애니메이션 끄기 · 녹화 중 방해 금지"),
            tx("실험실 새 기능: 뷰파인더 최대 밝기 · 녹화 중 성능 유지 · 발열 예보"),
            tx("실험실 › 모두 되돌리기: RealCam이 바꾼 시스템 값을 한 번에 원래대로"),
        ),
    ),
    ReleaseNote(
        "1.1.0", "2026-12-18",
        listOf(
            tx("화면비 가이드(촬영 보조): 2.39:1 · 1.85:1 · 16:9 · 1:1 · 4:5 · 9:16 틀을 화면에 그립니다"),
            tx("블루투스 셔터 리모컨 · 이어폰 버튼으로 촬영 · 녹화, 반셔터 키로 초점 잠금"),
            tx("남은 저장 공간(설정 › 저장): 사진 몇 장 · 동영상 몇 분 남았는지, 공간이 모자라면 녹화를 안전하게 멈춥니다"),
            tx("발열 경고: 휴대폰이 뜨거우면 알려 주고, 위험 단계에서는 녹화를 멈추고 저장합니다"),
            tx("촬영자 · 저작권 정보를 JPEG의 EXIF에 넣을 수 있습니다(설정 › 사진)"),
            tx("실험실 새 기능 (모두 기본 꺼짐): 흔들림이 멈추면 촬영 · 소리로 촬영 · 인터벌 중 화면 어둡게"),
        ),
    ),
    ReleaseNote(
        "1.0.6", "2026-12-11",
        listOf(
            tx("앱 아이콘을 NAMU.LABS 통합 아이콘(Now 시리즈와 같은 디자인)으로 바꿨습니다"),
        ),
    ),
    ReleaseNote(
        "1.0.5", "2026-12-09",
        listOf(
            tx("모드 다이얼을 빠르게 돌려 야간 · 스마트 모드를 지나칠 때 앱이 꺼지던 문제를 고쳤습니다 (제조사 AI 처리 세션)"),
            tx("RealConnect: 두 기기의 RealCam 버전이 다르면 어느 기기를 업데이트해야 하는지 알려 줍니다"),
            tx("RealConnect 뷰어 설정에 [실험실] · [정보 · 업데이트] 탭: 포커스 피킹 · 지브라 · 히스토그램 · 격자 · 좌우 반전 · 두 손가락 줌 · 끊김 진동 · 원격 인터벌 촬영 (모두 기본 꺼짐)"),
        ),
    ),
    ReleaseNote(
        "1.0.4", "2026-12-09",
        listOf(
            tx("실험실 탭(설정 › 디자인 다음): 모든 기능은 처음에 꺼져 있고, 프리셋으로 한 번에 켜고 끌 수 있습니다"),
            tx("스냅샷 · SLR 모드 강제 사용: 지원하지 않는 테마에서도 켤 수 있습니다 (클래식 테마는 SLR, 카메라 테마는 스냅샷 불가)"),
            tx("필름 카메라 체험(클래식 테마): 컷 수 제한 · 필름 감기 · 다 찍으면 다이얼 되감기나 밀어서 필름 교체 · 현상 기다리기"),
            tx("실험실 필터 5종, 엑스퍼트 화각 프레임 줌 · 렌즈 제한 해제는 실험실로 옮겼습니다"),
            tx("새 테마: 미라지 클래식 · 아틀리에 (Claude Edition)"),
            tx("'기본' 탭이 있는 설정 화면에도 새 버전 안내가 나오고, SLR · 스냅샷 정보 화면의 ISO가 더 이상 잘리지 않습니다"),
        ),
    ),
    ReleaseNote(
        "1.0.3", "2026-12-09",
        listOf(
            tx("엑스퍼트 테마의 디지털 줌: 35 · 50mm처럼 렌즈를 잘라 쓰는 줌은 화면을 넓은 화각 그대로 두고 흰 화각 프레임선(바깥은 어둡게, 모서리에 mm)으로 찍힐 범위를 보여 줍니다. 사진은 그 화각으로 찍히고, 망원 렌즈가 맡는 75mm는 그대로 확대됩니다"),
            tx("RealCam PRO 테마에서도 SLR 모드를 쓸 수 있습니다 (전문 모드)"),
            tx("RealCam 심플 테마에서는 전문 모드를 고를 수 없습니다. 다른 테마로 바꾸면 고른 구성이 그대로 돌아옵니다"),
            tx("화각 키가 정확한 초점 거리로 갑니다 (50을 누르면 51mm가 되던 문제 수정)"),
        ),
    ),
    ReleaseNote(
        "1.0.2", "2026-12-08",
        listOf(
            tx("업데이트 설치 버튼: 새 버전 안내의 [설치]를 누르면 앱 안에서 APK를 받아 확인(RealCam · 같은 서명)한 뒤 Android 설치 화면을 엽니다. 처음 한 번은 '이 출처 허용'을 켜야 합니다"),
        ),
    ),
    ReleaseNote(
        "1.0.1", "2026-12-08",
        listOf(
            tx("새 버전 알림: GitHub에 새 RealCam이 나오면 설정 버튼에 빨간 점, 설정 맨 위에 업데이트 안내가 뜹니다 (설정 › 정보에서 끄기, 기기 정보는 보내지 않음)"),
        ),
    ),
    ReleaseNote(
        "1.0.0", "2026-12-08",
        listOf(
            tx("버전 표기를 1.0.0부터 새로 시작합니다. 설정과 프리셋은 그대로 이어집니다"),
            tx("AE/AF 잠금 버튼: 뷰파인더 왼쪽 버튼으로 초점·노출을 마지막에 누른 곳(처음엔 가운데)에 고정 / 해제 (설정 › 보조에서 끄기)"),
            tx("RealCam 뷰어: 사진이 흐릿하고 깨져 보이던 문제 수정 (작은 미리보기 대신 화면 크기에 맞춘 원본으로 표시)"),
            tx("화면 회전 끊김 수정: 폰 방향을 더 빨리 알아채고, 버튼·패널이 머뭇거리거나 자리가 튀지 않고 이전 모습과 새 모습이 겹쳐지며 한 번에 쭉 돌아갑니다. 다 돈 뒤에 화면 전체가 따라 돕니다 (설정 › 디자인 › 창도 함께 회전으로 끌 수 있음)"),
            tx("자동 종료: 3분 / 5분(기본) / 10분 동안 조작이 없으면 RealCam을 닫습니다. 동영상 녹화·인터벌·타이머·저장 중이나 RealConnect 뷰어 연결 중에는 닫지 않습니다 (설정 › 촬영 보조, 꺼짐 가능)"),
            tx("권한을 두 번 거절한 뒤 '권한 허용'을 눌러도 아무 반응이 없던 문제: 이제 앱 설정 화면으로 안내합니다"),
            tx("English UI: 설정 › 디자인 › 언어에서 휴대폰 설정 / 한국어 / English (휴대폰이 한국어가 아니면 처음부터 English)"),
            tx("SLR 모드(카메라 테마 · 전문 모드)와 스냅샷 모드(클래식 테마): 화면에는 촬영 정보만, 셔터를 꾹 누르는 동안만 실시간 화면, 떼면 촬영 · 누른 채 옆으로 밀면 취소. SLR은 P · Av · Tv · M, 스냅샷은 자동 + EV · 플래시. 줌 · 렌즈 선택 가능, 처음 켜면 조작법 안내"),
            tx("테마마다 다른 야간 모드 버튼과 밝기 · 그림자 슬라이더: 모양 · 자리(아래 · 옆 · 위) · 슬라이더 그림(눈금자 · LCD 칸 · LED · 썸휠 · 유리 캡슐 …)이 테마마다 다릅니다"),
            tx("원형 모드 다이얼(파인드 · 프리즘 · 메탈)에서 모드가 10개일 때 글자가 겹치던 문제 수정"),
            tx("테마 26종: 카메라 화면의 색·배치·버튼·줌·모드 선택·빠른 설정·셔터음·설정 화면이 테마마다 통째로 바뀝니다 (설정 › 디자인, 목록 / 격자 보기)"),
            tx("RealCam UI: 스탠다드 · RealCam 심플(라이트) · RealCam PRO"),
            tx("모바일 UI: 은하수 · 은하수 클래식 · 바나나 · 바나나 클래식 · 모던. 라이트 / 다크 / 휴대폰 설정 따라"),
            tx("카메라 UI(항상 다크): 미라지 · 버딕트 · 엑스퍼트(레인지파인더, 빨간 점·▶●◀ 노출계·FAV 메뉴) · 엑스퍼트 라이트(하이브리드 미러리스, Q.MENU 띠) · 미디엄 · 스냅 · 옐로 · 패널"),
            tx("클래식 UI: 실루엣 · 파인드 · 세라믹 · 프리즘 · 메탈 · 하프 · 인스턴트(요즘 즉석 카메라). 데스크톱 UI: 타일 · 터미널 · 글래스(리퀴드 글래스)"),
            tx("테마마다 다른 모드 다이얼: 휠 · 윗면 다이얼(돌려서) · 눈금(눌러서) · 드럼 · 유리 렌즈, 한 칸씩 걸리는 다이얼도 있습니다"),
            tx("화면 방향: 자동 회전 · 세로 고정 · 가로 고정 · 테마를 따라감(테마마다 세로/가로 지정) (설정 › 디자인)"),
            tx("테마마다 다른 설정 화면 (탭 · 아이콘 레일 · 글자 탭 · LCD 메뉴 · 설명서 …). 설정 맨 위 버튼으로 RealCam 일반 설정 화면으로 볼 수도 있습니다"),
            tx("처음 설치 때 설정 안내: 테마(일반 · 라이트 · 프로) · 촬영 모드 구성 · 셔터 꾹 누르기 · 물리 렌즈 직접 사용. 휴대폰을 가로로 들어도 맞춰 돌아갑니다"),
            tx("셔터 조이스틱: 화면 아래쪽으로도 짧게 밀면 끝까지 민 것으로 처리, 가로로 들면 방향도 맞춰집니다. 튀거나 제자리로 돌아오지 않던 문제 수정"),
            tx("숨겨진 카메라 ID 탐색은 기본으로 꺼짐 (설정 › 렌즈 · 제한 해제에서 켤 수 있음)"),
            tx("테마마다 다른 시작 애니메이션 (처음 설치했을 때는 렌즈 인트로)"),
            tx("RealConnect(옛 원격 뷰파인더): 다른 휴대폰·태블릿의 RealCam으로 이 카메라 화면을 보고 셔터·녹화·모드·줌·ISO·셔터 스피드·WB·초점·비율·해상도·필터를 조작 (같은 Wi-Fi·핫스폿 안에서만, 4자리 코드 또는 QR로 연결, 설정 › RealConnect)"),
            tx("RealConnect DISP 버튼: 라이브 → 라이브 + 정보 → 촬영 정보(화면 없이 미러리스·DSLR 뒷면 LCD처럼 셔터·조리개·EV·ISO·WB·초점만, 눌러서 바로 조절) → 최근 사진 → 설정. 테마마다 모양이 다릅니다"),
            tx("RealConnect로만 쓸 때의 설정: 촬영 모드로 전환 · 연결된 기기(속도·연결 시간·다시 연결) · 화질(비트레이트)·프레임 · 촬영한 사진 이 기기에 저장(미리보기/원본) · 촬영 후 미리보기 · 데이터 절약 · 자동 다시 연결 · 화면 켜두기 · 테마. '앱을 열면 RealConnect로 시작'을 켜면 바로 뷰어로 열립니다"),
            tx("사진 꾸미기: 일반 · 워터마크(일반 정보 / 커스텀 문구, 한 줄·모서리 배지·날짜 스탬프·서명·반복 5종) · 스트랩(사진 아래 촬영 정보 띠, 화이트·블랙·필름 데이터·미니멀·사진 색 5종) · 프레임(액자처럼, 갤러리 매트·블랙·블러 배경·나무 액자·인스턴트 인화 5종). 설정 › 사진 또는 빠른 설정의 '꾸미기'"),
            tx("셔터 길게 누르기 선택: 없음(기본) · 동영상(QuickTake) · 연속 촬영 · 조이스틱(위아래 줌, 좌우 노출) · 반셔터. 셔터를 좌·우·위로 밀 때 동작도 각각 지정, 기본은 꺼져 있어 셔터가 움직이지 않습니다 (설정 › 촬영 보조)"),
            tx("렌즈 선택을 쉽게: 줌 버튼 끝의 렌즈 버튼으로 초점거리(mm)·렌즈를 한 화면에서 고릅니다"),
            tx("전문 모드의 프로 동영상에서 P · Av · Tv · M 노출 모드 선택 (Av는 조리개를 바꿀 수 있는 렌즈에서)"),
            tx("초기화: 촬영 설정 · 프리셋 · 모든 설정 (설정 › 정보 · 초기화)"),
            tx("전문 모드 6가지: 스마트 촬영 · 일반 촬영 · 프로그램(P) · 조리개 수동(Av) · 셔터 스피드 수동(Tv) · 프로(M). 미러리스 · DSLR처럼 모드 다이얼로 바꿉니다"),
            tx("일반 모드(야간·사진·동영상·프로·프로 동영상)와 전문 모드는 설정 맨 위 '촬영 모드 구성'에서 선택"),
            tx("가상 조리개(f/1.4~f/16): 조리개가 고정인 폰에서도 피사체를 분리해 배경 흐림을 조절. 전문 모드의 Av · M에서만 (기기 안에서 처리, Google Play 서비스 필요)"),
            tx("녹화 프리셋: 유튜브 · 릴스/숏츠/틱톡 기본 제공, 직접 저장하고 코드로 공유"),
            tx("볼륨 키 단축키: 줌 · 촬영 · 모드 변경 · 노출 보정 · 전/후면 · 플래시를 위·아래 키에 따로 지정"),
            tx("프로 · 전문 모드에서 플래시 밝기 조절 (Android 15 이상에서 기기가 지원하는 경우)"),
            tx("P·Av·Tv와 프로 모드의 ISO/셔터 AUTO가 장면 밝기를 계속 따라갑니다"),
            tx("동영상: 해상도 · 비율 · 프레임을 따로 고릅니다"),
            tx("렌즈·비율 전환 때 화면이 튀지 않게, 화면 회전 애니메이션도 더 자연스럽게"),
        ),
    ),
)

// ------------------------------------------------------------------ launch animation

private const val BLADES = 7
private const val FIRST_MS = 3300
private const val REGULAR_MS = 950

/**
 * Launch animation built on a lens aperture (tap to skip).
 * - [firstRun] (fresh install, about 3.3 s): a lens appears in the dark, its focus ring turns and the R mark inside comes
 *   into focus, the name and "찍힌 그대로" fade in, the shutter fires (iris snaps shut + flash), then the aperture opens
 *   across the whole screen onto the live camera.
 * - Every later start (about 1 s): the skin's own animation (STANDARD: the closed aperture turns and opens; others in SkinSplash.kt).
 */
@Composable
fun LaunchSplash(firstRun: Boolean = false, onDone: () -> Unit) {
    val done by rememberUpdatedState(onDone)
    val skin = remember { Themes.skin }
    val pal = Themes.p
    val total = if (firstRun) FIRST_MS else if (skin == Skin.STANDARD) REGULAR_MS else skinSplashMs(skin)
    val t = remember { Animatable(0f) }
    // Held sideways: the animation is laid out for the way the phone is held (the activity itself stays portrait).
    // The orientation sensor answers within a few frames; the frame is fixed for the rest of the animation.
    var heldAt by remember { mutableStateOf<Int?>(null) }
    var frameRot by remember { mutableStateOf(0) }
    rememberMotion { heldAt = it }
    LaunchedEffect(Unit) {
        val start = withFrameMillis { it }
        while (heldAt == null && withFrameMillis { it } - start < 140) Unit
        frameRot = frameRotation(heldAt ?: 0)
        t.animateTo(1f, tween(total, easing = LinearEasing))
        done()
    }
    val measurer = rememberTextMeasurer()
    val brand = remember { Brush.verticalGradient(listOf(Color(0xFFFFD36B), Color(0xFFFF7A00), Color(0xFFE5243B))) }
    val mark = remember(measurer) { measurer.measure("R", TextStyle(fontSize = 96.sp, fontWeight = FontWeight.Black)) }
    val word = remember(measurer) { "RealCam".map { measurer.measure(it.toString(), TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)) } }
    val tagline = remember(measurer) { measurer.measure(tx("찍힌 그대로"), TextStyle(fontSize = 14.sp, color = Color(0xFFB9B9C0), letterSpacing = 3.sp)) }
    val scale = remember(measurer) {
        listOf("∞", "10", "5", "3", "2", "1.5", "1m").map { measurer.measure(it, TextStyle(fontSize = 11.sp, color = Color(0xFFD8D8DE), fontWeight = FontWeight.Medium)) }
    }

    Box(Modifier.fillMaxSize().testTag("launchSplash").pointerInput(Unit) { detectTapGestures { done() } }) {
        Canvas(Modifier.fillMaxSize().rotateLayout(frameRot)) {
            val ms = t.value * total
            fun seg(a: Float, b: Float) = ((ms - a) / (b - a)).coerceIn(0f, 1f)
            val c = Offset(size.width / 2f, size.height / 2f)
            val openR = hypot(size.width, size.height) / 2f / cos(PI.toFloat() / BLADES) + 8.dp.toPx()

            if (!firstRun && skin != Skin.STANDARD) {
                skinSplash(skin, pal, ms, measurer)
                return@Canvas
            }
            if (!firstRun) {
                // Closed aperture with a warm glint, then it turns and opens onto the camera.
                val o = easeInOut(seg(170f, 880f))
                aperture(c, openR * o, turn = 0.35f + 0.9f * o, rim = Color(0xFFFFC94D).copy(alpha = 0.9f * (1f - o)))
                val glint = 1f - seg(120f, 380f)
                if (glint > 0f) drawCircle(
                    Brush.radialGradient(listOf(Color(0xCCFFC94D), Color.Transparent), c, 26.dp.toPx()), 26.dp.toPx(), c, alpha = glint,
                )
                return@Canvas
            }

            // ---- first run
            val reveal = seg(2480f, 3250f)
            if (reveal > 0f) {
                val o = easeInOut(reveal)
                aperture(c, openR * o, turn = 0.2f + 1.1f * o, rim = Color(0xFFFFC94D).copy(alpha = 0.8f * (1f - o)))
                return@Canvas
            }
            drawRect(Color.Black)
            val lc = Offset(c.x, c.y - 40.dp.toPx())
            val lensR = minOf(size.width, size.height) * 0.27f
            val appear = easeOut(seg(0f, 800f))
            val focusT = easeInOut(seg(650f, 1700f))
            withTransform({ scale(0.86f + 0.14f * appear, 0.86f + 0.14f * appear, lc) }) {
                val a = appear
                // barrel + knurled focus ring (turns while focusing)
                drawCircle(Color(0xFF111215), lensR * 1.3f, lc, alpha = a)
                drawCircle(
                    Brush.sweepGradient(listOf(Color(0xFF3A3C42), Color(0xFF1B1C20), Color(0xFF4A4C53), Color(0xFF1B1C20), Color(0xFF3A3C42)), lc),
                    lensR * 1.16f, lc, alpha = a, style = Stroke(lensR * 0.13f),
                )
                val knurl = focusT * 1.6f
                for (k in 0 until 90) {
                    val ang = knurl + 2f * PI.toFloat() * k / 90
                    val dir = Offset(cos(ang), sin(ang))
                    drawLine(Color.White.copy(alpha = 0.10f * a), lc + dir * (lensR * 1.1f), lc + dir * (lensR * 1.22f), 1.dp.toPx())
                }
                // distance scale turning towards ∞ under the index mark
                val idx = -PI.toFloat() / 2f
                scale.forEachIndexed { i, l ->
                    val ang = idx + (i * 0.32f) + (1f - focusT) * 1.9f
                    val p = lc + Offset(cos(ang), sin(ang)) * (lensR * 1.43f)
                    val near = (1f - abs(((ang - idx + PI.toFloat()) % (2 * PI.toFloat())) - PI.toFloat()) / 1.2f).coerceIn(0.25f, 1f)
                    drawText(l, topLeft = Offset(p.x - l.size.width / 2f, p.y - l.size.height / 2f), alpha = a * near)
                }
                drawPath(Path().apply {
                    val top = lc.y - lensR * 1.56f
                    moveTo(lc.x, top + 7.dp.toPx()); lineTo(lc.x - 5.dp.toPx(), top); lineTo(lc.x + 5.dp.toPx(), top); close()
                }, Color(0xFFFFC94D), alpha = a)
                // glass: deep coated element with rings
                drawCircle(Brush.radialGradient(listOf(Color(0xFF1C2B4D), Color(0xFF0B1020), Color(0xFF040507)), lc, lensR), lensR, lc, alpha = a)
                drawCircle(Color.White.copy(alpha = 0.07f * a), lensR * 0.74f, lc, style = Stroke(1.dp.toPx()))
                drawCircle(Color.White.copy(alpha = 0.05f * a), lensR * 0.46f, lc, style = Stroke(1.dp.toPx()))
                val spin = ms / 1000f * 0.6f
                val arcBox = androidx.compose.ui.geometry.Size(lensR * 1.6f, lensR * 1.6f)
                val arcTl = lc - Offset(lensR * 0.8f, lensR * 0.8f)
                drawArc(Color(0xFFA64DFF), 200f + spin * 57f, 46f, false, arcTl, arcBox, alpha = 0.55f * a, style = Stroke(lensR * 0.05f, cap = StrokeCap.Round))
                drawArc(Color(0xFF3FE0A0), 20f + spin * 57f, 30f, false, arcTl, arcBox, alpha = 0.4f * a, style = Stroke(lensR * 0.035f, cap = StrokeCap.Round))
                // the R mark focusing inside the glass (blurred copies converge)
                val markScale = lensR * 1.05f / mark.size.height
                val focus = focusT
                val markA = seg(350f, 900f) * a
                withTransform({ scale(markScale, markScale, lc) }) {
                    val tl = Offset(lc.x - mark.size.width / 2f, lc.y - mark.size.height / 2f)
                    val blur = (1f - focus) * 9.dp.toPx() / markScale
                    if (blur > 0.5f) for (k in 0 until 8) {
                        val ang = 2f * PI.toFloat() * k / 8
                        drawText(mark, brand, tl + Offset(cos(ang), sin(ang)) * blur, alpha = markA * 0.16f)
                    }
                    drawText(mark, brand, tl, alpha = markA * (0.25f + 0.75f * focus))
                }
                // specular highlight sweeping across the glass
                val sw = seg(500f, 2000f)
                val hp = lc + Offset(-0.55f + 1.1f * sw, -0.5f + 0.6f * sw) * lensR
                drawCircle(Brush.radialGradient(listOf(Color(0x55FFFFFF), Color.Transparent), hp, lensR * 0.28f), lensR * 0.28f, hp, alpha = a)
                // shutter fires: the iris snaps shut inside the lens
                val shut = easeIn(seg(2150f, 2380f))
                if (shut > 0f) clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(lc, lensR)) }) {
                    aperture(lc, lensR * 1.05f * (1f - shut), turn = 1.2f - 0.6f * shut, rim = Color(0xFFFFC94D).copy(alpha = 0.6f))
                }
            }
            // name + tagline
            val wy = lc.y + lensR * 1.75f
            val totalW = word.sumOf { it.size.width }.toFloat()
            var x = c.x - totalW / 2f
            val out = 1f - seg(2150f, 2350f)
            word.forEachIndexed { i, l ->
                val la = seg(1500f + i * 60f, 1700f + i * 60f) * out
                if (la > 0f) drawText(l, Color.White, Offset(x, wy + (1f - la) * 8.dp.toPx()), alpha = la)
                x += l.size.width
            }
            val ta = seg(1950f, 2150f) * out
            if (ta > 0f) drawText(tagline, topLeft = Offset(c.x - tagline.size.width / 2f, wy + word.first().size.height + 6.dp.toPx()), alpha = ta)
            // flash
            val flash = sin(PI.toFloat() * seg(2330f, 2560f))
            if (flash > 0f) drawRect(Color.White, alpha = 0.85f * flash)
        }
    }
}

private fun easeOut(x: Float) = 1f - (1f - x) * (1f - x) * (1f - x)
private fun easeIn(x: Float) = x * x * x
private fun easeInOut(x: Float) = if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).let { it * it * it } / 2f

/**
 * A [BLADES]-blade aperture centred on [c] whose opening is a regular polygon of circumradius [r] (0 = closed).
 * Each blade is the region between the extensions of two neighbouring polygon edges, so the blades tile everything
 * outside the opening; the opening itself stays transparent (the camera shows through).
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.aperture(c: Offset, r: Float, turn: Float, rim: Color) {
    val n = BLADES
    val far = (size.width + size.height) * 2f
    val tau = 2f * PI.toFloat()
    val v = List(n) { k -> val a = turn + tau * k / n; Offset(c.x + r * cos(a), c.y + r * sin(a)) }
    // direction of edge k (v[k] → v[k+1]); depends only on the angles, so it is defined even when closed
    val dir = List(n) { k -> val a = turn + tau * (k + 0.5f) / n + PI.toFloat() / 2f; Offset(cos(a), sin(a)) }
    for (k in 0 until n) {
        val p0 = v[(k + 1) % n]
        val p1 = v[(k + 2) % n]
        val d0 = dir[k]
        val d1 = dir[(k + 1) % n]
        val blade = Path().apply {
            moveTo(p0.x, p0.y); lineTo(p0.x + d0.x * far, p0.y + d0.y * far)
            lineTo(p1.x + d1.x * far, p1.y + d1.y * far); lineTo(p1.x, p1.y); close()
        }
        val na = turn + tau * (k + 1.5f) / n
        val mid = (p0 + p1) / 2f
        val normal = Offset(cos(na), sin(na))
        val base = if (k % 2 == 0) Color(0xFF17181C) else Color(0xFF111215)
        drawPath(blade, Brush.linearGradient(listOf(Color(0xFF34363C), base), start = mid, end = mid + normal * (90.dp.toPx() + r * 0.3f)))
        drawLine(Color.Black.copy(alpha = 0.6f), p0, p0 + d0 * far, 1.dp.toPx())
        drawLine(rim, p0, p1, 1.5.dp.toPx())
    }
}

// ------------------------------------------------------------------ first-run guide & update notes

/** One-time sheet over the camera: the how-to guide (fresh install) or the update notes (after an update). */
@Composable
fun IntroOverlay(vm: CameraViewModel) {
    val kind = vm.intro ?: return
    ProvideKoreanText {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).testTag("intro")
                .pointerInput(Unit) { detectTapGestures { } },   // the camera below stays untouched
            contentAlignment = Alignment.Center,
        ) {
            // Laid out for the way the phone is held, like the camera's own panels (the activity stays portrait).
            val anim = rememberFrameAnim(frameRotation(lockedOrientation(vm.orientLock, vm.deviceOrientation)))
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().rotateLayout(anim), contentAlignment = Alignment.Center) {
                val land = maxWidth > maxHeight
                // the sheet's scrolling body gets what is left of the height after title, dots and buttons
                val bodyMax = (maxHeight - if (land) 150.dp else 230.dp).coerceIn(160.dp, 470.dp)
                val sheetW = if (land) 640.dp else 420.dp
                when (kind) {
                    IntroKind.GUIDE -> GuidePager(vm, bodyMax, sheetW)
                    IntroKind.WHATS_NEW -> WhatsNew(vm, bodyMax, sheetW)
                }
            }
        }
    }
}

private data class GuidePage(val title: String, val body: @Composable () -> Unit)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GuidePager(vm: CameraViewModel, bodyMax: androidx.compose.ui.unit.Dp, sheetW: androidx.compose.ui.unit.Dp) {
    val pages = listOf(
        GuidePage(tx("RealCam에 오신 걸 환영해요")) {
            Bullets(
                tx("처음 몇 가지만 골라 주세요. 모두 나중에 설정에서 바꿀 수 있어요"),
                tx("화면을 탭하면 초점·밝기, 길게 누르면 AE/AF 잠금"),
                tx("두 번 탭하면 전면 ↔ 후면, 두 손가락으로 벌리면 확대"),
                tx("볼륨 버튼도 셔터로 쓸 수 있어요"),
            )
        },
        GuidePage(tx("테마")) {
            Column {
                Text(keepAll(txf("촬영 화면의 구성과 설정 화면이 테마마다 달라요. 설정 › 디자인에서 카메라 · 클래식 · 데스크톱 계열까지 {0}가지 중에서 언제든 바꿀 수 있어요.", Skin.entries.size)),
                    color = TextDim, fontSize = 13.sp, lineHeight = 18.sp)
                Spacer(Modifier.height(12.dp))
                listOf(
                    Triple(Skin.STANDARD, tx("일반 · 스탠다드"), tx("RealCam 기본 구성 · 요약 알약 상단바 · 필요한 기능이 모두 화면에")),
                    Triple(Skin.SIMPLE, tx("라이트 · RealCam 심플"), tx("야간 · 사진 · 동영상만 · 큰 셔터 · 가장 단순하고 가벼운 화면")),
                    Triple(Skin.PRO, tx("프로 · RealCam PRO"), tx("노출 HUD · 미니 히스토그램 · 눈금 줌 · 항상 다크")),
                ).forEachIndexed { i, (skin, title, desc) ->
                    if (i > 0) Spacer(Modifier.height(8.dp))
                    ThemeCard(skin, title, desc, Themes.skin == skin) { vm.setSkin(skin) }
                }
            }
        },
        GuidePage(tx("촬영 모드 구성")) {
            Column {
                Text(keepAll(tx("나중에 설정 맨 위 '촬영 모드 구성'에서 바꿀 수 있어요.")), color = TextDim, fontSize = 13.sp, lineHeight = 18.sp)
                Spacer(Modifier.height(12.dp))
                StyleCard(tx("일반 모드"), tx("야간 · 사진 · 동영상 · 프로 · 프로 동영상. 휴대폰 기본 카메라처럼 셔터 위 모드 바를 탭하거나 좌우로 밀어서 바꿉니다."), !vm.expertModes) {
                    vm.setExpertModes(false)
                }
                Spacer(Modifier.height(10.dp))
                StyleCard(tx("전문 모드"), if (vm.expertModesLocked) tx("RealCam 심플 테마에서는 쓸 수 없습니다. 다른 테마를 고르면 선택할 수 있어요.")
                    else tx("스마트 · 일반 · 프로그램(P) · 조리개 수동(Av) · 셔터 스피드 수동(Tv) · 프로(M) + 야간 · 동영상. 미러리스 · DSLR 카메라처럼 모드 다이얼을 돌려 바꿉니다."),
                    vm.expertModes, enabled = !vm.expertModesLocked) {
                    vm.setExpertModes(true)
                }
            }
        },
        GuidePage(tx("셔터 꾹 누르기")) {
            Column {
                Text(keepAll(tx("셔터를 길게 눌렀을 때 할 일이에요. 설정 › 촬영 보조에서 바꿀 수 있어요.")), color = TextDim, fontSize = 13.sp, lineHeight = 18.sp)
                Spacer(Modifier.height(12.dp))
                listOf(ShutterHold.NONE, ShutterHold.QUICKTAKE, ShutterHold.BURST, ShutterHold.JOYSTICK, ShutterHold.HALF_PRESS).forEachIndexed { i, h ->
                    if (i > 0) Spacer(Modifier.height(8.dp))
                    StyleCard(if (h == ShutterHold.NONE) tx("끔 (기본)") else h.label, h.desc, vm.assist.shutterHold == h) {
                        vm.updateAssist(vm.assist.copy(shutterHold = h))
                    }
                }
            }
        },
        GuidePage(tx("물리 렌즈 직접 사용")) {
            Column {
                Text(keepAll(tx("논리 카메라 안의 초광각 · 망원 센서를 따로 열어 렌즈 목록에서 직접 고를 수 있어요. 설정 › 렌즈 · 제한 해제에서 바꿀 수 있어요.")),
                    color = TextDim, fontSize = 13.sp, lineHeight = 18.sp)
                Spacer(Modifier.height(12.dp))
                StyleCard(tx("켬"), tx("렌즈 목록에 센서가 하나씩 따로 나옵니다. 렌즈마다 수동 설정 범위가 넓어질 수 있지만, 렌즈를 바꿀 때 잠깐 끊깁니다."), vm.assist.usePhysicalLenses) {
                    vm.updateAssist(vm.assist.copy(usePhysicalLenses = true))
                }
                Spacer(Modifier.height(10.dp))
                StyleCard(tx("끔"), tx("휴대폰이 알려 주는 카메라만 씁니다. 줌 버튼으로 렌즈가 매끄럽게 바뀝니다."), !vm.assist.usePhysicalLenses) {
                    vm.updateAssist(vm.assist.copy(usePhysicalLenses = false))
                }
            }
        },
        GuidePage(tx("빠른 설정 · 필터")) {
            Bullets(
                tx("빠른 설정(테마에 따라 요약 알약 · Fn · Q · FAV · 설명서 · MENU 버튼)에서 비율·형식·타이머, 동영상은 녹화 프리셋·해상도·비율·프레임"),
                tx("볼륨 키는 기본으로 줌입니다. 촬영·모드 변경 등으로 바꾸려면 설정 › 촬영 보조"),
                tx("필터 · 필름 룩은 직접 만들어 저장하고 코드로 공유할 수 있어요"),
                tx("톱니바퀴(또는 MENU)는 전체 설정: 테마, 저장 위치, 트윅, 렌즈 제한 해제, RealConnect"),
            )
        },
        GuidePage(tx("시작 애니메이션 · RealConnect")) {
            Column {
                Text(keepAll(tx("앱을 켤 때 테마마다 다른 시작 애니메이션이 나와요. 다른 폰·태블릿을 모니터와 리모컨으로 쓰려면 설정 › RealConnect.")),
                    color = Ink, fontSize = 14.sp, lineHeight = 20.sp)
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Chip).padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tx("시작 애니메이션"), color = Ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Switch(
                        vm.launchAnimation, { vm.updateLaunchAnimation(it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = Accent, checkedThumbColor = OnAccent, uncheckedTrackColor = Chip),
                    )
                }
            }
        },
    )
    val state = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    Column(
        Modifier.padding(16.dp).widthIn(max = sheetW).fillMaxWidth().clip(RoundedCornerShape(CardRadius)).background(SheetBg)
            .border(1.dp, Hairline, RoundedCornerShape(CardRadius)).padding(vertical = 16.dp),
    ) {
        HorizontalPager(state, Modifier.fillMaxWidth().height(bodyMax), verticalAlignment = Alignment.Top) { i ->
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
                Text("${i + 1} / ${pages.size}", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(pages[i].title, color = Ink, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))
                pages[i].body()
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.Center) {
            repeat(pages.size) { i ->
                Box(Modifier.padding(3.dp).size(if (i == state.currentPage) 18.dp else 6.dp, 6.dp).clip(CircleShape)
                    .background(if (i == state.currentPage) Accent else Ink.copy(alpha = 0.2f)))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(tx("건너뛰기"), primary = false) { vm.dismissIntro() }
            Spacer(Modifier.weight(1f))
            val last = state.currentPage == pages.size - 1
            TextButton(if (last) tx("시작하기") else tx("다음"), primary = true) {
                if (last) vm.dismissIntro() else scope.launch { state.animateScrollToPage(state.currentPage + 1) }
            }
        }
    }
}

@Composable
private fun WhatsNew(vm: CameraViewModel, bodyMax: androidx.compose.ui.unit.Dp, sheetW: androidx.compose.ui.unit.Dp) {
    val note = RELEASE_NOTES.first()
    Column(
        Modifier.padding(16.dp).widthIn(max = sheetW).fillMaxWidth().clip(RoundedCornerShape(CardRadius)).background(SheetBg)
            .border(1.dp, Hairline, RoundedCornerShape(CardRadius)).padding(vertical = 16.dp),
    ) {
        Column(Modifier.padding(horizontal = 22.dp)) {
            Text(tx("업데이트됨"), color = Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text("RealCam ${note.version}", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            if (note.date.isNotEmpty()) Text(note.date, color = TextDim, fontSize = 12.sp)
        }
        Spacer(Modifier.height(12.dp))
        Column(Modifier.heightIn(max = bodyMax - 30.dp).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
            Bullets(*note.items.toTypedArray())
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(tx("사용법 보기"), primary = false) { vm.showIntro(IntroKind.GUIDE) }
            Spacer(Modifier.weight(1f))
            TextButton(tx("확인"), primary = true) { vm.dismissIntro() }
        }
    }
}

@Composable
private fun Bullets(vararg lines: String) {
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        lines.forEach { l ->
            Row {
                Box(Modifier.padding(top = 7.dp).size(5.dp).clip(CircleShape).background(Accent))
                Spacer(Modifier.width(10.dp))
                Text(keepAll(l), color = Ink, fontSize = 14.sp, lineHeight = 20.sp)
            }
        }
    }
}

@Composable
private fun StyleCard(title: String, desc: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (selected) Accent.copy(alpha = 0.16f) else Chip)
            .border(if (selected) 1.5.dp else 0.dp, if (selected) Accent else Color.Transparent, RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick).alpha(if (enabled) 1f else 0.45f).padding(14.dp),
    ) {
        Text((if (selected) "✓ " else "") + title, color = if (selected) Accent else Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(3.dp))
        Text(keepAll(desc), color = TextDim, fontSize = 12.sp, lineHeight = 17.sp)
    }
}

/** A theme to pick on the setup sheet: its miniature, name and what it is like. */
@Composable
private fun ThemeCard(skin: Skin, title: String, desc: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (selected) Accent.copy(alpha = 0.16f) else Chip)
            .border(if (selected) 1.5.dp else 0.dp, if (selected) Accent else Color.Transparent, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick).testTag("setupSkin_" + skin.name).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SkinThumb(skin, paletteOf(skin, skin.darkOnly || Themes.dark))
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text((if (selected) "✓ " else "") + title, color = if (selected) Accent else Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(keepAll(desc), color = TextDim, fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun TextButton(text: String, primary: Boolean, onClick: () -> Unit) {
    Text(
        text, color = if (primary) Themes.p.chipSelInk else Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (primary) Themes.p.chipSel else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp),
    )
}
