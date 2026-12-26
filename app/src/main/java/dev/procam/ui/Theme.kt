package dev.procam.ui


import dev.procam.tx
import dev.procam.txf
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

import androidx.compose.ui.graphics.graphicsLayer

import android.content.Context
import android.content.Intent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * RealCam skins: each one is a palette AND its own camera-screen layout (top bar, zoom control, mode selector, shutter,
 * quick menu, launch animation) and its own settings frame (SettingsFrame.kt).
 * Five families: RealCam's own, phone-app style, camera (mirrorless / DSLR) style, classic film-camera style, desktop PC style.
 */
enum class SkinFamily(val label: String, val note: String) {
    REALCAM("RawEye", tx("RawEye 고유 디자인 · 기본과 프로")),
    MOBILE(tx("모바일"), tx("휴대폰 카메라 앱 구성 · 라이트/다크")),
    CAMERA(tx("카메라"), tx("미러리스 · DSLR 화면 구성 · 항상 다크")),
    CLASSIC(tx("클래식"), tx("필름 카메라 구성 · 갈색(베이지·세피아) 팔레트 · 라이트/다크")),
    PC("PC", tx("데스크톱 운영체제 창 구성 · 라이트/다크")),
}

enum class Skin(val label: String, val family: SkinFamily, val note: String) {
    STANDARD(tx("스탠다드"), SkinFamily.REALCAM, tx("RawEye 고유 구성 · 요약 알약 상단바 · 앰버 포인트")),
    SIMPLE(tx("RawEye 심플"), SkinFamily.REALCAM, tx("꼭 필요한 것만 · 야간 · 사진 · 동영상 세 모드 · 플래시와 설정뿐인 상단 · 큰 셔터 · 가벼운 화면")),
    PRO("RawEye PRO", SkinFamily.REALCAM, tx("노출 HUD 상단바 · 미니 히스토그램 · 눈금 줌 · 탭 모드 바 · SLR 모드 · 앰버·시안 포인트 · 항상 다크")),
    /** Claude Edition: designed whole by Claude (its look, bars, modes, menus, settings frame, start animation, sound). */
    ATELIER(tx("아틀리에"), SkinFamily.REALCAM, "Claude Edition · " + tx("아이보리 종이와 테라코타 · 손으로 그린 동그라미 모드 표시 · 스크랩북 사진 모서리 · 노트 메뉴 · 세리프 글씨 · 연필 셔터음")),
    GALAXY(tx("은하수"), SkinFamily.MOBILE, tx("아이콘 줄 상단바 · 동그란 줌 버튼 · 알약 모드 탭 · 펼치는 목록 메뉴 · 블루 포인트")),
    GALAXY_CLASSIC(tx("은하수 클래식"), SkinFamily.MOBILE, tx("옛 휴대폰 카메라 · 반투명 검은 바 · 사각 아이콘 · 카메라/동영상 스위치 · 유광 셔터")),
    BANANA(tx("바나나"), SkinFamily.MOBILE, tx("최소 상단바 · 셔터 위 컨트롤 줄 · 노란 포인트 · 굵은 링 셔터")),
    BANANA_CLASSIC(tx("바나나 클래식"), SkinFamily.MOBILE, tx("입체 시절 디자인 · 브러시드 알루미늄 바 · 은색 알약 셔터 · 사진/동영상 토글 · 조리개 열림")),
    MODERN(tx("모던"), SkinFamily.MOBILE, tx("머티리얼 토널 버튼 · 세그먼트 메뉴 · 셔터 아래 모드 칩")),
    MIRAGE(tx("미라지"), SkinFamily.CAMERA, tx("미러리스 정보 화면 · Fn 메뉴 격자 · mm 줌 바 · 주황 하이라이트")),
    MIRAGE_CLASSIC(tx("미라지 클래식"), SkinFamily.CAMERA, tx("초기 미러리스 화면 · 화면 속 컨트롤 휠 · 소프트 키 · 촬영 모드 아이콘 띠 · 큰 아이콘 타일 메뉴 · 은색 그라데이션 · 주황 선택")),
    VERDICT(tx("버딕트"), SkinFamily.CAMERA, tx("DSLR 라이브뷰 · Q 빠른 제어 · 노출 레벨 눈금 · W/T 줌 버튼 · 빨간 포인트")),
    EXPERT(tx("엑스퍼트"), SkinFamily.CAMERA, tx("레인지파인더 하이엔드 · 빨간 점 · 흰 글씨 정보 줄 · 디지털 줌은 넓은 화면 위 28·35·50·75 화각 프레임선 · 노출계 ▶●◀ · FAV 즐겨찾기 메뉴")),
    EXPERT_LITE(tx("엑스퍼트 라이트"), SkinFamily.CAMERA, tx("하이브리드 미러리스 · Q.MENU 띠와 값 드럼 · 화각 눈금 줌 · 모드 다이얼 · 왼쪽 탭 메뉴 · 레드 포인트")),
    SILHOUETTE(tx("실루엣"), SkinFamily.CLASSIC, tx("똑딱이 필름 카메라 · 컷 수 창 · 렌즈 링 줌 · 슬라이드 모드 스위치 · 설명서 메뉴")),
    FIND(tx("파인드"), SkinFamily.CLASSIC, tx("레인지파인더 · 상판 셔터·ISO·EV 다이얼 · 필름 시뮬레이션 · 원형 모드 다이얼")),
    CERAMIC(tx("세라믹"), SkinFamily.CLASSIC, tx("90년대 디지털 카메라 · LCD 표시창 · 십자 버튼 · LCD 메뉴")),
    MEDIUM(tx("미디엄"), SkinFamily.CAMERA, tx("중형 카메라 · 간결한 회색 정보 줄 · 큰 터치 타일 메뉴 · 정사각 프레임 가이드 · 리프 셔터 · 오렌지 포인트")),
    SNAP(tx("스냅"), SkinFamily.CAMERA, tx("스트리트 스냅 컴팩트 · 스냅 초점 거리 · 28 · 35 · 50mm 화각 버튼 · ADJ 메뉴 · 그린 포인트")),
    YELLOW(tx("옐로"), SkinFamily.CAMERA, tx("미러리스 · i 메뉴 격자 · 모드 다이얼 · 노출 정보 줄 · 노란 포인트")),
    PANEL(tx("패널"), SkinFamily.CAMERA, tx("미러리스 · 슈퍼 컨트롤 패널 격자 · 모드 다이얼 · 먼지 털기 시작 화면 · 파란 포인트")),
    PRISM(tx("프리즘"), SkinFamily.CLASSIC, tx("필름 일안 반사식(SLR) · 상단 표시 패널 · 초록 버튼(자동 복귀) · 모드 다이얼 · 컨트롤 패널 격자")),
    METAL(tx("메탈"), SkinFamily.CLASSIC, tx("기계식 필름 SLR · 금속 상판 셔터 다이얼 · 노출계 LED(+ ● −) · 나사식 릴리스 · 가로 주행 셔터막")),
    HALF(tx("하프"), SkinFamily.CLASSIC, tx("하프 프레임 필름 카메라 · 세로 프레임 창 · 셀레늄 노출계 무늬 · 72컷 카운터 · 썸휠 · 슬라이드 모드")),
    TILE(tx("타일"), SkinFamily.PC, tx("데스크톱 창 · 제목 표시줄 · 확장 카드 메뉴 · 밑줄 탭 모드 · 강조색 셔터")),
    TERMINAL(tx("터미널"), SkinFamily.PC, tx("리눅스 데스크톱 · 상단 패널과 시계 · 하단 독 · 오렌지 포인트 · 시스템 메뉴")),
    INSTANT(tx("인스턴트"), SkinFamily.CLASSIC, tx("요즘 즉석 카메라 · 둥근 투톤 몸체 · 세 가지 색 줄무늬 · 큰 주황 셔터 · 필름 팩 카운터 · 사진이 나오는 시작 화면")),
    GLASS(tx("글래스"), SkinFamily.PC, tx("리퀴드 글래스 데스크톱 · 떠 있는 유리 캡슐 · 창 신호등 · 유리 독 셔터 · 반투명 사이드바 설정")),
    ;

    /** 화면 방향 "테마를 따라감": camera-like themes are held sideways (the half-frame camera shoots upright frames). */
    val landscapeDefault: Boolean get() = ((family == SkinFamily.CAMERA || family == SkinFamily.CLASSIC) && this != HALF && this != INSTANT) || this == GLASS

