# RawEye 변경 사항

## 1.6.2 (2026-12-26) — Android 개발자 확인 안내 · Android developer verification notice
* 앱을 아이콘으로 열면 Google 의 'Android 개발자 확인' 제도를 알려 주는 안내가 나옵니다. 이번만 닫기 · 다음 업데이트까지 닫기 · 평생 보지 않기 중에서 고르고, 설정에서 다시 볼 수 있습니다. 잠금 화면 카메라 · 측면 버튼으로 열 때는 나오지 않습니다

---
* A notice about Google's Android developer verification appears when the app opens. Close it once, until the next update or for good; Settings can bring it back. It never appears on the lock screen camera or when a button opens RawEye

## 1.6.1 (2026-12-26) — 잠금 화면에서 바로 열기 · Straight from the lock screen
* **잠금 해제를 묻던 문제를 고쳤습니다**: '잠금 화면에서 쓰기'를 켜 두었는데도 앱 아이콘 · 측면(전원) 버튼 · 잠금 화면 바로가기로 열면 휴대폰이 먼저 잠금 해제를 물었습니다. RawEye가 이미 켜져 있으면 아무것도 열리지 않기도 했습니다. 이제 어느 쪽으로 열어도 잠근 채로 바로 카메라가 열립니다. 홈 화면 아이콘과 버튼 설정은 그대로 쓰면 됩니다.
* **꺼져 있으면 한 번만 묻습니다**: 잠금을 푼 뒤 '잠금 화면에서 바로 찍기를 켤까요?'를 한 번 묻고, 처음 설정에도 같은 단계가 생겼습니다. 휴대폰을 손에 든 사람은 누구나 찍을 수 있게 되므로 처음에는 여전히 꺼져 있습니다.
* **여는 방법을 순서대로 적었습니다**(설정 › 촬영 보조 › 잠금 화면): 빠른 설정 타일, 갤럭시 측면 버튼, 갤럭시 잠금 화면 바로가기, 그 밖의 휴대폰. 앱이 바꿀 수 없는 것도 함께 적었습니다.
* **잠긴 동안 보이는 것은 그대로입니다**: 이번에 찍은 것만 보이고, 원래 앱 화면은 잠금 화면 위에 나타나지 않습니다.
* 다른 앱이 동영상 카메라를 열면 동영상 모드로 열립니다. 권한 안내 화면의 글자가 밝은 테마에서도 잘 보입니다.
* 확인 범위: Android 에뮬레이터(PIN 설정)에서 배포용 APK로 확인했습니다. 갤럭시에서는 아직 확인하지 못했습니다.

---
* **No more unlock request**: with 'Use on the lock screen' on, opening RawEye from its icon, the side (power) button or a lock screen shortcut still made the phone ask for the unlock first, and if RawEye was already running nothing opened at all. Every way in now opens the camera right away while the phone stays locked. Home screen icons and button settings keep working as they are.
* **Asked once when it is off**: after the unlock RawEye asks once whether to turn it on, and the first-start setup has the same step. It still starts off, because anyone holding the phone could shoot.
* **The ways to open it, step by step** (Settings › Shooting assist › Lock screen): Quick Settings tile, Galaxy side button, Galaxy lock screen shortcut, other phones, and what no app can change.
* **What is visible while locked has not changed**: only what you just shot, and the normal app screen never appears over the lock screen.
* When another app opens the video camera, RawEye starts in the video mode. The permission screen is readable in light themes too.
* What was checked: the release APK on the Android emulator with a PIN. Not yet checked on a Galaxy.

## 1.6.0 (2026-12-25) — 새 이름 RawEye · New name: RawEye
* **이름이 RawEye로 바뀌었습니다** (옛 이름 RealCam). 설정과 기록은 그대로 이어집니다. 찍은 사진과 앨범(DCIM/RealCam), 필터, 프리셋 코드도 그대로 쓰고, 옛 이름의 휴대폰과도 RealConnect로 계속 연결됩니다. 새로 설치한 휴대폰은 DCIM/RawEye에 저장합니다.
* **새 아이콘 · 시작 화면 · 색**: 심플 테마의 강조 색을 새 아이콘에 맞췄습니다. 다른 테마는 그대로입니다.
* **업데이트한 뒤 다시 켜기**: 업데이트가 끝나면 앱을 다시 엽니다. 휴대폰이 막으면 알림으로 알려 줍니다. 설정에서 끌 수 있습니다.

---
* **RealCam is now called RawEye.** Settings and history carry over, with your photos and album (DCIM/RealCam), filters and preset codes. RealConnect still works with phones that have the old name. New installs save to DCIM/RawEye.
* **New icon, start animation and colour** for the Simple theme. The other themes are unchanged.
* **Reopen after updating**: the app opens again when an update is finished, or shows a notification if the phone blocks that. You can turn it off in settings.

## 1.5.0 (2026-12-22) — 잠금 화면에서 쓰기
* **잠금 화면에서 쓰기**(설정 › 촬영 보조 › 잠금 화면, 기본 꺼짐): 휴대폰을 잠근 채로 RealCam을 열어 사진과 동영상을 찍습니다. 휴대폰 잠금은 그대로이고, Android가 카메라 앱에 제공하는 정식 방법만 씁니다.
* **여는 방법**: 빠른 설정 타일(설정의 [빠른 설정에 타일 추가]) · 카메라 앱을 고를 수 있는 휴대폰의 전원 버튼 두 번과 잠금 화면 카메라 바로가기(처음 한 번 RealCam과 '항상' 선택). 제조사가 기본 카메라로 정해 둔 휴대폰에서는 바로가기를 바꿀 수 없습니다.
* **잠긴 동안에는 이번에 찍은 것만** 보고, 재생하고, 지울 수 있습니다. 예전 사진 · 공유 · 다른 앱으로 열기 · 설정 · 프리셋 편집과 가져오기 · LUT 불러오기 · QR 링크는 잠금 해제를 먼저 묻고, RealConnect는 잠긴 동안 연결을 받지 않습니다.
* 화면이 꺼지면 카메라가 닫히고 찍은 목록이 비워집니다(파일은 그대로). 녹화 중이었다면 그때까지의 영상을 저장합니다.
* 카메라 권한이 아직 없으면 잠금을 해제하고 허용하도록 안내합니다.
* 앱을 닫는 순간 저장 중이던 사진 · 영상이 사라질 수 있던 틈을 막았습니다.
* 확인 범위: Android 에뮬레이터(PIN 설정)에서 배포용 APK로 확인했습니다. 갤럭시를 비롯한 실제 휴대폰에서는 아직 확인하지 못했습니다.

---

## 1.5.0 (2026-12-22) — Use on the lock screen
* **Use on the lock screen** (Settings › Shooting assist › Lock screen, off by default): open RealCam and take photos and videos while the phone stays locked, using only what Android officially offers camera apps.
* **Ways to open it**: a Quick Settings tile ([Add Quick Settings tile] in Settings) · on phones that let you choose the camera app, pressing power twice or the lock-screen camera shortcut (pick RealCam and 'Always' once). Where the maker has fixed the shortcut to its own camera, it cannot be changed.
* **While locked you can view, play and delete only what you just shot.** Older photos, sharing, opening in other apps, settings, editing and importing presets, importing LUTs and QR links ask for the unlock first, and RealConnect accepts no connections.
* When the screen turns off, the camera closes and the list is cleared (the files stay). A running recording is saved up to that point.
* Without the camera permission it asks you to unlock and allow it.
* Closed a gap where a photo or video still being saved could be lost as the app closed.
* What was checked: the release APK on the Android emulator with a PIN. Not yet checked on a Galaxy or any other real phone.

