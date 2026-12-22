package dev.procam.camera


import dev.procam.tx
import kotlin.math.abs
import kotlin.math.min

/**
 * Shooting modes. Two sets are offered (설정 › 촬영 보조, or the 일반/전문 chip on the mode bar):
 *  - 일반 [NORMAL_SET]: 야간 · 사진 · 동영상 · 프로 · 프로 동영상 – exactly as in 1.5 (사진 = processing of your choice,
 *    프로 = Galaxy-style: anything left at AUTO stays automatic).
 *  - 전문 [EXPERT_SET]: 스마트 · 일반 · 프로그램(P) · 조리개 수동(Av) · 셔터 스피드 수동(Tv) · 프로(M), then 야간 · 동영상 · 프로 동영상.
 * [label] is the short name on the mode bar, [glyph] the big letter on the dial, [title] / [desc] the dial explanation.
 * PHOTO and PRO keep their 1.5 names so the saved mode still loads.
 */
enum class CaptureMode(
    val label: String,
    val glyph: String,
    val title: String,
    val desc: String,
    val isVideo: Boolean,
    /** Shows the pro panel (ISO / shutter / EV / WB / focus) and keeps manual values. */
    val isPro: Boolean,
) {
    // ---- 전문 (expert) photo modes, mode-dial order
    AUTO_AI(tx("스마트"), "AI+", tx("스마트 촬영 모드"),
        tx("장면을 알아서 판단하고 AI 보정을 최대로 씁니다. 제조사 AI 처리 + 다중 프레임 합성 + 고품질 노이즈 제거. 셔터만 누르세요."), false, false),
    AUTO(tx("일반"), "AUTO", tx("일반 촬영 모드"),
        tx("노출·초점·색은 자동, AI 보정은 일부만. 다중 프레임 합성과 기기 표준 처리로 자연스럽게 찍습니다."), false, false),
    PROGRAM(tx("프로그램"), "P", tx("프로그램 촬영 모드 (P)"),
        tx("프로 모드에서 조리개와 셔터 스피드만 자동으로 고정한 모드. ISO·노출 보정·화이트밸런스·초점은 직접 고릅니다."), false, true),
    APERTURE(tx("조리개"), "Av", tx("조리개 수동 모드 (Av)"),
        tx("조리개(F값)를 직접 정하면 셔터 스피드는 자동. 노출 보정·ISO·화이트밸런스도 직접 조절. 조리개가 고정인 폰은 가상 조리개로 배경 흐림을 정합니다."), false, true),
    SHUTTER(tx("셔터"), "Tv", tx("셔터 스피드 수동 모드 (Tv)"),
        tx("셔터 스피드를 직접 정하고 밝기는 ISO AUTO가 맞춥니다. 노출 보정·ISO·화이트밸런스도 직접 조절. 빠르게 하면 움직임이 멈추고, 느리게 하면 흐름이 담깁니다."), false, true),
    MANUAL(tx("프로"), "M", tx("프로 모드 (M)"),
        tx("조리개·셔터 스피드·ISO·초점·화이트밸런스까지 모든 요소를 직접 정합니다. 화면에 보이는 밝기가 그대로 찍힙니다."), false, true),
    /** Camera themes, 전문 set: info screen, live picture only while the shutter is held (P / Av / Tv / M inside). */
    SLR("SLR", "SLR", tx("SLR 모드"),
        tx("옛 SLR처럼 화면에는 촬영 정보만 보이고, 셔터를 꾹 누르는 동안만 실시간 화면이 보입니다. 손을 떼면 찍히고, 누른 채 옆으로 밀면 취소. 노출은 P · Av · Tv · M 중에서 고릅니다."), false, true),

    // ---- 일반 (normal) set, 1.5 behaviour
    PHOTO(tx("사진"), tx("사진"), tx("사진"),
        tx("자동 노출 사진. 처리 방식(자연스럽게·표준·AI 최대)과 합성은 빠른 설정에서 직접 고릅니다."), false, false),
    PRO(tx("프로"), "PRO", tx("프로"),
        tx("ISO·셔터·EV·WB·초점 중 필요한 것만 수동으로. 손대지 않은 값은 AUTO로 남습니다."), false, true),
    /** Classic themes, both sets: like [SLR] with automatic exposure (EV and flash only). */
    SNAP(tx("스냅샷"), "SNAP", tx("스냅샷 모드"),
        tx("필름 똑딱이처럼 화면에는 촬영 정보만 보이고, 셔터를 꾹 누르는 동안만 실시간 화면이 보입니다. 손을 떼면 찍히고, 누른 채 옆으로 밀면 취소. 노출은 자동이고 EV와 플래시만 고릅니다."), false, false),

    // ---- both sets
    NIGHT(tx("야간"), "☾", tx("야간"),
        tx("어두운 곳에서 여러 장을 길게 찍어 합성합니다. 폰을 내려놓거나 삼각대에 올리면 노출을 더 길게 씁니다."), false, false),
    VIDEO(tx("동영상"), "●", tx("동영상"),
        tx("노출·초점 자동 동영상. 해상도·비율·프레임만 고르면 됩니다."), true, false),
    PRO_VIDEO(tx("프로 동영상"), "PRO●", tx("프로 동영상"),
        tx("ISO·셔터·WB·초점을 직접 + 비트레이트·톤(Log) 설정. 영상 작업용."), true, true),
    ;

    /** A photo mode where exposure is fully automatic. */
    val isAutoPhoto: Boolean get() = this == AUTO_AI || this == AUTO || this == PHOTO || this == SNAP
    /** SLR / 스냅샷: shooting info instead of the picture; the shutter is held to look and released to shoot. */
    val holdView: Boolean get() = this == SLR || this == SNAP
    /** Photo modes that take still pictures the normal way (everything except night and video). */
    val isStill: Boolean get() = !isVideo && this != NIGHT
    val expertOnly: Boolean get() = this in EXPERT_SET && this !in NORMAL_SET

    companion object {
        val NORMAL_SET = listOf(NIGHT, PHOTO, VIDEO, PRO, PRO_VIDEO)
        val EXPERT_SET = listOf(AUTO_AI, AUTO, PROGRAM, APERTURE, SHUTTER, MANUAL, NIGHT, VIDEO, PRO_VIDEO)

        /** The closest mode of the other set when switching sets. */
        fun mapTo(m: CaptureMode, expert: Boolean): CaptureMode = if (expert) when (m) {
            PHOTO -> AUTO
            PRO -> MANUAL
            else -> m
        } else when (m) {
            AUTO_AI, AUTO -> PHOTO
            PROGRAM, APERTURE, SHUTTER, MANUAL, SLR -> PRO
            else -> m
        }
    }
}