    /** SLR mode (전문 set) on the camera themes and RealCam PRO. */
    val hasSlr: Boolean get() = family == SkinFamily.CAMERA || this == PRO
    /** 스냅샷 mode (both sets) on the classic themes. */
    val hasSnap: Boolean get() = family == SkinFamily.CLASSIC
    /** 실험실 can add SLR here: everywhere but the classic themes (no 전문-set SLR on a film body) and RealCam 심플 (no 전문 set). */
    val slrForceable: Boolean get() = family != SkinFamily.CLASSIC && this != SIMPLE
    /** 실험실 can add 스냅샷 here: everywhere but the camera themes. */
    val snapForceable: Boolean get() = family != SkinFamily.CAMERA
    fun slrOk(lab: dev.procam.camera.LabSettings): Boolean = hasSlr || lab.forceSlr && slrForceable
    fun snapOk(lab: dev.procam.camera.LabSettings): Boolean = hasSnap || lab.forceSnap && snapForceable
    /** The film experiments (roll, winding, developing) only act on the classic themes. */
    val filmBody: Boolean get() = family == SkinFamily.CLASSIC
    /** Film change: the mode dial turns into a rewind crank (FIND · PRISM · METAL); the others load a new roll / pack with a swipe. */
    val rewindDial: Boolean get() = this == FIND || this == PRISM || this == METAL

    /** Design-page line: the extra modes this theme has, and what 실험실 can switch on here. */
    val modeNote: String get() {
        val own = listOfNotNull(if (hasSnap) tx("스냅샷") else null, if (hasSlr) tx("SLR (전문 세트)") else null)
        val lab = listOfNotNull(
            if (!hasSnap && snapForceable) tx("스냅샷") else null,
            if (!hasSlr && slrForceable) tx("SLR (전문 세트)") else null,
            if (filmBody) tx("필름 컷 수 제한 · 필름 교체 · 필름 감기") else null,
            if (this == EXPERT) tx("화각 프레임 줌") else null,
        )
        val no = listOfNotNull(if (family == SkinFamily.CLASSIC) tx("SLR 불가") else null, if (family == SkinFamily.CAMERA) tx("스냅샷 불가") else null,
            if (this == SIMPLE) tx("SLR 불가 (전문 세트 없음)") else null)
        return listOfNotNull(
            if (own.isNotEmpty()) txf("추가 모드 사용 가능: {0}", own.joinToString(", ")) else null,
            if (lab.isNotEmpty()) txf("실험실에서도 활성화 가능: {0}", lab.joinToString(", ")) else null,
            if (no.isNotEmpty()) no.joinToString(" · ") else null,
        ).joinToString("\n")
    }

    /** Camera skins are dark only. */
    val darkOnly: Boolean get() = family == SkinFamily.CAMERA || this == PRO

    companion object {
        /** Themes saved by RealCam 1.6 and earlier ("GALAXY_DARK", "LIGHT", …) → skin. */
        fun fromOld(name: String?): Skin? = when {
            name == null -> null
            name.startsWith("GALAXY") -> GALAXY
            name.startsWith("IOS") -> BANANA
            name.startsWith("GOOGLE") || name == "PIXEL" -> MODERN
            else -> STANDARD
        }
        /** Light/dark of an old saved theme name. */
        fun oldDark(name: String?): Boolean = name == null || name.endsWith("DARK") || name == "DARK" || name == "GRAY" || name == "GALAXY"
    }
}

/** The skin's shutter sound (설정 › 촬영 보조 › 테마별 셔터음). */
val Skin.tone: dev.procam.camera.ShutterTone get() = when (this) {
    Skin.STANDARD, Skin.MODERN -> dev.procam.camera.ShutterTone.SOFT
    Skin.SIMPLE -> dev.procam.camera.ShutterTone.TICK
    Skin.MEDIUM -> dev.procam.camera.ShutterTone.CLUNK
    Skin.SNAP -> dev.procam.camera.ShutterTone.LEAF
    Skin.YELLOW -> dev.procam.camera.ShutterTone.MECH
    Skin.PANEL -> dev.procam.camera.ShutterTone.CRISP
    Skin.METAL -> dev.procam.camera.ShutterTone.MIRROR
    Skin.HALF -> dev.procam.camera.ShutterTone.WIND
    Skin.PRO -> dev.procam.camera.ShutterTone.CRISP
    Skin.GALAXY -> dev.procam.camera.ShutterTone.DIGI
    Skin.GALAXY_CLASSIC -> dev.procam.camera.ShutterTone.GLASS
    Skin.BANANA, Skin.BANANA_CLASSIC -> dev.procam.camera.ShutterTone.PHONE
    Skin.MIRAGE, Skin.EXPERT_LITE -> dev.procam.camera.ShutterTone.MECH
    Skin.EXPERT -> dev.procam.camera.ShutterTone.SOFT
    Skin.VERDICT, Skin.PRISM -> dev.procam.camera.ShutterTone.MIRROR
    Skin.SILHOUETTE -> dev.procam.camera.ShutterTone.FILM
    Skin.FIND -> dev.procam.camera.ShutterTone.LEAF
    Skin.CERAMIC -> dev.procam.camera.ShutterTone.BEEP
    Skin.TILE -> dev.procam.camera.ShutterTone.CHIME
    Skin.TERMINAL -> dev.procam.camera.ShutterTone.POP
    Skin.INSTANT -> dev.procam.camera.ShutterTone.FILM
    Skin.GLASS -> dev.procam.camera.ShutterTone.GLASS
    Skin.MIRAGE_CLASSIC -> dev.procam.camera.ShutterTone.CRISP
    Skin.ATELIER -> dev.procam.camera.ShutterTone.PENCIL
}

/** Light / dark choice of the mobile and classic skins. */
enum class Shade(val label: String) { SYSTEM(tx("시스템 따라")), LIGHT(tx("라이트")), DARK(tx("다크")) }

data class Palette(
    val screen: Color,      // behind the preview: top / bottom bars
    val panel: Color,       // floating panels over the preview (filters, quick settings, lens picker, pro controls)
    val card: Color,        // grouped settings rows
    val sheet: Color,       // full-screen pages (settings, editor)
    val ink: Color,         // primary text / icons
    val dim: Color,         // secondary text
    val accent: Color,      // active state, as text or line
    val onAccent: Color,    // text on an accent fill
    val hairline: Color,
    val chip: Color,        // unselected chip / control fill
    val chipSel: Color,     // selected chip fill
    val chipSelInk: Color,
    val shutterRing: Color,
    val shutterFill: Color,
    val radius: Int,        // card corner radius (dp)
    /** Body / top-plate colour of the camera-style skins (classic: leatherette, camera: rubber). */
    val plate: Color = screen,
    /** Segment LCD of the CERAMIC skin (and any LCD-ish readout). */
    val lcd: Color = Color(0xFF1A1A1A),
    val lcdInk: Color = ink,
    /** Typeface of the camera screen (settings keep the system font). */
    val font: FontFamily = FontFamily.Default,
)