## 1.4.0 (2026-12-22) — 전문가 녹화 도구 · 알림바 / 내비게이션 바 숨기기
* **알림바 숨기기 · 내비게이션 바 숨기기**(설정 › 디자인 › 시스템 바): 이제 따로 켜고 끕니다. 기본은 지금까지처럼 둘 다 숨김입니다. 숨기면 그 자리를 미리보기와 조작부가 쓰고, 보이게 하면 단추가 바나 카메라 구멍에 가리지 않게 비켜납니다(세로 · 가로 · 뒤집힌 가로, 제스처 · 3버튼). 숨긴 바는 가장자리에서 쓸면 잠깐 나타나고, 다른 앱에 다녀와도 설정이 유지됩니다.
* **프로 동영상 도구 줄**: 셔터 바로 위 조절판에 화면 보조 · LUT · 오디오 · 초점/줌 이동이 생겼습니다. 누를 때만 펼쳐지고 기본 화면은 그대로입니다.
* **셔터 각도**: 동영상에서 셔터를 시간(1/60초) 대신 각도(180°)로 고릅니다. 프레임을 바꾸면 시간이 따라 바뀝니다.
* **화면 보조**: 폴스 컬러(범례 포함), 안전 영역(90% · 80%), 격자 5종(3분할 · 황금비 · 4분할 · 십자 · 대각선), 피킹 색 5가지와 감도 3단계, 좌우 오디오 미터, 상태 표시(남은 공간 · 녹화 시간 · 배터리 · 온도 · 발열). 모두 기본 꺼짐이며 파일에는 남지 않습니다.
* **LUT**: .cube 파일(1D · 3D)을 불러와 동영상 화면에 입혀 봅니다. 녹화에 입힐지는 따로 고르고 세기도 조절합니다. Log 촬영용 'RealCam Log → Rec.709'가 들어 있습니다.
* **촬영 속도**: 슬로 모션(렌즈가 60fps 넘는 프레임을 앱에 열어 줄 때만)과 타임랩스(0.5 ~ 60초 간격). 둘 다 소리 없이 기록합니다.
* **녹화**: 비트레이트 직접 입력(5 ~ 300Mbps, 기기 한도까지), 녹음 음량(-12 ~ +24dB, 녹화 중에도), 타임코드(현재 시각 · 녹화 누적 — 파일에 타임코드 트랙으로 기록), AV1(하드웨어 인코더가 있는 Android 14 이상에서만 보임).
* **초점 · 줌 이동**: 두 지점 A · B를 지정하고 1 ~ 10초에 걸쳐 부드럽게 옮깁니다. 녹화 중에도 됩니다.
* 녹화 프리셋에 속도 · 비트레이트 · 음량이 함께 저장됩니다. 예전 프리셋과 공유 코드는 그대로 읽습니다.
* 확인 범위: 화면과 녹화 파일(H.264)은 Android 에뮬레이터에서 확인했습니다. 슬로 모션 · HEVC · AV1 · 10-bit HDR과 새 도구의 조합은 실제 기기에서 아직 확인하지 못했습니다.

---

## 1.4.0 (2026-12-22) — Professional filming tools · hide the status bar / navigation bar
* **Hide status bar · Hide navigation bar** (Settings › Design › System bars) are now two separate switches. Both stay hidden by default, as before. Hidden, their space goes to the picture and the controls; shown, the buttons move clear of the bars and the camera hole (upright, sideways either way, gestures or three buttons). Swipe in from the edge to see a hidden bar for a moment; the choice survives switching apps.
* **Pro-video tool row**: monitoring, LUT, audio and focus/zoom moves sit right above the shutter. They open only when tapped, so the basic screen stays as it was.
* **Shutter angle**: pick the video shutter as an angle (180°) instead of a time (1/60 s). It follows the frame rate.
* **Monitoring**: false colour with a legend, safe area (90% · 80%), five grids (thirds · golden ratio · quarters · cross · diagonal), five peaking colours with three sensitivities, a left/right audio meter, and a status block (free space · recording time left · battery · temperature · heat). All off by default and never in the file.
* **LUT**: import .cube files (1D · 3D) and preview them in the video modes. Baking into the clip is a separate choice, with adjustable strength. 'RealCam Log → Rec.709' for Log footage is included.
* **Capture speed**: slow motion (only where the lens opens faster frame rates to apps) and time-lapse (every 0.5 – 60 s). Both are recorded without sound.
* **Recording**: custom bitrate (5 – 300 Mbps, up to the device limit), recording level (-12 to +24 dB, also while recording), timecode (time of day · record run, written as a timecode track), AV1 (shown only on Android 14+ with a hardware encoder).
* **Focus · zoom moves**: store two points A and B and glide between them over 1 – 10 s, also while recording.
* Recording presets now include speed, bitrate and level. Older presets and share codes still load.
* What was checked: screens and recorded files (H.264) on the Android emulator. Slow motion, HEVC, AV1 and 10-bit HDR together with the new tools have not been checked on a real phone yet.

## 1.3.0 (2026-12-18) — 처음 설정 새로 구성
* **처음 설정**(새로 설치했을 때 한 번)을 지금 기능과 1.1 · 1.2에 넣은 기능까지 담아 12단계로 새로 만들었습니다. 어느 단계든 [건너뛰기]로 닫을 수 있고, [이전] · [다음]으로 오가며, 마지막 [시작하기]. 아무것도 고르지 않으면 지금 기본값 그대로이고, 한 번 열린 뒤에는 중간에 닫아도 다시 뜨지 않습니다(업데이트 뒤에는 업데이트 내역만).
  1. 환영 · 언어(휴대폰 설정 / 한국어 / English — 바꾸면 새 언어로 다시 시작해 이 단계로 돌아옴)
  2. 테마 · 밝기(스탠다드 · 심플 · PRO, 라이트 / 다크 / 시스템 따라)
  3. 권한: 카메라 · 마이크 · 위치를 무엇에 쓰는지 설명과 함께, 허용 상태와 [허용] 버튼(두 번 거절하면 [설정에서 허용]). 위치 저장 스위치(기본 꺼짐)
  4. 촬영 모드 구성(일반 / 전문) 5. 사진 형식(JPEG · RAW+JPEG · RAW(DNG), 렌즈가 RAW를 주지 않으면 흐리게) · 셔터음 · 테마별 셔터음 · 들어보기
  6. 셔터 꾹 누르기 7. 동영상 화질(해상도 · 비율 · 프레임) 8. 저장 위치(휴대폰 / 휴대폰 + 폴더 / 선택한 폴더만, 폴더 선택, 남은 공간)
  9. 리모컨 셔터(블루투스 리모컨 · 이어폰 버튼, 볼륨 키 묶음) · RealConnect 안내 10. 렌즈(물리 렌즈 직접 사용) · 시작 애니메이션
  11. 실험실: 맨 위 경고, 🧪 실험 5가지(흔들림이 멈추면 촬영 · 소리로 촬영 · 인터벌 중 화면 어둡게 · 뷰파인더 최대 밝기 · 녹화 중 성능 유지, 모두 꺼짐), 시스템 튜닝 2가지는 설정 › 실험실과 똑같은 경고 상자(바꾸는 값 · 생길 수 있는 문제 · 되돌리는 법 · 필요한 권한)를 거쳐야 켜짐
  12. 요약(고른 값 한눈에, '설정에서 언제든 바꿀 수 있음')
