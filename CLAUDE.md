# RealCam — notes for continuing development

Android Camera2 camera app for the Galaxy S24 Ultra. User-facing name **RealCam**; package/applicationId stays
`dev.procam` (old name ProCam) so updates install over existing installs. UI text is Korean source + English (see i18n below); reply to the user in Korean.
Current release: 1.6.1 (versionCode 24) (version numbering restarted at 1.0.0 after 1.6.0). Tested on the user's S24 Ultra only where the
report says so — say what was not checked on device when delivering.

## Build / test
- `./gradlew compileDebugKotlin` – quick compile check.
- `./gradlew testDebugUnitTest` – JVM unit tests + Robolectric/Roborazzi UI snapshots → `app/build/ui-snapshots/`.
  Optional `-ProboOfflineDir=<dir>` points Robolectric at pre-downloaded android-all jars.
- `./gradlew lintRelease assembleRelease` – release APK, signed with `keystore/realcam.keystore`
  (alias androiddebugkey, passwords `android`, cert SHA-256 2a892247…b0af). Every shipped APK used this key; never change it.
- Ship as `RealCam-<version>.apk` in the project root (delete the previous one); verify with `apksigner verify --print-certs`.

## Layout
- `CameraViewModel.kt` – all UI state, session spec building (`buildSpec`, `extensionFor`), shutter / timer / interval logic,
  save-target handling. Kotlin init order matters: state read by `init` (pushFilter etc.) must be declared above `init`.
- `camera/CameraEngine.kt` – Camera2 session/requests: `applyCommon` (exposure, WB, focus, processing), `applyTweaks` (ISP blocks),
  `doCapture` (single shot, brackets, ISO/shutter limits), `doBurst` (YUV multi-frame merge, night), extension sessions
  (`createExtSession`, `doExtCapture`) for "AI 최대", QuickTake recording.
- `camera/Models.kt` – settings data classes (PhotoSettings, VideoSettings, Tweaks, AssistSettings, Bracket) + `ExposureMath`.
- `camera/TweakCodec.kt` – tweak share codes; new Tweaks fields need encode + decode entries. `Prefs.kt` – SharedPreferences.
- `camera/LensCaps.kt` – per-lens capabilities incl. vendor extensions (`ExtCaps`). `camera/BurstMerger.kt`, `camera/Night.kt` – merge math.
- `gl/` – shared GLSL colour pipeline for preview, video and photos. `filter/` – filter params, film presets, PresetCodec.
- `media/` – VideoRecorder (MediaCodec/MediaMuxer, pause), MediaStoreSaver (+ FolderSink copy to a SAF folder), QR, location, mics.
- `camera/VirtualAperture.kt` – 가상 조리개: ML Kit subject segmentation (Play services module, downloaded on first use)
  → mask; `radius(f, focusDiopters)`. Preview: PreviewRenderer reads a 384px frame, segments async, GL bokeh (FilterProgram
  `BokehPass`, mode 1 = background blur, mode 2 = composite). Photo: `CameraEngine.virtualMask` + PhotoFilterProcessor. JPEG only.
- `camera/VideoPresets.kt` – recording presets (built-in 유튜브 / 릴스·숏츠·틱톡, share codes `RealCam:video:1:…`).
- Volume keys: `KeyAction` / `KeyPreset` in Models.kt, `CameraViewModel.onVolumeKey`, MainActivity key hooks.
- `ui/` – Compose: CameraScreen, SettingsScreen (pages enum `Page`), Overlays (level/LevelMath, histogram…), Theme
  (`FrameAnim`/`rotateLayout` rotation animation, themes + follow system), Intro (splash, guide, RELEASE_NOTES), FilterUi, ProControls.

## i18n (Korean / English)
- Every user-visible Korean literal is wrapped: `tx("…")`, or `txf("…{0}…", a, b)` for templates (`I18n.kt`, object `L`).
  English lives in `app/src/main/assets/i18n/en.tsv` (Korean → English, tab separated, `\n` escaped). Missing key → Korean shows.