fun paletteOf(s: Skin, dark: Boolean): Palette = when (s) {
    Skin.STANDARD -> if (!dark) Palette(
        screen = Color(0xFFF4F4F5), panel = Color(0xF2FFFFFF), card = Color(0xFFFFFFFF), sheet = Color(0xFFF4F4F5),
        ink = Color(0xFF141416), dim = Color(0xFF63636A), accent = Color(0xFFCF2B4E), onAccent = Color.White,
        hairline = Color(0x1F000000), chip = Color(0x12000000), chipSel = Color(0xFF141416), chipSelInk = Color.White,
        shutterRing = Color(0xFF141416), shutterFill = Color(0xFF141416), radius = 18,
    ) else Palette(
        screen = Color(0xFF0B0B0C), panel = Color(0xE6161618), card = Color(0xFF1C1C1F), sheet = Color(0xFF0B0B0C),
        ink = Color.White, dim = Color(0xFF9A9AA0), accent = Color(0xFFE2748B), onAccent = Color(0xFF101114),
        hairline = Color(0x1FFFFFFF), chip = Color(0x14FFFFFF), chipSel = Color.White, chipSelInk = Color.Black,
        shutterRing = Color.White, shutterFill = Color.White, radius = 18,
    )
    Skin.GALAXY -> if (!dark) Palette(   // phone-maker light: F6F6F6 background, white cards, blue, large radius
        screen = Color(0xFFF6F6F6), panel = Color(0xF5FCFCFC), card = Color(0xFFFCFCFC), sheet = Color(0xFFF6F6F6),
        ink = Color(0xFF0A0A0A), dim = Color(0xFF6F6F72), accent = Color(0xFF0072DE), onAccent = Color.White,
        hairline = Color(0xFFE5E5E7), chip = Color(0xFFEAEAEC), chipSel = Color(0xFF0381FE), chipSelInk = Color.White,
        shutterRing = Color(0xFF0A0A0A), shutterFill = Color(0xFF0A0A0A), radius = 26,
    ) else Palette(
        screen = Color(0xFF000000), panel = Color(0xEB171717), card = Color(0xFF171717), sheet = Color(0xFF000000),
        ink = Color(0xFFFAFAFA), dim = Color(0xFF8E8E93), accent = Color(0xFF3E91FF), onAccent = Color.White,
        hairline = Color(0xFF262626), chip = Color(0xFF252525), chipSel = Color(0xFF3E91FF), chipSelInk = Color.White,
        shutterRing = Color.White, shutterFill = Color.White, radius = 26,
    )
    Skin.BANANA -> if (!dark) Palette(   // grouped grey background, white cells, camera yellow (darker for text on light)
        screen = Color(0xFFF2F2F7), panel = Color(0xF2FFFFFF), card = Color(0xFFFFFFFF), sheet = Color(0xFFF2F2F7),
        ink = Color(0xFF000000), dim = Color(0xFF8A8A8E), accent = Color(0xFFB07C00), onAccent = Color.Black,
        hairline = Color(0xFFC6C6C8), chip = Color(0xFFE3E3E8), chipSel = Color(0xFFFFCC00), chipSelInk = Color.Black,
        shutterRing = Color(0xFF1C1C1E), shutterFill = Color(0xFF1C1C1E), radius = 12,
    ) else Palette(
        screen = Color(0xFF000000), panel = Color(0xEB1C1C1E), card = Color(0xFF1C1C1E), sheet = Color(0xFF000000),
        ink = Color.White, dim = Color(0xFF8E8E93), accent = Color(0xFFFFD60A), onAccent = Color.Black,
        hairline = Color(0xFF38383A), chip = Color(0xFF2C2C2E), chipSel = Color(0xFFFFD60A), chipSelInk = Color.Black,
        shutterRing = Color.White, shutterFill = Color.White, radius = 12,
    )
    Skin.MODERN -> if (!dark) Palette(   // Material 3 baseline: surface F8FAFD, primary 0B57D0, containers D3E3FD
        screen = Color(0xFFF0F4F9), panel = Color(0xF5F8FAFD), card = Color(0xFFFFFFFF), sheet = Color(0xFFF0F4F9),
        ink = Color(0xFF1F1F1F), dim = Color(0xFF444746), accent = Color(0xFF0B57D0), onAccent = Color.White,
        hairline = Color(0xFFDDE3EA), chip = Color(0xFFE1E7EF), chipSel = Color(0xFFD3E3FD), chipSelInk = Color(0xFF041E49),
        shutterRing = Color(0xFF0B57D0), shutterFill = Color(0xFF0B57D0), radius = 24, plate = Color(0xFFE1E7EF),
    ) else Palette(
        screen = Color(0xFF131314), panel = Color(0xF01E1F20), card = Color(0xFF1E1F20), sheet = Color(0xFF131314),
        ink = Color(0xFFE3E3E3), dim = Color(0xFFC4C7C5), accent = Color(0xFFA8C7FA), onAccent = Color(0xFF062E6F),
        hairline = Color(0xFF2E3133), chip = Color(0xFF282A2C), chipSel = Color(0xFF004A77), chipSelInk = Color(0xFFC2E7FF),
        shutterRing = Color(0xFFA8C7FA), shutterFill = Color(0xFFE3E3E3), radius = 24, plate = Color(0xFF282A2C),
    )
    Skin.MIRAGE_CLASSIC -> Palette(      // early mirrorless: black screen, charcoal-to-silver soft keys, orange selection, round corners
        screen = Color(0xFF000000), panel = Color(0xF0101114), card = Color(0xFF1B1C20), sheet = Color(0xFF07080A),
        ink = Color(0xFFF4F4F4), dim = Color(0xFFA2A4A8), accent = Color(0xFFF59A23), onAccent = Color.Black,
        hairline = Color(0xFF3A3C42), chip = Color(0xFF26282D), chipSel = Color(0xFFF59A23), chipSelInk = Color.Black,
        shutterRing = Color(0xFFB8BABE), shutterFill = Color(0xFFE6E7E9), radius = 8, plate = Color(0xFF15161A),
        lcd = Color(0xFF000000), lcdInk = Color.White,
    )
    Skin.ATELIER -> if (!dark) Palette(  // Claude Edition: ivory paper, warm ink, terracotta, a sage second colour
        screen = Color(0xFFF4EFE6), panel = Color(0xF5FAF7F1), card = Color(0xFFFBF8F2), sheet = Color(0xFFF4EFE6),
        ink = Color(0xFF2B2622), dim = Color(0xFF7A7066), accent = Color(0xFFC2603F), onAccent = Color(0xFFFFF8F0),
        hairline = Color(0x22302820), chip = Color(0x142B2622), chipSel = Color(0xFFC2603F), chipSelInk = Color(0xFFFFF8F0),
        shutterRing = Color(0xFF2B2622), shutterFill = Color(0xFFC2603F), radius = 14, plate = Color(0xFFEDE6DA),
        lcd = Color(0xFFEDE6DA), lcdInk = Color(0xFF2B2622), font = FontFamily.Serif,
    ) else Palette(
        screen = Color(0xFF22201D), panel = Color(0xF02B2824), card = Color(0xFF2E2B27), sheet = Color(0xFF1D1B19),
        ink = Color(0xFFF1EBE1), dim = Color(0xFFB2A898), accent = Color(0xFFE08A68), onAccent = Color(0xFF231A15),
        hairline = Color(0x33F1EBE1), chip = Color(0x1FF1EBE1), chipSel = Color(0xFFE08A68), chipSelInk = Color(0xFF231A15),
        shutterRing = Color(0xFFF1EBE1), shutterFill = Color(0xFFE08A68), radius = 14, plate = Color(0xFF2B2824),
        lcd = Color(0xFF2B2824), lcdInk = Color(0xFFF1EBE1), font = FontFamily.Serif,
    )
    Skin.MIRAGE -> Palette(              // mirrorless info screen: black, grey cells, orange selection, square corners
        screen = Color(0xFF000000), panel = Color(0xEE0E0E0E), card = Color(0xFF181818), sheet = Color(0xFF050505),
        ink = Color(0xFFF2F2F2), dim = Color(0xFF9C9C9C), accent = Color(0xFFF08A1C), onAccent = Color.Black,
        hairline = Color(0xFF333333), chip = Color(0xFF242424), chipSel = Color(0xFFF08A1C), chipSelInk = Color.Black,
        shutterRing = Color(0xFF9A9A9A), shutterFill = Color(0xFFDADADA), radius = 3, plate = Color(0xFF111111),
        lcd = Color(0xFF000000), lcdInk = Color.White,
    )
    Skin.VERDICT -> Palette(             // DSLR live view: near-black, red tabs / selection, rounded rubber
        screen = Color(0xFF0A0A0A), panel = Color(0xEE141414), card = Color(0xFF1C1C1C), sheet = Color(0xFF0A0A0A),
        ink = Color(0xFFF0F0F0), dim = Color(0xFF999999), accent = Color(0xFFE0332B), onAccent = Color.White,
        hairline = Color(0xFF2E2E2E), chip = Color(0xFF262626), chipSel = Color(0xFFE0332B), chipSelInk = Color.White,
        shutterRing = Color(0xFF4A4A4A), shutterFill = Color(0xFF1E1E1E), radius = 8, plate = Color(0xFF161616),
        lcd = Color(0xFF101418), lcdInk = Color(0xFFE8EEF2),
    )
    Skin.EXPERT_LITE -> Palette(         // hybrid mirrorless: black, charcoal cells, red-orange cursor, bold type
        screen = Color(0xFF050505), panel = Color(0xEE121212), card = Color(0xFF1B1B1B), sheet = Color(0xFF0B0B0B),
        ink = Color(0xFFF4F4F4), dim = Color(0xFF9E9E9E), accent = Color(0xFFE5482A), onAccent = Color.White,
        hairline = Color(0xFF2E2E2E), chip = Color(0xFF262626), chipSel = Color(0xFFE5482A), chipSelInk = Color.White,
        shutterRing = Color(0xFF4A4A4A), shutterFill = Color(0xFF222222), radius = 3, plate = Color(0xFF151515),
        lcd = Color(0xFF000000), lcdInk = Color.White,
    )
    Skin.EXPERT -> Palette(              // rangefinder high-end: black, white type, red dot, square corners
        screen = Color(0xFF0C0C0C), panel = Color(0xEE101010), card = Color(0xFF161616), sheet = Color(0xFF0C0C0C),
        ink = Color(0xFFEDEDED), dim = Color(0xFF8A8A8A), accent = Color(0xFFE3262E), onAccent = Color.White,
        hairline = Color(0xFF2A2A2A), chip = Color(0xFF1E1E1E), chipSel = Color(0xFFEDEDED), chipSelInk = Color(0xFF0C0C0C),
        shutterRing = Color(0xFFBDBDBD), shutterFill = Color(0xFF3A3A3A), radius = 2, plate = Color(0xFF141414),
    )
    Skin.SILHOUETTE -> if (!dark) Palette(  // beige leatherette, sepia ink, sienna / brass
        screen = Color(0xFFE8D9BF), panel = Color(0xF5F6ECDA), card = Color(0xFFF7EEDD), sheet = Color(0xFFEDE2CD),
        ink = Color(0xFF3A2717), dim = Color(0xFF7A6250), accent = Color(0xFFA0522D), onAccent = Color(0xFFFFF6E6),
        hairline = Color(0x333A2717), chip = Color(0x1A3A2717), chipSel = Color(0xFF5C3A21), chipSelInk = Color(0xFFF6EAD4),
        shutterRing = Color(0xFF6B4A2E), shutterFill = Color(0xFFC9A777), radius = 10, plate = Color(0xFF5C3A21),
        lcd = Color(0xFFF7EEDD), lcdInk = Color(0xFF3A2717), font = FontFamily.Serif,
    ) else Palette(
        screen = Color(0xFF2A1E15), panel = Color(0xF2332519), card = Color(0xFF3A2B1F), sheet = Color(0xFF241A12),
        ink = Color(0xFFF1E3CB), dim = Color(0xFFBFA88A), accent = Color(0xFFD9A35B), onAccent = Color(0xFF2A1E15),
        hairline = Color(0x33F1E3CB), chip = Color(0x1FF1E3CB), chipSel = Color(0xFFD9A35B), chipSelInk = Color(0xFF2A1E15),
        shutterRing = Color(0xFFC9A777), shutterFill = Color(0xFFE3C79A), radius = 10, plate = Color(0xFF1C140E),
        lcd = Color(0xFFEFE1C6), lcdInk = Color(0xFF2A1E15), font = FontFamily.Serif,
    )
    Skin.FIND -> if (!dark) Palette(    // warm khaki, dark-brown type, chrome dials
        screen = Color(0xFFE4D8C4), panel = Color(0xF5F5ECE0), card = Color(0xFFF3EADB), sheet = Color(0xFFEAE0CF),
        ink = Color(0xFF2E2218), dim = Color(0xFF74624F), accent = Color(0xFF8B5A2B), onAccent = Color(0xFFF7EFE2),
        hairline = Color(0x332E2218), chip = Color(0x172E2218), chipSel = Color(0xFF2E2218), chipSelInk = Color(0xFFF3EADB),
        shutterRing = Color(0xFF5A4634), shutterFill = Color(0xFFCFC5B4), radius = 4, plate = Color(0xFFD2C4AC),
        lcd = Color(0xFF2E2218), lcdInk = Color(0xFFF3EADB),
    ) else Palette(
        screen = Color(0xFF1F1914), panel = Color(0xF2292119), card = Color(0xFF2C241C), sheet = Color(0xFF1A1511),
        ink = Color(0xFFEDE2D0), dim = Color(0xFFAE9C86), accent = Color(0xFFC8935A), onAccent = Color(0xFF1F1914),
        hairline = Color(0x33EDE2D0), chip = Color(0x1AEDE2D0), chipSel = Color(0xFFEDE2D0), chipSelInk = Color(0xFF1F1914),
        shutterRing = Color(0xFFD8CDBB), shutterFill = Color(0xFF8C8273), radius = 4, plate = Color(0xFF2E261E),
        lcd = Color(0xFF120E0B), lcdInk = Color(0xFFEDE2D0),
    )
    Skin.CERAMIC -> if (!dark) Palette(  // putty plastic body, sepia segment LCD, chunky rubber keys
        screen = Color(0xFFD9CDB5), panel = Color(0xF5F2E9DA), card = Color(0xFFEDE3D1), sheet = Color(0xFFE3D8C3),
        ink = Color(0xFF3B3127), dim = Color(0xFF7D6E5C), accent = Color(0xFF9C6B3A), onAccent = Color(0xFFF6EEDF),
        hairline = Color(0x333B3127), chip = Color(0x1F3B3127), chipSel = Color(0xFF3B3127), chipSelInk = Color(0xFFEDE3D1),
        shutterRing = Color(0xFF7D6B55), shutterFill = Color(0xFFB39B7C), radius = 14, plate = Color(0xFFC7B89C),
        lcd = Color(0xFFB9B08E), lcdInk = Color(0xFF2B2416), font = FontFamily.Monospace,
    ) else Palette(
        screen = Color(0xFF262019), panel = Color(0xF22F2820), card = Color(0xFF352D24), sheet = Color(0xFF211C16),
        ink = Color(0xFFE9DECB), dim = Color(0xFFA89880), accent = Color(0xFFC9935C), onAccent = Color(0xFF262019),
        hairline = Color(0x33E9DECB), chip = Color(0x1FE9DECB), chipSel = Color(0xFFE9DECB), chipSelInk = Color(0xFF262019),
        shutterRing = Color(0xFF9C8A72), shutterFill = Color(0xFF6E5E4B), radius = 14, plate = Color(0xFF3A3128),
        lcd = Color(0xFF3B2E1C), lcdInk = Color(0xFFF2C77E), font = FontFamily.Monospace,
    )
    Skin.SIMPLE -> if (!dark) Palette(   // plain white, black type, one blue
        screen = Color(0xFFFFFFFF), panel = Color(0xF5FFFFFF), card = Color(0xFFF6F6F7), sheet = Color(0xFFFFFFFF),
        ink = Color(0xFF111111), dim = Color(0xFF6B6B70), accent = Color(0xFF0A84FF), onAccent = Color.White,
        hairline = Color(0x1A000000), chip = Color(0x0F000000), chipSel = Color(0xFF111111), chipSelInk = Color.White,
        shutterRing = Color(0xFF111111), shutterFill = Color(0xFF111111), radius = 20,
    ) else Palette(
        screen = Color(0xFF000000), panel = Color(0xF0161616), card = Color(0xFF141414), sheet = Color(0xFF000000),
        ink = Color(0xFFFFFFFF), dim = Color(0xFF9A9AA0), accent = Color(0xFF0A84FF), onAccent = Color.White,
        hairline = Color(0x26FFFFFF), chip = Color(0x1AFFFFFF), chipSel = Color(0xFFFFFFFF), chipSelInk = Color.Black,
        shutterRing = Color(0xFFFFFFFF), shutterFill = Color(0xFFFFFFFF), radius = 20,
    )
    Skin.MEDIUM -> Palette(              // medium format: soft graphite, light grey type, orange
        screen = Color(0xFF1B1C1E), panel = Color(0xEE222326), card = Color(0xFF2A2B2E), sheet = Color(0xFF1B1C1E),
        ink = Color(0xFFF2F2F2), dim = Color(0xFF9A9A9A), accent = Color(0xFFE8762D), onAccent = Color(0xFF111111),
        hairline = Color(0xFF34353A), chip = Color(0xFF2A2B2E), chipSel = Color(0xFFF2F2F2), chipSelInk = Color(0xFF111111),
        shutterRing = Color(0xFFE8762D), shutterFill = Color(0xFFD9D9D9), radius = 8, plate = Color(0xFF232427),
        lcd = Color(0xFF141516), lcdInk = Color(0xFFF2F2F2),
    )
    Skin.SNAP -> Palette(                // street compact: pure black, white type, green
        screen = Color(0xFF000000), panel = Color(0xEE111111), card = Color(0xFF161616), sheet = Color(0xFF050505),
        ink = Color(0xFFFFFFFF), dim = Color(0xFF8A8A8A), accent = Color(0xFF59D48A), onAccent = Color(0xFF04140B),
        hairline = Color(0xFF2A2A2A), chip = Color(0xFF1C1C1C), chipSel = Color(0xFF59D48A), chipSelInk = Color(0xFF04140B),
        shutterRing = Color(0xFF59D48A), shutterFill = Color(0xFF2A2A2A), radius = 4, plate = Color(0xFF0B0B0B),
        lcd = Color(0xFF0B0B0B), lcdInk = Color(0xFFFFFFFF),
    )
    Skin.YELLOW -> Palette(              // mirrorless: black, white type, yellow
        screen = Color(0xFF000000), panel = Color(0xEE141414), card = Color(0xFF1A1A1A), sheet = Color(0xFF0A0A0A),
        ink = Color(0xFFFFFFFF), dim = Color(0xFF9E9E9E), accent = Color(0xFFFFE100), onAccent = Color(0xFF111111),
        hairline = Color(0xFF2E2E2E), chip = Color(0xFF222222), chipSel = Color(0xFFFFE100), chipSelInk = Color(0xFF111111),
        shutterRing = Color(0xFFFFE100), shutterFill = Color(0xFF2A2A2A), radius = 4, plate = Color(0xFF111111),
        lcd = Color(0xFF0A0A0A), lcdInk = Color(0xFFFFFFFF),
    )
    Skin.PANEL -> Palette(               // mirrorless: blue-black, cool grey type, blue
        screen = Color(0xFF050608), panel = Color(0xEE10141A), card = Color(0xFF15181D), sheet = Color(0xFF07090C),
        ink = Color(0xFFF0F3F7), dim = Color(0xFF8C96A3), accent = Color(0xFF3D8BFF), onAccent = Color.White,
        hairline = Color(0xFF242A33), chip = Color(0xFF1B2028), chipSel = Color(0xFF3D8BFF), chipSelInk = Color.White,
        shutterRing = Color(0xFF8C96A3), shutterFill = Color(0xFFCFD6DF), radius = 6, plate = Color(0xFF0D1014),
        lcd = Color(0xFF0A0E14), lcdInk = Color(0xFF9CC7FF),
    )
    Skin.METAL -> if (!dark) Palette(    // satin chrome top plate, black leatherette, red meter LED
        screen = Color(0xFFD3D3CF), panel = Color(0xF5ECECE9), card = Color(0xFFF2F2EF), sheet = Color(0xFFE4E4E0),
        ink = Color(0xFF1A1A1A), dim = Color(0xFF5E5E5A), accent = Color(0xFFD0312D), onAccent = Color.White,
        hairline = Color(0x331A1A1A), chip = Color(0x141A1A1A), chipSel = Color(0xFF1A1A1A), chipSelInk = Color(0xFFF2F2EF),
        shutterRing = Color(0xFF3A3A3A), shutterFill = Color(0xFFBDBDB8), radius = 4, plate = Color(0xFF1C1C1C),
        lcd = Color(0xFF181818), lcdInk = Color(0xFFFF4B3E),
    ) else Palette(                      // black chrome
        screen = Color(0xFF1C1C1C), panel = Color(0xF2242424), card = Color(0xFF262626), sheet = Color(0xFF161616),
        ink = Color(0xFFEDEDE8), dim = Color(0xFFA3A39E), accent = Color(0xFFFF4B3E), onAccent = Color.White,
        hairline = Color(0x33EDEDE8), chip = Color(0x1AEDEDE8), chipSel = Color(0xFFEDEDE8), chipSelInk = Color(0xFF1C1C1C),
        shutterRing = Color(0xFF8A8A86), shutterFill = Color(0xFF4A4A48), radius = 4, plate = Color(0xFF0E0E0E),
        lcd = Color(0xFF0A0A0A), lcdInk = Color(0xFFFF4B3E),
    )
    Skin.HALF -> if (!dark) Palette(     // satin chrome, dark grey leather, warm red
        screen = Color(0xFFDCD8D0), panel = Color(0xF5F2EFE9), card = Color(0xFFF5F2EC), sheet = Color(0xFFE7E3DB),
        ink = Color(0xFF2A2622), dim = Color(0xFF6E6760), accent = Color(0xFFE2583E), onAccent = Color.White,
        hairline = Color(0x332A2622), chip = Color(0x172A2622), chipSel = Color(0xFF2A2622), chipSelInk = Color(0xFFF5F2EC),
        shutterRing = Color(0xFF6E6760), shutterFill = Color(0xFFC8C3BA), radius = 10, plate = Color(0xFF3B3632),
        lcd = Color(0xFFF5F2EC), lcdInk = Color(0xFF2A2622), font = FontFamily.Serif,
    ) else Palette(
        screen = Color(0xFF24211E), panel = Color(0xF22C2925), card = Color(0xFF2F2B27), sheet = Color(0xFF1C1A17),
        ink = Color(0xFFEEE8DE), dim = Color(0xFFAAA196), accent = Color(0xFFF07A5E), onAccent = Color(0xFF1C1A17),
        hairline = Color(0x33EEE8DE), chip = Color(0x1AEEE8DE), chipSel = Color(0xFFEEE8DE), chipSelInk = Color(0xFF24211E),
        shutterRing = Color(0xFFAAA196), shutterFill = Color(0xFF5A544D), radius = 10, plate = Color(0xFF171513),
        lcd = Color(0xFFEEE8DE), lcdInk = Color(0xFF24211E), font = FontFamily.Serif,
    )
    Skin.PRO -> Palette(                 // RealCam PRO: graphite HUD, amber primary, cyan secondary readouts
        screen = Color(0xFF07080A), panel = Color(0xEE101318), card = Color(0xFF14171C), sheet = Color(0xFF07080A),
        ink = Color(0xFFEDEFF2), dim = Color(0xFF8B929C), accent = Color(0xFFFFB020), onAccent = Color(0xFF111111),
        hairline = Color(0xFF242A31), chip = Color(0xFF1B2027), chipSel = Color(0xFFFFB020), chipSelInk = Color(0xFF111111),
        shutterRing = Color(0xFFFFB020), shutterFill = Color(0xFFEDEFF2), radius = 10, plate = Color(0xFF101318),
        lcd = Color(0xFF0B1A1F), lcdInk = Color(0xFF5CE1E6),
    )
    Skin.GALAXY_CLASSIC -> if (!dark) Palette(   // early-2010s phone camera, light: frosted grey bars, sky blue
        screen = Color(0xFFE9ECEF), panel = Color(0xF2F4F6F8), card = Color(0xFFFFFFFF), sheet = Color(0xFFEEF1F4),
        ink = Color(0xFF1B2430), dim = Color(0xFF5E6B78), accent = Color(0xFF1E88D6), onAccent = Color.White,
        hairline = Color(0xFFC9D1D9), chip = Color(0xFFDDE3E9), chipSel = Color(0xFF1E88D6), chipSelInk = Color.White,
        shutterRing = Color(0xFF6E7C8A), shutterFill = Color(0xFF1E88D6), radius = 4, plate = Color(0xFFD5DCE3),
    ) else Palette(                      // translucent black glass bars, cyan-blue highlights
        screen = Color(0xFF0A0C0E), panel = Color(0xE6141A20), card = Color(0xFF1A2128), sheet = Color(0xFF0D1114),
        ink = Color(0xFFF2F6FA), dim = Color(0xFF8D9AA6), accent = Color(0xFF33B5E5), onAccent = Color(0xFF05202B),
        hairline = Color(0xFF2A3541), chip = Color(0xFF1F2830), chipSel = Color(0xFF33B5E5), chipSelInk = Color(0xFF05202B),
        shutterRing = Color(0xFF8D9AA6), shutterFill = Color(0xFF33B5E5), radius = 4, plate = Color(0xFF151B21),
    )
    Skin.BANANA_CLASSIC -> if (!dark) Palette(   // skeuomorphic: brushed aluminium, glossy keys, classic blue
        screen = Color(0xFFC9CDD2), panel = Color(0xF2E6E8EB), card = Color(0xFFF7F7F7), sheet = Color(0xFFDADDE1),
        ink = Color(0xFF1E2329), dim = Color(0xFF5A626C), accent = Color(0xFF2F6FD0), onAccent = Color.White,
        hairline = Color(0xFFA9AFB6), chip = Color(0xFFDDE0E4), chipSel = Color(0xFF2F6FD0), chipSelInk = Color.White,
        shutterRing = Color(0xFF8C939B), shutterFill = Color(0xFFE6E8EB), radius = 9, plate = Color(0xFFB8BDC3),
    ) else Palette(                      // glossy black bars, graphite metal
        screen = Color(0xFF111214), panel = Color(0xEE1C1E22), card = Color(0xFF24272C), sheet = Color(0xFF16181B),
        ink = Color(0xFFEFF1F4), dim = Color(0xFF959BA3), accent = Color(0xFF5B9BF0), onAccent = Color.White,
        hairline = Color(0xFF34383E), chip = Color(0xFF2A2D33), chipSel = Color(0xFF5B9BF0), chipSelInk = Color.White,
        shutterRing = Color(0xFF6B7078), shutterFill = Color(0xFFC9CDD2), radius = 9, plate = Color(0xFF2B2E33),
    )
    Skin.PRISM -> if (!dark) Palette(    // SLR in tan leather: beige body, dark-brown print, olive-green button
        screen = Color(0xFFE6D8C0), panel = Color(0xF5F4EAD9), card = Color(0xFFF5ECDD), sheet = Color(0xFFEBDFCB),
        ink = Color(0xFF33261A), dim = Color(0xFF786450), accent = Color(0xFF5E7F2A), onAccent = Color(0xFFF7F1E4),
        hairline = Color(0x3333261A), chip = Color(0x1733261A), chipSel = Color(0xFF5E7F2A), chipSelInk = Color(0xFFF7F1E4),
        shutterRing = Color(0xFF4E3B2A), shutterFill = Color(0xFF8A7560), radius = 6, plate = Color(0xFF4E3B2A),
        lcd = Color(0xFFCFC6A8), lcdInk = Color(0xFF2B2416),
    ) else Palette(                      // espresso body, sepia print, lit olive
        screen = Color(0xFF221A13), panel = Color(0xF22B2119), card = Color(0xFF30251B), sheet = Color(0xFF1C1610),
        ink = Color(0xFFEFE3CF), dim = Color(0xFFB09C84), accent = Color(0xFF9DBB5C), onAccent = Color(0xFF1C1610),
        hairline = Color(0x33EFE3CF), chip = Color(0x1AEFE3CF), chipSel = Color(0xFF9DBB5C), chipSelInk = Color(0xFF1C1610),
        shutterRing = Color(0xFF8A7560), shutterFill = Color(0xFF4A3A2C), radius = 6, plate = Color(0xFF15100C),
        lcd = Color(0xFF2E2A1C), lcdInk = Color(0xFFE6C98A),
    )
    Skin.TILE -> if (!dark) Palette(     // desktop light: mica grey, white cards, accent blue, small radius
        screen = Color(0xFFF3F3F3), panel = Color(0xF5F9F9F9), card = Color(0xFFFBFBFB), sheet = Color(0xFFF3F3F3),
        ink = Color(0xFF1B1B1B), dim = Color(0xFF616161), accent = Color(0xFF005FB8), onAccent = Color.White,
        hairline = Color(0xFFE5E5E5), chip = Color(0xFFEDEDED), chipSel = Color(0xFF005FB8), chipSelInk = Color.White,
        shutterRing = Color(0xFFD1D1D1), shutterFill = Color(0xFF005FB8), radius = 6, plate = Color(0xFFEBEBEB),
    ) else Palette(                      // desktop dark: 202020 base, 2B2B2B cards, light-blue accent
        screen = Color(0xFF202020), panel = Color(0xF22B2B2B), card = Color(0xFF2B2B2B), sheet = Color(0xFF202020),
        ink = Color(0xFFFFFFFF), dim = Color(0xFFC5C5C5), accent = Color(0xFF60CDFF), onAccent = Color(0xFF003A57),
        hairline = Color(0xFF3A3A3A), chip = Color(0xFF333333), chipSel = Color(0xFF60CDFF), chipSelInk = Color(0xFF003A57),
        shutterRing = Color(0xFF4A4A4A), shutterFill = Color(0xFF60CDFF), radius = 6, plate = Color(0xFF2B2B2B),
    )
    Skin.INSTANT -> if (!dark) Palette(  // instant camera, white body: cream, near-black ink, orange-red shutter, big radius
        screen = Color(0xFFF4F1EA), panel = Color(0xF5FBF8F1), card = Color(0xFFFFFFFF), sheet = Color(0xFFF1EDE4),
        ink = Color(0xFF1C1B19), dim = Color(0xFF6E6A62), accent = Color(0xFFE8452C), onAccent = Color.White,
        hairline = Color(0x1F1C1B19), chip = Color(0x141C1B19), chipSel = Color(0xFFE8452C), chipSelInk = Color.White,
        shutterRing = Color(0xFF1A1A1A), shutterFill = Color(0xFFE8452C), radius = 22, plate = Color(0xFFE7E2D7),
        lcd = Color(0xFFFBF8F1), lcdInk = Color(0xFF222222),
    ) else Palette(                      // instant camera, black body: charcoal, white ink, the same orange-red
        screen = Color(0xFF151515), panel = Color(0xF21E1E1E), card = Color(0xFF232323), sheet = Color(0xFF121212),
        ink = Color(0xFFF5F2EC), dim = Color(0xFFA7A39B), accent = Color(0xFFFF5A3C), onAccent = Color.White,
        hairline = Color(0x22FFFFFF), chip = Color(0x18FFFFFF), chipSel = Color(0xFFFF5A3C), chipSelInk = Color.White,
        shutterRing = Color(0xFF0A0A0A), shutterFill = Color(0xFFFF5A3C), radius = 22, plate = Color(0xFF262626),
        lcd = Color(0xFFFBF8F1), lcdInk = Color(0xFF222222),
    )
    Skin.GLASS -> if (!dark) Palette(    // liquid glass light: frosted white over a cool grey, system blue
        screen = Color(0xFFE9ECF1), panel = Color(0xCCFFFFFF), card = Color(0xB8FFFFFF), sheet = Color(0xFFE4E8EE),
        ink = Color(0xFF1D1D1F), dim = Color(0xFF6E6E73), accent = Color(0xFF0A7AFF), onAccent = Color.White,
        hairline = Color(0x1A000000), chip = Color(0x14000000), chipSel = Color(0xFF0A7AFF), chipSelInk = Color.White,
        shutterRing = Color.White, shutterFill = Color.White, radius = 20, plate = Color(0x99FFFFFF),
    ) else Palette(                      // liquid glass dark: smoked glass over near-black, brighter blue
        screen = Color(0xFF0F1115), panel = Color(0xB8262A31), card = Color(0x9E2A2E35), sheet = Color(0xFF111318),
        ink = Color(0xFFF5F5F7), dim = Color(0xFFA1A1A6), accent = Color(0xFF3B9BFF), onAccent = Color.White,
        hairline = Color(0x22FFFFFF), chip = Color(0x1CFFFFFF), chipSel = Color(0xFF3B9BFF), chipSelInk = Color.White,
        shutterRing = Color.White, shutterFill = Color.White, radius = 20, plate = Color(0x33FFFFFF),
    )
    Skin.TERMINAL -> if (!dark) Palette( // Linux desktop light: off-white, warm grey, orange, aubergine panel
        screen = Color(0xFFFAFAFA), panel = Color(0xF5FFFFFF), card = Color(0xFFFFFFFF), sheet = Color(0xFFF2F2F2),
        ink = Color(0xFF3D3D3D), dim = Color(0xFF6F6F6F), accent = Color(0xFFE95420), onAccent = Color.White,
        hairline = Color(0xFFDCDCDC), chip = Color(0xFFEBEBEB), chipSel = Color(0xFFE95420), chipSelInk = Color.White,
        shutterRing = Color(0xFFE95420), shutterFill = Color(0xFF3D3D3D), radius = 12, plate = Color(0xFF2C001E),
    ) else Palette(                      // dark: charcoal, aubergine panel, orange
        screen = Color(0xFF1D1D1D), panel = Color(0xF2303030), card = Color(0xFF2C2C2C), sheet = Color(0xFF242424),
        ink = Color(0xFFF7F7F7), dim = Color(0xFFAEA79F), accent = Color(0xFFE95420), onAccent = Color.White,
        hairline = Color(0xFF3B3B3B), chip = Color(0xFF363636), chipSel = Color(0xFFE95420), chipSelInk = Color.White,
        shutterRing = Color(0xFFE95420), shutterFill = Color(0xFFF7F7F7), radius = 12, plate = Color(0xFF2C001E),
    )
}