* **설정 › 디자인 › 시작**과 **설정 › 정보**에 **처음 설정 다시**(옛 '사용법 다시 보기'를 대신). 업데이트 내역 창의 버튼도 [처음 설정 열기].
* HEIF 저장은 RealCam에 없는 형식이라 넣지 않았습니다(사진 형식은 지금 있는 JPEG · RAW+JPEG · RAW).

---

## 1.3.0 (2026-12-18) — First-run setup rebuilt
* The **first-run setup** (once, on a fresh install) is rebuilt as 12 steps covering today's features and those added in 1.1 and 1.2. Any step can be closed with [Skip], [Back] · [Next] move between steps, and the last one is [Get started]. Picking nothing keeps today's defaults; once shown it does not come back even if closed half-way (after an update only the release notes show).
  1. Welcome · language (follow phone / 한국어 / English — changing it restarts in the new language and returns to this step)
  2. Theme · brightness (Standard · Simple · PRO, light / dark / follow system)
  3. Permissions: camera, mic and location with what each is for, whether it is given and an [Allow] key ([Allow in Settings] after two refusals). Save-location switch (off by default)
  4. Shooting modes (normal / expert) 5. Photo format (JPEG · RAW+JPEG · RAW (DNG), greyed out when the lens gives no RAW) · shutter sound · theme shutter sound · preview
  6. Shutter hold 7. Video quality (resolution · aspect · frame rate) 8. Storage location (phone / phone + folder / picked folder only, folder picker, free space)
  9. Remote shutter (Bluetooth remotes · earphone buttons, volume key sets) · RealConnect note 10. Lenses (physical lenses) · launch animation
  11. Labs: the warning on top, 5 🧪 experiments (shoot when steady · sound shutter · dim during interval · max viewfinder brightness · sustained performance, all off), and the 2 system tuning labs only turn on through the same warning box as Settings › Labs (values changed · possible problems · how to undo · permission needed)
  12. Summary (your choices at a glance, 'change anything in Settings at any time')
* **Run setup again** in **Settings › Design › Start** and **Settings › About** (replaces 'Show guide again'). The release-notes sheet's button is now [Open setup].
* HEIF saving is not a RealCam format, so it was not added (the photo formats are the existing JPEG · RAW+JPEG · RAW).

## 1.2.0 (2026-12-18) — 실험실 2차: 시스템 튜닝 · 최대 밝기 · 성능 유지 · 모두 되돌리기
* **실험실 › 시스템 튜닝**(새 묶음, 모두 기본 꺼짐): 휴대폰의 시스템 설정을 잠시 바꿔 촬영에 이득을 보는 실험입니다. 켜면 먼저 경고 상자가 열려 무엇을(키 · 값 이름) 바꾸는지, 생길 수 있는 문제, 되돌리는 법, 필요한 권한을 보여 주고 [이해했고 켭니다]를 눌러야 켜집니다. 바꾸기 전 값을 따로 저장해 두었다가 끄면 그대로 써 넣습니다.
  - 🧪 화면 전환 애니메이션 끄기: RealCam이 화면에 있는 동안만 `Settings.Global` window_animation_scale · transition_animation_scale을 0으로(갤러리 · 공유 창 · 권한 창 · 키보드가 바로 열림). 나가면 원래 값으로. Android가 앱 화면에서 줄 수 없는 WRITE_SECURE_SETTINGS 권한이 필요해 PC에서 한 번 `adb shell pm grant dev.procam android.permission.WRITE_SECURE_SETTINGS`(명령 복사 버튼 있음).
  - 🧪 녹화 중 방해 금지: 녹화하는 동안만 방해 금지를 '모두 허용' → '중요 알림만'으로(알림음 · 진동이 영상에 섞이지 않게). 휴대폰의 방해 금지 예외는 그대로, 이미 방해 금지 중이면 건드리지 않음. 녹화를 멈추면 되돌립니다. 방해 금지 접근 권한이 필요합니다(권한 화면 열기 버튼).
  - 그 사이 사용자가 직접 값을 바꿨다면 그 값을 존중해 덮어쓰지 않습니다. RealCam이 강제 종료돼 값이 남았더라도 다음에 RealCam을 열거나 닫을 때 되돌립니다.
* **실험실 › 모두 되돌리기**: 시스템 튜닝 · 밝기 · 성능 실험을 모두 끄고, 저장해 둔 원래 값을 무조건 다시 써 넣습니다. 지금 RealCam이 바꿔 둔 값도 보여 줍니다. 설정 › 정보 › 모든 설정 초기화도 먼저 되돌립니다. RealCam을 지우기 전에 누르세요.
* 새 실험(기본 꺼짐, 시스템 값은 바꾸지 않음):
  - 🧪 뷰파인더 최대 밝기: RealCam 창만 최대 밝기(휴대폰 밝기 설정은 그대로). 휴대폰이 뜨거워지면(심각) 원래 밝기로 내려갑니다.
  - 🧪 녹화 중 성능 유지 · 발열 예보: 녹화하는 동안 Android의 지속 성능 모드를 요청하고(지원하는 기기), 10초마다 발열 예보를 읽어 30초 안에 성능 제한이 예상되면 알려 줍니다.

---

## 1.2.0 (2026-12-18) — Labs round 2: system tuning · max brightness · sustained performance · revert all
* **Labs › System tuning** (new group, all off by default): experiments that change phone system settings for a while to help shooting. Turning one on first opens a warning box with what changes (key and value names), possible problems, how to undo and the permission needed; it only turns on after [I understand, turn on]. The previous values are saved separately and written back when it is turned off.
  - 🧪 Turn off screen transition animations: `Settings.Global` window_animation_scale · transition_animation_scale are 0 only while RealCam is on screen (gallery, share sheet, permission dialogs and keyboard open at once); your values come back when you leave. Needs WRITE_SECURE_SETTINGS, which Android cannot grant from an app screen: run `adb shell pm grant dev.procam android.permission.WRITE_SECURE_SETTINGS` once from a PC (copy button included).
  - 🧪 Do Not Disturb while recording: Do Not Disturb goes from 'allow all' to 'priority only' just while recording (no notification sounds or vibration in the video). Your exceptions still apply; nothing is touched if Do Not Disturb is already on. Restored when the recording stops. Needs Do Not Disturb access (open-permission-screen button).
  - A value you changed yourself in the meantime is respected and not overwritten. If RealCam was force-closed and left a value changed, it is put back the next time RealCam opens or closes.
* **Labs › Revert all**: turns the system tuning, brightness and performance experiments off and always writes the saved original values back; shows what RealCam has changed right now. Settings › About › Reset all settings reverts first, too. Press it before uninstalling RealCam.
* New experiments (off by default, no system values changed):
  - 🧪 Max viewfinder brightness: only RealCam's window at full brightness (the phone's brightness setting is untouched); drops back when the phone gets hot (severe).
  - 🧪 Sustained performance · heat forecast while recording: asks Android for sustained performance mode while recording (where supported), reads the thermal forecast every 10 s and warns when throttling is expected within 30 s.

