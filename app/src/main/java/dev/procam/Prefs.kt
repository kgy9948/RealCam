package dev.procam

import android.content.Context
import dev.procam.camera.*
import dev.procam.filter.FilterParams
import dev.procam.filter.PresetCodec
import dev.procam.filter.UserPreset

/** Small, explicit persistence for user choices (no reflection, survives R8). */
class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("procam", Context.MODE_PRIVATE)

    private inline fun <reified E : Enum<E>> enum(key: String, def: E): E =
        sp.getString(key, null)?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: def

    var mode: CaptureMode
        get() = enum("mode", CaptureMode.PHOTO)
        set(v) = sp.edit().putString("mode", v.name).apply()

    /** Skin (palette + camera-screen layout). Falls back to the theme saved by 1.6 and earlier. */
    var skin: dev.procam.ui.Skin
        get() = sp.getString("skin", null)?.let { n -> dev.procam.ui.Skin.entries.firstOrNull { it.name == n } }
            ?: dev.procam.ui.Skin.fromOld(sp.getString("uiTheme", null)) ?: dev.procam.ui.Skin.STANDARD
        set(v) = sp.edit().putString("skin", v.name).apply()

    var shade: dev.procam.ui.Shade
        get() = sp.getString("shade", null)?.let { n -> dev.procam.ui.Shade.entries.firstOrNull { it.name == n } } ?: when {
            sp.getBoolean("uiTheme.system", false) -> dev.procam.ui.Shade.SYSTEM
            dev.procam.ui.Skin.oldDark(sp.getString("uiTheme", null)) -> dev.procam.ui.Shade.DARK
            sp.getString("uiTheme", null) != null -> dev.procam.ui.Shade.LIGHT   // kept for users of 1.6 and earlier
            else -> dev.procam.ui.Shade.SYSTEM   // fresh install: follow the system dark/light mode
        }
        set(v) = sp.edit().putString("shade", v.name).apply()

    /** RealConnect: let viewers on the local network connect while RealCam is in front (off by default). */
    var remoteEnabled: Boolean
        get() = sp.getBoolean("remote.on", false)
        set(v) = sp.edit().putBoolean("remote.on", v).apply()

    /** The 4-digit pairing code, made once and kept until the user asks for a new one. */
    var remoteCode: String
        get() = sp.getString("remote.code", null)?.takeIf { dev.procam.remote.RemoteProto.validCode(it) }
            ?: dev.procam.remote.RemoteProto.newCode().also { sp.edit().putString("remote.code", it).apply() }
        set(v) = sp.edit().putString("remote.code", v).apply()

    /** Last camera this device viewed (host list, port, code), for one-tap reconnect. */
    var remoteLast: String?
        get() = sp.getString("remote.last", null)
        set(v) = sp.edit().putString("remote.last", v).apply()

    // ---- RealConnect viewer side (this device watches another phone)
    /** Open straight into RealConnect: the device is used only as a monitor / remote. */
    var viewerOnly: Boolean
        get() = sp.getBoolean("rc.viewerOnly", false)
        set(v) = sp.edit().putBoolean("rc.viewerOnly", v).apply()
    var rcQuality: dev.procam.RcQuality
        get() = enum("rc.quality", dev.procam.RcQuality.MID)
        set(v) = sp.edit().putString("rc.quality", v.name).apply()
    var rcFps: Int
        get() = sp.getInt("rc.fps", 15).takeIf { it in dev.procam.RC_FPS } ?: 15
        set(v) = sp.edit().putInt("rc.fps", v).apply()
    var rcSave: dev.procam.RcSave
        get() = enum("rc.save", dev.procam.RcSave.OFF)
        set(v) = sp.edit().putString("rc.save", v.name).apply()
    /** Seconds a new shot stays on screen after the shutter (0 = no review, -1 = until tapped). */
    var rcReview: Int
        get() = sp.getInt("rc.review", 0).takeIf { it in dev.procam.RC_REVIEW } ?: 0
        set(v) = sp.edit().putInt("rc.review", v).apply()
    /** Stop the live picture on screens that do not show it (촬영 정보 · 최근 사진). */
    var rcSaver: Boolean
        get() = sp.getBoolean("rc.saver", true)
        set(v) = sp.edit().putBoolean("rc.saver", v).apply()
    var rcReconnect: Boolean
        get() = sp.getBoolean("rc.reconnect", true)
        set(v) = sp.edit().putBoolean("rc.reconnect", v).apply()
    var rcKeepOn: Boolean
        get() = sp.getBoolean("rc.keepOn", true)
        set(v) = sp.edit().putBoolean("rc.keepOn", v).apply()
    /** RealConnect 실험실 toggles (viewer only, all off by default). */
    fun rcLab(key: String): Boolean = sp.getBoolean("rc.lab.$key", false)
    fun setRcLab(key: String, on: Boolean) = sp.edit().putBoolean("rc.lab.$key", on).apply()
    /** 원격 인터벌 촬영 seconds (0 = off). */
    var rcLabInterval: Int
        get() = sp.getInt("rc.lab.interval", 0)
        set(v) = sp.edit().putInt("rc.lab.interval", v).apply()

    /** 가상 조리개 f-numbers (0 = off): pro modes (Av · M · 프로) and the 사진 mode's own toggle. */
    var virtualF: Float
        get() = sp.getFloat("va.f", 0f)
        set(v) = sp.edit().putFloat("va.f", v).apply()
    var virtualFPhoto: Float
        get() = sp.getFloat("va.photo", 0f)
        set(v) = sp.edit().putFloat("va.photo", v).apply()
    /** M's own 가상 조리개 toggle (0 = off), apart from Av's f-number so visiting Av never switches it on in M. */
    var screenOrient: ScreenOrient
        get() = enum("ui.orient", ScreenOrient.AUTO)
        set(v) = sp.edit().putString("ui.orient", v.name).apply()
    /** Per-theme direction for 화면 방향 "테마를 따라감" (null = the theme's own default). */
    fun skinLandscape(s: dev.procam.ui.Skin): Boolean = sp.getBoolean("ui.land." + s.name, s.landscapeDefault)
    fun setSkinLandscape(s: dev.procam.ui.Skin, land: Boolean) = sp.edit().putBoolean("ui.land." + s.name, land).apply()

    /** 전문 set, 프로 동영상: exposure program P / Av / Tv / M (default M = everything as set). */
    var videoProgram: CaptureMode
        get() = enum("vprog", CaptureMode.MANUAL).takeIf { it in VIDEO_PROGRAMS } ?: CaptureMode.MANUAL
        set(v) = sp.edit().putString("vprog", v.name).apply()

    /** SLR mode: exposure program P / Av / Tv / M (default P). */
    var slrProgram: CaptureMode
        get() = enum("slrprog", CaptureMode.PROGRAM).takeIf { it in VIDEO_PROGRAMS } ?: CaptureMode.PROGRAM
        set(v) = sp.edit().putString("slrprog", v.name).apply()
    fun holdTutorialSeen(m: CaptureMode): Boolean = sp.getBoolean("tut." + m.name, false)
    fun setHoldTutorialSeen(m: CaptureMode) = sp.edit().putBoolean("tut." + m.name, true).apply()

    var virtualFManual: Float
        get() = sp.getFloat("va.m", 0f)
        set(v) = sp.edit().putFloat("va.m", v).apply()

    /** Settings shown in RealCam's own frame instead of the skin's (설정 › "RawEye 일반 설정으로 보기"). */
    var plainSettings: Boolean
        get() = sp.getBoolean("set.plain", false)
        set(v) = sp.edit().putBoolean("set.plain", v).apply()

    /** 디자인 page shows the skins as a grid instead of a list. */
    var designGrid: Boolean
        get() = sp.getBoolean("design.grid", false)
        set(v) = sp.edit().putBoolean("design.grid", v).apply()

    /** Aperture launch animation when the app starts (long intro on the first run). */
    var launchAnimation: Boolean
        get() = sp.getBoolean("launch.anim", true)
        set(v) = sp.edit().putBoolean("launch.anim", v).apply()

    /** versionCode whose guide / update notes the user has seen (-1 = never ran a version that recorded it). */
    var seenVersion: Int
        get() = sp.getInt("seen.version", -1)
        set(v) = sp.edit().putInt("seen.version", v).apply()

    /** "잠금 화면에서 바로 찍기를 켤까요?" was answered (or the setup showed the switch): never asked again. */
    var lockAsked: Boolean
        get() = sp.getBoolean("lock.asked", false)
        set(v) = sp.edit().putBoolean("lock.asked", v).apply()

    /** First-run setup page to reopen at after the language step restarted the app (-1 = none). Written with commit(). */
    var setupResume: Int
        get() = sp.getInt("setup.resume", -1)
        set(v) { sp.edit().putInt("setup.resume", v).commit() }

    /** Any setting saved before: the app was used before this version (an update, not a fresh install). */
    val hasOldData: Boolean get() = sp.contains("mode") || sp.contains("p.format") || sp.contains("v.w") || sp.contains("uiTheme")

    /** 촬영 설정 초기화: photo / video / tweak / filter / manual-exposure choices (presets and app settings stay). */
    fun removeShooting() {
        val e = sp.edit()
        sp.all.keys.filter { k -> k.startsWith("p.") || k.startsWith("v.") || k.startsWith("va.") ||
            k in setOf("tweaks", "filter", "filterIntensity", "custom.look", "vprog") }.forEach { e.remove(it) }
        e.apply()
    }
    /** 프리셋 초기화: own looks gone, recording presets back to the built-in ones. */
    fun removePresets() = sp.edit().remove("user.presets").remove("video.presets").apply()
    /** 모든 설정 초기화: as freshly installed (the first-run setup shows again). */
    fun clearAll() = sp.edit().clear().commit()

    /** Load the theme state into [dev.procam.ui.Themes]. */
    fun applyTheme() {
        dev.procam.ui.Themes.skin = skin
        dev.procam.ui.Themes.shade = shade
    }

    var lensId: String?
        get() = sp.getString("lens", null)
        set(v) = sp.edit().putString("lens", v).apply()

    var filterId: String
        get() = sp.getString("filter", "original")!!
        set(v) = sp.edit().putString("filter", v).apply()

    var filterIntensity: Float
        get() = sp.getFloat("filterIntensity", 1f)
        set(v) = sp.edit().putFloat("filterIntensity", v).apply()

    /** Recording presets; the first run gets the built-in YouTube and Reels/Shorts/TikTok ones. */
    fun loadVideoPresets(): List<dev.procam.camera.VideoPreset> =
        sp.getString("video.presets", null)?.lines()?.mapNotNull { dev.procam.camera.VideoPresets.fromLine(it) }
            ?: dev.procam.camera.VideoPresets.BUILT_INS

    fun saveVideoPresets(list: List<dev.procam.camera.VideoPreset>) =
        sp.edit().putString("video.presets", list.joinToString("\n") { dev.procam.camera.VideoPresets.toLine(it) }).apply()

    fun loadUserPresets(): List<UserPreset> =
        sp.getString("user.presets", null)?.lines()?.mapNotNull { PresetCodec.fromLine(it) } ?: emptyList()

    fun saveUserPresets(list: List<UserPreset>) =
        sp.edit().putString("user.presets", list.joinToString("\n") { PresetCodec.toLine(it) }).apply()

    fun loadCustom(): FilterParams = sp.getString("custom.look", null)?.let { PresetCodec.fromLine(it)?.params } ?: FilterParams.IDENTITY
    fun saveCustom(p: FilterParams) = sp.edit().putString("custom.look", PresetCodec.toLine(UserPreset("custom", tx("편집됨"), p))).apply()

    fun loadTweaks(): Tweaks = sp.getString("tweaks", null)?.let { TweakCodec.parse(it) } ?: Tweaks()
    fun saveTweaks(t: Tweaks) = sp.edit().putString("tweaks", dev.procam.filter.ShareCode.wrap(TweakCodec.KIND, TweakCodec.encode(t))).apply()

    fun loadPhoto() = PhotoSettings(
        format = enum("p.format", PhotoFormat.JPEG),
        aspect = enum("p.aspect", Aspect.R4_3),
        jpegQuality = sp.getInt("p.quality", 97),
        hiRes = sp.getBoolean("p.hires", false),
        processing = enum("p.proc", Processing.NATURAL),
        timerSec = sp.getInt("p.timer", 0),
        nightBright = sp.getBoolean("p.nightBright", true),
        frontMirror = sp.getBoolean("p.mirror", true),
        screenFlash = sp.getBoolean("p.screenFlash", true),
        location = sp.getBoolean("p.location", false),
        qrScan = sp.getBoolean("p.qr", true),
        artist = sp.getString("own.artist", "") ?: "",
        copyright = sp.getString("own.copyright", "") ?: "",
    )

    fun savePhoto(p: PhotoSettings) = sp.edit()
        .putString("p.format", p.format.name).putString("p.aspect", p.aspect.name)
        .putInt("p.quality", p.jpegQuality).putBoolean("p.hires", p.hiRes)
        .putString("p.proc", p.processing.name).putInt("p.timer", p.timerSec)
        .putBoolean("p.nightBright", p.nightBright).putBoolean("p.mirror", p.frontMirror)
        .putBoolean("p.screenFlash", p.screenFlash).putBoolean("p.location", p.location).putBoolean("p.qr", p.qrScan)
        .putString("own.artist", p.artist).putString("own.copyright", p.copyright).apply()

    /** 사진 꾸미기 (kept apart from the "p." shooting keys so the texts survive 촬영 설정 초기화). */
    fun loadMark() = dev.procam.camera.MarkSettings(
        kind = enum("mark.kind", dev.procam.camera.MarkKind.NONE),
        wmText = enum("mark.wmText", dev.procam.camera.WmText.INFO),
        wmStyle = enum("mark.wmStyle", dev.procam.camera.WmStyle.LINE),
        strap = enum("mark.strap", dev.procam.camera.StrapStyle.WHITE),
        frame = enum("mark.frame", dev.procam.camera.FrameStyle.GALLERY),
        customText = sp.getString("mark.text", "") ?: "",
        deviceName = sp.getString("mark.device", "") ?: "",
        brand = sp.getBoolean("mark.brand", true),
        date = sp.getBoolean("mark.date", true),
    )

    fun saveMark(m: dev.procam.camera.MarkSettings) = sp.edit()
        .putString("mark.kind", m.kind.name).putString("mark.wmText", m.wmText.name).putString("mark.wmStyle", m.wmStyle.name)
        .putString("mark.strap", m.strap.name).putString("mark.frame", m.frame.name)
        .putString("mark.text", m.customText).putString("mark.device", m.deviceName)
        .putBoolean("mark.brand", m.brand).putBoolean("mark.date", m.date).apply()

    fun loadVideo() = VideoSettings(
        width = sp.getInt("v.w", 3840), height = sp.getInt("v.h", 2160), fps = sp.getInt("v.fps", 30),
        codec = enum("v.codec", VideoCodec.HEVC), bitrate = enum("v.bitrate", BitrateLevel.HIGH),
        hdr10 = sp.getBoolean("v.hdr", false), stabilization = enum("v.stab", Stabilization.STANDARD),
        tone = enum("v.tone", ToneProfile.STANDARD), audio = enum("v.audio", AudioInput.CAMCORDER),
        externalMic = enum("v.extmic", ExternalMic.AUTO),
        processing = enum("v.proc", Processing.NATURAL), filterInVideo = sp.getBoolean("v.filter", true),
        keyframeSec = sp.getFloat("v.gop", 1f),
        speed = enum("v.speed", dev.procam.camera.VideoSpeed.NORMAL),
        slowW = sp.getInt("v.slowW", 0), slowH = sp.getInt("v.slowH", 0), slowFps = sp.getInt("v.slowFps", 0),
        lapseSec = sp.getFloat("v.lapse", 1f), customMbps = sp.getInt("v.mbps", 0), audioGainDb = sp.getInt("v.gain", 0),
    )

    fun saveVideo(v: VideoSettings) = sp.edit()
        .putInt("v.w", v.width).putInt("v.h", v.height).putInt("v.fps", v.fps)
        .putString("v.codec", v.codec.name).putString("v.bitrate", v.bitrate.name)
        .putBoolean("v.hdr", v.hdr10).putString("v.stab", v.stabilization.name)
        .putString("v.tone", v.tone.name).putString("v.audio", v.audio.name).putString("v.extmic", v.externalMic.name)
        .putString("v.proc", v.processing.name).putBoolean("v.filter", v.filterInVideo).putFloat("v.gop", v.keyframeSec)
        .putString("v.speed", v.speed.name).putInt("v.slowW", v.slowW).putInt("v.slowH", v.slowH).putInt("v.slowFps", v.slowFps)
        .putFloat("v.lapse", v.lapseSec).putInt("v.mbps", v.customMbps).putInt("v.gain", v.audioGainDb).apply()

    var saveTarget: dev.procam.media.SaveTarget
        get() = enum("st.target", dev.procam.media.SaveTarget.PHONE)
        set(v) = sp.edit().putString("st.target", v.name).apply()
    var saveFolder: String?
        get() = sp.getString("st.tree", null)
        set(v) = sp.edit().putString("st.tree", v).apply()

    // 실험실 (all off by default). The three unlock options stay in AssistSettings (a.hidden3 / a.physical / a.force).
    fun loadLab() = LabSettings(
        frameZoom = sp.getBoolean("lab.frameZoom", false), forceSnap = sp.getBoolean("lab.snap", false), forceSlr = sp.getBoolean("lab.slr", false),
        filmRoll = sp.getBoolean("lab.roll", false), rollSize = sp.getInt("lab.rollSize", 24).let { if (it in listOf(12, 24, 36)) it else 24 },
        filmWind = sp.getBoolean("lab.wind", false), develop = sp.getBoolean("lab.develop", false), labPresets = sp.getBoolean("lab.presets", false),
        steadyShot = sp.getBoolean("lab.steadyShot", false), soundShutter = sp.getBoolean("lab.soundShutter", false),
        intervalDim = sp.getBoolean("lab.intervalDim", false),
        maxBright = sp.getBoolean("lab.maxBright", false), perfHold = sp.getBoolean("lab.perfHold", false),
        sysAnim = sp.getBoolean("lab.sysAnim", false), sysDnd = sp.getBoolean("lab.sysDnd", false),
    )
    fun saveLab(l: LabSettings) = sp.edit()
        .putBoolean("lab.frameZoom", l.frameZoom).putBoolean("lab.snap", l.forceSnap).putBoolean("lab.slr", l.forceSlr)
        .putBoolean("lab.roll", l.filmRoll).putInt("lab.rollSize", l.rollSize).putBoolean("lab.wind", l.filmWind)
        .putBoolean("lab.develop", l.develop).putBoolean("lab.presets", l.labPresets)
        .putBoolean("lab.steadyShot", l.steadyShot).putBoolean("lab.soundShutter", l.soundShutter).putBoolean("lab.intervalDim", l.intervalDim)
        .putBoolean("lab.maxBright", l.maxBright).putBoolean("lab.perfHold", l.perfHold)
        .putBoolean("lab.sysAnim", l.sysAnim).putBoolean("lab.sysDnd", l.sysDnd).apply()
    /** Film state of the classic themes: shots on the roll in the camera, and whether the next frame is wound on. */
    var filmShots: Int
        get() = sp.getInt("film.shots", 0)
        set(v) = sp.edit().putInt("film.shots", v).apply()
    var filmWound: Boolean
        get() = sp.getBoolean("film.wound", true)
        set(v) = sp.edit().putBoolean("film.wound", v).apply()

    /** Volume key action; before 1.6 there was only "볼륨 키로 촬영" on/off (off = keep the system volume). */
    private fun keyAction(key: String, def: KeyAction): KeyAction =
        sp.getString(key, null)?.let { n -> KeyAction.entries.firstOrNull { it.name == n } }
            ?: if (sp.contains("a.vol") && !sp.getBoolean("a.vol", true)) KeyAction.SYSTEM else def

    fun loadAssist() = AssistSettings(
        grid = sp.getBoolean("a.grid", true), level = sp.getBoolean("a.level", true), levelPitch = sp.getBoolean("a.levelPitch", true),
        histogram = sp.getBoolean("a.hist", true), peaking = sp.getBoolean("a.peak", false),
        zebra = sp.getBoolean("a.zebra", false), zebraLevel = sp.getInt("a.zebraLevel", 95),
        volUp = keyAction("a.volUp", KeyAction.ZOOM_IN), volDown = keyAction("a.volDown", KeyAction.ZOOM_OUT),
        shutterHold = enum("a.hold", ShutterHold.NONE), joyVertical = enum("a.joyV", JoyAxis.ZOOM), joyHorizontal = enum("a.joyH", JoyAxis.EV), swipeLeft = enum("a.swL2", ShutterSwipe.NONE),
        swipeRight = enum("a.swR2", ShutterSwipe.NONE), swipeUp = enum("a.swU2", ShutterSwipe.NONE), probeHiddenLenses = sp.getBoolean("a.hidden3", false),
        usePhysicalLenses = sp.getBoolean("a.physical", true), forceUnlistedModes = sp.getBoolean("a.force", false),
        shutterSound = sp.getBoolean("a.sound", true), aeafButton = sp.getBoolean("a.aeafBtn", true), autoOffMin = sp.getInt("a.autoOff", 5), windowTurn = sp.getBoolean("a.winTurn", true), skinSound = sp.getBoolean("a.skinSound", true), expertModes = sp.getBoolean("a.expert", false),
        galleryTap = enum("a.galTap", GalleryTap.APP), photoOpen = enum("a.photoOpen", PhotoOpen.VIEWER),
        frameGuide = enum("a.guide", dev.procam.camera.FrameGuide.NONE), remoteKeys = sp.getBoolean("a.remoteKeys", true),
        heatWarn = sp.getBoolean("a.heat", true),
        hideStatusBar = sp.getBoolean("a.hideStatus", true), hideNavBar = sp.getBoolean("a.hideNav", true),
        gridType = enum("a.gridType", dev.procam.camera.GridType.THIRDS), safeArea = sp.getBoolean("a.safe", false),
        peakColor = enum("a.peakColor", dev.procam.camera.PeakColor.RED), peakLevel = enum("a.peakLevel", dev.procam.camera.PeakLevel.NORMAL),
        falseColor = sp.getBoolean("a.false", false), audioMeter = sp.getBoolean("a.meter", false), statusStrip = sp.getBoolean("a.strip", false),
        timecode = enum("a.tc", dev.procam.camera.TimecodeMode.OFF), lut = sp.getString("a.lut", "") ?: "",
        lutInVideo = sp.getBoolean("a.lutVideo", false), lutAmount = sp.getFloat("a.lutAmount", 1f),
    )

    /** 타임코드 '녹화 누적': frames recorded so far, as seconds (kept across clips until it is reset). */
    var timecodeRunMs: Long
        get() = sp.getLong("tc.run", 0L)
        set(v) = sp.edit().putLong("tc.run", v).apply()

    fun saveAssist(a: AssistSettings) = sp.edit()
        .putBoolean("a.grid", a.grid).putBoolean("a.level", a.level).putBoolean("a.levelPitch", a.levelPitch).putBoolean("a.hist", a.histogram)
        .putBoolean("a.peak", a.peaking).putBoolean("a.zebra", a.zebra).putInt("a.zebraLevel", a.zebraLevel)
        .putString("a.volUp", a.volUp.name).putString("a.volDown", a.volDown.name)
        .putString("a.hold", a.shutterHold.name).putString("a.joyV", a.joyVertical.name).putString("a.joyH", a.joyHorizontal.name).putString("a.swL2", a.swipeLeft.name).putString("a.swR2", a.swipeRight.name).putString("a.swU2", a.swipeUp.name).putBoolean("a.hidden3", a.probeHiddenLenses)
        .putBoolean("a.physical", a.usePhysicalLenses).putBoolean("a.force", a.forceUnlistedModes)
        .putBoolean("a.sound", a.shutterSound).putBoolean("a.aeafBtn", a.aeafButton).putInt("a.autoOff", a.autoOffMin).putBoolean("a.winTurn", a.windowTurn).putBoolean("a.skinSound", a.skinSound).putBoolean("a.expert", a.expertModes)
        .putString("a.galTap", a.galleryTap.name).putString("a.photoOpen", a.photoOpen.name)
        .putString("a.guide", a.frameGuide.name).putBoolean("a.remoteKeys", a.remoteKeys).putBoolean("a.heat", a.heatWarn)
        .putBoolean("a.hideStatus", a.hideStatusBar).putBoolean("a.hideNav", a.hideNavBar)
        .putString("a.gridType", a.gridType.name).putBoolean("a.safe", a.safeArea).putString("a.peakColor", a.peakColor.name).putString("a.peakLevel", a.peakLevel.name)
        .putBoolean("a.false", a.falseColor).putBoolean("a.meter", a.audioMeter).putBoolean("a.strip", a.statusStrip).putString("a.tc", a.timecode.name)
        .putString("a.lut", a.lut).putBoolean("a.lutVideo", a.lutInVideo).putFloat("a.lutAmount", a.lutAmount).apply()
}

/** Exposure programs 프로 동영상 offers in the 전문 set. */
val VIDEO_PROGRAMS = listOf(CaptureMode.PROGRAM, CaptureMode.APERTURE, CaptureMode.SHUTTER, CaptureMode.MANUAL)