/** Current skin and palette; snapshot state, so composition and draw code both follow a change. */
object Themes {
    var skin by mutableStateOf(Skin.STANDARD)
    var shade by mutableStateOf(Shade.DARK)
    /** Phone is in dark mode right now (updated by the activity). */
    var systemDark by mutableStateOf(true)

    /** Dark palette in use (camera skins are always dark). */
    val dark: Boolean get() = skin.darkOnly || when (shade) { Shade.SYSTEM -> systemDark; Shade.LIGHT -> false; Shade.DARK -> true }
    val p: Palette get() = paletteOf(skin, dark)
    val family: SkinFamily get() = skin.family
}

val Accent: Color get() = Themes.p.accent
val OnAccent: Color get() = Themes.p.onAccent
val PanelBg: Color get() = Themes.p.panel
val CardBg: Color get() = Themes.p.card
val ScreenBg: Color get() = Themes.p.screen
val SheetBg: Color get() = Themes.p.sheet
val Ink: Color get() = Themes.p.ink
val TextDim: Color get() = Themes.p.dim
val Hairline: Color get() = Themes.p.hairline
val Chip: Color get() = Themes.p.chip
val CardRadius: androidx.compose.ui.unit.Dp get() = Themes.p.radius.dp

/** Colours of the notice about Android developer verification ([dev.procam.FreeDroidWarn]) in the theme in use. */
fun warnColors(): dev.procam.FreeDroidWarn.Look = Themes.p.let { p ->
    val card = p.card.compositeOver(p.screen.compositeOver(Color.Black))
    dev.procam.FreeDroidWarn.Look(card.toArgb(), p.ink.compositeOver(card).toArgb(), p.dim.compositeOver(card).toArgb(), p.hairline.compositeOver(card).toArgb(), p.accent.compositeOver(card).toArgb(), p.radius.toFloat())
}