enum class FlashMode(val label: String) { OFF(tx("끄기")), AUTO(tx("자동")), ON(tx("켜기")), TORCH(tx("상시")) }

enum class Aspect(val label: String, val ratio: Float) { R4_3("4:3", 4f / 3f), R1_1("1:1", 1f), R16_9("16:9", 16f / 9f) }

enum class PhotoFormat(val label: String, val jpeg: Boolean, val raw: Boolean) {
    JPEG("JPEG", true, false),
    RAW_JPEG("RAW+JPEG", true, true),
    RAW("RAW(DNG)", false, true),
}

/** How much of the ISP's own clean-up is allowed (Camera2 NR/edge modes); AI_MAX also uses the maker's extension. */
enum class Processing(val label: String, val desc: String) {
    OFF(tx("완전 끄기"), tx("노이즈 제거·샤프닝 OFF – 센서 그대로")),
    NATURAL(tx("자연스럽게"), tx("최소 노이즈 제거, 샤프닝 OFF (권장)")),
    STANDARD(tx("표준"), tx("기기 기본 처리")),
    HIGH_QUALITY(tx("고품질"), tx("강한 노이즈 제거 + 샤프닝")),
    AI_MAX(tx("AI 최대"), tx("제조사 AI 처리(삼성 카메라 확장)로 사진을 찍고, 노이즈 제거·샤프닝·렌즈 보정을 모두 최고 단계로")),
}

enum class WbMode(val label: String, val kelvinHint: Int) {
    AUTO(tx("자동"), 0),
    DAYLIGHT(tx("주광"), 5500),
    CLOUDY(tx("흐림"), 6500),
    SHADE(tx("그늘"), 7500),
    FLUORESCENT(tx("형광등"), 4000),
    INCANDESCENT(tx("백열등"), 2850),
    MANUAL(tx("켈빈"), 0),
}

enum class FocusMode(val label: String) { CONTINUOUS("C-AF"), SINGLE("S-AF"), MANUAL("MF") }

enum class ToneProfile(val label: String, val desc: String) {
    STANDARD(tx("표준"), tx("기본 감마")),
    FLAT(tx("플랫"), tx("대비를 낮춘 편집용 프로파일")),
    LOG("Log", tx("로그 감마 – 후보정(컬러 그레이딩) 전제")),
}

enum class Stabilization(val label: String) {
    OFF(tx("끄기")),
    OIS(tx("OIS만")),
    STANDARD(tx("표준 (OIS+EIS)")),
    PREVIEW(tx("강력 (미리보기 일치)")),
}

enum class VideoCodec(val label: String, val mime: String) {
    HEVC("HEVC (H.265)", "video/hevc"),
    AVC("H.264", "video/avc"),
    /** Only offered where the phone has a hardware AV1 encoder (and Android 14+, whose MP4 writer takes AV1). */
    AV1("AV1", "video/av01"),
}