## 1.1.0 (2026-12-18) — 화면비 가이드 · 리모컨 셔터 · 남은 공간 · 발열 경고 · 촬영자 정보 · 실험실 3종
* **화면비 가이드**(설정 › 촬영 보조 › 화면): 2.39:1 · 1.85:1 · 16:9 · 1:1 · 4:5 · 9:16 틀을 찍힐 화면 위에 그리고 바깥을 어둡게 합니다. 휴대폰을 눕히면 틀도 돕니다. 파일은 자르지 않습니다.
* **블루투스 리모컨 · 이어폰 버튼**(설정 › 촬영 보조 › 조작, 기본 켜짐): 블루투스 셔터 리모컨 · 셀카봉 · 이어폰의 재생/일시정지 버튼으로 촬영 · 녹화합니다. 반셔터(초점) 키는 초점 · 노출을 잠급니다.
* **남은 저장 공간**(설정 › 저장): 남은 용량과 지금 설정으로 찍을 수 있는 사진 장수 · 동영상 길이(어림값). 1GB보다 적으면 카메라를 열 때 알려 주고, 녹화 중 300MB 아래로 내려가면 녹화를 멈추고 저장합니다. 녹화 중 남은 시간이 30분보다 적으면 녹화 표시 옆에 보입니다.
* **발열 경고**(설정 › 촬영 보조 › 화면, 기본 켜짐): 휴대폰이 뜨거워지면 알려 주고, 위험 단계에서는 녹화를 멈추고 파일을 안전하게 저장합니다.
* **촬영자 정보 (EXIF)**(설정 › 사진): 촬영자 · 저작권을 적어 두면 JPEG의 EXIF Artist · Copyright에 들어갑니다. 촬영 설정 초기화에도 남습니다.
* **실험실**: 맨 위에 경고 문구를 두고, 실험 항목 이름 앞에 🧪를 붙였습니다. 새 실험(모두 기본 꺼짐):
  - 🧪 흔들림이 멈추면 촬영: 셔터를 누르면 자이로 센서로 휴대폰이 멈추기를 기다렸다가(최대 3초) 찍습니다.
  - 🧪 소리로 촬영: 사진 모드에서 박수 · 큰 소리로 셔터를 누릅니다(3초에 한 번, 소리는 저장하지 않음).
  - 🧪 인터벌 중 화면 어둡게: 인터벌 촬영 중 5초간 손대지 않으면 화면 밝기를 최저로 내립니다.

---

## 1.1.0 (2026-12-18) — Frame guide · remote shutter · free space · heat warning · photographer info · 3 new labs
* **Frame guide** (Settings › Assist › Screen): draws a 2.39:1 · 1.85:1 · 16:9 · 1:1 · 4:5 · 9:16 frame over the picture and dims the rest; it turns with the phone. The file is not cropped.
* **Bluetooth remotes · earphone buttons** (Settings › Assist › Controls, on by default): Bluetooth shutter remotes, selfie sticks and the play/pause button of earphones take photos and start/stop recordings. A half-press (focus) key locks focus and exposure.
* **Free space** (Settings › Storage): space left and about how many photos / how much video fit with the current settings. Below 1 GB the camera warns when it opens; a recording is stopped and saved below 300 MB; under 30 minutes left, the time shows next to the recording badge.
* **Heat warning** (Settings › Assist › Screen, on by default): tells you when the phone gets hot, and at the critical level stops the recording and saves the file safely.
* **Photographer info (EXIF)** (Settings › Photo): artist and copyright are written into the EXIF Artist · Copyright of JPEGs. Kept when the shooting settings are reset.
* **Labs**: a warning at the top and 🧪 in front of every experiment. New experiments (all off by default):
  - 🧪 Shoot when steady: after the shutter press, waits (up to 3 s) for the gyroscope to say the phone is still.
  - 🧪 Sound shutter: a clap or loud sound presses the shutter in the photo modes (once every 3 s; nothing is recorded).
  - 🧪 Dim screen during interval: the screen drops to minimum brightness after 5 s without a touch while interval shooting runs.

## 1.0.6 (2026-12-11) — 통합 아이콘
* 앱 아이콘을 NAMU.LABS 통합 아이콘(Now 시리즈와 같은 디자인)으로 바꿨습니다. 홈 화면 · 앱 목록 · 테마 아이콘(Android 13+ 단색) 모두.

## 1.0.5 (2026-12-09) — 모드 다이얼 크래시 수정 · RealConnect 실험실
* 모드 다이얼(다이얼 · 휠 · 모드 띠)을 빠르게 돌려 **야간 · 스마트 모드를 지나칠 때 앱이 꺼지던 문제**를 고쳤습니다. 처리 방식이 [AI 최대]일 때 두 모드는 휴대폰 제조사의 AI 처리 세션을 여는데, 그 세션이 다 열리기 전에 다음 모드로 넘어가면 시스템 쪽에서 오류가 나 앱 전체가 닫혔습니다. 이제 세션이 다 열릴 때까지 기다렸다가 정리하고, 다이얼이 지나가기만 하는 모드에서는 세션을 열지 않습니다(멈춘 뒤 0.3초).
* **RealConnect 버전 안내**: 두 기기의 RealCam 버전이 다르면 카메라 · 뷰어 양쪽에 어느 기기를 업데이트해야 하는지 알려 줍니다. 통신 규약이 달라 연결할 수 없을 때도 "이전 버전 쪽을 업데이트하세요"라고 안내합니다.
* **RealConnect 뷰어 설정 탭**: [설정] · [실험실] · [정보 · 업데이트]. 정보 탭에서 이 기기 버전, 새 버전 확인 · 설치, 연결된 카메라의 버전을 봅니다.
* **RealConnect 실험실**(모두 기본 꺼짐, 뷰어에서만 계산 — 카메라의 사진은 그대로): 포커스 피킹, 노출 경고(지브라), 히스토그램, 3×3 격자, 좌우 반전 보기, 두 손가락 줌, 연결이 끊기면 진동, 원격 인터벌 촬영(2 · 5 · 10 · 30 · 60초).

## 1.0.4 (2026-12-09) — 실험실 · 필름 카메라 체험 · 테마 2종
* **실험실 탭**(설정 › 디자인 다음): 모든 기능은 기본으로 꺼져 있습니다. 프리셋 [필름 카메라 체험] · [모드 모두 열기] · [모두 끄기].
* **스냅샷 / SLR 모드 강제 사용**: 지원하지 않는 테마에서도 켤 수 있습니다. 단, 클래식 카메라 테마는 SLR을, 카메라 테마는 스냅샷을 쓸 수 없고, RealCam 심플은 전문 모드가 없어 SLR을 쓸 수 없습니다. 디자인 페이지의 테마마다 "추가 모드 사용 가능" · "실험실에서도 활성화 가능"을 적어 둡니다.
* **필름 컷 수 제한**(클래식 테마): 12 · 24 · 36장(하프는 두 배, 인스턴트는 8장 팩). 다 찍으면 "필름을 갈아주세요" — 모드 다이얼 테마는 되감기 크랭크를 두 바퀴 돌리고, 버튼 테마는 밀어서 새 필름을 넣으면 카운터가 0으로 돌아갑니다.
* **필름 와인딩**: 한 장 찍을 때마다 레버 · 휠 · 슬라이드 · 인화지 당기기로 감아야 다음 사진을 찍습니다. 필름 교체와 겹치지 않습니다(마지막 장 뒤에는 감지 않고 바로 교체).
* **현상 기다리기**: 롤을 다 찍을 때까지 갤러리 썸네일을 숨깁니다. **실험실 필터** 5종(만료 필름 · 크로스 프로세스 · 2스톱 증감 · 적외선 흉내 · 셀레늄 토닝).
* 엑스퍼트 화각 프레임 줌, 숨은 렌즈 ID · 물리 렌즈 강제 표시도 실험실로 옮겼습니다(화각 프레임 줌은 이제 기본 꺼짐).
* **새 테마**: 미라지 클래식(초기 미러리스 화면 · 소프트 키 · 파워 줌 바 · 컨트롤 휠), 아틀리에(Claude Edition · 아이보리 종이와 테라코타, 연필 셔터음).
* "기본" 탭이 있는 설정 화면에서도 새 버전이 있으면 탭에 점과 "기본 · 새 버전"이 표시됩니다.
* 수정: SLR · 스냅샷 정보 화면에서 ISO 값이 커서 세로 · 가로 모두 잘리던 문제(칸에 맞춰 글자가 줄어듭니다).