/** Fixed dark glass for controls drawn on top of the camera image (same in every theme). */
val GlassBg = Color(0x6B000000)

/** Choice chips that wrap onto the next line instead of running off the edge (large fonts, landscape, long labels). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    FlowRow(
        modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) { content() }
}

/**
 * Korean text breaks between words (어절), not inside them: "멀티프/레임" → "멀티프레임" stays whole.
 * Applied once at the root so every Text inherits it.
 */
@Composable
fun ProvideKoreanText(content: @Composable () -> Unit) {
    val base = LocalTextStyle.current
    CompositionLocalProvider(
        LocalTextStyle provides base.merge(
            TextStyle(
                localeList = LocaleList("ko-KR"),
                lineBreak = LineBreak(LineBreak.Strategy.HighQuality, LineBreak.Strictness.Normal, LineBreak.WordBreak.Phrase),
            ),
        ),
        content = content,
    )
}

/** How choice chips look: settings always use [PILL]; the camera screen uses its skin's style. */
enum class ChipStyle { PILL, SQUARE, PAPER, TAG, LCD }

/** Ink for chips drawn on a surface of another colour (the paper instruction sheet). */
val LocalInkOverride = androidx.compose.runtime.compositionLocalOf<Color?> { null }

val LocalChipStyle = androidx.compose.runtime.staticCompositionLocalOf { ChipStyle.PILL }