/** 촬영 속도: normal, slow motion (more frames in than out) or time-lapse (fewer). */
enum class VideoSpeed(val label: String) { NORMAL(tx("보통")), SLOW(tx("슬로 모션")), LAPSE(tx("타임랩스")) }

/** 타임코드 shown while filming and written into the MP4 as a timecode track. */
enum class TimecodeMode(val label: String) { OFF(tx("없음")), CLOCK(tx("현재 시각")), RUN(tx("녹화 누적")) }

/** 격자 모양. */
enum class GridType(val label: String) {
    THIRDS(tx("3분할")), GOLDEN(tx("황금비")), QUARTERS(tx("4분할")), CROSS(tx("십자")), DIAGONAL(tx("대각선"))
}

/** 피킹 색. */
enum class PeakColor(val label: String, val r: Float, val g: Float, val b: Float) {
    RED(tx("빨강"), 1f, 0.15f, 0.1f), GREEN(tx("초록"), 0.2f, 1f, 0.3f), BLUE(tx("파랑"), 0.25f, 0.55f, 1f),
    YELLOW(tx("노랑"), 1f, 0.9f, 0.1f), WHITE(tx("흰색"), 1f, 1f, 1f),
}

/** 피킹 감도: the edge strength that counts as "in focus" (NORMAL = the value used before there was a choice). */
enum class PeakLevel(val label: String, val threshold: Float) { LOW(tx("낮음"), 0.6f), NORMAL(tx("보통"), 0.35f), HIGH(tx("높음"), 0.18f) }

enum class BitrateLevel(val label: String, val bitsPerPixel: Float) {
    STANDARD(tx("표준"), 0.08f),
    HIGH(tx("높음"), 0.16f),
    MAX(tx("최대"), 0.32f),
}

/** Which microphone records when an external one is plugged in. */
enum class ExternalMic(val label: String) {
    AUTO(tx("유선·USB 자동")),
    AUTO_BT(tx("블루투스 포함 자동")),
    OFF(tx("내장 마이크만")),
}

enum class AudioInput(val label: String) {
    CAMCORDER(tx("캠코더 (기본)")),
    UNPROCESSED(tx("무가공 (원음)")),
    MIC(tx("일반 마이크")),
    OFF(tx("녹음 안 함")),
}

data class ManualSettings(
    val isoAuto: Boolean = true,
    val iso: Int = 100,
    val shutterAuto: Boolean = true,
    val exposureNs: Long = 10_000_000L,
    val ev: Int = 0,                 // in AE compensation steps
    val wb: WbMode = WbMode.AUTO,
    val kelvin: Int = 5500,
    val tint: Int = 0,               // -50..50
    val focus: FocusMode = FocusMode.CONTINUOUS,
    val focusDiopters: Float = 0f,
    val zoom: Float = 1f,
    val flash: FlashMode = FlashMode.OFF,
    val aeLock: Boolean = false,
    val awbLock: Boolean = false,
    /** Chosen f-number on a variable-aperture lens (0 = the lens default, exposure left to the camera). */
    val aperture: Float = 0f,
    /**
     * App-metered values used for the "auto" half of a priority mode (S: ISO, P with fixed ISO: shutter, A: both)
     * while the camera's own AE is off. 0 = not metered yet (the last AE value is used).
     */
    val meterIso: Int = 0,
    val meterExposureNs: Long = 0L,
    /** Flash brightness in pro modes, 0 = the camera's default, else a fraction of the lens's top level (Android 15+). */
    val flashStrength: Float = 0f,
    /** Video: shutter given as an angle (0 = as a time). The exposure time follows the frame rate, see [ShutterAngle]. */
    val shutterAngle: Float = 0f,
) {
    val manualExposure: Boolean get() = !isoAuto || !shutterAuto || aperture > 0f
    /** Some of ISO / shutter is left to the app's own metering (a priority mode). */
    val appMetered: Boolean get() = manualExposure && (isoAuto || shutterAuto)
}

data class PhotoSettings(
    val format: PhotoFormat = PhotoFormat.JPEG,
    val aspect: Aspect = Aspect.R4_3,
    val jpegQuality: Int = 97,
    val hiRes: Boolean = false,
    val processing: Processing = Processing.NATURAL,
    val timerSec: Int = 0,
    /** Night mode look: true = bright (Pixel-like), false = natural, darker night. */
    val nightBright: Boolean = true,
    /** Front camera photos saved mirrored, as seen in the preview (Pixel / Galaxy default). */
    val frontMirror: Boolean = true,
    /** Screen flash for the front camera when the flash is on / auto in the dark. */
    val screenFlash: Boolean = true,
    /** Save where the photo / video was taken (GPS) in the file. */
    val location: Boolean = false,
    /** Look for QR codes in the viewfinder (photo mode). */
    val qrScan: Boolean = true,
    /** EXIF Artist / Copyright written into every JPEG (blank = not written). */
    val artist: String = "",
    val copyright: String = "",
)