## 1.0.3 (2026-12-09) — 엑스퍼트 화각 프레임 줌 · PRO의 SLR
* **엑스퍼트 테마의 화각 프레임 줌**: 35 · 50mm처럼 메인 렌즈를 잘라 쓰는 디지털 줌은 화면을 넓은 화각 그대로 두고, 흰 화각 프레임선(바깥은 살짝 어둡게, 모서리에 50mm 같은 표시)으로 찍힐 범위만 보여 줍니다. 고정 렌즈 하이엔드 카메라처럼 주변을 보면서 구도를 잡을 수 있고, 사진은 그 화각으로 찍힙니다(화질은 이전과 같음). 망원 렌즈가 맡는 75mm는 화질을 위해 그대로 화면이 확대됩니다. 사진 모드에서만 쓰고, 동영상 · 녹화 중에는 예전처럼 확대됩니다.
* **RealCam PRO 테마에서도 SLR 모드**(전문 모드): 카메라 테마처럼 M 다음에 SLR이 나옵니다.
* **RealCam 심플 테마에서는 전문 모드를 고를 수 없습니다**: 심플은 야간 · 사진 · 동영상만 쓰는 일반 모드 전용이고, 설정의 [전문 모드]가 회색으로 바뀝니다. 다른 테마로 바꾸면 고른 구성이 그대로 돌아옵니다.
* 화각 키가 정확한 초점 거리로 갑니다: 엑스퍼트 · 스냅 테마에서 50을 누르면 51mm가 되던 문제를 고쳤습니다(메인 렌즈 22.4mm를 22로 반올림해 계산하던 탓).

## 1.0.2 (2026-12-08) — 업데이트 바로 설치
* **[설치] 버튼**: 새 버전 안내(설정 맨 위 · 설정 › 정보 › 업데이트)의 [설치]를 누르면 GitHub 릴리스의 APK를 앱 안에서 받아, 패키지 이름 · 버전 · 서명이 지금 RealCam과 같은지 확인한 뒤 Android 설치 화면을 엽니다. 받는 동안 진행률이 보이고, 실패하면 이유와 [다시 시도]가 나옵니다.
* 처음 한 번은 Android가 "이 출처 허용"(RealCam에서 앱 설치)을 물어봅니다. 켜고 돌아오면 이어서 설치합니다. 설치 화면에서 '업데이트'를 누르는 건 매번 직접 합니다.
* [변경 내용 보기]로 릴리스 페이지를 열 수 있습니다.

## 1.0.1 (2026-12-08) — 새 버전 알림
* **새 버전 알림**: 6시간마다 GitHub의 최신 릴리스를 확인해, 새 버전이 있으면 모든 테마의 설정 버튼에 빨간 점이 붙고 설정 첫 화면 맨 위에 "RealCam x.y.z 업데이트 · 받기" 안내가 나옵니다(누르면 릴리스 페이지). 설정 › 정보 › 업데이트에서 끄거나 바로 확인할 수 있고, 앱 · 기기 정보는 보내지 않습니다.
* 1.0.0 위에 그대로 업데이트됩니다(같은 서명 키). 이 버전부터는 다음 릴리스가 나오면 앱 안에서 바로 알려 줍니다.

## 1.0.0 (2026-12-08) — 버전 새로 시작 · English · SLR/스냅샷 · 테마 26종 · RealConnect · 사진 꾸미기
버전 표기를 1.0.0부터 새로 시작합니다(이전 마지막 1.6.0). 서명 키가 같아 1.6.0 위에 업데이트되고 설정 · 프리셋이 이어집니다.

* **English UI** (설정 › 디자인 › 언어): 휴대폰 설정 따라(기본) · 한국어 · English. 휴대폰이 한국어가 아니면 처음부터 English.
  바꾸면 앱이 다시 시작합니다. 영어로 저장한 프리셋 이름도 한국어로 돌아오면 한국어로 보입니다.
* **SLR 모드**(카메라 테마 · 전문 모드)와 **스냅샷 모드**(클래식 테마, 일반 · 전문 모드): 화면에는 RealConnect 촬영 정보처럼 정보만 보이고,
  셔터를 꾹 누르는 동안만 실시간 화면이 나옵니다. 0.25초 넘게 누른 뒤 떼면 촬영, 누른 채 셔터를 옆으로 밀면 취소
  (세로로 들면 좌 · 우, 가로로 들면 위 · 아래). SLR은 P · Av · Tv · M을 고르고 ISO · EV · WB · 초점 · 플래시를, 스냅샷은 노출 자동에 EV · 플래시만 바꿉니다.
  줌 버튼 · 렌즈 버튼은 그대로 쓰고, 처음 켜면 조작법 카드가 나옵니다.
* **테마 26종**: 색 · 배치 · 버튼 · 줌 · 모드 다이얼 · 빠른 설정 · 셔터음 · 설정 화면 · 시작 애니메이션이 테마마다 바뀝니다
  (RealCam UI · 모바일 UI · 카메라 UI · 클래식 UI · 데스크톱 UI). 화면 방향: 자동 · 세로 · 가로 · 테마 따라.
* **RealConnect**(옛 원격 뷰파인더): 같은 Wi-Fi · 핫스폿의 다른 기기에서 화면을 보고 셔터 · 녹화 · 모드 · 줌 · ISO · 셔터 · WB · 초점 · 비율 · 해상도 · 필터 조작.
  DISP: 라이브 → 라이브 + 정보 → 촬영 정보 → 최근 사진 → 설정. 뷰어 전용 설정(화질 · 프레임 · 사진 받기 · 데이터 절약 · 자동 다시 연결).
* **사진 꾸미기**: 워터마크 · 스트랩 · 프레임 각 5종을 JPEG에 넣습니다(RAW는 그대로).
* **AE/AF 잠금 버튼**, **자동 종료**(3 / 5 / 10분, 녹화 · 인터벌 · 타이머 · 저장 · RealConnect 중에는 닫지 않음), 셔터 길게 누르기 · 밀기 동작 선택, 렌즈 버튼, 초기화.
* **회전**: 패널이 이전 모습과 겹쳐지며 한 번에 돌고, 다 돈 뒤 창 전체가 따라 돕니다(설정 › 디자인 › 창도 함께 회전).
* **테마마다 다른 야간 모드 버튼 · 밝기/그림자 슬라이더**: 초점을 누르면 나오는 밝기 · 그림자 슬라이더와 "어두워요 · 야간 모드" 버튼이 테마마다 모양 · 자리(아래 · 옆 · 위) · 그림(눈금자 · 노출 레벨 · LCD 칸 · LED · 썸휠 · 유리 캡슐 · 터미널 막대 …)이 다릅니다. 스냅샷 · SLR 정보 화면에서는 야간 버튼을 숨깁니다.
* 원형 모드 다이얼(파인드 · 프리즘 · 메탈)에서 전문 모드 + 스냅샷으로 모드가 10개일 때 글자가 겹치던 문제 수정(긴 이름은 칸에 맞게 작게).
* 버그 수정
  - RealCam 뷰어에서 사진이 흐릿하고 깨져 보이던 문제(작은 썸네일 대신 화면 크기 원본으로 표시).
  - 270° 쪽으로 돌릴 때 화면이 거꾸로 잡히거나 회전이 끊기던 문제.
  - 권한을 두 번 거절한 뒤 '권한 허용'이 반응하지 않던 문제(앱 설정 화면으로 안내).
  - 셔터 조이스틱이 튀거나 제자리로 돌아오지 않던 문제.