/** Chip style of each skin's camera screen. */
val Skin.chipStyle: ChipStyle get() = when (this) {
    Skin.MIRAGE, Skin.VERDICT, Skin.EXPERT, Skin.EXPERT_LITE, Skin.PRO, Skin.GALAXY_CLASSIC, Skin.TILE,
    Skin.MEDIUM, Skin.SNAP, Skin.YELLOW, Skin.PANEL -> ChipStyle.SQUARE
    Skin.METAL -> ChipStyle.TAG
    Skin.HALF -> ChipStyle.PAPER
    Skin.SILHOUETTE -> ChipStyle.PAPER
    Skin.FIND -> ChipStyle.TAG
    Skin.CERAMIC -> ChipStyle.LCD
    Skin.PRISM -> ChipStyle.TAG
    else -> ChipStyle.PILL
}

/** Every discrete choice: pill (settings, phone skins), square cell, paper check box, tag or LCD cell. */
@Composable
fun Chip(text: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val p = Themes.p
    // A card in its own colours (INSTANT's white print card, paper sheets) hands its ink down: unselected chips
    // then use it instead of the theme's ink, which may be white on a dark theme and vanish on the card.
    val over = LocalInkOverride.current
    val base = over ?: Ink
    val ink = when {
        !enabled -> base.copy(alpha = 0.3f)
        selected -> p.chipSelInk
        else -> base.copy(alpha = 0.88f)
    }
    val chipBg = over?.copy(alpha = 0.08f) ?: Chip
    val chipLine = over?.copy(alpha = 0.22f) ?: Hairline
    when (LocalChipStyle.current) {
        ChipStyle.PILL -> Text(
            text, color = ink, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (selected && enabled) p.chipSel else chipBg)
                .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 13.dp, vertical = 7.dp),
        )
        ChipStyle.SQUARE -> Text(
            text, color = ink, fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, maxLines = 1,
            modifier = Modifier.clip(RoundedCornerShape(p.radius.dp))
                .background(if (selected && enabled) p.chipSel else chipBg)
                .border(1.dp, if (selected) p.chipSel else chipLine, RoundedCornerShape(p.radius.dp))
                .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
        )
        ChipStyle.PAPER -> Text(
            (if (selected) "■ " else "□ ") + text, color = (LocalInkOverride.current ?: Ink).copy(alpha = if (!enabled) 0.3f else 1f), fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, maxLines = 1, fontFamily = FontFamily.Serif,
            modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 6.dp, vertical = 6.dp),
        )
        ChipStyle.TAG -> Text(
            text.uppercase(), color = ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp, maxLines = 1,
            modifier = Modifier.clip(RoundedCornerShape(3.dp)).background(if (selected && enabled) p.chipSel else Color.Transparent)
                .border(1.dp, if (selected) p.chipSel else base.copy(alpha = 0.35f), RoundedCornerShape(3.dp))
                .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
        )
        ChipStyle.LCD -> Text(
            text, color = if (!enabled) p.lcdInk.copy(alpha = 0.35f) else if (selected) p.lcd else p.lcdInk, fontSize = 13.sp,
            fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, maxLines = 1,
            modifier = Modifier.background(if (selected && enabled) p.lcdInk else p.lcd)
                .border(1.dp, p.lcdInk.copy(alpha = 0.5f))
                .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 9.dp, vertical = 5.dp),
        )
    }
}