data class VideoSettings(
    val width: Int = 3840,
    val height: Int = 2160,
    val fps: Int = 30,
    val codec: VideoCodec = VideoCodec.HEVC,
    val bitrate: BitrateLevel = BitrateLevel.HIGH,
    val hdr10: Boolean = false,
    val stabilization: Stabilization = Stabilization.STANDARD,
    val tone: ToneProfile = ToneProfile.STANDARD,
    val audio: AudioInput = AudioInput.CAMCORDER,
    val externalMic: ExternalMic = ExternalMic.AUTO,
    val processing: Processing = Processing.NATURAL,
    /** Bake the colour filter into the video. Off = clean camera output (direct path, supports 10-bit). */
    val filterInVideo: Boolean = true,
    /** Seconds between key frames (GOP). Shorter = easier editing / scrubbing, longer = smaller files. */
    val keyframeSec: Float = 1f,
    val speed: VideoSpeed = VideoSpeed.NORMAL,
    /** Slow motion: size and capture rate (0 = the best the lens offers, see [SlowMotion.pick]). */
    val slowW: Int = 0,
    val slowH: Int = 0,
    val slowFps: Int = 0,
    /** Time-lapse: seconds between two frames of the clip. */
    val lapseSec: Float = 1f,
    /** 프로 동영상: own bitrate in Mbps (0 = the [bitrate] level). */
    val customMbps: Int = 0,
    /** Recording level in dB on top of what the microphone gives. */
    val audioGainDb: Int = 0,
)

/** Volume-key shortcuts. Zoom and EV repeat while the key is held. */
enum class KeyAction(val label: String) {
    ZOOM_IN(tx("확대")), ZOOM_OUT(tx("축소")), SHUTTER(tx("촬영·녹화")), NEXT_MODE(tx("다음 모드")), PREV_MODE(tx("이전 모드")),
    EV_UP("EV +"), EV_DOWN("EV −"), FLIP(tx("전·후면 전환")), FLASH(tx("플래시 전환")), SYSTEM(tx("시스템 볼륨"));
    val repeats: Boolean get() = this == ZOOM_IN || this == ZOOM_OUT || this == EV_UP || this == EV_DOWN
}

/** One-tap settings for both volume keys. */
enum class KeyPreset(val label: String, val up: KeyAction, val down: KeyAction) {
    ZOOM(tx("줌"), KeyAction.ZOOM_IN, KeyAction.ZOOM_OUT),
    SHUTTER(tx("촬영"), KeyAction.SHUTTER, KeyAction.SHUTTER),
    MODE(tx("모드 변경"), KeyAction.NEXT_MODE, KeyAction.PREV_MODE),
    EV(tx("노출 보정"), KeyAction.EV_UP, KeyAction.EV_DOWN),
    SYSTEM(tx("시스템 볼륨"), KeyAction.SYSTEM, KeyAction.SYSTEM),
}

/** What holding the shutter does in the photo modes. */
enum class ShutterHold(val label: String, val desc: String) {
    QUICKTAKE(tx("동영상 촬영"), tx("누르는 동안 동영상을 찍습니다 (QuickTake). 누른 채 오른쪽 자물쇠로 밀면 손을 떼도 계속 녹화")),
    BURST(tx("연속 촬영"), tx("누르는 동안 한 장씩 계속 찍습니다 (합성 없이 빠르게)")),
    JOYSTICK(tx("조이스틱"), tx("누른 채 움직이면 셔터가 조이스틱이 됩니다. 위·아래와 좌·우에 맡길 기능(줌 · 노출 보정 · ISO · 셔터 속도 · 초점 · 색온도)은 따로 고르며, 많이 밀수록 빠르게 바뀝니다. 손을 떼면 제자리로 돌아옵니다 (촬영 안 함, 바꾼 값은 유지)")),
    HALF_PRESS(tx("반셔터"), tx("누르면 초점·노출을 잠그고, 손을 떼면 찍습니다 (DSLR 반셔터). 셔터 밖으로 밀어 떼면 취소")),
    NONE(tx("끔"), tx("꾹 눌러도 한 번 누른 것과 같습니다")),
}

/** What one axis of the shutter joystick drives (ISO, shutter, focus and colour temperature only in the pro modes). */
enum class JoyAxis(val label: String, val short: String) {
    ZOOM(tx("줌"), tx("줌")), EV(tx("노출 보정"), "EV"), ISO("ISO", "ISO"), SHUTTER(tx("셔터 속도"), tx("셔터")), FOCUS(tx("초점"), tx("초점")), WB(tx("색온도"), tx("색온도")), NONE(tx("없음"), ""),
}

/** What sliding the shutter does in the photo modes (one choice per direction). */
enum class ShutterSwipe(val label: String) {
    BURST(tx("연속 촬영")), VIDEO(tx("동영상 고정 녹화")), TIMER(tx("3초 타이머")), ZOOM(tx("밀어서 줌")), FLIP(tx("전·후면 전환")), NONE(tx("없음"));
}