## 1.6.0 변경 사항 — 일반/전문 모드 세트 · 가상 조리개 · 녹화 프리셋 · 볼륨 키 단축키
* **촬영 모드 구성** (설정 맨 위): **일반 모드**는 갤럭시처럼 야간 · 사진 · 동영상 · 프로 · 프로 동영상을 아래 줄에서 넘기고,
  **전문 모드**는 소니처럼 스마트 · 일반 · P · Av · Tv · M + 야간 · 동영상 · 프로 동영상을 다이얼로 돌립니다(모드마다 설명 카드).
* **가상 조리개** (사진 빠른 설정, Av · M · 프로의 조리개 칸): 조리개가 고정된 폰에서 f/1.4–f/16을 고르면
  기기 안 피사체 분리 모델(Google Play 서비스, 처음 한 번 내려받음)로 피사체를 찾고, 초점 거리로 흐림 정도를 정해 배경을 흐립니다.
  미리보기와 저장된 JPEG에 같은 셰이더를 씁니다. RAW와 동영상에는 적용되지 않고, 피사체를 못 찾으면 흐림 없이 저장합니다.
  가변 조리개 렌즈가 있는 기기는 실제 조리개를 그대로 씁니다.
* **녹화 프리셋** (동영상 빠른 설정 · 설정 → 동영상): 모드 · 해상도 · 비율 · 프레임 · 코덱 · 비트레이트 · HDR · 손떨림 보정 · 톤 · 오디오 · 처리 · 키프레임을
  한 번에 저장/적용합니다. 기본으로 **유튜브**(프로 동영상 4K 16:9 30p HEVC 높음)와 **릴스 · 숏츠 · 틱톡**(동영상 1080p 30p H.264 강력 보정, 세로로 들면 9:16)이 있고,
  내 프리셋 추가 · 공유 코드로 보내기/붙여넣어 가져오기 · 삭제 · 기본 프리셋 복원이 됩니다. 렌즈가 못 하는 값은 가장 가까운 값으로 맞추고 알려 줍니다.
* **볼륨 키 단축키** (설정 → 촬영 보조): 볼륨 위/아래에 확대 · 축소(기본) · 촬영/녹화 · 다음/이전 모드 · EV ± · 전후면 전환 · 플래시 전환 · 시스템 볼륨을 따로 지정.
* **플래시 밝기** (프로 · 전문 모드 빠른 설정): Android 15 이상에서 제조사가 단계 조절을 열어 준 기기는 20–100%로 조절합니다.
  Galaxy S24 Ultra는 Camera2에 1단계만 알려 줘서 "지원하지 않음"으로 표시됩니다.
* **첫 실행 안내 · 업데이트 소식**, 넷플릭스 스타일 시작 애니메이션(설정에서 끄기), 테마 10종 + 시스템 라이트/다크 따라가기, 더 부드러운 전환 애니메이션.
* 버그 수정: 1:1 · 4:3 4K 동영상이 FHD/QHD로 잘못 분류되던 문제(짧은 변 기준으로 판정).

## 1.5.0 변경 사항 — 회전 애니메이션 · 저장 위치 · 수직계 · AI 최대 · 트윅
* **가로/세로 전환 애니메이션**: 폰을 돌리면 버튼·패널·설정·편집기가 툭 바뀌지 않고, 기존 배치가 살짝 돌며 사라진 뒤
  새 배치가 반대쪽에서 돌아 들어옵니다(약 0.35초). 미리보기 위치와 상단 요약/아이콘 전환도 부드럽게 움직입니다.
* **저장 위치 · 클라우드** (설정 → 저장 위치 · 클라우드): 시스템 폴더 선택 화면에서 USB-C 메모리, SD카드, 폴더를 제공하는 클라우드 앱의 폴더를 고르면
  사진(합성·RAW 포함)·동영상·QuickTake를 **휴대폰 + 폴더** 또는 **선택한 폴더만**에 저장합니다. 클라우드는 “방금 찍은 사진·영상 보내기”
  (갤러리 버튼 길게 누르기)로 Google Drive·OneDrive·Dropbox 등에 바로 올리거나, Google 포토/OneDrive 폴더 자동 백업에 `DCIM/RealCam`을 켜세요.
* **슬로우 모션 제거**: 모드 줄과 설정에서 뺐습니다.
* **수직계**: 수평선 오른쪽에 앞뒤 기울기 점(±20°, 똑바로 세우면 초록). 폰을 눕혀 바닥·책상을 내려찍을 때는 십자 두 개가 나오고 겹치면 노란색이 됩니다.
  설정 → 촬영 보조에서 수평계/수직계를 따로 끌 수 있습니다.
* **AI 최대** (사진·야간 빠른 설정의 “처리”, 설정의 “처리 강도”): 기기가 Camera2 확장(삼성의 자동/HDR/야간 처리)을 앱에 열어 주면 셔터를 그 경로로 보내
  제조사 AI 노이즈 제거·HDR·야간 합성을 씁니다. 확장이 없거나 실패하면 RealCam 합성 + ISP 노이즈 제거·샤프닝·셰이딩·색수차·왜곡·핫픽셀 보정을
  모두 “고품질”로 올려 찍습니다. 동영상은 ISP 고품질 단계만 적용됩니다(동영상용 제조사 확장은 없음).
* **기본 카메라에 없는 트윅** (설정 → 트윅 · 합성 / 동영상):
  - **브라케팅**: 노출 3장 ±1·±2EV, 5장 ±2EV(HDR 병합용), 초점 5·10장(접사 포커스 스태킹용). 각 장이 `_BR1`, `_BR2`… 파일로 따로 저장되고 RAW를 켜면 DNG도 함께.
  - **인터벌 촬영**: 2초–1분 간격, 10–300장 또는 무제한. 화면 위에 “인터벌 7/30장 · 다음 3초”, 셔터를 다시 누르면 멈춤.
  - **자동 ISO 상한**(400–3200)과 **최저 셔터 속도**(1/30–1/500): 자동 노출을 유지하면서 노이즈나 흔들림 한쪽을 막습니다. 멀티프레임 합성에도 적용.
  - **동영상 키프레임 간격** 0.5/1/2/5초.
* 실기기에서 테스트하지 않은 빌드입니다. 특히 AI 최대(삼성 확장 노출 여부), 폴더 저장, 브라케팅은 S24 Ultra에서 확인이 필요합니다.