/**
 * Name on the left and value on the right above a full-width slider: nothing has to fit a fixed label column,
 * so long names ("하이라이트 채도") and large system fonts never wrap or clip.
 */
@Composable
fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String? = null,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (valueText != null) {
                Text(valueText, color = TextDim, fontSize = 13.sp, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 8.dp))
            }
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.fillMaxWidth().height(36.dp),
            colors = SliderDefaults.colors(
                thumbColor = if (Themes.dark) Ink else Accent,
                activeTrackColor = (if (Themes.dark) Ink else Accent).copy(alpha = 0.85f),
                inactiveTrackColor = Ink.copy(alpha = 0.15f),
            ),
        )
    }
}

/**
 * Korean "keep-all": glue Hangul syllables of one word together with WORD JOINER (U+2060, invisible) so lines only
 * break at spaces, e.g. never "멀티프 / 레임". Works on every Android version, unlike phrase-based line breaking.
 */
fun keepAll(text: String): String {
    if (text.length < 2) return text
    val sb = StringBuilder(text.length + text.length / 2)
    for (i in text.indices) {
        val c = text[i]
        if (i > 0 && isWordChar(text[i - 1]) && isWordChar(c) && (isHangul(text[i - 1]) || isHangul(c))) sb.append('\u2060')
        sb.append(c)
    }
    return sb.toString()
}

private fun isHangul(c: Char) = c in '\uAC00'..'\uD7A3' || c in '\u3131'..'\u318E'
private fun isWordChar(c: Char) = isHangul(c) || c.isLetterOrDigit() || c in "()[]%°·‘’'\".,:+-/~"

@Composable
fun SmallNote(text: String, modifier: Modifier = Modifier) {
    Text(keepAll(text), color = LocalInkOverride.current?.copy(alpha = 0.7f) ?: TextDim, fontSize = 11.sp, lineHeight = 15.sp,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 3.dp))
}

/**
 * Lays the content out for the way the phone is held. For ±90° the incoming width/height are swapped and the
 * content is rotated, so a panel designed for portrait becomes a real landscape panel (touch input follows).
 */
fun Modifier.rotateLayout(degrees: Int): Modifier = this.layout { measurable, c ->
    val swap = degrees % 180 != 0
    val cc = if (swap) Constraints(c.minHeight, c.maxHeight, c.minWidth, c.maxWidth) else c
    val p = measurable.measure(cc)
    val w = if (swap) p.height else p.width
    val h = if (swap) p.width else p.height
    layout(w, h) {
        p.placeWithLayer((w - p.width) / 2, (h - p.height) / 2) { rotationZ = degrees.toFloat() }
    }
}

/**
 * The frame a rotated panel is laid out in, plus the animation that carries it there (see [rememberFrameAnim]).
 */
@androidx.compose.runtime.Stable
class FrameAnim(initial: Int) {
    var shown by androidx.compose.runtime.mutableIntStateOf(initial)
        internal set
    /** Extra turn of the live (new) layout; runs from "where the old one was" to 0. */
    internal val angle = androidx.compose.animation.core.Animatable(0f)
    internal val alpha = androidx.compose.animation.core.Animatable(1f)
    internal val scale = androidx.compose.animation.core.Animatable(1f)
    /** When the slots' [GhostSlot.prepared] pictures were taken (0 = none). */
    internal var preparedAt = 0L
    /** One per box drawn with this animation (several boxes may share it): its layer and the picture of its old layout. */
    internal val slots = ArrayList<GhostSlot>()
    internal val ghostAngle = androidx.compose.animation.core.Animatable(0f)
    internal val ghostAlpha = androidx.compose.animation.core.Animatable(0f)
}

/**
 * One continuous turn with a cross-fade: when the frame changes, a picture of the panels as they are is taken; the new
 * layout appears drawn turned back to exactly where the old one was, and both swing round together (380 ms, slight size
 * dip) while the picture fades out and the new layout fades in. Nothing jumps (the new layout puts things in other
 * places, which the picture covers) and nothing stops half-way (the 1.6 "fade out, swap, fade in" paused at an empty
 * moment, which read as a hitch). A new orientation arriving mid-way continues from the angle the panel is at.
 */