data class AssistSettings(
    val grid: Boolean = true,
    val level: Boolean = true,
    /** Vertical level (forward / back tilt) and the top-down crosshair. */
    val levelPitch: Boolean = true,
    val histogram: Boolean = true,
    val peaking: Boolean = false,
    val zebra: Boolean = false,
    val zebraLevel: Int = 95,
    /** What the volume keys do (each key on its own); default = zoom in / out. */
    val volUp: KeyAction = KeyAction.ZOOM_IN,
    val volDown: KeyAction = KeyAction.ZOOM_OUT,
    /** Shutter gestures (photo modes): hold, and slides toward the gallery (left), the flip button (right) and the viewfinder (up). */
    val shutterHold: ShutterHold = ShutterHold.NONE,
    /** Shutter joystick: what pushing up / down and left / right drives. */
    val joyVertical: JoyAxis = JoyAxis.ZOOM,
    val joyHorizontal: JoyAxis = JoyAxis.EV,
    /** Shutter slides: off by default (the shutter stays put and acts as a plain button); turned on in 촬영 보조. */
    val swipeLeft: ShutterSwipe = ShutterSwipe.NONE,
    val swipeRight: ShutterSwipe = ShutterSwipe.NONE,
    val swipeUp: ShutterSwipe = ShutterSwipe.NONE,
    /** Unlock options: try camera ids the OS does not list. */
    val probeHiddenLenses: Boolean = false,
    /** Unlock options: stream lenses hidden inside the logical multi-camera directly. */
    val usePhysicalLenses: Boolean = true,
    /** Unlock options: offer common video modes the camera did not advertise. */
    val forceUnlistedModes: Boolean = false,
    /** Shutter / recording sounds played by this app. */
    val shutterSound: Boolean = true,
    /** Round AE/AF lock button on the viewfinder (long-press on the picture locks too). */
    val aeafButton: Boolean = true,
    /** 자동 종료: close RealCam after this many minutes without a touch or key (0 = never; not while recording etc.). */
    val autoOffMin: Int = 5,
    /** 자동 회전: also turn the window (system screenshots / recordings come out the way the phone is held). */
    val windowTurn: Boolean = true,
    /** Shutter sound follows the skin (synthesized tones) instead of the phone's own. */
    val skinSound: Boolean = true,
    /**
     * Mode set: false = 일반 (야간·사진·동영상·프로·프로 동영상, Galaxy-style mode bar above the shutter),
     * true = 전문 (스마트·일반·P·Av·Tv·M + 야간·동영상·프로 동영상, a mirrorless / DSLR-style mode dial).
     */
    val expertModes: Boolean = false,
    /** What the gallery button (next to the shutter) opens. */
    val galleryTap: GalleryTap = GalleryTap.APP,
    /** How a photo is opened from RealCam: another app, or RealCam's own viewer drawn in the theme's style. */
    val photoOpen: PhotoOpen = PhotoOpen.VIEWER,
    /** 화면비 가이드: crop lines (2.39:1, 4:5, 9:16 …) over the viewfinder; the file is not cropped. */
    val frameGuide: FrameGuide = FrameGuide.NONE,
    /** Bluetooth remotes / earphone buttons (play-pause, headset hook) press the shutter; the focus key half-presses. */
    val remoteKeys: Boolean = true,
    /** 발열 경고: warn when the phone runs hot, and end a recording cleanly before the system has to. */
    val heatWarn: Boolean = true,
    /** 알림바 / 내비게이션 바 숨기기, each on its own (both on = how RealCam always was). */
    val hideStatusBar: Boolean = true,
    val hideNavBar: Boolean = true,
    val gridType: GridType = GridType.THIRDS,
    /** 안전 영역: 90 % (action) and 80 % (title) frames. */
    val safeArea: Boolean = false,
    val peakColor: PeakColor = PeakColor.RED,
    val peakLevel: PeakLevel = PeakLevel.NORMAL,
    /** 폴스 컬러: brightness shown as colours (never recorded). */
    val falseColor: Boolean = false,
    /** Video modes: left / right level meter with peak hold, also before recording. */
    val audioMeter: Boolean = false,
    /** Video modes: strip with timecode, space left, battery and temperature. */
    val statusStrip: Boolean = false,
    val timecode: TimecodeMode = TimecodeMode.OFF,
    /** LUT shown in the video modes ("" = none), and whether it is baked into the recording. */
    val lut: String = "",
    val lutInVideo: Boolean = false,
    val lutAmount: Float = 1f,
)