| AI 최대 | 인터벌·수직계 | 브라케팅 | 저장 위치 | 회전 중 |
|---|---|---|---|---|
| ![](screenshots/22_ai_max.png) | ![](screenshots/23_interval_level.png) | ![](screenshots/24_bracket.png) | ![](screenshots/25_storage.png) | ![](screenshots/26_rotation_mid.png) |

## 1.4.0 변경 사항 — 픽셀·아이폰 카메라의 기본 기능 + 야간 모드
* **야간 모드** (모드 줄의 "야간"): 노출을 길게(손에 들면 프레임당 최대 1/4초, 삼각대면 1초) 나눠 4–15장을 찍고
  정렬·평균한 뒤 밝기를 올립니다(AI 없이 GCam 방식 멀티프레임 합성). 촬영 전 예상 시간이 표시되고("손으로 들고 · 약 3초"),
  자이로로 폰이 1초 이상 고정되면 삼각대로 판단해 더 길게(최대 8초) 찍습니다. 촬영 중엔 남은 초·장수 링이 나옵니다.
  빠른 설정에서 밝기 "밝게 / 자연스럽게"를 고릅니다. 사진 모드에서 어두우면 "어두워요 · 야간 모드" 버튼이 뜹니다.
* **탭 밝기·그림자 슬라이더** (픽셀의 이중 노출 조절): 화면을 탭하면 초점과 함께 ☀ 밝기(노출 보정)와 ◐ 그림자 슬라이더가 4초간 나타납니다.
  그림자는 사진·영상에도 같은 셰이더로 적용됩니다. 모드를 바꾸면 초기화됩니다.
* **QuickTake** (아이폰): 사진 모드에서 셔터를 길게 누르면 바로 동영상 촬영, 손을 떼면 저장. 누른 채 오른쪽 🔒 쪽으로 밀면 손을 떼도 계속 찍고,
  셔터를 다시 누르면 멈춥니다. 미리보기 화면 그대로(비율·필터 포함, 30fps, 소리 포함) 저장됩니다.
* **동영상 일시정지 / 계속**: 녹화 중 왼쪽 버튼(⏸)으로 멈췄다 이어 찍으면 한 파일로 저장됩니다. 멈춘 시간은 파일에서 빠지고,
  이어 찍을 때는 키프레임부터 시작해 깨진 화면이 없습니다. 시간 표시도 멈춘 동안 정지합니다.
* **전면 카메라**: 사진을 미리보기에서 보이던 그대로(거울처럼) 저장(설정 → 사진 → 편의 기능에서 끌 수 있음, 재인코딩 없이 EXIF로 반전).
  **화면 플래시**: 전면에서 플래시를 켜거나 자동이면 어두울 때 화면을 최대 밝기의 흰색으로 밝혀 얼굴을 비춘 뒤 찍습니다.
* **위치 정보 저장** (기본 꺼짐): 켜면 위치 권한을 묻고 사진(JPEG·합성·DNG)과 동영상에 GPS 위치를 기록합니다. 10분 넘게 갱신 안 된 위치는 쓰지 않습니다.
* **QR 코드 인식** (기본 켜짐): 사진 모드에서 QR을 비추면 아래에 칩이 뜹니다. 링크·전화·메일·지도는 "열기", Wi-Fi는 암호 복사, 그 밖의 글은 복사.
  Google Play 서비스 없이 ZXing으로 기기 안에서만 해석합니다(10프레임마다, 즉 초당 약 3회, 800px 회색 영상).
* 넣지 않은 것(1.4.0 당시): 인물 사진 배경 흐림(1.6.0에서 선택 기능 “가상 조리개”로 추가), 베스트 샷/Top Shot, Live Photo, 파노라마 — 피사체 분리나 장면 판단 같은 AI/학습 모델이 필요해
  "AI 보정 없는 카메라" 원칙과 맞지 않거나 앱 크기·발열 대비 이득이 작아 제외했습니다.

| 야간 | 탭 밝기·그림자 | QR | QuickTake | 일시정지 |
|---|---|---|---|---|
| ![](screenshots/17_night.png) | ![](screenshots/18_tap_adjust.png) | ![](screenshots/19_qr.png) | ![](screenshots/20_quicktake.png) | ![](screenshots/21_video_paused.png) |

## 1.3.1 변경 사항
* **설정·룩 편집기가 가로로 바뀌지 않던 문제**: 1.2.2에서 스크롤 튐을 막으려고 연 방향에 고정했던 것을 되돌렸습니다.
  이제 폰을 돌리면 따라 회전하되, 폰이 0.35초 이상 그 방향으로 멈춰 있고 화면에서 손가락을 뗀 뒤에만 회전하므로
  스크롤 중 흔들려도 페이지가 뒤집히지 않습니다. 회전해도 스크롤 위치는 유지됩니다(테스트로 확인).

## 1.3.0 변경 사항
* **앱 이름 RealCam**: 패키지 ID(`dev.procam`)는 그대로라 1.2.x 위에 업데이트되고 설정·내 프리셋이 유지됩니다.
  새 사진·영상은 `DCIM/RealCam`에 저장됩니다(이전 파일은 `DCIM/ProCam`에 그대로). 예전 `ProCam:` 공유 코드도 계속 가져올 수 있습니다.