@Composable
fun rememberFrameAnim(target: Int): FrameAnim {
    val a = androidx.compose.runtime.remember { FrameAnim(target) }
    androidx.compose.runtime.LaunchedEffect(a) {
        FrameTurn.requests.collect {
            if (a.slots.isEmpty() || a.slots.any { it.ghost != null }) return@collect
            val slots = a.slots.toList()
            val pics = kotlinx.coroutines.coroutineScope {
                slots.map { slot -> this.async { try { if (slot.layer.size.width > 0) slot.layer.toImageBitmap() else null } catch (_: Throwable) { null } } }.map { it.await() }
            }
            slots.forEachIndexed { i, slot -> slot.prepared = pics[i] }
            a.preparedAt = android.os.SystemClock.uptimeMillis()
        }
    }
    androidx.compose.runtime.LaunchedEffect(target) {
        if (a.shown == target) return@LaunchedEffect
        // the panels exactly as on screen now (null if the picture cannot be taken: then the turn runs without it)
        // The picture taken while the phone was on its way over (FrameTurn.prepare), so the turn starts at once.
        // Without a fresh one the new layout simply fades in while it turns (taking a picture now would hold the start).
        val fresh = android.os.SystemClock.uptimeMillis() - a.preparedAt < 3000
        var pic = false
        for (slot in a.slots) {
            slot.ghost = if (fresh) slot.prepared else null
            slot.prepared = null
            if (slot.ghost != null) pic = true
        }
        a.preparedAt = 0L
        val visual = a.shown + a.angle.value          // total turn of the live layout on screen right now
        val turn = visual - target                    // how far the new layout starts turned back
        a.shown = target
        a.angle.snapTo(turn)
        a.ghostAngle.snapTo(0f)
        a.ghostAlpha.snapTo(if (pic) 1f else 0f)
        a.alpha.snapTo(if (pic) 0f else 1f)
        val far = kotlin.math.abs(turn) / 90f         // 1 for a quarter turn, 2 for a half turn
        val ms = if (far > 1.2f) 460 else 380
        val ease = androidx.compose.animation.core.CubicBezierEasing(0.3f, 0f, 0.15f, 1f)
        try {
            kotlinx.coroutines.coroutineScope {
                launch {
                    a.scale.animateTo(1f - 0.07f * far.coerceAtMost(1.5f), androidx.compose.animation.core.tween(ms * 2 / 5, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
                    a.scale.animateTo(1f, androidx.compose.animation.core.tween(ms * 3 / 5, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                }
                launch { a.ghostAngle.animateTo(-turn, androidx.compose.animation.core.tween(ms, easing = ease)) }
                launch { a.ghostAlpha.animateTo(0f, androidx.compose.animation.core.tween(ms * 11 / 20, easing = androidx.compose.animation.core.LinearEasing)) }
                launch { a.alpha.animateTo(1f, androidx.compose.animation.core.tween(ms / 2, delayMillis = ms / 10, easing = androidx.compose.animation.core.LinearEasing)) }
                a.angle.animateTo(0f, androidx.compose.animation.core.tween(ms, easing = ease))
            }
        } finally {
            // interrupted by the next turn: that one takes its own picture of whatever is on screen then
            a.slots.forEach { it.ghost = null }
            a.alpha.snapTo(1f)
        }
    }
    return a
}

internal class GhostSlot(val layer: androidx.compose.ui.graphics.layer.GraphicsLayer) {
    var ghost by androidx.compose.runtime.mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    /** Taken ahead of the turn (see [FrameTurn]). */
    var prepared: androidx.compose.ui.graphics.ImageBitmap? = null
}

/**
 * "The phone is about to turn": sent by the orientation listener once it is well on its way over (30°, the turn itself
 * comes at 50°). Every [rememberFrameAnim] then takes its picture ahead of time; at most one request per 400 ms.
 */
object FrameTurn {
    internal val requests = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private var last = 0L
    fun prepare() {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - last < 400) return
        last = now
        requests.tryEmit(Unit)
    }
}

/** [rotateLayout] that follows a [FrameAnim]: the fading picture of the old layout behind, the live layout on top. */
fun Modifier.rotateLayout(a: FrameAnim): Modifier = this.composed {
    // (Robolectric cannot render a layer to a bitmap: the turn then runs without the picture)
    val layer = if (android.os.Build.FINGERPRINT == "robolectric") null else androidx.compose.ui.graphics.rememberGraphicsLayer()
    val slot = androidx.compose.runtime.remember(layer) { layer?.let { GhostSlot(it) } }
    androidx.compose.runtime.DisposableEffect(a, slot) {
        slot?.let { a.slots += it }
        onDispose { slot?.let { a.slots -= it } }
    }
    Modifier.drawWithContent {
        slot?.ghost?.let { g ->
            val s = a.scale.value
            withTransform({ rotate(a.ghostAngle.value, center); scale(s, s, center) }) {
                drawImage(g, dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()), alpha = a.ghostAlpha.value)
            }
        }
        if (slot != null) {
            slot.layer.record { this@drawWithContent.drawContent() }
            drawLayer(slot.layer)
        } else drawContent()
    }.graphicsLayer { rotationZ = a.angle.value; alpha = a.alpha.value; scaleX = a.scale.value; scaleY = a.scale.value }.rotateLayout(a.shown)
}

/** Rotation of the landscape frame for an [OrientationEventListener]-style orientation (180° stays portrait). */
fun frameRotation(orientation: Int): Int = when (orientation) {
    90 -> -90
    270 -> 90
    else -> 0
}

/** Share sheet for a saved photo / video (e.g. "Save to Drive"). */
fun shareMedia(ctx: Context, uri: android.net.Uri) = dev.procam.LockCamera.guard(ctx) {
    val type = try { ctx.contentResolver.getType(uri) } catch (_: Throwable) { null } ?: "image/*"
    val send = Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try { ctx.startActivity(Intent.createChooser(send, tx("클라우드·앱으로 보내기")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Throwable) {}
}

fun shareText(ctx: Context, text: String, title: String) = dev.procam.LockCamera.guard(ctx) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    try { ctx.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Throwable) {}
}

/**
 * Fling that uses a velocity measured in the scrolling node's own coordinates. Inside the rotated landscape frame
 * Compose's own tracker reports a sideways (≈0 or wrong-signed) velocity, so a flick stopped dead or bounced back up.
 */
class FrameSafeFling(private val base: androidx.compose.foundation.gestures.FlingBehavior) : androidx.compose.foundation.gestures.FlingBehavior {
    internal val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
    internal var measured: Float? = null
    var lastPassed = 0f; private set
    override suspend fun androidx.compose.foundation.gestures.ScrollScope.performFling(initialVelocity: Float): Float {
        lastPassed = initialVelocity
        val v = measured ?: initialVelocity
        measured = null
        return with(base) { performFling(v) }
    }
}

@Composable
fun rememberFrameSafeFling(): FrameSafeFling {
    val base = androidx.compose.foundation.gestures.ScrollableDefaults.flingBehavior()
    return remember(base) { FrameSafeFling(base) }
}

/** Put on the scrolling node (before the scroll modifier) together with `flingBehavior = fling`. */
fun Modifier.trackFling(f: FrameSafeFling, vertical: Boolean = true): Modifier = this.pointerInput(f, vertical) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
        f.tracker.resetTracking()
        f.measured = null
        f.tracker.addPosition(down.uptimeMillis, down.position)
        while (true) {
            val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            val c = e.changes.firstOrNull { it.id == down.id } ?: break
            f.tracker.addPosition(c.uptimeMillis, c.position)
            if (!c.pressed) {
                // Scroll containers fling with the scroll delta sign: finger moving up/left scrolls down/right (positive).
                val v = f.tracker.calculateVelocity()
                f.measured = -(if (vertical) v.y else v.x)
                break
            }
        }
    }
}

/** verticalScroll that keeps its fling inside the rotated landscape frame. */
@Composable
fun Modifier.frameSafeVerticalScroll(state: androidx.compose.foundation.ScrollState): Modifier {
    val f = rememberFrameSafeFling()
    return this.trackFling(f).verticalScroll(state, flingBehavior = f)
}

/** horizontalScroll that keeps its fling inside the rotated landscape frame. */
@Composable
fun Modifier.frameSafeHorizontalScroll(state: androidx.compose.foundation.ScrollState): Modifier {
    val f = rememberFrameSafeFling()
    return this.trackFling(f, vertical = false).horizontalScroll(state, flingBehavior = f)
}