/** 화면비 가이드 (framing lines). [ratio] = width / height of the picture as the phone is held. */
enum class FrameGuide(val label: String, val ratio: Float) {
    NONE(tx("없음"), 0f),
    CINEMA("2.39:1", 2.39f),
    FLAT("1.85:1", 1.85f),
    WIDE("16:9", 16f / 9f),
    SQUARE("1:1", 1f),
    PORTRAIT("4:5", 0.8f),
    STORY("9:16", 9f / 16f),
}

/**
 * 실험실 (settings › 실험실): experiments and limit-lifting options, every one off by default.
 * The film ones only act on the classic themes; forced 스냅샷 / SLR follow [dev.procam.ui.Skin.snapOk] / [dev.procam.ui.Skin.slrOk].
 */
data class LabSettings(
    /** 엑스퍼트: digital zoom draws 28·35·50·75 frame lines on the wide picture instead of zooming it. */
    val frameZoom: Boolean = false,
    /** 스냅샷 on themes that do not have it (not the camera family). */
    val forceSnap: Boolean = false,
    /** SLR (전문 set) on themes that do not have it (not the classic family, not RealCam 심플). */
    val forceSlr: Boolean = false,
    /** Classic themes: a roll holds [rollSize] shots (half frame twice as many, instant an 8-shot pack); then change the film. */
    val filmRoll: Boolean = false,
    val rollSize: Int = 24,
    /** Classic themes: wind the film on after every shot before the next one. */
    val filmWind: Boolean = false,
    /** Classic themes with a roll: the gallery thumbnail stays hidden until the roll is finished (현상 기다리기). */
    val develop: Boolean = false,
    /** Extra film-lab filter presets (실험실 category). */
    val labPresets: Boolean = false,
    /** 🧪 흔들림이 멈추면 촬영: the shutter waits (up to 3 s) until the gyroscope says the phone is steady. */
    val steadyShot: Boolean = false,
    /** 🧪 소리로 촬영: a loud sound (clap, "cheese!") presses the shutter in the photo modes; listens with the mic. */
    val soundShutter: Boolean = false,
    /** 🧪 인터벌 중 화면 어둡게: the screen dims while interval shooting runs and nobody touches it. */
    val intervalDim: Boolean = false,
    /** 🧪 뷰파인더 최대 밝기: this window at full brightness while RealCam is on screen (the phone's brightness setting is untouched). */
    val maxBright: Boolean = false,
    /** 🧪 녹화 중 성능 유지 · 발열 예보: sustained performance mode on the window while recording + thermal headroom warning. */
    val perfHold: Boolean = false,
    /** 🧪 시스템: window / transition animation scales 0 while RealCam is on screen (SystemLabs, WRITE_SECURE_SETTINGS). */
    val sysAnim: Boolean = false,
    /** 🧪 시스템: 방해 금지 (priority only) while recording (SystemLabs, notification policy access). */
    val sysDnd: Boolean = false,
)

enum class GalleryTap(val label: String, val desc: String) {
    APP(tx("갤러리 앱"), tx("휴대폰의 갤러리 앱을 엽니다")),
    LATEST(tx("최근 사진"), tx("RealCam으로 마지막에 찍은 사진(또는 동영상)을 바로 엽니다")),
}

enum class PhotoOpen(val label: String, val desc: String) {
    VIEWER(tx("RealCam 뷰어"), tx("테마 모양의 RealCam 뷰어로 DCIM/RealCam의 사진을 최신순으로 넘겨 봅니다")),
    EXTERNAL(tx("외부 앱"), tx("갤러리 등 다른 앱으로 엽니다")),
}

/** Live readout from capture results (shown as the "A" values in pro mode). */
data class LiveInfo(
    val iso: Int = 0,
    val exposureNs: Long = 0,
    val focusDiopters: Float = 0f,
    val kelvin: Int = 0,
    val aperture: Float = 0f,
    val focalMm: Float = 0f,
    val afState: Int = 0,
    val aeState: Int = 0,
)

// ------------------------------------------------------------------ tweaks (GCam-style low-level options)

/** Camera2 processing blocks that can be left to the device, turned off, or forced to high quality. */
enum class IspBlock(val label: String) { DEFAULT(tx("기기 기본")), OFF(tx("끄기")), HIGH(tx("고품질")) }

enum class Antibanding(val label: String) { AUTO(tx("자동")), HZ50("50Hz"), HZ60(tx("60Hz (한국)")), OFF(tx("끄기")) }

enum class ToneMapTweak(val label: String, val desc: String) {
    DEFAULT(tx("기기 기본"), tx("삼성 ISP 톤 커브")),
    SRGB("sRGB", tx("표준 sRGB 곡선 – 덜 꾸민 대비")),
    REC709("Rec.709", tx("방송 표준 곡선 – 약간 밝은 중간톤")),
    GAMMA22(tx("감마 2.2"), tx("순수 감마 – 가장 평탄함")),
    HIGH(tx("고품질"), tx("ISP 고품질 톤맵")),
}