* **테마 5종** (설정 → 디자인): 라이트 · 라이트(구글 픽셀 팔레트: #0B57D0 블루, 둥근 카드) · 그레이 · 다크(기본) · 갤럭시(One UI 다크: 순검정, 블루, 큰 라운드).
  상·하단 바, 패널, 설정, 편집기, 셔터가 테마를 따르고, 사진 위에 그려지는 배율 바·수평계·히스토그램은 가독성을 위해 어두운 유리 스타일을 유지합니다.
* **컬러 포인트 필터 (한 색만 남기기)**: 필터 → **포인트** 탭에 빨강·주황·노랑·초록·하늘·파랑·보라·분홍만 8종.
  룩 편집기 → 흑백 탭에서 남길 색(0–360°), 색 범위(±6–70°), 나머지 색 지우기 강도를 조절합니다. 채도가 낮은 흰색·회색은 항상 회색으로 처리하고,
  색·채도 경계를 부드럽게 해 피부나 반사광이 깜빡이지 않습니다. 미리보기·사진·영상 모두 같은 셰이더입니다.
* **외부 마이크**: USB-C 마이크, 유선 이어폰 마이크, 라인 입력, 블루투스 헤드셋을 연결하면 자동으로 감지해 알려 주고 녹음에 사용합니다.
  설정 → 동영상 → 외부 마이크: 유선·USB 자동(기본) / 블루투스 포함 자동 / 내장 마이크만. 블루투스는 통화 음질(16kHz 모노)이라 기본에서는 제외합니다.
  녹화 표시에 마이크 아이콘이 나타납니다.
* **갤러리 버튼**: 앱을 열면 갤러리 아이콘(누르면 갤러리 앱), 촬영하면 방금 찍은 사진 1장이 미리보기로 나옵니다. RAW만 찍어도 미리보기가 나옵니다.
* **녹화 파일 길이가 비정상적으로 길던 문제 수정**: 카메라 프레임과 오디오가 서로 다른 시계(부팅 후 경과 시간 vs 깨어 있던 시간)로 기록되면
  폰이 잠들어 있던 시간만큼 오디오가 뒤로 밀려 파일 길이가 몇 시간이 되었습니다. 이제 모든 스트림을 같은 시계(MONOTONIC)로 요청하고,
  녹화기가 첫 프레임에서 시계를 다시 확인해 맞춥니다. 슬로우 모션은 실제로 들어온 프레임 속도로 늘이기 배율을 계산해,
  강제한 240fps가 실제로는 30fps였을 때 8배로 늘어지던 문제도 막았습니다.
* **1:1 가로 화면**: 폰을 눕히면 미리보기를 화면 가운데에 두어, 회전된 배율 바·패널이 미리보기와 맞게 정렬됩니다.

## 1.2.2 변경 사항
* **줌 다이얼**: 아래 배율 바를 좌우로 밀면 로그 눈금 다이얼이 나타나 0.6x~최대 배율까지 연속으로 줌합니다
  (왼쪽으로 밀면 확대, 88dp마다 2배, 배율 버튼을 지날 때 진동). 손을 떼고 1.4초 뒤 버튼으로 돌아갑니다.
  배율 버튼을 누르면 그 배율로 바로 이동합니다.
* **렌즈 선택**: 배율 바를 꾹 누르면 후면·전면 렌즈 목록이 열립니다(녹화 중에는 변경 불가).
  줌 중에는 논리 카메라(ID 0)를 우선 사용해 카메라를 다시 열지 않고 센서가 내부에서 전환됩니다.
* **렌즈 전환 시 멈춤 수정**: 이전 카메라가 완전히 닫힌 뒤 새 카메라를 엽니다(삼성 HAL은 닫히는 중에 열면 멈출 수 있음).
  미리보기 프레임이 3.5초 안에 오지 않으면 한 번 다시 열고, 그래도 안 되면 마지막으로 동작한 렌즈로 돌아가며 이유를 표시합니다.
* **렌즈 목록이 비던 문제**: 기기 정보 조회 중 예외가 나도 나머지 렌즈는 표시되도록 하고, 비어 있으면 숨김 탐색 없이 다시 찾습니다.
  앱으로 돌아올 때 자동으로 다시 찾으며, 그래도 비어 있으면 설정 → 렌즈 · 제한 해제에 원인과 "다시 찾기"가 표시됩니다.
* **설정 스크롤이 위로 튀던 문제**: 가로 화면(회전된 레이아웃)에서 플링 속도가 잘못 계산되어 멈추거나 반대로 튀던 것을 고쳤고,
  설정·룩 편집기는 연 방향으로 고정해 읽는 중 폰이 기울어도 화면이 돌아가지 않습니다. 필터 목록·렌즈 목록도 같은 수정 적용.

## 1.2.1 변경 사항
* **1:1 비율**: 빠른 설정(상단 알약) 또는 설정 → 사진 → 화면비. 센서가 정사각 출력을 직접 지원하지 않으면 4:3 전체 높이를 쓰고
  가운데를 잘라 저장합니다(합성·필터 사진 모두). 뷰파인더는 잘리는 영역을 가리고 격자도 정사각 안에 그립니다.
  RAW(DNG)는 4:3 원본, 초고해상도는 4:3으로 저장됩니다.
* **텍스트 깨짐 수정** (S24 Ultra 기본 폭 384dp + 큰 글꼴 130%에서 모든 화면 점검)
  * 한글이 단어 중간에서 줄바꿈되던 문제("멀티프/레임") → 띄어쓰기 단위로만 줄바꿈
  * 슬라이더 이름이 좁은 칸에서 두 줄로 깨지던 문제 → 이름·값을 슬라이더 위 한 줄에 배치
  * 필터 타일 이름이 잘리던 문제("UltraMax 400" → "UltraMax") → 두 줄 표시
  * 칩 목록이 화면 밖으로 튀어나가던 문제("RAW(DNG", "-2EV", "강하게 (움…") → 자동 줄바꿈
  * 기기 카메라 정보를 항목별 한 줄로 정리
* UI 테스트가 모든 화면에서 잘림·넘침·좁은 칸 줄바꿈을 자동 검사합니다(`app/build/ui-snapshots/text-report.tsv`).

## 1.2.0 변경 사항
* **멀티프레임 합성 (HDR+ 방식, AI 없음)**: 셔터 한 번에 4–15장을 같은 노출로 찍어 타일 단위로 정렬한 뒤
  움직인 부분은 제외하고 평균합니다. 노이즈가 √N만큼 줄고, 언더 노출(-0.7~-2EV)로 하이라이트를 지킨 뒤 섀도를 끌어올립니다.
  12MP 8장 합성 ≈ 0.6초(백그라운드 처리, 썸네일에 진행 표시). 설정 → **트윅 · 합성**.
* **트윅 (Camera2 ISP 블록)**: 렌즈 셰이딩·핫픽셀·색수차·왜곡 보정, 플리커(50/60Hz), 톤 커브(sRGB/Rec.709/감마 2.2/고품질),
  저조도 미리보기, 합성 전 ISP 노이즈 제거, 고스트 제거 강도. 트윅 설정 전체를 공유 코드로 내보내고 가져올 수 있습니다.
* **필름 시뮬레이션 29종**: Portra 400/160, Ektar 100, Gold 200, UltraMax 400, Superia 400, Pro 400H, Velvia 50, Provia 100F,
  K-Chrome 64, CineStill 800T(헐레이션)/50D, Tri-X 400, HP5 Plus, Delta 3200 등. 각 필름의 색·대비와 **입자(크기·거칠기·컬러 입자)** 를 따라갑니다.
  입자는 화면 높이 기준이라 미리보기·사진·영상에서 같은 크기이며, 영상은 프레임마다 새로 생성됩니다.
* **룩 편집기 · 내 프리셋**: 톤 / 색(분할 톤·영역별 채도·채널 믹서) / 그레인 / 효과(헐레이션·비네팅·선명도) / 흑백.
  저장·덮어쓰기·복제·삭제가 가능하고 **공유 코드**(`RealCam:preset:1:…`)로 메신저에 보내거나 받을 수 있습니다.
  받은 코드는 다른 앱의 "공유 → RealCam" 또는 필터 패널의 📋(클립보드 가져오기)로 추가됩니다.
* **셔터음 끄기**: 설정 → 촬영 보조 → 셔터음 · 녹화음.
* **가로 UI**: 폰을 눕히면 필터·빠른 설정·편집기·설정·정보 표시가 실제 가로 레이아웃으로 회전합니다
  (미리보기는 끊기지 않도록 액티비티는 세로 고정 — 기본 카메라와 같은 방식).

## 1.1.0 변경 사항
* **수평계**: 폰을 가로로 들어도 동작합니다(화면 방향 기준으로 수평선을 그림).
* **펀치홀 회피**: 상단 바가 카메라 컷아웃·상태 표시줄 아래에서 시작합니다.
* **UI 재디자인**: 단색 UI에 노란색 포인트 하나만 사용합니다. 상단은 설정 · 플래시 · 요약 알약(누르면 비율/형식/타이머 빠른 설정) · 필터 4개로 줄였습니다.
* **설정 카테고리화**: 사진 / 동영상 / 슬로우 모션 / 촬영 보조 / 렌즈 · 제한 해제 / 기기 카메라 정보
* **제한 해제 (루팅 없이 가능한 범위)**
  * 물리 렌즈 직접 사용: 논리 카메라 안의 초광각·망원 센서를 직접 스트리밍합니다.
  * 숨겨진 카메라 ID 탐색: OS 목록에 없는 ID 0–63을 조회합니다.
  * 미공개 해상도·프레임 강제 시도: 8K30, 4K60/120, FHD240 등을 광고 여부와 무관하게 요청합니다(기기가 거부할 수 있음).