- Choice: pref "app.lang" in "procam" (0 follow phone, 1 KO, 2 EN), design page 언어 section; changing it restarts the process.
  `L.ko(s)` maps a translated string back (names saved in prefs while in English). Dates/number formats switch Locale in English.
- New strings: wrap them, then add the English line to en.tsv (the session scripts lived in the scratchpad: lex/keys/apply/merge/missing.py;
  `missing.py` lists unwrapped or untranslated literals). Keep `{0}` placeholders identical.
- Robolectric runs Korean unless `-Plang=en` (system property `realcam.lang`); `UiSnapshotTest.enScreens` covers all skins and settings
  pages in English (`en_*.png`). Long English labels: ModeSlideSwitch shrinks to 10 sp with ≥10 modes, LensCard allows 2 lines.

## SLR / 스냅샷 (hold-to-view modes)
- `CaptureMode.SLR` (`Skin.hasSlr`: camera skins + RealCam PRO, expert set, after MANUAL; `slrProgram` P/Av/Tv/M, pref "slrprog") and `CaptureMode.SNAP`
  (classic skins, normal + expert; auto + EV/flash). `mode.holdView` true for both.
- Screen: `HoldInfoScreen` (ui/RealConnect.kt) draws the DISP info panel over the viewfinder (live picture hidden) and edits through
  `RemoteHost.applyCommand` (`InfoLink`). Shutter (CameraScreen): held = `vm.peeking` (live view), release after ≥250 ms = shoot,
  push > 44 dp along the bar = cancel. Uses pointer event `uptimeMillis` (SystemClock does not move in Robolectric).
- First use: `HoldTutorial` card (Prefs "tut.<MODE>"). Volume keys / RealConnect shutter still shoot directly.
- `exposureProgram` returns `slrProgram` in SLR; `dropSlrAv()` leaves Av when the virtual aperture is UNAVAILABLE.

## Mode sets per skin / 엑스퍼트 frame zoom
- RealCam 심플 never uses the 전문 set: `vm.expertModes` = `assist.expertModes && skin != SIMPLE` (use it, not `assist.expertModes`,
  for anything the camera screen does); the stored choice stays for other skins. Settings / setup guide grey out 전문 there
  (`vm.expertModesLocked`), `setExpertModes` refuses it. Simple's modes are always 야간 · 사진 · 동영상.