enum class Deghost(val label: String, val factor: Float) {
    LOW(tx("약하게 (노이즈 최소)"), 1.6f),
    NORMAL(tx("보통"), 1.25f),
    HIGH(tx("강하게 (움직임 우선)"), 0.9f),
}

data class Tweaks(
    /** Multi-frame merge for photos: aligned burst averaging (like HDR+), no AI. */
    val merge: Boolean = true,
    val mergeFrames: Int = 8,
    /** Stops of underexposure for the burst; recovered by tone mapping to protect highlights. */
    val hdrEv: Float = 1f,
    val deghost: Deghost = Deghost.NORMAL,
    /** Let the ISP denoise each burst frame (normally off: the merge itself removes noise). */
    val ispNrBeforeMerge: Boolean = false,
    val shading: IspBlock = IspBlock.DEFAULT,
    val hotPixel: IspBlock = IspBlock.DEFAULT,
    val aberration: IspBlock = IspBlock.DEFAULT,
    val distortion: IspBlock = IspBlock.DEFAULT,
    val antibanding: Antibanding = Antibanding.AUTO,
    val toneMap: ToneMapTweak = ToneMapTweak.DEFAULT,
    /** Allow the photo viewfinder to drop to 15 fps in the dark for a brighter, cleaner preview. */
    val lowLightPreview: Boolean = false,
    /** One shutter press = several separate files at different exposures / focus distances. */
    val bracket: Bracket = Bracket.OFF,
    /** Auto exposure never goes above this ISO (0 = no limit); the shutter gets longer instead. */
    val isoCap: Int = 0,
    /** Auto exposure never uses a shutter longer than this (0 = no limit); ISO goes up instead (sharper hand-held). */
    val maxShutterNs: Long = 0L,
    /** Interval shooting: seconds between photos (0 = off) and how many (0 = until stopped). */
    val intervalSec: Int = 0,
    val intervalCount: Int = 0,
)

enum class Bracket(val label: String, val evSteps: List<Float> = emptyList(), val focusSteps: Int = 0) {
    OFF(tx("끔")),
    EV3_1(tx("노출 3장 ±1"), listOf(0f, -1f, 1f)),
    EV3_2(tx("노출 3장 ±2"), listOf(0f, -2f, 2f)),
    EV5_1(tx("노출 5장 ±2"), listOf(0f, -1f, 1f, -2f, 2f)),
    FOCUS5(tx("초점 5장"), focusSteps = 5),
    FOCUS10(tx("초점 10장"), focusSteps = 10),
}

/** Exposure arithmetic for brackets and auto-ISO limits (unit tested). */
object ExposureMath {
    /** [iso]·[exp] shifted by [ev] stops: shutter first, ISO makes up what the shutter range cannot. */
    fun shift(iso: Int, exp: Long, ev: Float, isoMin: Int, isoMax: Int, expMin: Long, expMax: Long): Pair<Int, Long> {
        val product = iso.toDouble() * exp * Math.pow(2.0, ev.toDouble())
        val e = (exp * Math.pow(2.0, ev.toDouble())).toLong().coerceIn(expMin, expMax)
        val i = Math.round(product / e).toInt().coerceIn(isoMin, isoMax)
        return i to e
    }

    /**
     * Auto exposure with limits: shutter no longer than [maxExp] (ISO rises instead), ISO no higher than [isoCap]
     * (then the shutter gets longer again, up to [maxExp] or, with no shutter limit, [hardMaxExp]; when both limits
     * bind the photo comes out darker). 0 = no limit.
     */
    fun limit(iso: Int, exp: Long, isoCap: Int, maxExp: Long, isoMin: Int, isoMax: Int, expMin: Long, expMax: Long, hardMaxExp: Long = 250_000_000L): Pair<Int, Long> {
        val product = iso.toDouble() * exp
        var e = exp
        var i = iso.toDouble()
        if (maxExp > 0 && e > maxExp) { e = maxExp; i = product / e }
        if (isoCap > 0 && i > isoCap) { i = isoCap.toDouble(); e = maxOf(e, minOf((product / i).toLong(), if (maxExp > 0) maxExp else hardMaxExp)) }
        return Math.round(i).toInt().coerceIn(isoMin, isoMax) to e.coerceIn(expMin, expMax)
    }

