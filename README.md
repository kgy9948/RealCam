<div align="center">

# 📷 RawEye

(옛 이름: RealCam · formerly RealCam)

**AI 보정 없이 "찍힌 그대로" — Camera2를 직접 다루는 안드로이드 프로 카메라**
*A Camera2 pro camera for Android that keeps photos honest: math, not scene AI*

![Android](https://img.shields.io/badge/Android-13%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)
![Camera2](https://img.shields.io/badge/API-Camera2-1A73E8)
![Version](https://img.shields.io/badge/version-1.6.1-orange)
![Tested](https://img.shields.io/badge/tested%20on-Galaxy%20S24%20Ultra-1428A0?logo=samsung&logoColor=white)
![UI](https://img.shields.io/badge/UI-한국어%20%7C%20English-blue)
![License](https://img.shields.io/badge/license-MIT-green)
![Made with Claude](https://img.shields.io/badge/made%20with-Claude%20Code-D97757)

<img src="screenshots/v100_slr_info.png" width="23%"> <img src="screenshots/v100_theme_mirage.png" width="23%"> <img src="screenshots/v100_realconnect_panel.png" width="23%"> <img src="screenshots/v100_en_photo.png" width="23%">

**[🌐 웹사이트](https://kgy9948.github.io/RawEye/)** · **[⬇ APK 다운로드](https://github.com/kgy9948/RawEye/releases/latest)**

[기능](#-기능) · [스크린샷](#-스크린샷) · [설치](#-설치) · [사용법](#-사용법) · [직접 빌드](#-직접-빌드) · [변경 사항](CHANGELOG.md) · [English](#-english)

</div>

> [!NOTE]
> **AI로 만든 프로젝트입니다.** 이 앱의 코드 · 문서 · 웹사이트는 Anthropic의 AI 모델 **Claude(Claude Code)**를 사용해 만들었고, 작성자가 방향을 정하고 직접 써 보며 다듬었습니다.
> *Built with AI: the code, docs and website were created with Claude (Claude Code) by Anthropic, directed and tested by the author.*

> [!NOTE]
> 기본 촬영은 장면 인식 · AI 보정 없이 **정렬 + 평균, 톤 커브, 색 변환** 같은 수학적 처리만 씁니다.
> 스마트 촬영 · AI 최대 · 가상 조리개처럼 이름에 드러난 기능을 고를 때만 제조사 처리나 기기 안 학습 모델을 씁니다.
> 미리보기 · 사진 · 동영상이 모두 같은 GPU 셰이더를 쓰므로 **화면에 보이는 그대로 저장**됩니다.

> [!IMPORTANT]
> 1.0.0부터 버전 번호를 새로 시작합니다(이전 마지막 버전 1.6.0). 같은 서명 키라서 1.6.0 위에 그대로 업데이트되고, 설정과 프리셋도 이어집니다.

---

## ✨ 기능

### 1.0.0 하이라이트

| | |
|---|---|
| 🌐 **한국어 / English** | 설정 › 디자인 › 언어: 휴대폰 설정 따라 · 한국어 · English. 휴대폰이 한국어가 아니면 처음부터 English |
| 🎞️ **SLR · 스냅샷 모드** | 화면에는 촬영 정보만, 셔터를 **꾹 누르는 동안만** 실시간 화면, 떼면 촬영, 누른 채 옆으로 밀면 취소. SLR(카메라 테마 · RawEye PRO, 전문 모드)은 P · Av · Tv · M, 스냅샷(클래식 테마)은 자동 + EV · 플래시. 줌 · 렌즈 선택 그대로, 처음 켜면 조작법 안내 |
| 🎨 **테마 28종** | 색만이 아니라 배치 · 버튼 · 줌 · 모드 다이얼 · 빠른 설정 · 셔터음 · 설정 화면 · 시작 애니메이션이 테마마다 통째로 바뀝니다 |
| 📡 **RealConnect** | 같은 Wi-Fi · 핫스폿의 다른 휴대폰 · 태블릿에서 이 카메라 화면을 보고 셔터 · 녹화 · 모드 · 줌 · ISO · 셔터 · WB · 초점 · 필터 조작 (4자리 코드 또는 QR). DISP로 라이브 / 정보 / 촬영 정보 / 최근 사진. 뷰어 **실험실**(포커스 피킹 · 지브라 · 히스토그램 · 격자 · 좌우 반전 · 두 손가락 줌 · 끊김 진동 · 원격 인터벌, 모두 기본 꺼짐)과 **정보 · 업데이트** 탭, 버전이 다르면 업데이트 안내 |
| 🖼️ **사진 꾸미기** | 워터마크 5종 · 촬영 정보 스트랩 5종 · 프레임 5종을 저장할 때 JPEG에 넣습니다 (RAW는 그대로) |
| 🔒 **AE/AF 잠금 버튼** | 뷰파인더 옆 버튼으로 마지막에 누른 곳의 초점 · 노출 고정 / 해제 |
| 🔄 **회전** | 패널이 이전 모습과 겹쳐지며 한 번에 돌고, 다 돈 뒤 창 전체가 따라 돌아 시스템 스크린샷도 든 방향대로. 자동 · 세로 · 가로 · 테마 따라 |
| 🧪 **실험실** (1.0.4) | 설정 › 디자인 다음. 모든 기능은 처음에 꺼져 있습니다. 스냅샷 · SLR 모드 강제 사용(클래식 테마는 SLR, 카메라 테마는 스냅샷 불가), 필름 카메라 체험(클래식 테마: 12 · 24 · 36장 롤, 다 찍으면 다이얼을 크랭크처럼 되감거나 밀어서 필름 교체, 한 장마다 필름 감기, 현상 기다리기), 실험실 필터 5종, 화각 프레임 줌과 렌즈 제한 해제 |
| 🖋️ **새 테마** (1.0.4) | 미라지 클래식(초기 미러리스 화면 · 소프트 키 · 파워 줌 바 · 컨트롤 휠), 아틀리에(Claude Edition · 아이보리 종이와 테라코타 · 연필 셔터음) |
| 🔲 **화각 프레임 줌** (1.0.3) | 엑스퍼트 테마의 35 · 50mm 디지털 줌은 화면을 넓은 화각 그대로 두고 흰 프레임선으로 찍힐 범위만 보여 줍니다(바깥은 살짝 어둡게). 사진은 그 화각으로, 망원 렌즈가 맡는 75mm는 그대로 확대. 1.0.4부터 실험실에서 켭니다 |
| 🔔 **새 버전 알림** (1.0.1 · 1.0.2) | GitHub에 새 릴리스가 나오면 설정 버튼에 빨간 점, 설정 맨 위에 업데이트 안내와 [설치] 버튼(앱 안에서 받아 서명 확인 후 Android 설치 화면). 설정 › 정보에서 끄기 · 바로 확인, 기기 정보는 보내지 않음 |
| 🔓 **잠금 화면에서 쓰기** (1.5.0) | 휴대폰을 잠근 채로 열어 촬영. 이번에 찍은 것만 보이고 예전 사진 · 공유 · 설정은 잠금 해제를 먼저 묻습니다. 켜 두면 앱 아이콘 · 측면(전원) 버튼 · 잠금 화면 바로가기 · 빠른 설정 타일 어느 쪽으로 열어도 잠금 해제를 묻지 않습니다(1.6.1). 설정 › 촬영 보조 › 잠금 화면에서 켜고(기본 꺼짐), 여는 방법이 순서대로 적혀 있습니다. 휴대폰 제조사가 바로가기에 잠금 해제를 정해 둔 경우는 앱이 바꿀 수 없습니다. 에뮬레이터에서 확인했고 갤럭시에서는 아직 확인하지 못했습니다 |
| 🎬 **전문가 녹화 도구** (1.4.0) | 셔터 각도, 폴스 컬러 · 안전 영역 · 격자 5종 · 피킹 색, LUT(.cube) 미리보기와 녹화에 입히기, 좌우 오디오 미터 · 녹음 음량, 타임코드, 슬로 모션 · 타임랩스, 초점 · 줌 A↔B 이동. 프로 동영상의 셔터 위 도구 줄에서 필요할 때만 펼칩니다 |
| 📱 **알림바 · 내비게이션 바 숨기기** (1.4.0) | 설정 › 디자인 › 시스템 바에서 따로 켜고 끕니다. 숨기면 화면을 넓게, 보이면 단추가 비켜납니다 |
| ⏻ **자동 종료** | 3 / 5(기본) / 10분 조작이 없으면 닫기. 녹화 · 인터벌 · 타이머 · 저장 · RealConnect 중에는 닫지 않음 |

### 전체 기능

| 구분 | 내용 |
|---|---|
| 모드 | 일반: 야간 / 사진 / 동영상 / 프로 / 프로 동영상 · 전문: 스마트 / 일반 / P / Av / Tv / M (+ 카메라 테마 · RawEye PRO의 SLR, RawEye 심플은 일반 모드만) / 야간 / 동영상 / 프로 동영상 · 클래식 테마: 스냅샷 (실험실에서 다른 테마에도 스냅샷 · SLR 추가) |
| 테마 | RawEye UI 4 · 모바일 UI 5 · 카메라 UI 9 · 클래식 UI 7 · 데스크톱 UI 3. 테마마다 다른 모드 다이얼(휠 · 윗면 다이얼 · 눈금 · 드럼 · 유리 렌즈)과 설정 화면 |
| 가상 조리개 | f/1.4–f/16, 기기 안 피사체 분리 + 초점 거리 기반 배경 흐림(JPEG) |
| 녹화 프리셋 | 유튜브 · 릴스/숏츠/틱톡용 기본 프리셋, 추가 · 공유 코드 · 삭제 |
| 수동 제어 | ISO, 셔터(1/8000 ~ 30초, 동영상은 각도로도), EV, 화이트밸런스(프리셋 + 켈빈 2000–10000K + 틴트), 초점(C-AF/S-AF/MF), AE/AF 잠금 |
| 정밀 WB | 센서 자체 색 보정 데이터(DNG와 같은 데이터)로 켈빈 → 채널 게인 계산 |
| 사진 | JPEG / RAW+JPEG / RAW(DNG), 4:3 · 1:1 · 16:9, 초고해상도, JPEG 품질, 타이머, 플래시(밝기 조절은 지원 기기에서), 사진 꾸미기 |
| 처리 | 자연스럽게(최소 NR, 샤프닝 OFF, 기본) / 표준 / AI 최대 |
| 동영상 | 기기가 여는 모든 해상도 · 프레임(최대 8K / 120fps), HEVC · H.264 · AV1(하드웨어 인코더가 있을 때), 비트레이트 직접 입력, 10-bit HLG HDR, Log/플랫 톤, LUT, 슬로 모션(렌즈가 열어 줄 때) · 타임랩스, OIS · EIS · 강력 보정, 48kHz 스테레오 AAC · 녹음 음량, 타임코드 트랙 |
| 저장 | 휴대폰(DCIM/RawEye) / 휴대폰 + 선택한 폴더 / 선택한 폴더만(USB · SD · 클라우드 앱 폴더), RawEye 뷰어 |
| 필터 | 기본 · 필름 · 흑백 · 컬러 포인트 프리셋 + 룩 편집기, 내 프리셋 저장 · 공유 |
| 합성 · 트윅 | 멀티프레임 정렬 · 평균, HDR, 고스트 제거, ISP 트윅, 노출 · 초점 브라케팅, 인터벌 촬영, 자동 ISO 상한 · 최저 셔터 |
| 보조 | 격자 5종, 안전 영역, 화면비 가이드, 수평계 · 수직계, 히스토그램, 포커스 피킹(색 · 감도), 제브라, 폴스 컬러, 오디오 미터, 상태 표시(남은 공간 · 배터리 · 온도), 볼륨 키 단축키, 셔터 길게 누르기 / 밀기 동작, 렌즈 버튼(mm로 고르기), 자동 종료 |

---

## 📸 스크린샷

| SLR 모드 (촬영 정보) | SLR 조작법 안내 | 스냅샷 모드 | 셔터를 누르는 동안 |
|:-:|:-:|:-:|:-:|
| <img src="screenshots/v100_slr_info.png" width="200"> | <img src="screenshots/v100_slr_tutorial.png" width="200"> | <img src="screenshots/v100_snap_info.png" width="200"> | <img src="screenshots/v100_slr_peek.png" width="200"> |
| **테마: 미라지** | **테마: 엑스퍼트** | **테마: 인스턴트** | **테마: 글래스** |
| <img src="screenshots/v100_theme_mirage.png" width="200"> | <img src="screenshots/v100_theme_expert.png" width="200"> | <img src="screenshots/v100_theme_instant.png" width="200"> | <img src="screenshots/v100_theme_glass.png" width="200"> |
| **RealConnect 촬영 정보** | **사진 꾸미기** | **English UI** | **English 설정** |
| <img src="screenshots/v100_realconnect_panel.png" width="200"> | <img src="screenshots/v100_mark.png" width="200"> | <img src="screenshots/v100_en_photo.png" width="200"> | <img src="screenshots/v100_en_settings.png" width="200"> |
| **전문 모드 다이얼** | **가상 조리개 (Av)** | **녹화 프리셋** | **룩 편집기** |
| <img src="screenshots/v16_02_expert_dial.png" width="200"> | <img src="screenshots/v16_06b_Av_virtual.png" width="200"> | <img src="screenshots/v16_10b_video_presets.png" width="200"> | <img src="screenshots/04_editor.png" width="200"> |

> 스크린샷은 Robolectric + Roborazzi UI 스냅샷 테스트로 만든 화면입니다(카메라 미리보기는 검은 화면).

---

## 📥 설치

1. [Releases](https://github.com/kgy9948/RawEye/releases/latest)에서 `RawEye-<버전>.apk`를 받습니다.
2. 휴대폰에서 열고 "출처를 알 수 없는 앱 설치"를 허용합니다.
3. 카메라 · 마이크 권한을 허용합니다. 결과물은 `DCIM/RawEye`에 저장되고 갤러리에 바로 보입니다.

또는 PC에서:

```powershell
adb install -r RawEye-1.6.1.apk
```

> [!TIP]
> 처음 실행하면 **설정 → 기기 카메라 정보**를 확인하세요. 제조사가 서드파티 앱에 열어 준 기능(8K, 4K120, 200MP, 10-bit, Log 톤 커브, 제조사 확장 등)이 그대로 표시됩니다.

## 🕹️ 사용법

| 하고 싶은 것 | 방법 |
|---|---|
| 처음 설정 다시 | 설정 → 디자인 → 시작 (또는 설정 → 정보) → **처음 설정 다시** (언어 · 테마 · 권한 · 사진 형식 · 동영상 화질 · 저장 위치 · 셔터음 · 리모컨 · 실험실) |
| 알림바 · 내비게이션 바 | 설정 → 디자인 → **시스템 바** (숨긴 바는 가장자리를 쓸면 잠깐 나타남) |
| 전문가 녹화 도구 | 프로 동영상 → 셔터 위 **화면 보조 · LUT · 오디오 · 초점 · 줌 이동**. 각도는 셔터 칸 → **각도** |
| 슬로 모션 · 타임랩스 | 동영상 모드의 빠른 설정 → **속도** (또는 설정 → 동영상 → 촬영 속도) |
| 언어 바꾸기 | 설정 → 디자인 → 언어 (바꾸면 앱이 다시 시작) |
| 테마 바꾸기 | 설정 → 디자인 (목록 / 격자 보기) |
| 모드 세트 바꾸기 | 설정 맨 위 **촬영 모드 구성** → 일반 모드 / 전문 모드 |
| SLR · 스냅샷 | 셔터를 꾹 누르면 실시간 화면 → 떼면 촬영, 누른 채 옆으로 밀면 취소(세로로 들면 좌 · 우, 가로로 들면 위 · 아래). 정보 칸을 누르고 ◀ ▶로 값 변경 |
| RealConnect | 설정 → RealConnect, 두 기기 모두 RawEye · 같은 Wi-Fi, 코드 4자리 또는 QR |
| 사진 꾸미기 | 설정 → 사진, 또는 빠른 설정의 **꾸미기** |
| 배경 흐림 | 전문 모드 Av · M의 조리개 칸 (처음 한 번 모델 다운로드) |
| 렌즈 직접 고르기 | 줌 버튼 끝의 렌즈 버튼 |
| AE/AF 잠금 | 뷰파인더 옆 잠금 버튼, 또는 화면 길게 누르기 |

---

## 🛠️ 직접 빌드

**필요한 것**: JDK 17+, Android SDK 35 (Android Studio 최신 버전이면 충분)

```powershell
git clone https://github.com/kgy9948/RawEye.git
```
```powershell
cd RawEye
```
```powershell
./gradlew assembleRelease
```

- 결과물: `app/build/outputs/apk/release/app-release.apk`
- 서명 키는 저장소에 없습니다. 키가 없으면 **디버그 키로 서명**되므로 공식 APK 위에 업데이트 설치는 되지 않습니다(기존 앱을 지우고 설치).

### 테스트

```powershell
./gradlew testDebugUnitTest
```

JVM 단위 테스트와 Robolectric/Roborazzi UI 스냅샷(`app/build/ui-snapshots/`)을 돌립니다. 영어 화면만 따로 보려면:

```powershell
./gradlew testDebugUnitTest -Plang=en --tests "dev.procam.UiSnapshotTest.enScreens"
```

### 번역

화면 글자는 한국어 원문을 `tx("…")` / `txf("…{0}…", 값)`으로 감싸고, 영어는 `app/src/main/assets/i18n/en.tsv`(한국어 → 영어, 탭 구분, 줄바꿈은 `\n`)에서 찾습니다. 표에 없는 문장은 한국어로 보입니다.

### 프로젝트 구조

```text
camera/  LensCaps · CameraEngine · BurstMerger · Night · PhotoMark(사진 꾸미기) · VirtualAperture · VideoPresets · Models
gl/      EglCore · FilterProgram(공용 색 셰이더) · PreviewRenderer · PhotoFilterProcessor
media/   VideoRecorder · MediaStoreSaver · FolderSink · RealCamMedia · QrScanner · LocationTracker
remote/  RealConnect (RemoteHost · RemoteProto · 뷰어)
filter/  필터 파라미터 · 필름 프리셋 · PresetCodec(공유 코드)
ui/      Compose 화면 (테마 Skins*, 촬영 화면, 설정 프레임, RealConnect DISP, 오버레이, NaturalFrame 회전)
I18n.kt  언어 선택 · tx / txf
```

---

## ⚠️ 알려진 한계

* 펌웨어(카메라 HAL)가 막아 둔 기능은 일반 앱이 풀 수 없습니다. 이 앱은 **기기가 Camera2로 여는 범위 안에서** 모든 것을 끌어 씁니다.
* 셔터음: Camera2 앱은 셔터음을 직접 재생하므로 RawEye에서 끌 수 있습니다. 무음 촬영은 타인의 동의 없는 촬영에 쓰면 안 됩니다.
* 멀티프레임 합성은 JPEG(초고해상도 아님)에서 동작합니다. RAW / 초고해상도 / 플래시 촬영은 단일 프레임입니다.
* 초고해상도 사진에는 메모리 문제로 필터가 적용되지 않습니다. 사진 꾸미기는 큰 사진을 줄여서 넣습니다.
* 가상 조리개는 JPEG에만 적용됩니다. Google Play 서비스가 없는 기기에서는 쓸 수 없습니다.
* 플래시 밝기는 Android 15 이상 + 제조사 지원이 필요합니다.
* SLR · 스냅샷 모드에서도 볼륨 키와 RealConnect 셔터는 바로 찍습니다(누르고 있는 동작이 없으므로).
* 슬로 모션은 렌즈가 빠른 프레임을 일반 앱에 열어 줄 때만 고를 수 있고, 120fps 이상의 고속 전용 모드에서는 노출이 자동입니다. 1.4.0의 슬로 모션 · AV1은 실제 기기에서 아직 확인하지 못했습니다.
* LUT는 10-bit HDR과 슬로 모션 파일에는 입힐 수 없습니다(화면에만 보임).
* 영어 번역은 앱 화면 문구 전체를 담았지만, 아직 실제 기기에서 모든 화면을 확인하지는 않았습니다.

---

## 🌐 English

**RawEye** is a Camera2 camera app for Android (built and tested on the Galaxy S24 Ultra). The UI is available in **Korean and English**:
Settings › Design › Language (follows the phone by default; English from the start when the phone isn't set to Korean).
By default it uses only well-defined math (multi-frame align + average, tone curves, colour matrices, film grain) and no scene AI;
the preview, photos and videos share one GPU shader, so what you see is what is saved.

- **First-run setup** (1.3.0): language, theme, permissions (with what each is for), shooting modes, photo format, shutter sound, video quality, storage location, remote shutter, lenses and Labs (system tuning keeps its warnings), then a summary. Every step can be skipped; reopen it from Settings › Design › Start or Settings › About › Run setup again.
- **Use on the lock screen** (1.5.0, off by default): shoot while the phone stays locked. Only what you just shot is visible; older photos, sharing and settings ask for the unlock first. Once on, the app icon, the side (power) button, a lock screen shortcut and the Quick Settings tile all open it without the unlock (1.6.1). Turn it on in Settings › Shooting assist › Lock screen, where each way is explained step by step. Where the phone maker demands an unlock for a shortcut, no app can change that. Checked on the emulator, not yet on a Galaxy.
- **Professional filming tools** (1.4.0): shutter angle, false colour, safe area, five grids, peaking colours, .cube LUTs (preview or baked in), left/right audio meter and recording level, timecode track, slow motion where the lens allows it, time-lapse, and smooth focus/zoom moves between two points. They open from one row above the pro-video shutter. Slow motion and AV1 have not been checked on a real phone yet.
- **System bars** (1.4.0): hide the status bar and the navigation bar separately in Settings › Design; the layout uses the space or moves clear of the bars.
- **SLR & Snapshot modes**: the screen shows only shooting info; the live picture appears only while you hold the shutter. Let go to shoot, slide sideways while holding to cancel. SLR (camera themes and RawEye PRO, expert set) has P / Av / Tv / M; Snapshot (classic themes) is auto + EV / flash. Zoom and lens buttons keep working; a how-to card appears the first time.
- **Labs** (1.0.4, Settings › after Design, everything off by default): force Snapshot / SLR on themes without them (classic themes can't use SLR, camera themes can't use Snapshot); a film-camera experience on the classic themes (12 / 24 / 36-shot rolls, rewind the mode dial like a crank or swipe to change film, wind after every shot, wait for developing); 5 Labs filters; frame-line zoom and the lens unlock options.
- **New themes** (1.0.4): Mirage Classic (early-mirrorless screen, soft keys, power-zoom bar, control wheel) and Atelier (Claude Edition: ivory paper and terracotta, pencil shutter sound).
- **Frame-line zoom** (1.0.3, a Labs option since 1.0.4): on the Expert theme, 35 · 50 mm digital zoom keeps the full view on screen and draws a white frame (outside dimmed) for what the photo will hold; 75 mm, covered by the telephoto, zooms the picture as before.
- **28 themes** that change the whole camera screen: layout, buttons, zoom, mode dial, quick panel, shutter sound, settings screen and launch animation.
- **RealConnect**: view and control this camera from another phone or tablet running RawEye on the same Wi-Fi / hotspot (4-digit code or QR), with live, info-only and recent-photo screens, plus viewer Labs (focus peaking, zebra, histogram, grid, mirror, pinch zoom, remote interval) and a version check between the two devices.
- **Photo marks**: watermarks, info straps and frames baked into the JPEG (RAW untouched).
- **Full manual control**: ISO, shutter (1/8000–30 s), EV, Kelvin white balance from the sensor's own calibration, MF / AF, an AE/AF lock button.
- **Video**: every size and frame rate the device exposes (up to 8K / 120 fps), HEVC / H.264, 10-bit HLG, Log, OIS / EIS, recording presets with share codes.
- **Virtual aperture** (optional), volume-key shortcuts, auto-off, film / B&W / colour-point filters and a look editor.

Install `RawEye-1.6.1.apk` from Releases. Since 1.0.1 the app tells you when a newer release is out (red dot on the settings button); since 1.0.2 its Install button downloads, checks and installs it. Build with `./gradlew assembleRelease` (JDK 17+, SDK 35); without the release keystore the APK is debug-signed.
Version numbers restarted at 1.0.0 after 1.6.0; it installs over 1.6.0 and keeps your settings.

---

## 📄 라이선스 · License

[MIT](LICENSE) · Galaxy, Samsung은 Samsung의 상표입니다. 이 프로젝트는 Samsung · Google과 관련이 없습니다.