- 엑스퍼트 digital zoom (`camera/FrameZoom.kt`): in still modes, not recording, a zoom > 1.01× of the lens up to 77 mm-eq AND below the
  next optical lens (`vm.frameLimit`: listed back lenses + `LensCaps.subMm`, the logical camera's own lenses, which are loaded even
  when physical lenses are not listed — the S24 Ultra's telephoto is only inside camera 0) keeps the
  PREVIEW at the lens's own view (`CameraEngine.viewZoom`, `setFrameZoom` from a snapshotFlow of `vm.frameZoomAllowed`) and
  `ExpertZoomFrame` (Skins4.kt) draws the white frame + dimmed outside + "50mm". Stills still use the real zoom
  (`applyCommon(still = true)` / `applyExt(still = true)`), ZSL off while framed (a ZSL frame would carry the preview zoom).
  Tap-to-focus maps through `viewZoom`. Test: `v28FrameZoom`. Checked on the S24 Ultra 2026-12-09: 35 · 50 are frames (still from
  the main sensor at the real zoom, strap says 50mm), 75 really zooms (a framed 75 gave a main-sensor crop: the HAL keeps the
  preview's lens for a single still). `vm.relOfMm` turns the mm keys into zoom without `mmOf` rounding (the 50 key used to land
  on 51) and keeps the lens's own key at exactly 1×.

## 실험실 (Labs) — every gimmick off by default
- `LabSettings` (camera/Models.kt, Prefs `lab.*`), `vm.lab` / `vm.updateLab` (drops a mode no longer offered, LAB filter → ORIGINAL
  when the presets go off). Page `Page.LABS` (SettingsScreen `LabsPage`) sits right after 디자인; presets 필름 카메라 체험 / 모드 모두 열기 / 모두 끄기.
- Forced modes: `Skin.snapOk(lab)` / `slrOk(lab)` (Theme.kt) feed `vm.modes`. Camera family never gets 스냅샷, classic family never SLR,
  심플 never SLR (no 전문 set). `Skin.modeNote` is the line on the design page ("추가 모드 사용 가능 …", "실험실에서도 활성화 가능 …").
- 엑스퍼트 frame zoom now needs `lab.frameZoom` (`vm.frameZoomAllowed`). 제한 해제 (hidden IDs, physical lenses) moved here from 렌즈.
- Film (classic family, `Skin.filmBody`): `filmShots` / `filmWound` persisted (`film.shots`, `film.wound`); `rollSize` (INSTANT 8-shot pack,
  HALF ×2). `filmOut` (roll full) and `needsWind` (requires `!filmOut`) never overlap: the last frame is not unwound, `loadNewFilm` winds.
  `onFilmShot` runs from the engine's onShutter; every shutter path (press, timer, interval, burst) checks `filmBlocked` → `filmNudge`.
  UI `ui/FilmLab.kt`: `FilmLabOverlay` = rewind crank dial (FIND/PRISM/METAL, `Skin.rewindDial`, 720°) or swipe card (cartridge / pack),
  wind controls lever / wheel / CERAMIC slide / INSTANT pull-print, all with a semantics click. 현상 기다리기 hides the thumbnail.
- Lab filter presets: `FilterCategory.LAB`, `FilterPresets.lab` (tab shown only with `lab.labPresets`).
- Test: `UiSnapshotTest.v29Labs` (forced modes on every skin + hold info both orientations, film flow on classic skins, Labs page, new skins).

## 1.1.0 additions
- 화면비 가이드 `AssistSettings.frameGuide` ("a.guide", `FrameGuide`), drawn by `FrameGuideOverlay` (Overlays.kt) in ViewfinderOverlays,
  inside the photo crop like the grid; ratio is width/height as held, turned for 90/270 (`vm.deviceOrientation`).
- Remote keys `assist.remoteKeys` ("a.remoteKeys", default on): `vm.onRemoteKey` from MainActivity onKeyDown/onKeyUp
  (media play/pause, headset hook → shutter; KEYCODE_FOCUS → lock at `lastAf`, released 1.5 s after key up).
- 남은 공간: `media/StorageInfo.kt` (StatFs, estimates), `vm.freeBytes` / `photosLeft` / `videoSecondsLeft`; the VM's 100 ms loop
  calls `checkStorage` every 5 s while recording (stops below `STOP_BYTES`), else every 30 s. Low-space toast in onResume.
- 발열 경고 `assist.heatWarn` ("a.heat"): PowerManager thermal listener registered in onResume / removed in onPause; SEVERE → toast
  (once a minute), CRITICAL while recording → stop and save.
- EXIF owner: `PhotoSettings.artist` / `copyright` stored as "own.artist" / "own.copyright" (not "p.", so 촬영 설정 초기화 keeps them);
  `vm.updateOwner` (no reconfigure) → `engine.exifArtist/exifCopyright`, written in `finishExif` (JPEG only; DNG untouched).
- New labs (`lab.steadyShot`, `lab.soundShutter`, `lab.intervalDim`): `steadyThen` (fast gyro average < `STEADY_RAD_S`, 250 ms, max 3 s;
  only the direct shutter path), `media/SoundTrigger.kt` (AudioRecord thread, generation counter, `SoundMath` rule; `syncSoundTrigger`
  every 500 ms + stopped when recording starts, 3 s cool-down so the shutter sound cannot retrigger), interval dimming in MainActivity
  (`dimCheck`, `vm.dimForInterval`, any touch restores). Labs page: warning box on top, 🧪 before every toggle title (outside `tx`).
- Tests: `StorageSoundMathTest`. Not checked on a phone: remote keys, thermal callbacks, sound trigger thresholds, steady wait feel.

## 1.2.0 실험실 2차 (system tuning)
- `SystemLabs.kt`: `lab.sysAnim` (Settings.Global window / transition animation scale -> "0" while MainActivity is started; animator scale left
  alone because RealCam's own panel rotation uses it; needs `adb shell pm grant dev.procam android.permission.WRITE_SECURE_SETTINGS`) and
  `lab.sysDnd` (interruption filter ALL -> PRIORITY while recording, only when it was ALL; needs notification policy access). Backups in the
  separate prefs file "syslab" (survive Prefs.clearAll); a normal restore writes back only if the value is still RealCam's, `restoreAll`
  (실험실 › 모두 되돌리기 = `vm.revertSystemLabs`, also `vm.resetAll`) always does. MainActivity `syncLabs()` runs on onStart / onStop and on a
  snapshotFlow of (lab, recording, thermal >= SEVERE).
- Window-only labs: `lab.maxBright` (BRIGHTNESS_OVERRIDE_FULL while started and not SEVERE; cooperates with the interval dimming via
  `dimBefore`), `lab.perfHold` (`setSustainedPerformanceMode` while recording when supported + `getThermalHeadroom(30)` >= 0.95 toast, checked
  every 10 s from `dimCheck`).
- UI: `SystemLabsSection` / `SysLabToggle` in SettingsScreen (warning box tags `labSysAnim*`, `labSysDnd*`, `sysLabRevert`). Tests:
  `SystemLabsTest` (Robolectric settings store / ShadowNotificationManager), `v29Labs` (warning box, revert). Not tried on a phone or emulator.

## 1.4.0 전문가 녹화 · 시스템 바
- `SystemBars.kt`: 알림바 / 내비게이션 바 hidden separately (`a.hideStatus`, `a.hideNav`, both true by default); re-applied on resume, window focus and
  setting changes. `NaturalInsets` (top/bottom/left/right of the natural frame, `turned(deg)` for rotated panels) is what every screen pads by.
- Numbers live in `camera/VideoMath.kt` (ShutterAngle, SlowMotion, LapseGate, AudioMath, Timecode, MoveMath, FalseBand; tests in CineMathTest).
  UI in `ui/CineControls.kt`; the tool row is in ProPanel (PRO_VIDEO only). `vm.proToolOpen` hides the AE/AF key while a tool is open.
- Slow motion: `buildSpec` → `VideoSpec.highSpeed` = constrained high-speed session (auto exposure only) or a normal session at ≥ 2× playback fps; stamps
  stretched by `Config.stretch`. Time-lapse: GPU path, `LapseGate` picks frames. Both without sound.
- LUT: `filter/Lut.kt` (≤ 33³ 2D strip, files in filesDir/luts); `lutInVideo` forces the GPU path, never with HLG or slow motion.
- Timecode: `media/Mp4Timecode.kt` appends a tmcd track to the finished file (nothing in it moves; the old moov becomes `free` last).
- Not checked on a real phone: slow motion, AV1, HLG with the new tools.

## 1.5.0 잠금 화면에서 쓰기
- `LockCamera.kt`: the switch (촬영 보조 › 잠금 화면, off by default) IS the enabled state of `LockCameraActivity` + `LockTileService` (both `enabled="false"` in the
  manifest), no pref. `vm.updateLockCamera`, `resetAll` turns it off.
- `LockCameraActivity : MainActivity` (`lockMode`), own task, `showWhenLocked`, view model `CameraViewModel(app, lockMode = true)`: `lockShots` = this session only, no
  `refreshLatest` from the folder, no RealConnect, no intro, no update check. Closes on SCREEN_OFF / onStop with the screen off; another onStop empties the list.
- Anything that leaves the camera must go through `LockCamera.guard(ctx)` (runs in place after the unlock: share, other apps, QR) or `LockCamera.inApp(ctx, page)`
  (carries on in MainActivity: settings, older photos, presets, LUT import). NEW `startActivity` / clipboard / delete actions on the camera screen need one of them.
- Ways in: tile (`startActivityAndCollapse`), `STILL_IMAGE_CAMERA_SECURE`, and a launcher start while locked (`toLockCamera`, for side-button "open app"; only when RealCam is not already running: Android holds onNewIntent back until the unlock). IMAGE_CAPTURE_SECURE is
  left out: Android 11+ only gives it to preinstalled cameras. Never forward to MainActivity without an unlock.
- Tests: `LockCameraTest` (Robolectric, activities left open: no GL to release), `v33LockViewer`, `v33LockSettings`.
- Emulator: `am force-stop` while the preview runs can hang the emulator's GPU (eglSwapBuffers, "Failed to find ColorBuffer"): restart the emulator. It has no HEVC encoder.

## 1.3.0 처음 설정 (first-run setup)
- `ui/SetupWizard.kt` (`SetupWizard`, shown by `IntroOverlay` for `IntroKind.GUIDE`): 12 steps, tags `setup_<step>` (welcome, look, perm, modes,
  photo, hold, video, storage, remote, lens, labs, done), summary `setupSummary`. Steps only write when the user picks; 건너뛰기 = `dismissIntro`.
  `vm.markIntroSeen()` on show (closing half-way does not bring it back). Language step: `vm.rememberSetupPage(page)` (prefs "setup.resume",
  commit) then process restart; `computeIntro` returns GUIDE while it is set, MainActivity skips the splash, `vm.takeSetupResume()` opens that page.
- Labs step reuses `SysAnimLabToggle` / `SysDndLabToggle` (SettingsScreen, same warning box + tags as the Labs page). Shared sheet parts in
  Intro.kt are internal (`Bullets`, `StyleCard`, `ThemeCard`, `SheetButton`). '처음 설정 다시' = `SetupAgainRow` (디자인 › 시작, 정보).
- No HEIF: RealCam saves JPEG / RAW+JPEG / RAW only. Tests: `v17SetupAndJoystick` (walks every step, labs stay off, summary), `v16Features`, `enScreens`.

## Themes added with Labs
- 미라지 클래식 (`MIRAGE_CLASSIC`, camera family, early-mirrorless look: soft keys, W–T power-zoom bar, control wheel) and 아틀리에
  (`ATELIER`, RealCam family, "Claude Edition": ivory paper + terracotta, serif, ink keys, PENCIL shutter tone). Code: `ui/Skins6.kt`,
  settings frames ICONMENU / NOTEBOOK in `ui/SettingsFrame3.kt`. HoldInfo panel values use `FitText` (shrinks to fit, ISO no longer cut).
- Frames with a 기본 tab show the update dot + "기본 · 새 버전" (`HomeTabDot`, `homeTabLabel` in UpdateUi.kt).

## Gotchas
- Maker extension sessions (야간 / 스마트 with AI 최대): the framework starts them on its own thread and throws there
  ("Surface was abandoned") if the session's reader is closed mid-start — that killed the app when a mode dial passed
  야간 / 스마트 (1.0.4 crash). `CameraEngine` now keeps a starting session's reader (`extStarting`) until onConfigured /
  onConfigureFailed, opens an extension session only after the mode settles (`EXT_SETTLE_MS` 300 ms), and
  `installExtensionCrashGuard()` (MainActivity) lets only that framework thread die on IAE/ISE. Test: `v30DialSpin`
  (UI only — Robolectric has no extension sessions, check on the phone).
- A `var x … private set` property generates `setX`; a public `fun setX(...)` then clashes on the JVM — use another name.
- Landscape UI is done by rotating layouts (`rotateLayout`). Since 1.0.0 the window itself turns with the phone
  (`fullSensor` in the manifest, fixed orientations set by MainActivity, seamless rotation) so system screenshots come out the way the phone is held, but `ui/NaturalFrame.kt`
  counter-rotates the whole app back into the natural portrait frame and supplies the insets at the phone's own top /
  bottom (`LocalNaturalInsets`). The viewfinder is a TextureView for that reason (a SurfaceView would not turn with it;
  Robolectric falls back to SurfaceView). Gesture loops started once (`pointerInput(Unit)`) must read `rot` through
  `rememberUpdatedState`.
- Skins: Skins.kt (first set), Skins2/3/4/5.kt (5 = INSTANT, GLASS); settings frames SettingsFrame.kt / 2 / 3 (one per skin, `setFrame`).
  Mode dial per skin: `ui/ModeDials.kt` (`Skin.dialLook`; WHEEL stays in CameraScreen's `ModeDial`).
  New skins need entries in the exhaustive `when`s (Theme palette / tone, SkinSplash, setFrame) — the compiler lists them.
- Gallery button: `ui/Viewer.kt` (`onGalleryButton`, gallery app fallbacks, RealCam viewer of DCIM/RealCam via
  `media/RealCamMedia.kt`); options `AssistSettings.galleryTap` / `photoOpen` on the 저장 page.
- 화면 방향 (`ScreenOrient`, design page): `lockedOrientation()` in NaturalFrame.kt turns the UI frame; MainActivity sets
  `requestedOrientation` to match, so screenshots agree. Photos always follow the sensor.
- 프로 동영상 in the 전문 set has P/Av/Tv/M (`videoProgram`, `exposureProgram`): use `vm.exposureProgram`, not `vm.mode`,
  for "is the shutter / aperture free" checks.
- AE/AF 잠금 버튼 (`AeAfButton` in CameraScreen, `AssistSettings.aeafButton`, `vm.toggleAeAfLock` → lock at `vm.lastAf`).
  `focusLocked` only changes through the engine callback, so Robolectric cannot see the lock.
- RealCam viewer decodes with ImageDecoder at screen size (`Picture(full = true)`): Samsung's `loadThumbnail` returns a small
  cached image that looked broken when shown full screen.
- NaturalFrame reads `view.display.rotation` during layout: the display listener arrives after the new size, and a turn to 270°
  used to get a frame laid out upside down (the rotation "끊김"). Check rotation with
  `cmd window fixed-to-user-rotation enabled` + `cmd window user-rotation lock N` and screenrecord (reset both afterwards).
- 자동 회전 (ScreenOrient.AUTO): MainActivity no longer leaves the window on fullSensor. It sets a fixed orientation from
  `vm.deviceOrientation` WINDOW_TURN_DELAY_MS (500 ms) after the app's own reading changes, i.e. after the panels have swung
  round. A seamless window turn holds the app's drawing ~70 ms ("Rotation IS seamless" in logcat with
  `cmd protolog_configuration logcat enable WM_SHELL_TRANSITIONS`); during the panel animation that showed as a hitch.
  Upside down keeps the window in portrait. At start the side the window already took is kept.
- Panel rotation (`rememberFrameAnim` / `Modifier.rotateLayout(FrameAnim)`, Theme.kt): each box records itself into a
  GraphicsLayer; on a turn every box's layer is rendered to a bitmap ("ghost"), the new layout starts turned back to where
  the old one was, and ghost + live layout swing round together while cross-fading (380 ms). History: fade-out / swap /
  fade-in paused half-way (hitch); a plain rigid turn made panels jump, because the landscape layout puts them elsewhere.
  Robolectric has no layers → no ghost there. Several boxes may share one FrameAnim (one slot each).
  The pictures are taken AHEAD of the turn: the orientation listener (SENSOR_DELAY_GAME, switch at 50°) calls
  `FrameTurn.prepare()` once the phone is 30° over; at the switch a picture < 3 s old is used, else the new layout just
  fades in. (Taking it at the switch held the start ~a frame or two — the user saw the panels hesitate.)
- Night hint + tap adjust (밝기 · 그림자 after a focus tap) are per skin: `ui/SkinHints.kt` (`nightSpec` / `adjustSpec` tables, one row per
  skin: place BOTTOM* in the column above the zoom bar, RIGHT / TOP / TOP_END float via `SkinFloatingHints`; `SkinSlider` draws 13 looks).
  New skins need a row in both `when`s. `UiSnapshotTest.v26SkinHints` fakes a dark scene through `vm.liveInfo` (internal set).
- Round mode dial (`ModeRoundDial`, FIND · PRISM · METAL): labels shrink to their arc slot (10 stops = expert set + 스냅샷); `v25RoundDial`.
- Update check: `UpdateCheck.kt` (GitHub API releases/latest of kgy9948/RealCam, every 6 h from MainActivity.onResume, prefs "upd.*",
  skipped under Robolectric). `ui/UpdateUi.kt`: `UpdateDot(inset)` wraps every skin's settings key (Box keys use `Modifier.updateDot()`),
  `UpdateBanner` sits above FrameSwitch on the first settings page; toggle + 지금 확인 on 설정 › 정보. New skins: wrap their settings key. `v27UpdateDot`.
  The dot only lights when a release tag is newer than versionName, so ship real updates as a new version with `publish.ps1 -Release`.
  설치 key (`UpdateInstall.kt`, 1.0.2): downloads the release's `.apk` asset (`UpdateCheck.latestApk`, prefs "upd.apk") to cache/update,
  checks package / newer versionCode / signing cert, then a PackageInstaller session; `UpdateInstallReceiver` (not exported) starts the
  system confirm screen. Needs REQUEST_INSTALL_PACKAGES; first time → ACTION_MANAGE_UNKNOWN_APP_SOURCES, `onResume` continues.
  Every release must carry exactly one APK asset (publish.ps1 does) or the key falls back to the release page. Checked on the phone 2026-12-08: a build labelled 1.0.1 found v1.0.2, asked for 이 출처 허용, downloaded and updated itself (installer = dev.procam).
- 창도 함께 회전 (`AssistSettings.windowTurn`, "a.winTurn", default on, design page under 자동 회전): off = window stays
  portrait and only the app turns (pre-1.0.0 behaviour), for comparing the feel.
- 자동 종료 (`AssistSettings.autoOffMin`, "a.autoOff", default 5, 0 = off): MainActivity `onUserInteraction` + a 10 s check;
  `vm.busyForAutoOff` (recording, interval, timer, saving, RealConnect viewer) keeps it open and restarts the count.
- Permission screen: after two refusals the request returns at once; the button then opens the app's settings page.
- RealConnect (was 원격 뷰파인더): DISP screens in `ui/RealConnect.kt`; gallery thumbnails are `RemoteProto.T_THUMB` frames.
- RealConnect versions (1.0.5): HELLO / AUTH carry `"app"` (versionName; blank = 1.0.4 or older) and AUTH `"v"` (protocol).
  `RemoteProto.olderApp`; camera side `vm.remoteVersionNote` (toast + 설정 status line), viewer side `VersionNote` banner with an
  업데이트 chip (`UpdateInstall.start`). A protocol mismatch names the older side.
- RealConnect viewer tabs (`ViewerTabs`: 설정 / 실험실 / 정보 · 업데이트) and Labs (`ViewerLabs`, prefs "rc.lab.*", all off):
  `remote/FrameAnalysis.kt` (peaking / zebra / 64-bin histogram from the received preview JPEG, single analyzer thread, frames
  skipped while busy), grid, mirror (taps mapped back), pinch → "zoom" command (settle=false every 60 ms, settle=true at the end),
  vibrate on unexpected drop, remote interval (viewer sends the shutter; skips video / busy). Test: `v31RealConnectLabs`.
- RealConnect viewer settings live under "rc." prefs (viewerOnly = open straight into the viewer; MainActivity redirects
  unless `EXTRA_CAMERA`). Stream quality / fps / live on-off go to the camera as the "stream" command; shots come back as
  `RemoteProto.T_SHOT` (review "preview" = 2048px, "full" = original bytes). DISP `PANEL` = info only, no live picture.
- 사진 꾸미기: `camera/PhotoMark.kt` (`PhotoMarker.render`, MarkSettings in "mark." prefs, `vm.updateMark` → `engine.mark`).
  CameraEngine bakes it into the JPEG at save time (`markJpeg` / `markBitmap`): pixels turned upright and mirrored, then EXIF
  orientation set to normal (`setUpright`) and finishExif's mirror flip skipped.
  Canvas text on the phone: Samsung's system font ignores `Typeface.create(f, BOLD)` and has no italic — use
  `Typeface.create(f, weight, italic)` and `textSkewX` for a slant (Robolectric snapshots do not show this). Checked on device 2026-12-08. RAW untouched; > 26MP is sampled down (1/2, 1/4) first.
- 초기화 (설정 › 정보 · 초기화): `Prefs.removeShooting/removePresets/clearAll`; "모든 설정" restarts the process.
- Slow motion was removed in (old) 1.5.0 on request and came back in 1.4.0 as 촬영 속도 (user asked for Blackmagic-level tools).
- Robolectric text matchers: keepAll inserts U+2060 between Hangul syllables — use `hasPlainText` in UiSnapshotTest.

- Robolectric has no Play services → 가상 조리개 is UNAVAILABLE there (Av on a fixed lens is then not selectable).
- 일반/전문 mode set (`AssistSettings.expertModes`) is chosen at the top of 설정, not on the camera screen.
- Bracketing disables the YUV merge and the vendor extension (`buildSpec`, `extensionFor`).

## Not verified on device / ideas
- Flash strength (`FLASH_STRENGTH_LEVEL`, API 35): the S24 Ultra reports single/torch max level 1 → shown as unsupported.
- Samsung real-time bokeh vendor tags (`samsung.android.control.bokehBlurStrength`) exist but are undocumented — possible
  alternative to the ML Kit virtual aperture.
- Whether Samsung exposes Camera2 extensions to third-party apps on the S24 Ultra ("AI 최대" falls back to ISP HIGH_QUALITY).
- SAF folder copy speed on USB/SD; FOLDER mode video thumbnail race (minor).
- doBurst multiplies the metered exposure by the EV compensation even though preview AE already applied it — check on device
  whether EV is doubled in merge mode.
- Download page source: `download/index.html` (claude.ai artifact; ZIP_URL points to an uploaded blob).

## 1.6.1 way in / lock screen
- `MainActivity` is only the door (launcher icon, side button, camera intents, shared text): showWhenLocked in the manifest, shows nothing, `LockCamera.route`
  decides: `CameraActivity` (full app, exported=false, NEVER showWhenLocked), `LockCameraActivity` (function on + locked) or the unlock (then `EXTRA_ASK`).
  Never rename `MainActivity` (home screens, One UI button settings, "always" choices point to it) and never give `CameraActivity` a lock-screen flag.
- Why a door: SystemUI reads showWhenLocked from the manifest before the app runs, and a stopped singleTask activity gets no onNewIntent behind the keyguard.
- Off by default on purpose: anyone holding the phone can shoot, and a second STILL_IMAGE_CAMERA_SECURE app makes Android ask for the camera app (with the
  PIN) at the power-button gesture until 'Always' is chosen. Asked once: `Prefs.lockAsked`, `vm.offerLockCamera`, setup step "lock".