    /**
     * One step of the app's own metering for priority modes (camera AE off). [luma] is the mean preview brightness
     * (sRGB 0..1), [evStops] the exposure compensation. Free variables move so the scene lands on mid grey:
     * only ISO free (S), only shutter free (P with a fixed ISO), or both (A: shutter first up to [handheldNs], then ISO).
     * Returns null when the change would be smaller than ~1/8 stop (no request churn).
     */
    fun meter(
        iso: Int, exp: Long, luma: Float, evStops: Float, isoFree: Boolean, expFree: Boolean,
        isoMin: Int, isoMax: Int, expMin: Long, expMax: Long, handheldNs: Long,
    ): Pair<Int, Long>? {
        if (!isoFree && !expFree) return null
        val lin = Math.pow(luma.coerceIn(0.004f, 1f).toDouble(), 2.2)
        val target = 0.18 * Math.pow(2.0, evStops.toDouble())
        var factor = (target / lin).coerceIn(0.25, 4.0)
        factor = Math.pow(factor, 0.7)                       // damped: the next preview frame corrects the rest
        if (abs(Math.log(factor) / Math.log(2.0)) < 0.125) return null
        val product = iso.toDouble() * exp * factor
        var i = iso.toDouble()
        var e = exp.toDouble()
        when {
            isoFree && !expFree -> i = product / e
            !isoFree && expFree -> e = product / i
            else -> {
                i = isoMin.toDouble(); e = product / i
                if (e > handheldNs) { e = handheldNs.toDouble(); i = product / e }
                if (i > isoMax) { i = isoMax.toDouble(); e = min(product / i, expMax.toDouble()) }
            }
        }
        val out = Math.round(i).toInt().coerceIn(isoMin, isoMax) to e.toLong().coerceIn(expMin, expMax)
        return if (out == (iso to exp)) null else out
    }

    /** Focus distances (diopters) for a focus bracket, near to far. */
    fun focusSteps(minFocusDiopters: Float, n: Int): List<Float> =
        if (n <= 1 || minFocusDiopters <= 0f) listOf(0f) else List(n) { k -> minFocusDiopters * 0.95f * (1f - k.toFloat() / (n - 1)) }
}

// ------------------------------------------------------------------ video size picker (resolution × aspect)

/**
 * Resolution class of a video size: the first picker row. Classed by the short side, so 4K 16:9 (3840×2160),
 * 4K 4:3 (2880×2160) and 4K 1:1 (2160×2160) are all "4K" and differ only in the aspect row.
 */
enum class VideoRes(val label: String, val minShort: Int) {
    R8K("8K", 4320), R4K("4K", 2160), QHD("QHD", 1440), FHD("FHD", 1080), HD("HD", 720);

    companion object {
        fun of(w: Int, h: Int): VideoRes? { val s = minOf(w, h); return entries.firstOrNull { s >= it.minShort } }
    }
}

/**
 * Splits the camera's video sizes into two simple choices – resolution and aspect – instead of one long list
 * ("4K", "4K 1:1", "4K 4:3" …). Works on plain (width, height) pairs so it can be unit tested without Android.
 */
object VideoPick {
    fun aspectOf(w: Int, h: Int): Aspect? {
        val r = maxOf(w, h).toFloat() / minOf(w, h)
        return Aspect.entries.firstOrNull { abs(r - it.ratio) / it.ratio < 0.03f }
    }

    /** Resolutions that exist in any aspect, largest first. */
    fun <T> resolutions(items: List<T>, size: (T) -> Pair<Int, Int>): List<VideoRes> =
        items.mapNotNull { val (w, h) = size(it); if (aspectOf(w, h) == null) null else VideoRes.of(w, h) }.distinct().sortedBy { it.ordinal }

    /** Aspects available at [res]. */
    fun <T> aspects(items: List<T>, res: VideoRes, size: (T) -> Pair<Int, Int>): List<Aspect> =
        items.filter { val (w, h) = size(it); VideoRes.of(w, h) == res }.mapNotNull { val (w, h) = size(it); aspectOf(w, h) }
            .distinct().sortedBy { listOf(Aspect.R16_9, Aspect.R4_3, Aspect.R1_1).indexOf(it) }

    /**
     * The size for ([res], [aspect]): the largest one of that class and shape. If the shape does not exist at that
     * resolution, 16:9 (then any) of the same resolution; if the resolution does not exist, the closest smaller one.
     */
    fun <T> pick(items: List<T>, res: VideoRes, aspect: Aspect, size: (T) -> Pair<Int, Int>): T? {
        fun area(t: T) = size(t).let { it.first.toLong() * it.second }
        val avail = resolutions(items, size)
        val r = if (res in avail) res else avail.firstOrNull { it.ordinal >= res.ordinal } ?: avail.lastOrNull() ?: return null
        val same = items.filter { val (w, h) = size(it); VideoRes.of(w, h) == r && aspectOf(w, h) != null }
        return same.filter { val (w, h) = size(it); aspectOf(w, h) == aspect }.maxByOrNull(::area)
            ?: same.filter { val (w, h) = size(it); aspectOf(w, h) == Aspect.R16_9 }.maxByOrNull(::area)
            ?: same.maxByOrNull(::area)
    }
}

/** 화면 방향: the app turns with the phone, stays portrait / landscape, or does what the theme says. */
enum class ScreenOrient(val label: String) { AUTO(tx("자동 회전")), PORTRAIT(tx("세로 고정")), LANDSCAPE(tx("가로 고정")), THEME(tx("테마를 따라감")) }
