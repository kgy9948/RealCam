package dev.procam

import android.app.Application
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.util.Range
import android.util.Rational
import android.util.SizeF
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import kotlin.math.abs
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import org.robolectric.RuntimeEnvironment
import java.io.File
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import dev.procam.camera.CaptureMode
import dev.procam.ui.CameraScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowCameraCharacteristics

private object PresetCodecRoundTrip { fun parse(t: String) = dev.procam.filter.PresetCodec.parse(t) != null }

/** Text match that ignores the WORD JOINERs keepAll() puts between Hangul syllables. */
fun hasPlainText(t: String) = androidx.compose.ui.test.SemanticsMatcher("plain text contains '$t'") { n ->
    n.config.getOrNull(SemanticsProperties.Text)?.any { it.text.replace("⁠", "").contains(t) } == true
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class UiSnapshotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun fakeCamera(back: Boolean): CameraCharacteristics {
        val c = ShadowCameraCharacteristics.newCameraCharacteristics()
        val s = shadowOf(c)
        s.set(CameraCharacteristics.LENS_FACING, if (back) CameraCharacteristics.LENS_FACING_BACK else CameraCharacteristics.LENS_FACING_FRONT)
        s.set(CameraCharacteristics.SENSOR_ORIENTATION, if (back) 90 else 270)
        s.set(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS, floatArrayOf(if (back) 6.3f else 3.4f))
        s.set(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES, floatArrayOf(if (back) 1.7f else 2.2f))
        s.set(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE, if (back) SizeF(9.8f, 7.4f) else SizeF(4.6f, 3.4f))
        s.set(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE, if (back) Range(0.6f, 100f) else Range(1f, 4f))
        s.set(CameraCharacteristics.FLASH_INFO_AVAILABLE, back)
        s.set(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES, intArrayOf(
            CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR,
            CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_POST_PROCESSING,
            CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW,
        ))
        s.set(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE, Range(50, 3200))
        s.set(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE, Range(125_000L, 30_000_000_000L))
        s.set(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE, 10f)
        s.set(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE, Range(-12, 12))
        s.set(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP, Rational(1, 6))
        s.set(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES, arrayOf(Range(15, 30), Range(24, 24), Range(30, 30)))
        if (back) {
            // Video sizes for the resolution × aspect picker (8K, 4K in three shapes, FHD in three shapes).
            val b = org.robolectric.shadows.StreamConfigurationMapBuilder.newBuilder()
            for ((w, h) in listOf(7680 to 4320, 3840 to 2160, 2880 to 2160, 2160 to 2160, 1920 to 1080, 1440 to 1080, 1080 to 1080, 1280 to 720)) {
                b.addOutputSize(android.graphics.ImageFormat.PRIVATE, android.util.Size(w, h))
            }
            s.set(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP, b.build())
        }
        return c
    }

    private fun setup(): CameraViewModel {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val cm = app.getSystemService(CameraManager::class.java)
        shadowOf(cm).addCamera("0", fakeCamera(true))
        shadowOf(cm).addCamera("1", fakeCamera(false))
        val vm = CameraViewModel(app)
        vm.reloadLenses()
        check(vm.lens != null) { "fake camera not loaded" }
        return vm
    }

    /**
     * Lists every text that is cut off (overflow / ellipsis), sticks out of the screen, or wraps inside a narrow box
     * (Korean words broken across lines in chips and labels). Written next to the snapshots.
     */
    private fun textReport(name: String, dir: String) {
        val root = rule.onRoot(useUnmergedTree = true).fetchSemanticsNode()
        val rw = root.size.width
        val dens = rule.density.density
        val out = StringBuilder()
        fun visit(n: androidx.compose.ui.semantics.SemanticsNode) {
            val texts = n.config.getOrNull(SemanticsProperties.Text)
            val act = n.config.getOrNull(SemanticsActions.GetTextLayoutResult)
            if (texts != null && act != null) {
                val l = ArrayList<TextLayoutResult>()
                act.action?.invoke(l)
                l.firstOrNull()?.let { r ->
                    val t = texts.joinToString(" ") { it.text }.replace("\n", "⏎")
                    val b = n.boundsInRoot
                    val ell = (0 until r.lineCount).any { r.isLineEllipsized(it) }
                    val wDp = r.size.width / dens
                    val issues = buildList {
                        val mp = r.multiParagraph
                        val ow = (0 until r.lineCount).maxOf { r.getLineRight(it) - r.getLineLeft(it) } - r.size.width
                        val oh = r.getLineBottom(r.lineCount - 1) - r.size.height
                        if (mp.didExceedMaxLines) add("MAXLINES")
                        if (ow > 2f) add("OVERFLOW_W${(ow / dens).toInt()}dp")
                        if (oh > 2f) add("OVERFLOW_H${(oh / dens).toInt()}dp")
                        if (ell) add("ELLIPSIS")
                        if (r.lineCount in 2..4 && wDp < 150) add("WRAP${r.lineCount}@${wDp.toInt()}dp")
                        if (b.right > rw + 1 || b.left < -1) add("OFFSCREEN")
                    }
                    if (issues.isNotEmpty()) out.append("$name\t${issues.joinToString(",")}\t$t\n")
                }
            }
            n.children.forEach { visit(it) }
        }
        visit(root)
        File(dir, "text-report.tsv").appendText(out.toString())
    }

    private fun walk(prefix: String, vm: CameraViewModel, settingsOnly: Boolean = false) {
        val orientation = androidx.compose.runtime.mutableStateOf(0)
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFFFC94D))) { CameraScreen(vm, orientation.value) }
        }
        val dir = "build/ui-snapshots"
        File(dir).mkdirs()
        fun snap(name: String) {
            rule.waitForIdle()
            rule.onRoot().captureRoboImage("$dir/$prefix$name.png")
            textReport("$prefix$name", dir)
        }
        fun openPage(title: String) { rule.onAllNodesWithText(title).let { it[it.fetchSemanticsNodes().size - 1] }.performScrollTo().performClick() }
        fun back() = rule.onNodeWithContentDescription("뒤로").performClick()

        rule.runOnUiThread { vm.changeMode(CaptureMode.PHOTO) }
        if (!settingsOnly) {
            snap("01_photo")
            // ---- zoom bar: slide = zoom dial, long press = lens picker
            val z0 = vm.currentRelativeZoom
            rule.onNodeWithTag("zoomBar").performTouchInput {
                down(center)
                repeat(8) { moveBy(androidx.compose.ui.geometry.Offset(-30f, 0f)); advanceEventTime(16) }
            }
            snap("01b_zoom_dial")
            val z1 = vm.currentRelativeZoom
            check(z1 > z0 * 1.2f) { "slide left should zoom in: $z0 -> $z1" }
            rule.onNodeWithTag("zoomBar").performTouchInput { up() }
            rule.waitForIdle()
            rule.onNodeWithTag("zoomBar").performTouchInput { longClick(center) }
            snap("01c_lens_picker")
            rule.onNodeWithText("렌즈 선택").assertExists()
            rule.onNodeWithText("닫기").performClick()
            rule.runOnUiThread { vm.zoomTo(1f, settle = true) }
            rule.onNodeWithText("JPEG", substring = true).performClick()
            snap("02_quick_panel")
            rule.onAllNodesWithText("JPEG", substring = true)[0].performClick()
            rule.onNodeWithContentDescription("필터").performClick()
            snap("03_filters")
            rule.onNodeWithText("필름").performClick()
            rule.onNodeWithText("Portra 400").performClick()
            rule.onNodeWithText("Portra 400").performClick()
            snap("03b_film_actions")
            rule.runOnUiThread { vm.openEditor() }
            snap("04_editor")
            for ((tab, key) in listOf("색" to "color", "그레인" to "grain", "효과" to "effect", "흑백" to "mono")) {
                rule.onNodeWithText(tab).performClick()
                snap("04_editor_$key")
            }
            rule.onNodeWithText("저장").performClick()
            snap("04c_editor_save")
            rule.runOnUiThread { vm.saveDraft("내 포트라", overwrite = false) }
            rule.onNodeWithText("내 프리셋", substring = true).performClick()
            snap("04d_my_presets")
            val code = vm.shareTextFor(vm.userPresets.first().id)!!
            check(PresetCodecRoundTrip.parse(code)) { "share code does not parse" }
            rule.onNodeWithContentDescription("필터").performClick()
            rule.runOnUiThread { vm.changeMode(CaptureMode.PRO) }
            rule.onNodeWithText("ISO", useUnmergedTree = true).performClick()
            snap("05_pro_iso")
            rule.runOnUiThread { vm.changeMode(CaptureMode.VIDEO) }
            snap("06_video")
            rule.runOnUiThread { vm.changeMode(CaptureMode.PRO_VIDEO) }
            snap("06b_pro_video")

            // ---- 1:1 (no square stream on the fake sensor -> masked 4:3 preview)
            rule.runOnUiThread {
                vm.changeMode(CaptureMode.PHOTO)
                vm.updatePhoto(vm.photo.copy(aspect = dev.procam.camera.Aspect.R1_1))
                vm.activeSpec = vm.buildSpec()
            }
            check(vm.activeSpec?.cropRatio == 1f) { "1:1 should crop: ${vm.activeSpec}" }
            snap("06c_square")
            rule.onNodeWithText("1:1", substring = true).performClick()
            snap("06d_square_quick")
            rule.onAllNodesWithText("1:1", substring = true)[0].performClick()
        }
        rule.onNodeWithContentDescription("설정").performClick()
        snap("07_settings_home")
        for ((i, page) in listOf("사진", "동영상", "저장 위치 · 클라우드", "트윅 · 합성", "촬영 보조", "렌즈", "정보 · 초기화", "실험실").withIndex()) {
            openPage(page)
            snap("08_settings_${i}")
            back()
        }
        back()
        if (settingsOnly) return

        // ---- landscape (phone turned 90° clockwise)
        rule.runOnUiThread { vm.updatePhoto(vm.photo.copy(aspect = dev.procam.camera.Aspect.R4_3)); vm.activeSpec = null; orientation.value = 90 }
        rule.onNodeWithContentDescription("필터").performClick()
        snap("10_land_filters")
        rule.onNodeWithContentDescription("필터").performClick()
        rule.onNodeWithContentDescription("빠른 설정").performClick()
        snap("11_land_quick")
        rule.onNodeWithContentDescription("빠른 설정").performClick()
        rule.runOnUiThread { vm.changeMode(CaptureMode.PRO) }
        snap("11b_land_pro")
        rule.runOnUiThread { vm.changeMode(CaptureMode.PHOTO); vm.openEditor() }
        snap("12_land_editor")
        rule.runOnUiThread { vm.cancelEditor() }
        rule.onNodeWithContentDescription("설정").performClick()
        snap("13_land_settings")
    }

    @Test
    fun screens() = walk("", setup())

    /** Every theme: camera screen, filter strip (colour point presets), quick panel, design + video settings, editor. */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun themes() {
        val vm = setup()
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { CameraScreen(vm) } }
        val dir = "build/ui-snapshots"
        File(dir).mkdirs()
        fun snap(name: String) {
            rule.waitForIdle()
            rule.onRoot().captureRoboImage("$dir/$name.png")
            textReport(name, dir)
        }
        for (t in listOf(dev.procam.ui.Skin.STANDARD to dev.procam.ui.Shade.DARK, dev.procam.ui.Skin.STANDARD to dev.procam.ui.Shade.LIGHT,
                dev.procam.ui.Skin.GALAXY to dev.procam.ui.Shade.DARK, dev.procam.ui.Skin.MODERN to dev.procam.ui.Shade.LIGHT)) {
            val k = "theme_${t.first.name.lowercase()}_${t.second.name.lowercase()}"
            rule.runOnUiThread { vm.setSkin(t.first); vm.setShade(t.second); vm.changeMode(CaptureMode.PHOTO); vm.selectFilter("original") }
            snap("${k}_1_camera")
            // skins without a filter key on the camera screen reach filters through their quick menu (skinGallery)
            if (rule.onAllNodesWithContentDescription("필터").fetchSemanticsNodes().isNotEmpty()) {
                rule.onNodeWithContentDescription("필터").performClick()
                rule.onNodeWithText("포인트").performClick()
                rule.runOnUiThread { vm.selectFilter("point_red") }
                snap("${k}_2_point")
                rule.onNodeWithContentDescription("필터").performClick()
            }
            rule.onNodeWithContentDescription("설정").performClick()
            rule.onAllNodesWithText("디자인").let { it[it.fetchSemanticsNodes().size - 1] }.performScrollTo().performClick()
            snap("${k}_3_design")
            rule.onNodeWithContentDescription("뒤로").performClick()
            if (t.first == dev.procam.ui.Skin.STANDARD && t.second == dev.procam.ui.Shade.DARK || t.first == dev.procam.ui.Skin.MODERN) {
                rule.onAllNodesWithText("동영상").let { it[it.fetchSemanticsNodes().size - 1] }.performClick()
                rule.onNodeWithTag("settingsScroll", useUnmergedTree = true).performTouchInput { swipeUp(); swipeUp() }
                snap("${k}_4_video")
                rule.onNodeWithContentDescription("뒤로").performClick()
            }
            rule.onNodeWithContentDescription("뒤로").performClick()
            if (t.second == dev.procam.ui.Shade.LIGHT && t.first == dev.procam.ui.Skin.STANDARD || t.first == dev.procam.ui.Skin.GALAXY) {
                rule.runOnUiThread { vm.openEditor() }
                rule.onNodeWithText("흑백").performClick()
                snap("${k}_5_editor_point")
                rule.runOnUiThread { vm.cancelEditor() }
            }
        }
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.STANDARD); vm.setShade(dev.procam.ui.Shade.DARK) }
    }

    /** Galaxy S24 Ultra default display (384 dp wide) with large system font: where text breaks first. */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun screensLargeFont() {
        RuntimeEnvironment.setFontScale(1.3f)
        walk("L_", setup())
    }

    /** Very tall window so whole settings pages are captured (and checked) without scrolling. */
    @Test
    @Config(qualifiers = "w384dp-h2600dp-xxhdpi")
    fun settingsFullPagesLargeFont() {
        RuntimeEnvironment.setFontScale(1.3f)
        walk("T_", setup(), settingsOnly = true)
    }

    /** 1.4.0: night mode, tap brightness / shadows, QR chip, QuickTake, paused recording. */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun newFeatures() {
        val vm = setup()
        fun setPrivate(name: String, type: Class<*>, value: Any?) {
            val m = CameraViewModel::class.java.getDeclaredMethod(name, type)
            m.isAccessible = true
            m.invoke(vm, value)
        }
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { CameraScreen(vm) } }
        val dir = "build/ui-snapshots"
        File(dir).mkdirs()
        fun snap(name: String) {
            rule.waitForIdle()
            rule.onRoot().captureRoboImage("$dir/$name.png")
            textReport(name, dir)
        }
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.STANDARD); vm.setShade(dev.procam.ui.Shade.DARK); vm.changeMode(CaptureMode.NIGHT) }
        snap("new_1_night")
        rule.onNodeWithText("밝게", substring = true).assertExists()

        rule.runOnUiThread { vm.changeMode(CaptureMode.PHOTO); vm.pokeTapAdjust(); vm.changeTapShadows(0.4f) }
        snap("new_2_tap_adjust")
        rule.onNodeWithTag("tapAdjust").assertExists()

        rule.runOnUiThread {
            vm.resetTapAdjust()
            setPrivate("setTapAdjustVisible", Boolean::class.javaPrimitiveType!!, false)
            setPrivate("setQr", dev.procam.media.QrText.Info::class.java, dev.procam.media.QrText.describe("https://www.example.com/menu"))
        }
        snap("new_3_qr")
        rule.onNodeWithTag("qrChip").assertExists()

        rule.runOnUiThread {
            vm.dismissQr()
            setPrivate("setRecordStart", Long::class.javaPrimitiveType!!, System.currentTimeMillis() - 4_000L)
            setPrivate("setRecording", Boolean::class.javaPrimitiveType!!, true)
        }
        snap("new_4_quicktake")
        rule.onNodeWithContentDescription("녹화 고정").assertExists()

        rule.runOnUiThread {
            setPrivate("setRecording", Boolean::class.javaPrimitiveType!!, false)
            vm.changeMode(CaptureMode.VIDEO)
            setPrivate("setRecording", Boolean::class.javaPrimitiveType!!, true)
            setPrivate("setRecordStart", Long::class.javaPrimitiveType!!, System.currentTimeMillis() - 83_000L)
            setPrivate("setRecordPaused", Boolean::class.javaPrimitiveType!!, true)
        }
        snap("new_5_video_paused")
        rule.onNodeWithTag("pause").assertExists()
        rule.runOnUiThread { setPrivate("setRecording", Boolean::class.javaPrimitiveType!!, false) }
    }

    /** 1.5.0: AI 최대 in the quick panel, bracket / interval tweaks, the interval indicator. */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun v15Features() {
        val vm = setup()
        fun setPrivate(name: String, type: Class<*>, value: Any?) {
            val m = CameraViewModel::class.java.getDeclaredMethod(name, type)
            m.isAccessible = true
            m.invoke(vm, value)
        }
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { CameraScreen(vm) } }
        val dir = "build/ui-snapshots"
        File(dir).mkdirs()
        fun snap(name: String) {
            rule.waitForIdle()
            rule.onRoot().captureRoboImage("$dir/$name.png")
            textReport(name, dir)
        }
        rule.runOnUiThread {
            vm.setSkin(dev.procam.ui.Skin.STANDARD); vm.setShade(dev.procam.ui.Shade.DARK); vm.changeMode(CaptureMode.PROGRAM)
            vm.updatePhoto(vm.photo.copy(processing = dev.procam.camera.Processing.AI_MAX))
        }
        rule.onNodeWithText("JPEG", substring = true).performClick()
        snap("v15_1_ai_quick")
        rule.onNodeWithText("AI 최대").assertExists()
        rule.onAllNodesWithText("JPEG", substring = true)[0].performClick()

        rule.runOnUiThread {
            vm.updateTweaks(vm.tweaks.copy(bracket = dev.procam.camera.Bracket.EV3_2, intervalSec = 5, intervalCount = 30, isoCap = 1600))
            setPrivate("setIntervalDone", Int::class.javaPrimitiveType!!, 7)
            setPrivate("setIntervalNext", Int::class.javaPrimitiveType!!, 3)
        }
        snap("v15_2_interval")
        rule.onNodeWithText("인터벌 7/30장 · 다음 3초").assertExists()
        check(vm.buildSpec()?.yuvSize == null) { "bracketing must not use the YUV merge" }
        rule.runOnUiThread { setPrivate("setIntervalDone", Int::class.javaPrimitiveType!!, -1) }

        rule.onNodeWithContentDescription("설정").performClick()
        rule.onAllNodesWithText("트윅 · 합성").let { it[it.fetchSemanticsNodes().size - 1] }.performClick()
        rule.onNodeWithTag("settingsScroll", useUnmergedTree = true).performTouchInput { swipeUp(startY = bottom * 0.8f, endY = bottom * 0.35f, durationMillis = 800) }
        snap("v15_3_tweaks")
        rule.onNodeWithText("브라케팅").assertExists()
        rule.onNodeWithContentDescription("뒤로").performClick()
        rule.onAllNodesWithText("저장 위치 · 클라우드").let { it[it.fetchSemanticsNodes().size - 1] }.performClick()
        snap("v15_4_storage")
        rule.onNodeWithText("휴대폰 + 폴더").assertExists()
    }

    private fun snapper(): (String) -> Unit {
        val dir = "build/ui-snapshots"
        File(dir).mkdirs()
        return { name ->
            rule.waitForIdle()
            rule.onRoot().captureRoboImage("$dir/$name.png")
            textReport(name, dir)
        }
    }

    /** 1.6.0: 일반 / 전문 mode sets, P/Av/Tv/M, mode dial + card, video resolution × aspect picker, themes, guide, notes. */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun v16Features() {
        val vm = setup()
        val showIntro = androidx.compose.runtime.mutableStateOf(false)
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                androidx.compose.foundation.layout.Box {
                    CameraScreen(vm)
                    if (showIntro.value) dev.procam.ui.IntroOverlay(vm)
                }
            }
        }
        val snap = snapper()
        // ---- 일반 set: Galaxy-style bar, 1.5 modes, hint pill
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.STANDARD); vm.setShade(dev.procam.ui.Shade.DARK); vm.changeMode(CaptureMode.PRO); vm.changeMode(CaptureMode.PHOTO) }
        check(vm.modes == CaptureMode.NORMAL_SET) { "default is the 일반 set" }
        snap("v16_01_normal_bar")
        // no 일반/전문 button on the camera screen any more: the switch is the first thing in settings
        rule.onNodeWithTag("modeSet").assertDoesNotExist()

        // ---- 전문 set: mirrorless / DSLR-style dial
        rule.onNodeWithContentDescription("설정").performClick()
        rule.onNodeWithText("촬영 모드 구성").assertExists()
        rule.onNodeWithText("전문 모드").performClick()
        snap("v16_01b_settings_top")
        rule.onNodeWithContentDescription("뒤로").performClick()
        check(vm.assist.expertModes && vm.mode == CaptureMode.AUTO) { "사진 maps to 일반 촬영: ${vm.mode}" }
        rule.runOnUiThread { vm.changeMode(CaptureMode.AUTO_AI) }
        snap("v16_02_expert_dial")
        rule.onNodeWithText("스마트 촬영 모드").assertExists()
        rule.onNodeWithText("JPEG", substring = true).performClick()
        snap("v16_03_smart_quick")
        rule.onAllNodesWithText("JPEG", substring = true)[0].performClick()
        check(vm.effPhoto.processing == dev.procam.camera.Processing.AI_MAX) { "스마트 must use AI max" }

        rule.runOnUiThread { vm.changeMode(CaptureMode.PROGRAM) }
        rule.onNodeWithText("ISO", useUnmergedTree = true).performClick()
        snap("v16_04_P_iso")
        rule.onNodeWithText("셔터 🔒", useUnmergedTree = true).performClick()
        snap("v16_05_P_shutter_locked")
        rule.onNode(hasPlainText("셔터 스피드를 카메라가 정합니다")).assertExists()

        rule.runOnUiThread { vm.changeMode(CaptureMode.SHUTTER) }
        check(!vm.manual.shutterAuto && vm.manual.isoAuto) { "Tv = manual shutter, auto ISO: ${vm.manual}" }
        rule.onNodeWithText("셔터", useUnmergedTree = true).performClick()
        snap("v16_06_Tv_shutter")
        // fixed f/1.7 lens: Av works through the virtual aperture (starts at f/2.8)
        check(vm.modeAvailable(CaptureMode.APERTURE)) { "Av via 가상 조리개" }
        rule.runOnUiThread { vm.changeMode(CaptureMode.APERTURE) }
        check(vm.virtualF == 2.8f && vm.usesVirtual) { "Av on a fixed lens seeds f/2.8: ${vm.virtualF}" }
        rule.onNodeWithText("가상 조리개", useUnmergedTree = true).performClick()
        snap("v16_06b_Av_virtual")
        rule.onNodeWithText("f/1.4").performClick()
        check(vm.virtualF == 1.4f) { "pick f/1.4" }
        rule.runOnUiThread { vm.changeMode(CaptureMode.MANUAL) }
        check(!vm.manual.isoAuto && !vm.manual.shutterAuto) { "M = everything manual" }
        snap("v16_07_M")

        // ---- dial: swipe → card → choose
        rule.runOnUiThread { vm.changeMode(CaptureMode.AUTO) }
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("modeDial").performTouchInput {
            down(center)
            repeat(10) { moveBy(androidx.compose.ui.geometry.Offset(-14f, 0f)); advanceEventTime(16) }
        }
        rule.mainClock.advanceTimeBy(500)
        snap("v16_08_dial_card")
        // the card says "그대로 두면 선택돼요", or for Av here (no Play services in Robolectric → no 가상 조리개) that it springs back
        val choosable = rule.onAllNodesWithText("그대로 두면 선택돼요", substring = true).fetchSemanticsNodes().isNotEmpty()
        val springsBack = rule.onAllNodesWithText("잠시 후 원래 모드로", substring = true).fetchSemanticsNodes().isNotEmpty()
        check(choosable || springsBack) { "dial card text" }
        check(vm.message == null || rule.onAllNodesWithText(vm.message!!, substring = true).fetchSemanticsNodes().isEmpty()) { "no toast over the dial card" }
        // the finger rested on the card for a while: the lift must not read as a flick (the dial now coasts on a flick)
        rule.onNodeWithTag("modeDial").performTouchInput { advanceEventTime(600); up() }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        if (choosable) check(vm.mode != CaptureMode.AUTO) { "the dial should have chosen another mode" }
        else check(vm.mode == CaptureMode.AUTO) { "an unusable mode springs back: ${vm.mode}" }

        // ---- video: resolution × aspect × frame rate (+ bitrate only in pro video)
        rule.runOnUiThread { vm.changeMode(CaptureMode.VIDEO); vm.updateVideo(vm.video.copy(width = 3840, height = 2160, fps = 30)); vm.activeSpec = vm.buildSpec() }
        rule.onNodeWithText("16:9", substring = true).performClick()
        snap("v16_09_video_quick")
        rule.onNodeWithText("비율").assertExists()
        rule.onNodeWithText("1:1").performClick()
        check(vm.video.width == 2160 && vm.video.height == 2160) { "4K 1:1 should pick 2160×2160: ${vm.video}" }
        rule.onNodeWithText("FHD").performClick()
        check(vm.video.width == 1080 && vm.video.height == 1080) { "FHD keeps 1:1: ${vm.video}" }
        rule.onNodeWithText("16:9").performClick()
        rule.onNodeWithText("4K").performClick()
        check(vm.video.width == 3840 && vm.video.height == 2160) { "back to 4K 16:9: ${vm.video}" }
        rule.runOnUiThread { vm.changeMode(CaptureMode.PRO_VIDEO); vm.activeSpec = vm.buildSpec() }
        snap("v16_10_provideo_quick")
        rule.onNodeWithText("비트레이트").assertExists()
        rule.onAllNodesWithText("4K", substring = true)[0].performClick()

        // ---- recording presets
        rule.runOnUiThread { vm.changeMode(CaptureMode.VIDEO); vm.activeSpec = vm.buildSpec() }
        rule.onAllNodesWithText("4K", substring = true)[0].performClick()
        rule.onNodeWithText("유튜브").performClick()
        check(vm.mode == CaptureMode.PRO_VIDEO && vm.video.width == 3840 && vm.video.height == 2160) { "유튜브 preset: ${vm.mode} ${vm.video}" }
        check(vm.activeVideoPreset?.id == dev.procam.camera.VideoPresets.YOUTUBE.id) { "YouTube preset is active" }
        rule.onNodeWithText("릴스 · 숏츠 · 틱톡").performClick()
        check(vm.mode == CaptureMode.VIDEO && vm.video.width == 1920 && vm.video.codec == dev.procam.camera.VideoCodec.AVC) { "shorts preset: ${vm.video}" }
        snap("v16_10b_video_presets")
        // a preset with the same settings as an existing one is reported as a duplicate on import → save something different
        rule.runOnUiThread { vm.updateVideo(vm.video.copy(codec = dev.procam.camera.VideoCodec.HEVC)); vm.saveVideoPreset("내 브이로그") }
        check(vm.videoPresets.size == 3 && vm.videoPresets.last().name == "내 브이로그") { "saved preset" }
        val code = vm.videoPresetShareText(vm.videoPresets.last().id)!!
        rule.runOnUiThread { vm.deleteVideoPreset(vm.videoPresets.last().id) }
        check(vm.videoPresets.size == 2) { "deleted" }
        rule.runOnUiThread { vm.importCode(code.replace("내 브이로그", "x")) }
        check(vm.videoPresets.size == 3) { "imported back from the share code" }
        check(vm.videoPresets.last().name == "내 브이로그" && vm.videoPresets.last().v.codec == dev.procam.camera.VideoCodec.HEVC) { "imported values" }
        rule.runOnUiThread { vm.importCode(code) }
        check(vm.videoPresets.size == 3) { "the same preset twice is a duplicate" }

        // ---- volume keys: zoom by default, other actions per key
        check(vm.assist.volUp == dev.procam.camera.KeyAction.ZOOM_IN) { "zoom is the default" }
        rule.runOnUiThread {
            vm.changeMode(CaptureMode.AUTO)
            vm.updateAssist(vm.assist.copy(volUp = dev.procam.camera.KeyAction.NEXT_MODE, volDown = dev.procam.camera.KeyAction.PREV_MODE))
            vm.onVolumeKey(true, 0)
        }
        check(vm.mode == CaptureMode.PROGRAM) { "volume up = next mode: ${vm.mode}" }
        rule.runOnUiThread { vm.onVolumeKey(false, 0) }
        check(vm.mode == CaptureMode.AUTO) { "volume down = previous mode: ${vm.mode}" }
        rule.runOnUiThread { vm.updateAssist(vm.assist.copy(volUp = dev.procam.camera.KeyAction.SYSTEM)) }
        check(!vm.onVolumeKey(true, 0)) { "system volume passes the key through" }

        // ---- settings: assist (keys), video (presets), design (themes, tone, launch)
        rule.runOnUiThread { vm.changeMode(CaptureMode.AUTO) }
        rule.onNodeWithContentDescription("설정").performClick()
        fun open(t: String) = rule.onAllNodesWithText(t).let { it[it.fetchSemanticsNodes().size - 1] }.performScrollTo().performClick()
        snap("v16_10c_settings_home")
        open("촬영 보조")
        rule.onNodeWithTag("settingsScroll", useUnmergedTree = true).performTouchInput { swipeUp(); swipeUp() }
        snap("v16_11_assist_keys"); rule.onNodeWithContentDescription("뒤로").performClick()
        open("동영상"); snap("v16_12_video_settings")
        check(rule.onAllNodesWithTag("videoPreset").fetchSemanticsNodes().size == 3) { "3 presets listed" }
        rule.onNodeWithContentDescription("뒤로").performClick()
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.SILHOUETTE); vm.setShade(dev.procam.ui.Shade.LIGHT) }
        open("디자인"); snap("v16_13_design_custom")
        rule.onNodeWithTag("settingsScroll", useUnmergedTree = true).performTouchInput { swipeUp(); swipeUp() }
        snap("v16_14_design_bottom")
        rule.onNodeWithContentDescription("뒤로").performClick()
        rule.onNodeWithContentDescription("뒤로").performClick()

        // ---- guide pages + update notes
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.STANDARD); vm.setShade(dev.procam.ui.Shade.DARK); vm.showIntro(IntroKind.GUIDE); showIntro.value = true }
        var page = 1
        while (true) {
            snap("v16_15_guide_$page")
            if (rule.onAllNodesWithText("시작하기").fetchSemanticsNodes().isNotEmpty()) break
            rule.onNodeWithText("다음").performClick()
            page++
            check(page < 16) { "guide never ends" }
        }
        rule.runOnUiThread { vm.showIntro(IntroKind.WHATS_NEW) }
        snap("v16_16_whats_new")
        rule.onNodeWithText("RawEye ${dev.procam.ui.RELEASE_NOTES.first().version}").assertExists()
        rule.onNodeWithText("확인").performClick()
        check(vm.intro == null) { "intro should close" }
    }

    /** Launch animation frames: the long first-run intro and the short aperture opening of every later start. */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun v16Splash() {
        rule.mainClock.autoAdvance = false
        val first = androidx.compose.runtime.mutableStateOf(true)
        val key = androidx.compose.runtime.mutableIntStateOf(0)
        rule.setContent {
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF2E6E8E))) {
                androidx.compose.runtime.key(key.intValue) { dev.procam.ui.LaunchSplash(first.value) { } }
            }
        }
        val dir = "build/ui-snapshots"
        File(dir).mkdirs()
        var last = 0L
        for (ms in listOf(300L, 900L, 1400L, 1900L, 2250L, 2400L, 2700L, 3000L)) {
            rule.mainClock.advanceTimeBy(ms - last); last = ms
            rule.onRoot().captureRoboImage("$dir/v16_splash_first_$ms.png")
        }
        rule.runOnIdle { first.value = false; key.intValue++ }
        rule.mainClock.advanceTimeBy(16)
        last = 0L
        for (ms in listOf(100L, 400L, 600L, 800L)) {
            rule.mainClock.advanceTimeBy(ms - last); last = ms
            rule.onRoot().captureRoboImage("$dir/v16_splash_regular_$ms.png")
        }
    }

    /** Shutter hold / slides / joystick and the lens picker. */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun v16bShutterAndLens() {
        val vm = setup()
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { CameraScreen(vm) } }
        val snap = snapper()
        rule.runOnUiThread { vm.changeMode(CaptureMode.PHOTO) }
        val a0 = vm.assist
        check(a0.shutterHold == dev.procam.camera.ShutterHold.NONE && a0.swipeLeft == dev.procam.camera.ShutterSwipe.NONE &&
            a0.swipeRight == dev.procam.camera.ShutterSwipe.NONE && a0.swipeUp == dev.procam.camera.ShutterSwipe.NONE) { "gesture defaults: all off" }
        val shutter = rule.onNodeWithTag("shutter")

        // ---- defaults: sliding the shutter starts nothing (no burst, no locked video, no zoom)
        val zd = vm.currentRelativeZoom
        shutter.performTouchInput { down(center); moveBy(Offset(-120f, 0f)); up() }
        shutter.performTouchInput { down(center); moveBy(Offset(0f, -150f)); up() }
        shutter.performTouchInput { down(center); moveBy(Offset(120f, 0f)); up() }
        rule.waitForIdle()
        check(vm.burstCount == -1 && !vm.quickLocked && kotlin.math.abs(vm.currentRelativeZoom - zd) < 0.01f) { "slides are off by default" }

        // ---- joystick: hold, push up → zooms in; push right → EV up; let go → shutter springs back, values stay
        rule.runOnUiThread { vm.updateAssist(vm.assist.copy(shutterHold = dev.procam.camera.ShutterHold.JOYSTICK)) }
        val z0 = vm.currentRelativeZoom
        rule.mainClock.autoAdvance = false
        shutter.performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(450)
        shutter.performTouchInput { moveBy(Offset(0f, -300f)) }
        rule.mainClock.advanceTimeBy(700)
        snap("v16_20_joystick")
        check(vm.currentRelativeZoom > z0 * 1.3f) { "joystick up zooms in: $z0 → ${vm.currentRelativeZoom}" }
        rule.onNodeWithTag("shutterHint", useUnmergedTree = true).assertExists()
        val ev0 = vm.manual.ev
        shutter.performTouchInput { moveBy(Offset(300f, 300f)) }
        rule.mainClock.advanceTimeBy(900)
        check(vm.manual.ev > ev0) { "joystick right raises EV: $ev0 → ${vm.manual.ev}" }
        shutter.performTouchInput { up() }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        rule.onNodeWithTag("shutterHint", useUnmergedTree = true).assertDoesNotExist()
        val zKept = vm.currentRelativeZoom
        check(zKept > z0 * 1.2f) { "zoom stays after letting go" }

        // ---- slides, once turned on (left = burst, right = locked video, up = zoom)
        rule.runOnUiThread {
            vm.updateAssist(a0.copy(swipeLeft = dev.procam.camera.ShutterSwipe.BURST, swipeRight = dev.procam.camera.ShutterSwipe.VIDEO,
                swipeUp = dev.procam.camera.ShutterSwipe.ZOOM))
            vm.pickFocal(1f)
        }
        rule.mainClock.autoAdvance = false
        shutter.performTouchInput { down(center); moveBy(Offset(-120f, 0f)) }
        rule.mainClock.advanceTimeBy(200)
        snap("v16_21_slide_burst")
        check(vm.burstCount >= 0) { "slide left starts a burst" }
        shutter.performTouchInput { up() }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        check(vm.burstCount == -1) { "burst stops when the finger lifts" }

        val z1 = vm.currentRelativeZoom
        rule.mainClock.autoAdvance = false
        shutter.performTouchInput { down(center); moveBy(Offset(0f, -60f)); moveBy(Offset(0f, -150f)) }
        rule.mainClock.advanceTimeBy(200)
        check(vm.currentRelativeZoom > z1 * 1.2f) { "slide up zooms: $z1 → ${vm.currentRelativeZoom}" }
        shutter.performTouchInput { up() }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()

        rule.runOnUiThread { vm.pickFocal(1f) }
        shutter.performTouchInput { down(center); moveBy(Offset(120f, 0f)); up() }
        rule.waitForIdle()
        check(vm.quickLocked) { "slide right = locked QuickTake" }
        rule.runOnUiThread { vm.stopQuickTake() }

        // ---- half-press: hold locks, lifting shoots (focus lock is released afterwards)
        rule.runOnUiThread { vm.updateAssist(vm.assist.copy(shutterHold = dev.procam.camera.ShutterHold.HALF_PRESS)) }
        rule.mainClock.autoAdvance = false
        shutter.performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(450)
        check(vm.halfPressed) { "half-press holds" }
        snap("v16_22_half_press")
        shutter.performTouchInput { up() }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        check(!vm.halfPressed) { "half-press released" }
        rule.runOnUiThread { vm.updateAssist(a0) }

        // ---- lens picker: button on the zoom bar, field-of-view cards, folded camera-id list
        rule.onNodeWithTag("lensButton", useUnmergedTree = true).performClick()
        rule.onNodeWithTag("lensPicker").assertExists()
        snap("v16_23_lens_picker")
        val stops = vm.focalStops()
        check(stops.isNotEmpty()) { "focal stops" }
        val far = stops.last()
        rule.onNodeWithTag("focal_${far.label}").performScrollTo().performClick()
        rule.waitForIdle()
        check(abs(vm.currentRelativeZoom - far.relative) < 0.05f) { "card picks ${far.relative}: ${vm.currentRelativeZoom}" }
        rule.onNodeWithTag("lensButton", useUnmergedTree = true).performClick()
        rule.onNodeWithText("카메라 직접 선택 (고급)").performClick()
        snap("v16_24_lens_picker_advanced")
        val physical = vm.lenses.firstOrNull { it.isPhysical }
        if (physical != null) {
            rule.runOnUiThread { vm.selectLens(physical.id) }
            rule.waitForIdle()
            check(vm.lensFixed) { "physical lens = fixed" }
            snap("v16_25_lens_fixed")
            rule.onNodeWithTag("lensAuto", useUnmergedTree = true).performClick()
            rule.waitForIdle()
            check(!vm.lensFixed) { "자동 goes back to the lens system" }
        }

        // ---- settings: shutter gestures in 촬영 보조
        rule.runOnUiThread { vm.pickFocal(1f) }
        rule.onNodeWithContentDescription("설정").performClick()
        rule.onAllNodesWithText("촬영 보조").let { it[it.fetchSemanticsNodes().size - 1] }.performScrollTo().performClick()
        rule.onNodeWithText("셔터 꾹 누르기").performScrollTo()
        snap("v16_26_shutter_settings")
        rule.onNodeWithText("조이스틱").performScrollTo().performClick()
        check(vm.assist.shutterHold == dev.procam.camera.ShutterHold.JOYSTICK) { "joystick chosen in settings" }
    }

    /** Settings › 디자인 in any frame: the page row / text tab, or an icon tab named 디자인. */
    private fun openDesignPage(scroll: Boolean = true) {
        // performScrollTo never settles inside a rotated (landscape) layout: there the page is clicked where it is
        val byText = rule.onAllNodesWithText("디자인")
        val n = byText.fetchSemanticsNodes().size
        val node = if (n > 0) byText[n - 1] else rule.onAllNodesWithContentDescription("디자인")[0]
        (if (scroll) node.performScrollTo() else node).performClick()
    }

    /** Skins to snap: all, or the comma list in -Pskins=SIMPLE,PRO … */
    private fun testSkins() = System.getProperty("skins")?.takeIf { it.isNotBlank() }?.split(',')
        ?.map { n -> dev.procam.ui.Skin.valueOf(n.trim()) } ?: dev.procam.ui.Skin.entries

    /** Every skin: camera screen (photo + pro), its quick menu, settings › 디자인, and its launch animation. */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun skinGallery() {
        val vm = setup()
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { CameraScreen(vm) } }
        rule.mainClock.autoAdvance = true
        val snap = snapper()
        fun openSettings() {
            val byDesc = rule.onAllNodesWithContentDescription("설정").fetchSemanticsNodes()
            if (byDesc.isNotEmpty()) rule.onAllNodesWithContentDescription("설정")[0].performClick()
            else rule.onNodeWithTag("skinMenu").performClick()
        }
        fun openQuick() {
            val tagged = rule.onAllNodesWithTag("skinQuick").fetchSemanticsNodes()
            if (tagged.isNotEmpty()) rule.onAllNodesWithTag("skinQuick")[0].performClick()
            else rule.onAllNodesWithContentDescription("빠른 설정")[0].performClick()
        }
        fun closeSettings() {
            repeat(4) {
                if (rule.onAllNodesWithTag("settingsRoot").fetchSemanticsNodes().isEmpty()) return
                rule.onAllNodesWithContentDescription("뒤로")[0].performClick()
            }
            check(rule.onAllNodesWithTag("settingsRoot").fetchSemanticsNodes().isEmpty()) { "settings close" }
        }
        for (skin in testSkins()) {
            val shades = if (skin.darkOnly) listOf(dev.procam.ui.Shade.DARK) else listOf(dev.procam.ui.Shade.DARK, dev.procam.ui.Shade.LIGHT)
            for (sh in shades) {
                val k = "skin_${skin.name.lowercase()}_${sh.name.lowercase()}"
                rule.runOnUiThread { vm.setSkin(skin); vm.setShade(sh); vm.changeMode(CaptureMode.PHOTO) }
                snap("${k}_1_photo")
                if (sh == dev.procam.ui.Shade.DARK) {
                    openQuick()
                    check(rule.onAllNodesWithTag("quickPanel").fetchSemanticsNodes().isNotEmpty()) { "$skin quick panel opens" }
                    snap("${k}_2_quick")
                    openQuick()
                    rule.runOnUiThread { vm.changeMode(CaptureMode.PRO) }
                    snap("${k}_3_pro")
                    rule.runOnUiThread { vm.changeMode(CaptureMode.VIDEO) }
                    snap("${k}_4_video")
                    rule.runOnUiThread { vm.changeMode(CaptureMode.PHOTO) }
                    openSettings()
                    snap("${k}_5_settings")
                    openDesignPage()
                    snap("${k}_6_design")
                    closeSettings()
                }
            }
        }
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.STANDARD); vm.setShade(dev.procam.ui.Shade.DARK) }
    }

    /** Every skin held sideways (and upside down): photo, night, quick menu, pro — nothing may stop working or run off. */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun skinLandscape() {
        val vm = setup()
        val orientation = androidx.compose.runtime.mutableStateOf(90)
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { CameraScreen(vm, orientation.value) } }
        rule.mainClock.autoAdvance = true
        val snap = snapper()
        for (skin in testSkins()) {
            val k = "land_${skin.name.lowercase()}"
            rule.runOnUiThread { vm.setSkin(skin); vm.setShade(dev.procam.ui.Shade.DARK); orientation.value = 90; vm.changeMode(CaptureMode.PHOTO) }
            snap("${k}_1_photo")
            val tagged = rule.onAllNodesWithTag("skinQuick").fetchSemanticsNodes()
            if (tagged.isNotEmpty()) rule.onAllNodesWithTag("skinQuick")[0].performClick()
            else rule.onAllNodesWithContentDescription("빠른 설정")[0].performClick()
            check(rule.onAllNodesWithTag("quickPanel").fetchSemanticsNodes().isNotEmpty()) { "$skin quick panel opens in landscape" }
            snap("${k}_2_quick")
            if (tagged.isNotEmpty()) rule.onAllNodesWithTag("skinQuick")[0].performClick()
            else rule.onAllNodesWithContentDescription("빠른 설정")[0].performClick()
            rule.runOnUiThread { vm.changeMode(CaptureMode.PRO) }
            snap("${k}_3_pro")
            rule.runOnUiThread { vm.changeMode(CaptureMode.NIGHT); orientation.value = 270 }
            snap("${k}_4_night270")
            rule.runOnUiThread { vm.changeMode(CaptureMode.PHOTO) }
            val byDesc = rule.onAllNodesWithContentDescription("설정").fetchSemanticsNodes()
            if (byDesc.isNotEmpty()) rule.onAllNodesWithContentDescription("설정")[0].performClick() else rule.onNodeWithTag("skinMenu").performClick()
            openDesignPage(scroll = false)
            snap("${k}_5_settings")
            repeat(4) { if (rule.onAllNodesWithTag("settingsRoot").fetchSemanticsNodes().isNotEmpty()) rule.onAllNodesWithContentDescription("뒤로")[0].performClick() }
        }
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.STANDARD); orientation.value = 0 }
    }

    /** 1.0.0 fixes: joystick pushed down (short reach), sideways joystick axes, first-run setup upright and held sideways. */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun v17SetupAndJoystick() {
        val vm = setup()
        val showIntro = androidx.compose.runtime.mutableStateOf(false)
        val orientation = androidx.compose.runtime.mutableStateOf(0)
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                androidx.compose.foundation.layout.Box {
                    CameraScreen(vm, orientation.value)
                    if (showIntro.value) dev.procam.ui.IntroOverlay(vm)
                }
            }
        }
        val snap = snapper()
        check(!vm.assist.probeHiddenLenses) { "hidden camera ID probe is off by default" }
        rule.runOnUiThread {
            vm.setSkin(dev.procam.ui.Skin.STANDARD); vm.setShade(dev.procam.ui.Shade.DARK); vm.changeMode(CaptureMode.PHOTO)
            vm.updateAssist(vm.assist.copy(shutterHold = dev.procam.camera.ShutterHold.JOYSTICK,
                joyVertical = dev.procam.camera.JoyAxis.EV, joyHorizontal = dev.procam.camera.JoyAxis.NONE))
        }
        val shutter = rule.onNodeWithTag("shutter")
        // ---- a short push toward the bottom edge already counts fully: EV goes down
        rule.mainClock.autoAdvance = false
        val ev0 = vm.manual.ev
        shutter.performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(450)
        shutter.performTouchInput { moveBy(Offset(0f, 24.dp.toPx())) }
        rule.mainClock.advanceTimeBy(800)
        snap("v17_01_joystick_down")
        check(vm.manual.ev <= ev0 - 2) { "short push down lowers EV: $ev0 → ${vm.manual.ev}" }
        shutter.performTouchInput { up() }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        rule.onNodeWithTag("shutterHint", useUnmergedTree = true).assertDoesNotExist()
        // ---- held sideways (rot 90 = the user's "up" is the screen's right): pushing screen-right raises EV
        rule.runOnUiThread { vm.updateManual(vm.manual.copy(ev = 0)); orientation.value = 90; vm.deviceOrientation = 90 }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        shutter.performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(450)
        shutter.performTouchInput { moveBy(Offset(-60.dp.toPx(), 0f)) }
        rule.mainClock.advanceTimeBy(800)
        val evSide = vm.manual.ev
        shutter.performTouchInput { up() }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        check(evSide != 0) { "sideways push moves the vertical axis (EV) when held in landscape: $evSide" }
        rule.runOnUiThread { orientation.value = 0; vm.deviceOrientation = 0; vm.updateManual(vm.manual.copy(ev = 0)) }

        // ---- first-run setup: theme, physical lenses; portrait then held sideways
        for ((tag, deg) in listOf("port" to 0, "land" to 90)) {
            rule.runOnUiThread { orientation.value = deg; vm.deviceOrientation = deg; vm.showIntro(IntroKind.GUIDE); showIntro.value = true }
            rule.waitForIdle()
            var page = 1
            while (true) {
                snap("v17_setup_${tag}_$page")
                if (rule.onAllNodesWithText("시작하기").fetchSemanticsNodes().isNotEmpty()) break
                if (tag == "port" && rule.onAllNodesWithTag("setupSkin_SIMPLE").fetchSemanticsNodes().isNotEmpty()) {
                    rule.onNodeWithTag("setupSkin_SIMPLE").performClick()
                    check(dev.procam.ui.Themes.skin == dev.procam.ui.Skin.SIMPLE) { "setup picks the 라이트 theme" }
                    snap("v17_setup_${tag}_${page}b")
                    rule.onNodeWithTag("setupSkin_STANDARD").performClick()
                }
                if (tag == "port" && rule.onAllNodes(hasPlainText("휴대폰이 알려 주는 카메라만")).fetchSemanticsNodes().isNotEmpty()) {
                    rule.onAllNodes(hasPlainText("휴대폰이 알려 주는 카메라만"))[0].performClick()
                    check(!vm.assist.usePhysicalLenses) { "setup turns physical lenses off" }
                }
                // nothing picked = nothing changed: the labs stay off and the summary is there on the last step
                if (rule.onAllNodesWithTag("setup_labs").fetchSemanticsNodes().isNotEmpty())
                    check(vm.lab == dev.procam.camera.LabSettings()) { "setup leaves the labs off: ${vm.lab}" }
                rule.onNodeWithText("다음").performClick()
                page++
                check(page < 16) { "setup never ends" }
            }
            rule.onNodeWithTag("setupSummary").assertExists()
            rule.onNodeWithText("시작하기").performClick()
            check(vm.intro == null) { "setup closes" }
            rule.waitForIdle()
        }
        rule.runOnUiThread { vm.showIntro(IntroKind.WHATS_NEW); orientation.value = 90; vm.deviceOrientation = 90 }
        snap("v17_whats_new_land")
        rule.onNodeWithText("확인").performClick()
        rule.runOnUiThread { orientation.value = 0; vm.deviceOrientation = 0; vm.updateAssist(vm.assist.copy(usePhysicalLenses = true)) }
    }

    /** RealCam viewer in each theme family's frame (sample items: Robolectric has no media store), portrait and sideways. */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun v17Viewer() {
        val vm = setup()
        val now = System.currentTimeMillis()
        val sample = (0 until 12).map { k ->
            dev.procam.media.RealCamMedia.Item(android.net.Uri.parse("content://media/external/images/media/${100 + k}"), k == 2,
                "PC_20261208_1200${k}.jpg", now - k * 60_000L, 4000, 3000)
        }
        val orientation = androidx.compose.runtime.mutableStateOf(0)
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) {
            androidx.compose.foundation.layout.Box {
                CameraScreen(vm, orientation.value)
                if (vm.viewerOpen) dev.procam.ui.PhotoViewer(vm, sample)
            }
        } }
        rule.mainClock.autoAdvance = true
        val snap = snapper()
        check(vm.assist.galleryTap == dev.procam.camera.GalleryTap.APP) { "gallery button opens the gallery app by default" }
        for (skin in listOf(dev.procam.ui.Skin.STANDARD, dev.procam.ui.Skin.GALAXY, dev.procam.ui.Skin.MIRAGE, dev.procam.ui.Skin.FIND, dev.procam.ui.Skin.TILE)) {
            rule.runOnUiThread { vm.setSkin(skin); vm.setShade(dev.procam.ui.Shade.DARK); vm.viewerOpen = true }
            snap("v17_viewer_${skin.name.lowercase()}")
            rule.onAllNodesWithContentDescription("삭제")[0].performClick()
            snap("v17_viewer_${skin.name.lowercase()}_delete")
            rule.onNodeWithText("취소").performClick()
            rule.onAllNodesWithContentDescription("닫기")[0].performClick()
            check(!vm.viewerOpen) { "$skin viewer closes" }
        }
        // the gallery button set to 최근 사진 + RealCam 뷰어 opens the viewer
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.STANDARD); vm.updateAssist(vm.assist.copy(galleryTap = dev.procam.camera.GalleryTap.LATEST)) }
        rule.onNodeWithTag("gallery").performClick()
        check(vm.viewerOpen) { "gallery button opens the RawEye viewer" }
        rule.runOnUiThread { vm.viewerOpen = false; vm.updateAssist(vm.assist.copy(galleryTap = dev.procam.camera.GalleryTap.APP)) }
    }

    /** Launch animation of every skin (later starts), frames through the run. */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun skinSplashes() {
        rule.mainClock.autoAdvance = false
        val key = androidx.compose.runtime.mutableIntStateOf(0)
        rule.setContent {
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF2E6E8E))) {
                androidx.compose.runtime.key(key.intValue) { dev.procam.ui.LaunchSplash(false) { } }
            }
        }
        val dir = "build/ui-snapshots"
        File(dir).mkdirs()
        for (skin in testSkins()) {
            rule.runOnIdle { dev.procam.ui.Themes.skin = skin; dev.procam.ui.Themes.shade = dev.procam.ui.Shade.DARK; key.intValue++ }
            rule.mainClock.advanceTimeBy(16)
            val total = dev.procam.ui.skinSplashMs(skin).toLong()
            var last = 0L
            for (f in listOf(15, 40, 65, 90)) {
                val ms = total * f / 100
                rule.mainClock.advanceTimeBy(ms - last); last = ms
                rule.onRoot().captureRoboImage("$dir/skin_splash_${skin.name.lowercase()}_$f.png")
            }
        }
        dev.procam.ui.Themes.skin = dev.procam.ui.Skin.STANDARD
    }

    /** RealConnect: pairing over loopback (right code, wrong code, lockout), state + command flow. */
    @Test
    fun remoteLoopback() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewers = java.util.concurrent.LinkedBlockingQueue<String>()
        val cmds = java.util.concurrent.LinkedBlockingQueue<String>()
        val server = dev.procam.remote.RemoteServer(app, object : dev.procam.remote.RemoteServer.Listener {
            override fun onViewer(name: String?) { viewers.put(name ?: "-") }
            override fun onCommand(cmd: org.json.JSONObject) { cmds.put(cmd.toString()) }
        })
        server.start("4321", "TestCam")
        check(server.running && server.port > 0)
        val events = java.util.concurrent.LinkedBlockingQueue<String>()
        fun client() = dev.procam.remote.RemoteClient(object : dev.procam.remote.RemoteClient.Listener {
            override fun onConnected(cameraName: String) { events.put("connected:$cameraName") }
            override fun onFrame(bmp: android.graphics.Bitmap) { events.put("frame") }
            override fun onState(state: org.json.JSONObject) { events.put("state:" + state.optString("mode")) }
            override fun onClosed(why: String?) { events.put("closed:$why") }
        })
        fun next() = events.poll(5, java.util.concurrent.TimeUnit.SECONDS) ?: "timeout"
        val ok = client()
        ok.connect(listOf("127.0.0.1"), server.port, "4321", "Tablet")
        check(next() == "connected:TestCam") { "right code connects" }
        check(viewers.poll(5, java.util.concurrent.TimeUnit.SECONDS) == "Tablet")
        check(server.hasViewer)
        server.sendState("""{"mode":"PRO"}""")
        check(next() == "state:PRO")
        ok.send(org.json.JSONObject().put("c", "shutter"))
        check(cmds.poll(5, java.util.concurrent.TimeUnit.SECONDS)?.contains("shutter") == true)
        ok.close()
        check(next() == "closed:null")
        check(viewers.poll(5, java.util.concurrent.TimeUnit.SECONDS) == "-")
        // wrong code: refused, and after five tries the address is shut out
        repeat(4) {
            val bad = client()
            bad.connect(listOf("127.0.0.1"), server.port, "1111", "Bad")
            val e = next()
            check(e == "closed:연결 코드가 맞지 않습니다.") { e }
        }
        client().connect(listOf("127.0.0.1"), server.port, "1111", "Bad")
        check(next().contains("1분")) { "fifth wrong code locks" }
        client().connect(listOf("127.0.0.1"), server.port, "4321", "Late")
        check(next().startsWith("closed:")) { "locked address cannot pair even with the right code" }
        // a non-local address in a link is refused before connecting
        client().connect(listOf("8.8.8.8"), server.port, "4321", "Far")
        check(next().contains("로컬 네트워크 주소가 아닙니다"))
        server.release()
    }

    /** RealConnect screens: settings page, viewer connect list, viewer in portrait (state from the fake camera). */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun remoteScreens() {
        val vm = setup()
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewer = dev.procam.RemoteViewerModel(app)
        val page = androidx.compose.runtime.mutableIntStateOf(0)
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                when (page.intValue) {
                    0 -> dev.procam.ui.SettingsScreen(vm, dev.procam.ui.NaturalInsets(0.dp, 0.dp)) {}
                    else -> dev.procam.ui.RemoteViewerScreen(viewer) {}
                }
            }
        }
        val snap = snapper()
        rule.onAllNodesWithText("RealConnect").let { it[it.fetchSemanticsNodes().size - 1] }.performScrollTo().performClick()
        snap("remote_1_settings_off")
        rule.runOnUiThread { vm.updateRemoteEnabled(true) }
        snap("remote_2_settings_on")
        rule.onNodeWithTag("remoteCode").assertExists()
        rule.runOnUiThread {
            viewer.showForTest("", null, null, connected = false,
                found = listOf(dev.procam.remote.RemoteFinder.Found("SM-S928N", "192.168.0.23", 48620)),
                error = "연결 코드가 맞지 않습니다.")
            page.intValue = 1
        }
        snap("remote_3_connect")
        rule.onNodeWithTag("remoteFound").performClick()
        check(rule.onAllNodesWithTag("remoteCodeField").fetchSemanticsNodes().size == 2) { "code field opens under the picked camera" }
        snap("remote_4_connect_code")
        // a frame like the camera's portrait preview (sky over ground) and the fake camera's real state
        val bmp = android.graphics.Bitmap.createBitmap(720, 960, android.graphics.Bitmap.Config.ARGB_8888).also { b ->
            val c = android.graphics.Canvas(b)
            c.drawColor(0xFF6FA8DC.toInt())
            c.drawRect(0f, 600f, 720f, 960f, android.graphics.Paint().apply { color = 0xFF6AA84F.toInt() })
            c.drawCircle(560f, 180f, 70f, android.graphics.Paint().apply { color = 0xFFFFE599.toInt() })
        }
        for (m in listOf(CaptureMode.PHOTO, CaptureMode.PRO, CaptureMode.VIDEO)) {
            rule.runOnUiThread { vm.changeMode(m) }
            rule.runOnUiThread { viewer.showForTest("SM-S928N", vm.remote.state(), bmp, connected = true) }
            snap("remote_5_viewer_${m.name.lowercase()}")
        }
        rule.onNodeWithTag("remoteShutter").assertExists()
        rule.onNodeWithText("WB · 초점").performClick()
        rule.runOnUiThread { vm.changeMode(CaptureMode.PRO); viewer.showForTest("SM-S928N", vm.remote.state(), bmp, connected = true) }
        snap("remote_6_viewer_wb")
        // the camera held sideways (rotated 90°): the picture is turned to stand upright
        rule.runOnUiThread { vm.deviceOrientation = 90; viewer.showForTest("SM-S928N", vm.remote.state(), bmp, connected = true) }
        snap("remote_7_viewer_turned")
        // different RealCam versions: the older phone is asked to update (this device older → 업데이트 button)
        rule.runOnUiThread { vm.deviceOrientation = 0; UpdateCheck.current = "1.0.5"; viewer.applyCameraVersion("") }
        check(viewer.versionNote?.contains("1.0.4") == true && !viewer.selfOlder) { "old camera: ${viewer.versionNote}" }
        rule.onNodeWithTag("versionNote").assertExists()
        snap("remote_8_version_camera_older")
        rule.runOnUiThread { viewer.applyCameraVersion("1.0.6") }
        check(viewer.selfOlder) { "newer camera: this device updates" }
        rule.onNodeWithText("업데이트").assertExists()
        snap("remote_9_version_self_older")
        rule.runOnUiThread { viewer.applyCameraVersion("1.0.5") }
        check(viewer.versionNote == null) { "same version: no note" }
        check(vm.remoteVersionNote("Tab", "")?.contains("Tab") == true && vm.remoteVersionNote("Tab", "1.0.9")?.contains("이 휴대폰") == true &&
            vm.remoteVersionNote("Tab", "1.0.5") == null) { "camera-side notes" }
        rule.runOnUiThread { UpdateCheck.current = ""; vm.updateRemoteEnabled(false) }
    }

    /** The viewer on a tablet in landscape. */
    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun remoteTablet() {
        val vm = setup()
        val viewer = dev.procam.RemoteViewerModel(ApplicationProvider.getApplicationContext())
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { dev.procam.ui.RemoteViewerScreen(viewer) {} } }
        val bmp = android.graphics.Bitmap.createBitmap(720, 960, android.graphics.Bitmap.Config.ARGB_8888).also { it.eraseColor(0xFF6FA8DC.toInt()) }
        rule.runOnUiThread { vm.changeMode(CaptureMode.PRO); vm.deviceOrientation = 270; viewer.showForTest("SM-S928N", vm.remote.state(), bmp, connected = true) }
        snapper()("remote_8_tablet")
    }

    /** Batch 3: 프로 동영상 P/Av/Tv/M, 초기화 (shooting / presets), 화면 방향 lock (세로 · 가로 · 테마를 따라감). */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun v18ProVideoResetOrient() {
        val vm = setup()
        val settings = androidx.compose.runtime.mutableStateOf(false)
        val orientation = androidx.compose.runtime.mutableStateOf<Int?>(null)
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) {
            if (settings.value) dev.procam.ui.SettingsScreen(vm, dev.procam.ui.NaturalInsets(0.dp, 0.dp)) {} else CameraScreen(vm, orientation.value)
        } }
        rule.mainClock.autoAdvance = true
        val snap = snapper()
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.STANDARD); vm.setExpertModes(true); vm.changeMode(CaptureMode.PRO_VIDEO) }
        check(vm.exposureProgram == CaptureMode.MANUAL) { "pro video starts in M" }
        rule.onNodeWithTag("videoProgram").assertExists()
        snap("v18_01_provideo_m")
        rule.onNodeWithTag("vprog_SHUTTER").performClick()
        check(vm.exposureProgram == CaptureMode.SHUTTER && !vm.manual.shutterAuto) { "Tv fixes the shutter: ${vm.exposureProgram} ${vm.manual}" }
        check(vm.manual.exposureNs <= 1_000_000_000L / vm.video.fps) { "video shutter never longer than a frame" }
        snap("v18_02_provideo_tv")
        rule.onNodeWithTag("vprog_PROGRAM").performClick()
        check(vm.exposureProgram == CaptureMode.PROGRAM && vm.manual.shutterAuto) { "P leaves the shutter to the camera" }
        // the fake lens has one f-stop and video has no virtual aperture: Av is refused
        rule.onNodeWithTag("vprog_APERTURE").performClick()
        check(vm.exposureProgram == CaptureMode.PROGRAM) { "Av on a fixed lens is refused in video" }
        // the 일반 set has no program choice: pro video behaves as before
        rule.runOnUiThread { vm.setExpertModes(false) }
        check(vm.exposureProgram == CaptureMode.PRO_VIDEO) { "일반 set keeps the plain pro video" }
        check(rule.onAllNodesWithTag("videoProgram").fetchSemanticsNodes().isEmpty()) { "no P/Av/Tv/M row in the 일반 set" }
        rule.runOnUiThread { vm.setExpertModes(true); vm.changeMode(CaptureMode.MANUAL) }

        // ---- 초기화
        rule.runOnUiThread {
            vm.updatePhoto(vm.photo.copy(timerSec = 10, aspect = dev.procam.camera.Aspect.R1_1))
            vm.setIntensity(0.4f)
            settings.value = true
        }
        rule.onAllNodesWithText("정보 · 초기화").let { it[it.fetchSemanticsNodes().size - 1] }.performScrollTo().performClick()
        rule.onNodeWithTag("resetShooting").performScrollTo().performClick()
        snap("v18_03_reset_ask")
        rule.onNodeWithTag("resetShootingOk").performClick()
        rule.waitForIdle()
        check(vm.photo.timerSec == 0 && vm.photo.aspect == dev.procam.camera.Aspect.R4_3 && vm.filterIntensity == 1f) { "shooting settings back to defaults: ${vm.photo}" }
        check(vm.assist.expertModes) { "app settings stay" }
        rule.onNodeWithTag("resetAll").performScrollTo()
        snap("v18_04_reset_page")
        rule.onNodeWithTag("resetPresets").performScrollTo().performClick()
        rule.onNodeWithTag("resetPresetsOk").performClick()
        check(vm.userPresets.isEmpty() && vm.videoPresets == dev.procam.camera.VideoPresets.BUILT_INS) { "presets back to the built-in ones" }

        // ---- 화면 방향
        rule.runOnUiThread { settings.value = false; vm.updateScreenOrient(dev.procam.camera.ScreenOrient.LANDSCAPE) }
        snap("v18_05_lock_landscape")   // held upright, drawn sideways
        rule.runOnUiThread { vm.updateScreenOrient(dev.procam.camera.ScreenOrient.PORTRAIT); orientation.value = 90 }
        snap("v18_06_lock_portrait_turned")   // turned sideways, stays upright
        rule.runOnUiThread { orientation.value = null; vm.updateScreenOrient(dev.procam.camera.ScreenOrient.THEME); vm.setSkin(dev.procam.ui.Skin.MIRAGE) }
        check(vm.orientLock == dev.procam.camera.ScreenOrient.LANDSCAPE) { "camera themes default to landscape" }
        snap("v18_07_theme_mirage_landscape")
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.GALAXY) }
        check(vm.orientLock == dev.procam.camera.ScreenOrient.PORTRAIT) { "phone themes default to portrait" }
        rule.runOnUiThread { vm.setSkinLandscape(dev.procam.ui.Skin.GALAXY, true) }
        check(vm.orientLock == dev.procam.camera.ScreenOrient.LANDSCAPE) { "per-theme choice is kept" }
        rule.runOnUiThread { vm.setSkinLandscape(dev.procam.ui.Skin.GALAXY, false); settings.value = true }
        rule.onAllNodesWithText("디자인").let { it[it.fetchSemanticsNodes().size - 1] }.performScrollTo().performClick()
        rule.onNodeWithText("앱 화면 방향").performScrollTo()
        snap("v18_08_design_orient")
        rule.runOnUiThread { vm.updateScreenOrient(dev.procam.camera.ScreenOrient.AUTO) }
    }

    /** RealConnect DISP: 설정 → 라이브 → 촬영 정보 → 최근 사진 (+ big picture), in a theme of every family and the new ones. */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun v18RealConnect() {
        val vm = setup()
        val viewer = dev.procam.RemoteViewerModel(ApplicationProvider.getApplicationContext())
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { dev.procam.ui.RemoteViewerScreen(viewer) {} } }
        rule.mainClock.autoAdvance = true
        val snap = snapper()
        val bmp = android.graphics.Bitmap.createBitmap(720, 960, android.graphics.Bitmap.Config.ARGB_8888).also { b ->
            val c = android.graphics.Canvas(b)
            c.drawColor(0xFF6FA8DC.toInt())
            c.drawRect(0f, 600f, 720f, 960f, android.graphics.Paint().apply { color = 0xFF6AA84F.toInt() })
        }
        val shots = (0 until 9).map { k ->
            val t = android.graphics.Bitmap.createBitmap(160, 120, android.graphics.Bitmap.Config.ARGB_8888).also { it.eraseColor(listOf(0xFFE06666, 0xFF6FA8DC, 0xFF93C47D, 0xFFFFD966)[k % 4].toInt()) }
            dev.procam.RemoteShot("${200 + k}", k == 1, "PC_2026120${k}.jpg", 1_000_000L - k, t)
        }
        rule.runOnUiThread { vm.setExpertModes(true); vm.changeMode(CaptureMode.MANUAL) }
        for (skin in listOf(dev.procam.ui.Skin.STANDARD, dev.procam.ui.Skin.GALAXY, dev.procam.ui.Skin.MIRAGE, dev.procam.ui.Skin.CERAMIC,
            dev.procam.ui.Skin.TERMINAL, dev.procam.ui.Skin.INSTANT, dev.procam.ui.Skin.GLASS)) {
            val k = skin.name.lowercase()
            rule.runOnUiThread { vm.setSkin(skin); viewer.showForTest("SM-S928N", vm.remote.state(), bmp, connected = true); viewer.galleryForTest(shots) }
            rule.onNodeWithTag("remoteShutter").assertExists()   // 설정 (full panel) first
            rule.onNodeWithTag("dispKey").performClick()
            snap("v18_rc_${k}_1_live")
            rule.onNodeWithTag("dispKey").performClick()
            rule.onNodeWithTag("connectInfo").assertExists()
            rule.onNodeWithTag("info_SHUTTER").performClick()
            rule.onNodeWithTag("connectAdjust").assertExists()
            snap("v18_rc_${k}_2_info")
            rule.onNodeWithTag("dispKey").performClick()
            rule.onNodeWithTag("connectPanel").assertExists()      // 촬영 정보 only, no picture
            rule.onNodeWithTag("info_ISO").performClick()
            rule.onNodeWithTag("connectAdjust").assertExists()
            snap("v18_rc_${k}_2b_panel")
            rule.onNodeWithTag("dispKey").performClick()
            rule.onNodeWithTag("connectGallery").assertExists()
            snap("v18_rc_${k}_3_gallery")
            rule.onAllNodesWithTag("connectShot")[0].performClick()
            rule.onNodeWithTag("connectBig").assertExists()
            rule.onNodeWithTag("connectBigClose").performClick()
            rule.onNodeWithTag("dispKey").performClick()
            rule.onNodeWithTag("remoteShutter").assertExists()   // back to 설정
        }
        // the info screen sends the camera a value: ISO one stop up from AUTO
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.STANDARD); viewer.showForTest("SM-S928N", vm.remote.state(), bmp, connected = true) }
        val state = vm.remote.state()
        check(state.optString("glyph") == "M" && state.has("batt") && state.has("aps")) { "state carries the info-screen fields" }
        val ps = dev.procam.remote.RemoteProto.packThumb("{\"id\":\"7\"}", byteArrayOf(1, 2, 3))
        val (meta, at) = dev.procam.remote.RemoteProto.unpackThumb(ps)!!
        check(meta == "{\"id\":\"7\"}" && ps.size - at == 3) { "thumbnail framing round-trips" }
    }

    /** Every theme's own mode dial (전문 set), and the rotary / scale / notch gestures. */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun v18Dials() {
        val vm = setup()
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { CameraScreen(vm) } }
        rule.mainClock.autoAdvance = true
        val snap = snapper()
        rule.runOnUiThread { vm.setExpertModes(true); vm.changeMode(CaptureMode.AUTO) }
        for (skin in listOf(dev.procam.ui.Skin.STANDARD, dev.procam.ui.Skin.MIRAGE, dev.procam.ui.Skin.GALAXY, dev.procam.ui.Skin.VERDICT,
            dev.procam.ui.Skin.BANANA, dev.procam.ui.Skin.PANEL, dev.procam.ui.Skin.YELLOW, dev.procam.ui.Skin.MODERN,
            dev.procam.ui.Skin.EXPERT_LITE, dev.procam.ui.Skin.INSTANT, dev.procam.ui.Skin.GLASS)) {
            rule.runOnUiThread { vm.setSkin(skin); vm.changeMode(CaptureMode.AUTO) }
            rule.onNodeWithTag("modeDial").assertExists()
            snap("v18_dial_${skin.name.lowercase()}")
        }
        // scale (GALAXY): touching the right end points at the last mode
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.GALAXY); vm.changeMode(CaptureMode.AUTO) }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("modeDial").performTouchInput { down(Offset(width * 0.92f, height * 0.42f)); advanceEventTime(50); up() }
        rule.mainClock.advanceTimeBy(300)
        snap("v18_dial_galaxy_touch")
        check(rule.onAllNodes(hasPlainText(vm.modes.last().title)).fetchSemanticsNodes().isNotEmpty()) { "scale points where it is touched: mode=${vm.mode} last=${vm.modes.last()} modes=${vm.modes}" }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        // notch (MIRAGE): a long swipe still moves one mode
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.MIRAGE); vm.changeMode(CaptureMode.AUTO) }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("modeDial").performTouchInput { down(center); repeat(12) { moveBy(Offset(-30f, 0f)); advanceEventTime(16) }; up() }
        rule.mainClock.advanceTimeBy(300)
        val next = vm.modes[vm.modes.indexOf(CaptureMode.AUTO) + 1]
        val after = vm.modes[vm.modes.indexOf(CaptureMode.AUTO) + 2]
        check(rule.onAllNodes(hasPlainText(next.title)).fetchSemanticsNodes().isNotEmpty() &&
            rule.onAllNodes(hasPlainText(after.title)).fetchSemanticsNodes().isEmpty()) { "one notch per swipe" }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        // rotary (VERDICT): dragging the front rim sideways turns the big dial round its centre
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.VERDICT); vm.changeMode(CaptureMode.AUTO) }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("modeDial").performTouchInput {
            down(Offset(width / 2f, height / 2f))
            for (i in 1..12) { moveBy(Offset(-width * 0.45f / 12f, 0f)); advanceEventTime(16) }
            up()
        }
        rule.mainClock.advanceTimeBy(300)
        check(rule.onAllNodes(hasPlainText("그대로 두면 선택돼요")).fetchSemanticsNodes().isNotEmpty() ||
            rule.onAllNodes(hasPlainText("잠시 후 원래 모드로")).fetchSemanticsNodes().isNotEmpty()) { "rotary turn points at another mode (card shown)" }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
    }

    /** Demo: 가상 조리개 only in the 전문 set — the 일반 set's quick panel has no entry for it. */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun v18DemoVa() {
        val vm = setup()
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { CameraScreen(vm) } }
        rule.mainClock.autoAdvance = true
        val snap = snapper()
        fun quick() {
            val tagged = rule.onAllNodesWithTag("skinQuick").fetchSemanticsNodes()
            if (tagged.isNotEmpty()) rule.onAllNodesWithTag("skinQuick")[0].performClick()
            else rule.onAllNodesWithContentDescription("빠른 설정")[0].performClick()
        }
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.STANDARD); vm.setExpertModes(false); vm.changeMode(CaptureMode.PHOTO) }
        rule.waitForIdle()
        check(!vm.usesVirtual && vm.activeVirtualF == 0f) { "일반 set never uses the virtual aperture" }
        quick()
        snap("v18_demo_va_normal_quick")
        check(rule.onAllNodes(hasPlainText("가상 조리개")).fetchSemanticsNodes().isEmpty()) { "no 가상 조리개 entry in the 일반 set" }
        quick()
        rule.runOnUiThread { vm.setExpertModes(true); vm.changeMode(CaptureMode.APERTURE) }
        rule.waitForIdle()
        check(vm.usesVirtual) { "Av on a fixed lens uses the virtual aperture" }
        rule.onNodeWithText("가상 조리개", useUnmergedTree = true).performClick()
        snap("v18_demo_va_expert_av")
        // back to a non-Av mode: nothing turns it on by itself
        rule.runOnUiThread { vm.changeMode(CaptureMode.AUTO) }
        rule.waitForIdle()
        check(!vm.usesVirtual && vm.activeVirtualF == 0f) { "AUTO does not keep the virtual aperture on" }
        // 디자인 is the last settings page
        rule.onNodeWithContentDescription("설정").performClick()
        rule.onAllNodesWithText("디자인").let { it[it.fetchSemanticsNodes().size - 1] }.performScrollTo()
        snap("v18_demo_settings_end")
    }

    /** RealConnect viewer: its own settings (촬영 모드 · RealConnect · 테마), shot review, and the info-only screen in landscape. */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun v19ViewerSettings() {
        val vm = setup()
        val viewer = dev.procam.RemoteViewerModel(ApplicationProvider.getApplicationContext())
        var cameraAsked: Boolean? = null
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { dev.procam.ui.RemoteViewerScreen(viewer, onCamera = { cameraAsked = it }) {} } }
        rule.mainClock.autoAdvance = true
        val snap = snapper()
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        // not connected: the gear is on the connect screen too
        rule.onNodeWithTag("viewerGear").performClick()
        rule.onNodeWithTag("viewerSettings").assertExists()
        snap("v19_1_settings_idle")
        rule.onNodeWithTag("rcViewerOnly").performClick()
        check(prefs.viewerOnly) { "start in RealConnect saved" }
        rule.onNodeWithTag("rcCamera").performClick()
        check(cameraAsked == false) { "촬영 모드로 전환 asks for the camera (and drops the start-in-RealConnect)" }
        rule.onNodeWithContentDescription("뒤로").performClick()
        // connected
        val bmp = android.graphics.Bitmap.createBitmap(720, 960, android.graphics.Bitmap.Config.ARGB_8888).also { it.eraseColor(0xFF6FA8DC.toInt()) }
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.STANDARD); viewer.showForTest("SM-S928N", vm.remote.state(), bmp, connected = true); viewer.rateForTest(2300, 15) }
        rule.onNodeWithTag("viewerGear").performClick()
        snap("v19_2_settings_connected")
        rule.onNodeWithTag("rcQuality_LOW").performScrollTo().performClick()
        rule.onNodeWithTag("rcFps_24").performScrollTo().performClick()
        rule.onNodeWithTag("rcSave_ORIGINAL").performScrollTo().performClick()
        rule.onNodeWithTag("rcReview_2").performScrollTo().performClick()
        check(prefs.rcQuality == dev.procam.RcQuality.LOW && prefs.rcFps == 24 && prefs.rcSave == dev.procam.RcSave.ORIGINAL && prefs.rcReview == 2) { "RealConnect settings saved" }
        rule.onNodeWithTag("rcSaver").performScrollTo()
        snap("v19_3_settings_options")
        rule.onNodeWithTag("rcSkin_GLASS").performScrollTo().performClick()
        check(dev.procam.ui.Themes.skin == dev.procam.ui.Skin.GLASS && prefs.skin == dev.procam.ui.Skin.GLASS) { "theme from the viewer" }
        snap("v19_4_settings_theme")
        rule.onNodeWithContentDescription("뒤로").performClick()
        // review of a shot just taken
        val shotBmp = android.graphics.Bitmap.createBitmap(1200, 900, android.graphics.Bitmap.Config.ARGB_8888).also { b ->
            val c = android.graphics.Canvas(b); c.drawColor(0xFF93C47D.toInt())
            c.drawCircle(600f, 450f, 260f, android.graphics.Paint().apply { color = 0xFFE06666.toInt() })
        }
        rule.runOnUiThread { viewer.shotForTest(dev.procam.RemoteShot("shot", false, "RealCam_20261208_1402.jpg", 0L, shotBmp), "Pictures/RealConnect/RC_RealCam_20261208_1402.jpg") }
        rule.onNodeWithTag("shotReview").assertExists()
        snap("v19_5_review")
        rule.onNodeWithTag("shotReview").performClick()
        rule.waitForIdle()
        check(viewer.shot == null) { "tap closes the review (shot=${viewer.shot})" }
        rule.onNodeWithTag("shotReview").assertDoesNotExist()
        prefs.viewerOnly = false
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.STANDARD) }
    }

    /** The info-only DISP screen on a landscape tablet. */
    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun v19PanelTablet() {
        val vm = setup()
        val viewer = dev.procam.RemoteViewerModel(ApplicationProvider.getApplicationContext())
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { dev.procam.ui.RemoteViewerScreen(viewer) {} } }
        rule.mainClock.autoAdvance = true
        val snap = snapper()
        rule.runOnUiThread { vm.setExpertModes(true); vm.changeMode(CaptureMode.PRO_VIDEO) }
        for (skin in listOf(dev.procam.ui.Skin.VERDICT, dev.procam.ui.Skin.GLASS)) {
            rule.runOnUiThread { vm.setSkin(skin); viewer.showForTest("SM-S928N", vm.remote.state(), null, connected = true) }
            repeat(3) { rule.onNodeWithTag("dispKey").performClick() }
            rule.onNodeWithTag("connectPanel").assertExists()
            snap("v19_panel_tablet_${skin.name.lowercase()}")
            repeat(2) { rule.onNodeWithTag("dispKey").performClick() }   // 최근 사진 → 설정
        }
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.STANDARD) }
    }

    /** 사진 꾸미기: every watermark / strap / frame design on a landscape and a portrait picture, plus the settings and quick panel. */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun v20PhotoMarks() {
        import_marks()
        val vm = setup()
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { CameraScreen(vm) } }
        rule.mainClock.autoAdvance = true
        val snap = snapper()
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.STANDARD); vm.changeMode(CaptureMode.PHOTO) }
        rule.waitForIdle()
        // quick panel: 꾸미기 → 스트랩, then step the design
        val tagged = rule.onAllNodesWithTag("skinQuick").fetchSemanticsNodes()
        if (tagged.isNotEmpty()) rule.onAllNodesWithTag("skinQuick")[0].performClick()
        else rule.onAllNodesWithContentDescription("빠른 설정")[0].performClick()
        rule.waitForIdle()
        rule.onAllNodes(hasPlainText("꾸미기"))[0].performClick()
        rule.waitForIdle()
        rule.onAllNodes(hasPlainText("스트랩"))[0].performClick()
        rule.waitForIdle()
        check(vm.mark.kind == dev.procam.camera.MarkKind.STRAP) { "quick panel picks 스트랩" }
        rule.onAllNodes(hasPlainText("디자인: 화이트 ›"))[0].performClick()
        rule.waitForIdle()
        check(vm.mark.strap == dev.procam.camera.StrapStyle.BLACK) { "design chip steps to 블랙" }
        snap("v20_quick_mark")
        // settings › 사진 › 사진 꾸미기
        rule.runOnUiThread { vm.updateMark(vm.mark.copy(kind = dev.procam.camera.MarkKind.NONE)) }
        rule.onNodeWithContentDescription("설정").performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("사진").let { it[it.fetchSemanticsNodes().size - 1] }.performScrollTo().performClick()
        rule.waitForIdle()
        fun tap(t: String) { rule.onAllNodes(hasPlainText(t)).let { it[it.fetchSemanticsNodes().size - 1] }.performScrollTo().performClick(); rule.waitForIdle() }
        tap("스트랩")
        rule.onNodeWithTag("markPreview").performScrollTo()
        snap("v20_settings_strap")
        tap("필름 데이터")
        check(vm.mark.strap == dev.procam.camera.StrapStyle.FILM)
        rule.onNodeWithTag("markPreview").performScrollTo()
        snap("v20_settings_strap_film")
        tap("프레임"); tap("블러 배경")
        check(vm.mark.kind == dev.procam.camera.MarkKind.FRAME && vm.mark.frame == dev.procam.camera.FrameStyle.BLUR)
        rule.onNodeWithTag("markPreview").performScrollTo()
        snap("v20_settings_frame_blur")
        tap("워터마크"); tap("커스텀")
        rule.onNodeWithTag("markCustom").performScrollTo().performTextInput("© RawEye 2026")
        rule.waitForIdle()
        check(vm.mark.customText == "© RawEye 2026") { "custom text saved: ${vm.mark.customText}" }
        tap("서명")
        rule.onNodeWithTag("markPreview").performScrollTo()
        snap("v20_settings_wm_custom")
        val back = dev.procam.Prefs(ApplicationProvider.getApplicationContext()).loadMark()
        check(back == vm.mark) { "marks persist: $back" }
    }

    /** Renders every design straight to PNG (no UI) and checks the output sizes. */
    private fun import_marks() {
        val dir = File("build/ui-snapshots").apply { mkdirs() }
        val info = dev.procam.camera.PhotoMarker.sampleInfo("SM-S928N")
        val land = dev.procam.camera.PhotoMarker.sample(1200, 800)
        val port = dev.procam.camera.PhotoMarker.sample(800, 1200)
        val all = buildList {
            dev.procam.camera.WmStyle.entries.forEach { st -> dev.procam.camera.WmText.entries.forEach { t ->
                add("wm_${st.name.lowercase()}_${t.name.lowercase()}" to dev.procam.camera.MarkSettings(kind = dev.procam.camera.MarkKind.WATERMARK, wmStyle = st, wmText = t, customText = "© RawEye 2026"))
            } }
            dev.procam.camera.StrapStyle.entries.forEach { add("strap_${it.name.lowercase()}" to dev.procam.camera.MarkSettings(kind = dev.procam.camera.MarkKind.STRAP, strap = it)) }
            dev.procam.camera.FrameStyle.entries.forEach { add("frame_${it.name.lowercase()}" to dev.procam.camera.MarkSettings(kind = dev.procam.camera.MarkKind.FRAME, frame = it)) }
            add("frame_instant_caption" to dev.procam.camera.MarkSettings(kind = dev.procam.camera.MarkKind.FRAME, frame = dev.procam.camera.FrameStyle.INSTANT, customText = "여름 바다"))
            add("strap_white_nobrand" to dev.procam.camera.MarkSettings(kind = dev.procam.camera.MarkKind.STRAP, brand = false, date = false, deviceName = "My Phone"))
        }
        for ((n, m) in all) for ((o, src) in listOf("l" to land, "p" to port)) {
            val out = dev.procam.camera.PhotoMarker.render(src.copy(android.graphics.Bitmap.Config.ARGB_8888, true), m, info.copy(width = src.width, height = src.height))
            when (m.kind) {
                dev.procam.camera.MarkKind.STRAP -> check(out.width == src.width && out.height > src.height) { n }
                dev.procam.camera.MarkKind.FRAME -> check(out.width > src.width && out.height > src.height) { n }
                else -> check(out.width == src.width && out.height == src.height) { n }
            }
            java.io.FileOutputStream(File(dir, "v20_mark_${n}_$o.png")).use { out.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** 1:1 is centred in portrait on every theme; INSTANT's white print card keeps its chips readable in dark mode. */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun v21SquareAndPrintCard() {
        val vm = setup()
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { CameraScreen(vm) } }
        rule.mainClock.autoAdvance = true
        val snap = snapper()
        fun quick() {
            val tagged = rule.onAllNodesWithTag("skinQuick").fetchSemanticsNodes()
            if (tagged.isNotEmpty()) rule.onAllNodesWithTag("skinQuick")[0].performClick()
            else rule.onAllNodesWithContentDescription("빠른 설정")[0].performClick()
            rule.waitForIdle()
        }
        rule.runOnUiThread { vm.changeMode(CaptureMode.PHOTO); vm.updatePhoto(vm.photo.copy(aspect = dev.procam.camera.Aspect.R1_1)) }
        for (shade in listOf(dev.procam.ui.Shade.DARK, dev.procam.ui.Shade.LIGHT)) {
            rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.INSTANT); vm.setShade(shade) }
            rule.waitForIdle()
            quick()
            rule.onAllNodes(hasPlainText("비율"))[0].performClick(); rule.waitForIdle()
            snap("v21_instant_${shade.name.lowercase()}_quick_aspect")
            rule.onAllNodes(hasPlainText("꾸미기"))[0].performClick(); rule.waitForIdle()
            snap("v21_instant_${shade.name.lowercase()}_quick_mark")
            quick()
        }
        rule.runOnUiThread { vm.setShade(dev.procam.ui.Shade.DARK) }
        for (sk in dev.procam.ui.Skin.entries) {
            rule.runOnUiThread { vm.setSkin(sk) }
            rule.waitForIdle()
            snap("v21_square_${sk.name.lowercase()}")
        }
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.STANDARD); vm.updatePhoto(vm.photo.copy(aspect = dev.procam.camera.Aspect.R4_3)) }
    }

    @Test
    fun v22AeAfButton() {
        val vm = setup()
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { CameraScreen(vm) } }
        rule.mainClock.autoAdvance = true
        val snap = snapper()
        rule.waitForIdle()
        // (no camera under Robolectric: the engine never reports the lock, so only the button itself is checked)
        org.junit.Assert.assertEquals(1, rule.onAllNodesWithTag("aeafButton").fetchSemanticsNodes().size)
        rule.onAllNodesWithTag("aeafButton")[0].performClick(); rule.waitForIdle()
        snap("v22_aeaf_button")
        rule.runOnUiThread { vm.updateAssist(vm.assist.copy(aeafButton = false)) }
        rule.waitForIdle()
        org.junit.Assert.assertTrue(rule.onAllNodesWithTag("aeafButton").fetchSemanticsNodes().isEmpty())
        rule.runOnUiThread { vm.updateAssist(vm.assist.copy(aeafButton = true)) }
    }

    @Test
    fun v23AutoOff() {
        val vm = setup()
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { dev.procam.ui.SettingsScreen(vm, dev.procam.ui.NaturalInsets(0.dp, 0.dp)) {} } }
        rule.mainClock.autoAdvance = true
        val snap = snapper()
        check(vm.assist.autoOffMin == 5) { "자동 종료 defaults to 5 minutes" }
        check(!vm.busyForAutoOff) { "nothing running at start" }
        check(vm.assist.windowTurn) { "창도 함께 회전 is on by default" }
        rule.runOnUiThread { vm.updateAssist(vm.assist.copy(windowTurn = false)) }
        check(!Prefs(vm.getApplication()).loadAssist().windowTurn) { "창도 함께 회전 saved" }
        rule.runOnUiThread { vm.updateAssist(vm.assist.copy(windowTurn = true)) }
        rule.onAllNodes(hasPlainText("촬영 보조"))[0].performClick(); rule.waitForIdle()
        // [0] is the grid's 3분할
        rule.onAllNodes(hasPlainText("3분"))[1].performScrollTo(); rule.waitForIdle()
        snap("v23_auto_off")
        rule.onAllNodes(hasPlainText("3분"))[1].performClick(); rule.waitForIdle()
        check(vm.assist.autoOffMin == 3) { "chip sets 3 minutes" }
        check(Prefs(vm.getApplication()).loadAssist().autoOffMin == 3) { "saved" }
        rule.onAllNodes(hasPlainText("꺼짐"))[0].performClick(); rule.waitForIdle()
        check(vm.assist.autoOffMin == 0) { "off" }
        rule.runOnUiThread { vm.updateAssist(vm.assist.copy(autoOffMin = 5)) }
    }

    /** SLR (camera themes, 전문 set) and 스냅샷 (classic themes): info screen, hold the shutter to look, release to shoot, slide to cancel. */
    /** Night hint + tap adjust (밝기 · 그림자) drawn and placed per theme; a dark scene is faked through liveInfo. */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun v26SkinHints() {
        val vm = setup()
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { CameraScreen(vm, 0) } }
        rule.mainClock.autoAdvance = true
        val snap = snapper()
        for (skin in testSkins()) {
            val k = skin.name.lowercase()
            rule.runOnUiThread { vm.setSkin(skin); vm.setExpertModes(false); vm.changeMode(CaptureMode.PHOTO) }
            rule.mainClock.advanceTimeBy(5000)   // let the mode card fade
            rule.runOnUiThread { vm.liveInfo = dev.procam.camera.LiveInfo(iso = 3200, exposureNs = 60_000_000L) }
            check(vm.suggestNight) { "dark scene not faked" }
            rule.onNodeWithTag("nightHint").assertExists()
            rule.runOnUiThread { vm.changeTapShadows(0.4f); vm.setTapBrightness(0.7f) }
            rule.waitForIdle()
            rule.onNodeWithTag("tapAdjust").assertExists()
            snap("v26_${k}_1_dark")
            rule.runOnUiThread { vm.resetTapAdjust(); vm.changeMode(CaptureMode.NIGHT) }
            rule.mainClock.advanceTimeBy(4500)
            snap("v26_${k}_2_night")
        }
        rule.runOnUiThread { vm.liveInfo = dev.procam.camera.LiveInfo() }
    }

    /** Update check: red dot on every skin's settings key + banner at the top of 설정 when GitHub has a newer release. */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun v27UpdateDot() {
        check(UpdateCheck.newer("1.0.10", "1.0.9") && UpdateCheck.newer("v1.1", "1.0.0") && !UpdateCheck.newer("1.0.0", "1.0.0") && !UpdateCheck.newer("1.0.0", "1.0.1"))
        val vm = setup()
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { CameraScreen(vm, 0) } }
        rule.mainClock.autoAdvance = true
        val snap = snapper()
        rule.runOnUiThread { UpdateCheck.current = "1.0.0"; UpdateCheck.latest = "1.0.0" }
        check(rule.onAllNodesWithTag("updateDot").fetchSemanticsNodes().isEmpty()) { "no dot when up to date" }
        rule.runOnUiThread { UpdateCheck.latest = "1.0.1"; UpdateCheck.latestApk = "https://github.com/kgy9948/RawEye/releases/download/v1.0.1/RawEye-1.0.1.apk" }
        for (skin in dev.procam.ui.Skin.values()) {
            rule.runOnUiThread { vm.setSkin(skin) }
            rule.mainClock.advanceTimeBy(5000)
            snap("v27_${skin.name.lowercase()}")
        }
        for (skin in listOf(dev.procam.ui.Skin.STANDARD, dev.procam.ui.Skin.GALAXY)) {
            rule.runOnUiThread { vm.setSkin(skin) }
            rule.mainClock.advanceTimeBy(1000)
            val byDesc = rule.onAllNodesWithContentDescription(tx("설정")).fetchSemanticsNodes()
            if (byDesc.isNotEmpty()) rule.onAllNodesWithContentDescription(tx("설정"))[0].performClick() else rule.onNodeWithTag("skinMenu").performClick()
            rule.onNodeWithTag("updateBanner").assertExists()
            rule.onNodeWithTag("updateInstall").assertExists()
            snap("v27_settings_${skin.name.lowercase()}")
            if (skin == dev.procam.ui.Skin.STANDARD) {
                rule.runOnUiThread { UpdateInstall.state = UpdateInstall.St.Downloading(2_400_000, 4_600_000) }
                snap("v27_settings_downloading")
                rule.runOnUiThread { UpdateInstall.state = UpdateInstall.St.NeedPermission }
                snap("v27_settings_permission")
                rule.runOnUiThread { UpdateInstall.state = UpdateInstall.St.Failed(tx("내려받지 못했습니다. 인터넷 연결을 확인하세요")) }
                snap("v27_settings_failed")
                rule.runOnUiThread { UpdateInstall.state = UpdateInstall.St.Idle }
            }
            repeat(4) { if (rule.onAllNodesWithTag("settingsRoot").fetchSemanticsNodes().isNotEmpty()) rule.onAllNodesWithContentDescription(tx("뒤로"))[0].performClick() }
        }
        rule.runOnUiThread { UpdateCheck.latest = null; UpdateCheck.latestApk = null; vm.setSkin(dev.procam.ui.Skin.STANDARD) }
    }

    /** 엑스퍼트 digital zoom as frame lines, SLR on RealCam PRO, no 전문 set on RealCam 심플. */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun v28FrameZoom() {
        val fz = dev.procam.camera.FrameZoom
        val inf = Float.POSITIVE_INFINITY
        check(!fz.framed(inf, false, 24f, 1f) && fz.framed(inf, false, 24f, 50f / 24f) && fz.framed(inf, false, 24f, 75f / 24f))
        check(!fz.framed(inf, false, 24f, 100f / 24f) && !fz.framed(0f, false, 24f, 2f) && !fz.framed(inf, true, 24f, 2f))
        // S24 Ultra: 22.4 mm main, 3× telephoto → 50 is a frame, 75 really zooms (the still then comes from the telephoto)
        check(fz.framed(3f, false, 22.4f, 50f / 22.4f) && !fz.framed(3f, false, 22.4f, 75f / 22.4f))
        val vm = setup()
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { CameraScreen(vm, 0) } }
        rule.mainClock.autoAdvance = true
        val snap = snapper()
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.PRO); vm.setExpertModes(true) }
        rule.mainClock.advanceTimeBy(1500)
        check(CaptureMode.SLR in vm.modes) { "PRO has SLR: ${vm.modes}" }
        snap("v28_pro_modes")
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.GALAXY) }
        check(CaptureMode.SLR !in vm.modes) { "phone themes have no SLR" }
        // RealCam 심플: the 전문 set is off there but remembered for the other themes
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.SIMPLE) }
        check(!vm.expertModes && vm.assist.expertModes && vm.modes == listOf(CaptureMode.NIGHT, CaptureMode.PHOTO, CaptureMode.VIDEO)) { "simple: ${vm.modes}" }
        check(vm.mode in vm.modes) { "simple mode ${vm.mode}" }
        rule.runOnUiThread { vm.setExpertModes(false) }
        check(vm.assist.expertModes) { "the choice cannot change on simple" }
        rule.mainClock.advanceTimeBy(1500)
        val byDesc = rule.onAllNodesWithContentDescription(tx("설정")).fetchSemanticsNodes()
        if (byDesc.isNotEmpty()) rule.onAllNodesWithContentDescription(tx("설정"))[0].performClick() else rule.onNodeWithTag("skinMenu").performClick()
        rule.mainClock.advanceTimeBy(1000)
        snap("v28_simple_settings")
        repeat(4) { if (rule.onAllNodesWithTag("settingsRoot").fetchSemanticsNodes().isNotEmpty()) rule.onAllNodesWithContentDescription(tx("뒤로"))[0].performClick() }
        // 엑스퍼트: 35 · 50 · 75 are frames on the lens's own view, the preview is not magnified
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.EXPERT) }
        check(vm.expertModes && CaptureMode.SLR in vm.modes) { "expert set is back on other themes" }
        check(!vm.frameZoomAllowed) { "frame zoom is a lab feature, off by default" }
        rule.runOnUiThread { vm.updateLab(vm.lab.copy(frameZoom = true)) }
        rule.runOnUiThread { vm.changeMode(CaptureMode.AUTO) }
        rule.mainClock.advanceTimeBy(1500)
        check(rule.onAllNodesWithTag("frameZoom").fetchSemanticsNodes().isEmpty()) { "no frame at 1x" }
        check(vm.relOfMm(vm.mmOf(1f)) == 1f) { "the lens's own key is exactly 1x" }
        for (mm in listOf(35, 50, 75)) {
            rule.runOnUiThread { vm.zoomTo(vm.relOfMm(mm), settle = true) }
            rule.mainClock.advanceTimeBy(800)
            check(vm.mmOf(vm.currentRelativeZoom) == mm) { "the $mm key lands on $mm: ${vm.mmOf(vm.currentRelativeZoom)}" }
            val optical = vm.lenses.any { !it.isFront && it.relZoom > 1.05f && it.relZoom <= vm.relOfMm(mm) / 0.98f }
            check((vm.frameZoom != null) == !optical) { "frame at ${mm}mm unless a lens covers it (zoom ${vm.manual.zoom}, limit ${vm.frameLimit})" }
            if (!optical) rule.onNodeWithTag("frameZoom").assertExists()
            snap("v28_expert_$mm")
        }
        rule.runOnUiThread { vm.changeMode(CaptureMode.VIDEO) }
        rule.mainClock.advanceTimeBy(800)
        check(vm.frameZoom == null) { "video zooms the picture" }
        rule.runOnUiThread { vm.changeMode(CaptureMode.AUTO); vm.setSkin(dev.procam.ui.Skin.EXPERT_LITE) }
        check(vm.frameZoom == null) { "only 엑스퍼트 uses frames" }
        rule.runOnUiThread { vm.zoomTo(1f, settle = true); vm.setExpertModes(false); vm.setSkin(dev.procam.ui.Skin.STANDARD) }
    }

    /** Round mode dial (FIND · PRISM · METAL): 10 stops in the 전문 set with 스냅샷 must not overlap. */
    @Test
    @Config(qualifiers = "w360dp-h780dp-xxhdpi")
    fun v25RoundDial() {
        val vm = setup()
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { CameraScreen(vm, 0) } }
        rule.mainClock.autoAdvance = true
        val snap = snapper()
        for (skin in listOf(dev.procam.ui.Skin.FIND, dev.procam.ui.Skin.PRISM, dev.procam.ui.Skin.METAL)) {
            for (expert in listOf(false, true)) {
                rule.runOnUiThread { vm.setSkin(skin); vm.setExpertModes(expert); vm.changeMode(CaptureMode.SNAP) }
                rule.onAllNodesWithTag("holdTutorialOk").fetchSemanticsNodes().takeIf { it.isNotEmpty() }?.let { rule.onNodeWithTag("holdTutorialOk").performClick() }
                check(CaptureMode.SNAP in vm.modes) { "SNAP on ${skin.name}: ${vm.modes}" }
                snap("v25_dial_${skin.name.lowercase()}_${if (expert) "expert" else "normal"}")
            }
        }
    }

    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun v24HoldView() {
        val vm = setup()
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { CameraScreen(vm, 0) } }
        rule.mainClock.autoAdvance = true
        val snap = snapper()
        // ---- SLR only on camera themes with the 전문 set
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.STANDARD); vm.setExpertModes(true) }
        check(CaptureMode.SLR !in vm.modes && CaptureMode.SNAP !in vm.modes) { "no hold modes on RawEye themes: ${vm.modes}" }
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.MIRAGE) }
        check(CaptureMode.SLR in vm.modes && CaptureMode.SNAP !in vm.modes) { "SLR on camera themes: ${vm.modes}" }
        rule.runOnUiThread { vm.changeMode(CaptureMode.SLR) }
        rule.onNodeWithTag("holdTutorial").assertExists()
        snap("v24_01_slr_tutorial")
        rule.onNodeWithTag("holdTutorialOk").performClick()
        check(rule.onAllNodesWithTag("holdTutorial").fetchSemanticsNodes().isEmpty()) { "tutorial closes" }
        rule.onNodeWithTag("holdInfo").assertExists()
        check(vm.exposureProgram == CaptureMode.PROGRAM) { "SLR starts in P: ${vm.exposureProgram}" }
        snap("v24_02_slr_info")
        // mode cell → ◀ ▶ picks P / Av / Tv / M (Av needs a variable lens or the virtual aperture: skipped on the fake lens)
        rule.onNodeWithTag("info_PROG").performClick()
        // (Robolectric: Av is offered until the virtual aperture reports itself unavailable, then P · Tv · M remain)
        repeat(3) { if (vm.exposureProgram != CaptureMode.SHUTTER) { rule.onNodeWithTag("adjUp").performClick(); rule.waitForIdle() } }
        check(vm.exposureProgram == CaptureMode.SHUTTER) { "▶ reaches Tv: ${vm.exposureProgram}" }
        check(!vm.manual.shutterAuto) { "Tv fixes the shutter in SLR" }
        snap("v24_03_slr_program")
        // held: the live picture instead of the info
        rule.runOnUiThread { vm.setPeek(true) }
        check(rule.onAllNodesWithTag("holdInfo").fetchSemanticsNodes().isEmpty()) { "info hidden while the shutter is held" }
        snap("v24_04_slr_peek")
        rule.runOnUiThread { vm.setPeek(false) }
        // gestures: tap = no shot, hold + release = shot (timer shows it), hold + slide = cancel
        rule.runOnUiThread { vm.updatePhoto(vm.photo.copy(timerSec = 3)) }
        rule.onNodeWithTag("shutter").performTouchInput { down(center); advanceEventTime(60); up() }
        rule.waitForIdle()
        check(vm.countdown == 0 && vm.message == dev.procam.tx("셔터를 꾹 누르고 있다가 떼면 찍힙니다")) { "a tap does not shoot: ${vm.countdown} ${vm.message}" }
        rule.onNodeWithTag("shutter").performTouchInput { down(center); advanceEventTime(400); moveBy(androidx.compose.ui.geometry.Offset(6f, -4f)); advanceEventTime(200); up() }
        rule.waitForIdle()
        check(vm.countdown > 0) { "hold and release shoots" }
        rule.runOnUiThread { vm.onShutterPressed() }   // cancel the timer
        rule.onNodeWithTag("shutter").performTouchInput { down(center); advanceEventTime(300); moveBy(androidx.compose.ui.geometry.Offset(220f, 0f)); advanceEventTime(100); up() }
        rule.waitForIdle()
        check(vm.countdown == 0 && vm.message == dev.procam.tx("촬영 취소")) { "slide cancels: ${vm.countdown} ${vm.message}" }
        check(!vm.peeking) { "back to the info screen" }
        rule.runOnUiThread { vm.updatePhoto(vm.photo.copy(timerSec = 0)) }
        // ---- leaving the camera family drops SLR
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.SILHOUETTE) }
        check(vm.mode != CaptureMode.SLR && CaptureMode.SNAP in vm.modes) { "classic theme: no SLR, 스냅샷 instead: ${vm.mode} ${vm.modes}" }
        rule.runOnUiThread { vm.changeMode(CaptureMode.SNAP) }
        rule.onNodeWithTag("holdTutorial").assertExists()
        snap("v24_05_snap_tutorial")
        rule.onNodeWithTag("holdTutorialOk").performClick()
        snap("v24_06_snap_info")
        rule.onNodeWithTag("info_FLASH").performClick()
        val f0 = vm.manual.flash
        rule.onNodeWithTag("adjUp").performClick()
        rule.waitForIdle()
        check(vm.manual.flash != f0) { "flash changes from the info screen" }
        // 일반 set on a classic theme keeps 스냅샷
        rule.runOnUiThread { vm.setExpertModes(false) }
        check(vm.mode == CaptureMode.SNAP && CaptureMode.SNAP in vm.modes) { "스냅샷 in the 일반 set: ${vm.mode}" }
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.HALF) }
        snap("v24_07_snap_half")
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.STANDARD) }
        check(vm.mode != CaptureMode.SNAP) { "스냅샷 leaves with the classic theme" }
    }

    /**
     * English UI (run with `-Plang=en`, skipped otherwise): every theme's camera screen in both mode sets, quick and
     * filter panels, all settings pages, setup guide, what's new, SLR / Snapshot, permission-free screens. The text
     * report lists clipped or overflowing English.
     */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun enScreens() {
        org.junit.Assume.assumeTrue("English run only (-Plang=en)", dev.procam.L.en)
        val vm = setup()
        val settings = androidx.compose.runtime.mutableStateOf(false)
        val showIntro = androidx.compose.runtime.mutableStateOf(false)
        val orientation = androidx.compose.runtime.mutableStateOf(0)
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) {
            androidx.compose.foundation.layout.Box {
                if (settings.value) dev.procam.ui.SettingsScreen(vm, dev.procam.ui.NaturalInsets(0.dp, 0.dp)) {} else CameraScreen(vm, orientation.value)
                if (showIntro.value) dev.procam.ui.IntroOverlay(vm)
            }
        } }
        rule.mainClock.autoAdvance = true
        val snap = snapper()
        check(dev.procam.tx("설정") == "Settings") { "English strings loaded" }
        // ---- every theme, 일반 and 전문 sets
        for (skin in dev.procam.ui.Skin.entries) {
            val k = skin.name.lowercase()
            rule.runOnUiThread { vm.setSkin(skin); vm.setExpertModes(false); vm.changeMode(CaptureMode.PHOTO) }
            snap("en_skin_${k}_1_photo")
            rule.runOnUiThread { vm.changeMode(CaptureMode.PRO) }
            snap("en_skin_${k}_2_pro")
            rule.runOnUiThread { vm.setExpertModes(true); vm.changeMode(CaptureMode.APERTURE.takeIf { vm.modeAvailable(it) } ?: CaptureMode.PROGRAM) }
            snap("en_skin_${k}_3_expert")
            val quick = rule.onAllNodesWithContentDescription("Quick settings").fetchSemanticsNodes()
            if (quick.isNotEmpty()) {
                rule.onAllNodesWithContentDescription("Quick settings")[0].performClick()
                snap("en_skin_${k}_4_quick")
                rule.onAllNodesWithContentDescription("Quick settings")[0].performClick()
            }
            val hold = when (skin.family) { dev.procam.ui.SkinFamily.CAMERA -> CaptureMode.SLR; dev.procam.ui.SkinFamily.CLASSIC -> CaptureMode.SNAP; else -> null }
            if (hold != null) {
                rule.runOnUiThread { vm.changeMode(hold) }
                if (rule.onAllNodesWithTag("holdTutorial").fetchSemanticsNodes().isNotEmpty()) {
                    snap("en_skin_${k}_5_hold_tutorial")
                    rule.onNodeWithTag("holdTutorialOk").performClick()
                }
                snap("en_skin_${k}_6_hold_info")
            }
            rule.runOnUiThread { settings.value = true }
            snap("en_skin_${k}_7_settings")
            rule.runOnUiThread { settings.value = false }
        }
        // ---- settings pages (plain RealCam frame)
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.STANDARD); vm.setExpertModes(false); vm.changeMode(CaptureMode.PHOTO); settings.value = true }
        snap("en_set_0_home")
        for ((i, page) in listOf("Photo", "Video", "Save location · cloud", "Tweaks · merging", "Shooting assist", "Lenses", "RealConnect", "About · reset", "Design", "Labs").withIndex()) {
            rule.onAllNodesWithText(page).let { it[it.fetchSemanticsNodes().size - 1] }.performScrollTo().performClick()
            snap("en_set_${i + 1}_top")
            rule.onNodeWithTag("settingsScroll", useUnmergedTree = true).performTouchInput { swipeUp(); swipeUp() }
            snap("en_set_${i + 1}_mid")
            rule.onNodeWithTag("settingsScroll", useUnmergedTree = true).performTouchInput { swipeUp(); swipeUp(); swipeUp(); swipeUp() }
            snap("en_set_${i + 1}_end")
            rule.onNodeWithContentDescription("Back").performClick()
        }
        rule.runOnUiThread { settings.value = false }
        // ---- filters, lens picker, landscape
        rule.onNodeWithContentDescription("Filters").performClick()
        snap("en_cam_1_filters")
        rule.onNodeWithText("Film").performClick()
        snap("en_cam_2_film")
        rule.onNodeWithContentDescription("Filters").performClick()
        rule.onNodeWithTag("zoomBar").performTouchInput { longClick(center) }
        snap("en_cam_3_lens_picker")
        rule.onNodeWithText("Close").performClick()
        rule.runOnUiThread { vm.openEditor() }
        snap("en_cam_4_editor")
        rule.runOnUiThread { vm.cancelEditor(); orientation.value = 90; vm.changeMode(CaptureMode.PRO) }
        snap("en_cam_5_land_pro")
        rule.runOnUiThread { orientation.value = 0 }
        // ---- setup guide + what's new
        rule.runOnUiThread { vm.showIntro(IntroKind.GUIDE); showIntro.value = true }
        for (i in 0 until 12) {
            snap("en_guide_$i")
            val next = rule.onAllNodesWithText("Next").fetchSemanticsNodes()
            if (next.isEmpty()) break
            rule.onAllNodesWithText("Next")[0].performClick()
        }
        rule.runOnUiThread { vm.showIntro(IntroKind.WHATS_NEW) }
        snap("en_whatsnew")
    }

    /**
     * 실험실: forced 스냅샷 / SLR on every theme (both sets, hold info portrait + landscape), the film roll on the classic
     * themes (wind control, roll end card / rewind dial, change back to 0, never both at once), the Labs page, and the
     * two new themes (미라지 클래식 · 아틀리에).
     */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun v29Labs() {
        val vm = setup()
        val settings = androidx.compose.runtime.mutableStateOf(false)
        val orientation = androidx.compose.runtime.mutableStateOf(0)
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) {
            if (settings.value) dev.procam.ui.SettingsScreen(vm, dev.procam.ui.NaturalInsets(0.dp, 0.dp)) {} else CameraScreen(vm, orientation.value)
        } }
        rule.mainClock.autoAdvance = true
        val snap = snapper()
        fun dismissTutorial() {
            rule.onAllNodesWithTag("holdTutorialOk").fetchSemanticsNodes().takeIf { it.isNotEmpty() }?.let { rule.onNodeWithTag("holdTutorialOk").performClick() }
        }
        val skins = testSkins()
        // ---- defaults: every gimmick off, no forced modes
        check(vm.lab == dev.procam.camera.LabSettings()) { "lab defaults: ${vm.lab}" }
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.STANDARD); vm.setExpertModes(true) }
        check(CaptureMode.SNAP !in vm.modes && CaptureMode.SLR !in vm.modes) { "no hold modes on RawEye by default: ${vm.modes}" }
        // ---- forced 스냅샷 / SLR
        rule.runOnUiThread { vm.updateLab(vm.lab.copy(forceSnap = true, forceSlr = true)) }
        for (skin in skins) {
            val k = skin.name.lowercase()
            for (expert in listOf(false, true)) {
                rule.runOnUiThread { vm.setSkin(skin); vm.setExpertModes(expert); vm.changeMode(CaptureMode.PHOTO) }
                val m = vm.modes
                check(skin.snapOk(vm.lab) == (CaptureMode.SNAP in m)) { "$k snap: $m" }
                if (skin.family == dev.procam.ui.SkinFamily.CAMERA) check(CaptureMode.SNAP !in m) { "camera themes never get 스냅샷: $k" }
                if (skin.family == dev.procam.ui.SkinFamily.CLASSIC) check(CaptureMode.SLR !in m) { "classic themes never get SLR: $k" }
                snap("v29_force_${k}_${if (expert) "expert" else "normal"}")
            }
            for (hold in listOf(CaptureMode.SNAP, CaptureMode.SLR)) {
                if (hold !in vm.modes) continue
                val h = hold.name.lowercase()
                rule.runOnUiThread { vm.changeMode(hold) }
                dismissTutorial()
                snap("v29_hold_${k}_${h}_port")
                rule.runOnUiThread { orientation.value = 90 }
                snap("v29_hold_${k}_${h}_land")
                rule.runOnUiThread { orientation.value = 0 }
            }
        }
        rule.runOnUiThread { vm.updateLab(vm.lab.copy(forceSnap = false, forceSlr = false)); vm.setExpertModes(false); vm.changeMode(CaptureMode.PHOTO) }
        // ---- film roll + winding on the classic themes
        rule.runOnUiThread { vm.updateLab(vm.lab.copy(filmRoll = true, rollSize = 12, filmWind = true, develop = true)) }
        for (skin in skins.filter { it.filmBody }) {
            val k = skin.name.lowercase()
            rule.runOnUiThread { vm.setSkin(skin); vm.changeMode(CaptureMode.PHOTO); vm.loadNewFilm() }
            check(vm.filmShots == 0 && vm.filmWound && !vm.filmBlocked) { "$k fresh roll" }
            rule.runOnUiThread { vm.onFilmShot() }
            check(vm.needsWind && !vm.filmOut) { "$k wind after a shot" }
            rule.mainClock.advanceTimeBy(600)
            snap("v29_film_${k}_1_wind")
            val windTag = listOf("windLever", "windWheel", "windSlide", "pullPrint").first { rule.onAllNodesWithTag(it).fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithTag(windTag).performSemanticsAction(SemanticsActions.OnClick)
            check(!vm.needsWind) { "$k wound by $windTag" }
            // fill the roll: the last frame is not wound on, the change card / dial is shown alone
            rule.runOnUiThread { while (vm.filmShots < vm.rollSize) { vm.onFilmShot(); vm.windFilm() } }
            check(vm.filmOut && !vm.needsWind && vm.filmBlocked) { "$k roll end: out ${vm.filmOut} wind ${vm.needsWind}" }
            check(rule.onAllNodesWithTag("filmWind").fetchSemanticsNodes().isEmpty()) { "$k: winding and changing never overlap" }
            rule.mainClock.advanceTimeBy(600)
            snap("v29_film_${k}_2_out")
            val change = if (rule.onAllNodesWithTag("rewindDial").fetchSemanticsNodes().isNotEmpty()) "rewindDial" else "filmSwipe"
            check((change == "rewindDial") == skin.rewindDial) { "$k change control $change" }
            rule.runOnUiThread { vm.setFilmChangeProgress(0.5f) }
            snap("v29_film_${k}_3_changing")
            rule.onNodeWithTag(change).performSemanticsAction(SemanticsActions.OnClick)
            rule.mainClock.advanceTimeBy(3000)
            check(vm.filmShots == 0 && !vm.filmBlocked) { "$k new roll counts from 0: ${vm.filmShots}" }
            snap("v29_film_${k}_4_new")
        }
        rule.runOnUiThread { vm.updateLab(dev.procam.camera.LabSettings()); vm.loadNewFilm(); vm.setSkin(dev.procam.ui.Skin.STANDARD) }
        // ---- Labs page
        rule.runOnUiThread { settings.value = true }
        rule.onAllNodesWithText("실험실").let { it[it.fetchSemanticsNodes().size - 1] }.performScrollTo().performClick()
        snap("v29_labs_1_top")
        rule.onNodeWithTag("settingsScroll", useUnmergedTree = true).performTouchInput { swipeUp(); swipeUp() }
        snap("v29_labs_2_mid")
        rule.onNodeWithTag("settingsScroll", useUnmergedTree = true).performTouchInput { swipeUp(); swipeUp(); swipeUp(); swipeUp() }
        snap("v29_labs_3_end")
        // 시스템 튜닝: turning one on opens the warning box first; without WRITE_SECURE_SETTINGS it cannot be confirmed
        rule.onNodeWithTag("labSysAnim").performScrollTo().performClick()
        rule.onNodeWithTag("labSysAnimWarn").performScrollTo()
        snap("v29_labs_4_syswarn")
        rule.onNodeWithTag("labSysAnimOk").performClick()
        check(!vm.lab.sysAnim) { "sysAnim needs the adb grant first" }
        rule.onNodeWithTag("labSysAnimCancel").performClick()
        check(rule.onAllNodesWithTag("labSysAnimWarn").fetchSemanticsNodes().isEmpty()) { "warning closes on 취소" }
        rule.onNodeWithTag("sysLabRevert").performScrollTo().performClick()
        check(vm.lab == dev.procam.camera.LabSettings()) { "모두 되돌리기 leaves every lab off: ${vm.lab}" }
        rule.runOnUiThread { settings.value = false }
        // ---- the two new themes, both shades, settings frame home + quick panel
        for (skin in listOf(dev.procam.ui.Skin.MIRAGE_CLASSIC, dev.procam.ui.Skin.ATELIER)) {
            val k = skin.name.lowercase()
            val shades = if (skin.darkOnly) listOf(dev.procam.ui.Shade.DARK) else listOf(dev.procam.ui.Shade.DARK, dev.procam.ui.Shade.LIGHT)
            for (sh in shades) {
                rule.runOnUiThread { vm.setSkin(skin); vm.setShade(sh); vm.setExpertModes(true); vm.changeMode(CaptureMode.PHOTO) }
                rule.mainClock.advanceTimeBy(4000)
                snap("v29_${k}_${sh.name.lowercase()}_1_photo")
                rule.runOnUiThread { vm.changeMode(CaptureMode.MANUAL.takeIf { it in vm.modes } ?: CaptureMode.PRO) }
                snap("v29_${k}_${sh.name.lowercase()}_2_manual")
                rule.runOnUiThread { orientation.value = 90 }
                snap("v29_${k}_${sh.name.lowercase()}_3_land")
                rule.runOnUiThread { orientation.value = 0 }
            }
            rule.runOnUiThread { settings.value = true }
            snap("v29_${k}_4_settings")
            rule.runOnUiThread { settings.value = false }
        }
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.STANDARD); vm.setShade(dev.procam.ui.Shade.DARK); vm.setExpertModes(false) }
    }

    /**
     * Turning the mode dial fast on every theme (both sets, 야간 / 스마트 included) must not crash, and must end on a
     * mode the theme offers; also with the film roll full (the round dial is the rewind crank then).
     */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun v30DialSpin() {
        val vm = setup()
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { CameraScreen(vm, 0) } }
        rule.mainClock.autoAdvance = true
        val snap = snapper()
        fun spin(k: String) {
            for (tag in listOf("modeDial", "controlWheel", "modeBar")) {
                if (rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()) continue
                rule.onAllNodesWithTag(tag)[0].performTouchInput {
                    down(center); repeat(20) { moveBy(Offset(-24f, -6f)); advanceEventTime(12) }
                    repeat(40) { moveBy(Offset(24f, 6f)); advanceEventTime(12) }; up()
                }
                rule.onAllNodesWithTag(tag)[0].performTouchInput {
                    down(Offset(width * 0.85f, height * 0.3f)); repeat(30) { moveBy(Offset(-10f, 8f)); advanceEventTime(8) }; up()
                }
            }
            check(vm.mode in vm.modes) { "$k ends on an offered mode: ${vm.mode} / ${vm.modes}" }
        }
        for (skin in testSkins()) {
            val k = skin.name.lowercase()
            for (expert in listOf(false, true)) {
                rule.runOnUiThread { vm.setSkin(skin); vm.setExpertModes(expert); vm.changeMode(CaptureMode.PHOTO.takeIf { it in vm.modes } ?: vm.modes.first()) }
                rule.onAllNodesWithTag("holdTutorialOk").fetchSemanticsNodes().takeIf { it.isNotEmpty() }?.let { rule.onNodeWithTag("holdTutorialOk").performClick() }
                // every stop in a row, as a fast dial does
                rule.runOnUiThread { repeat(2) { vm.modes.forEach { m -> vm.changeMode(m) } } }
                spin("$k/$expert")
                rule.onAllNodesWithTag("holdTutorialOk").fetchSemanticsNodes().takeIf { it.isNotEmpty() }?.let { rule.onNodeWithTag("holdTutorialOk").performClick() }
            }
            snap("v30_spin_$k")
        }
        // film roll full: the round dial is the rewind crank, turning it changes the film and nothing crashes
        rule.runOnUiThread { vm.updateLab(vm.lab.copy(filmRoll = true, rollSize = 12)); vm.setExpertModes(false) }
        for (skin in testSkins().filter { it.rewindDial }) {
            rule.runOnUiThread { vm.setSkin(skin); vm.changeMode(CaptureMode.PHOTO); vm.loadNewFilm(); repeat(vm.rollSize) { vm.onFilmShot() } }
            check(vm.filmOut) { "${skin.name} roll full" }
            rule.onNodeWithTag("rewindDial").performTouchInput {
                down(Offset(width * 0.5f, height * 0.05f))
                repeat(90) { i -> val a = Math.toRadians(i * 9.0); moveTo(Offset(center.x + width * 0.45f * Math.sin(a).toFloat(), center.y - height * 0.45f * Math.cos(a).toFloat())); advanceEventTime(10) }
                up()
            }
            rule.mainClock.advanceTimeBy(2500)
            check(vm.filmShots == 0 && !vm.filmOut) { "${skin.name} rewound by turning: ${vm.filmShots}" }
        }
        rule.runOnUiThread { vm.updateLab(dev.procam.camera.LabSettings()); vm.setSkin(dev.procam.ui.Skin.STANDARD) }
    }

    /** RealConnect viewer: 설정 · 실험실 · 정보 · 업데이트 tabs, and the 실험실 tools over the live picture. */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun v31RealConnectLabs() {
        val vm = setup()
        val viewer = dev.procam.RemoteViewerModel(ApplicationProvider.getApplicationContext())
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { dev.procam.ui.RemoteViewerScreen(viewer) {} } }
        rule.mainClock.autoAdvance = true
        val snap = snapper()
        check(viewer.labCount == 0) { "RealConnect labs start off" }
        val bmp = android.graphics.Bitmap.createBitmap(720, 960, android.graphics.Bitmap.Config.ARGB_8888).also { b ->
            val c = android.graphics.Canvas(b)
            c.drawColor(0xFF6FA8DC.toInt())
            c.drawRect(0f, 600f, 720f, 960f, android.graphics.Paint().apply { color = 0xFF6AA84F.toInt() })
            c.drawCircle(500f, 220f, 110f, android.graphics.Paint().apply { color = 0xFFFFFFFF.toInt() })
            c.drawRect(80f, 420f, 300f, 700f, android.graphics.Paint().apply { color = 0xFF202020.toInt() })
        }
        rule.runOnUiThread { UpdateCheck.current = "1.0.5"; UpdateCheck.latest = "1.0.6"; viewer.showForTest("SM-S928N", vm.remote.state(), bmp, connected = true); viewer.applyCameraVersion("1.0.5") }
        rule.onAllNodesWithTag("viewerGear")[0].performClick()
        rule.onNodeWithTag("viewerSettings").assertExists()
        snap("v31_1_tab_settings")
        rule.onNodeWithTag("rcTab_1").performClick()
        snap("v31_2_tab_labs")
        for (k in listOf("peak", "zebra", "hist", "grid", "pinch", "buzz")) rule.onNodeWithTag("rcLab_$k").performScrollTo().performClick()
        rule.onNodeWithTag("rcLabInterval_5").performScrollTo().performClick()
        check(viewer.labPeak && viewer.labZebra && viewer.labHist && viewer.labGrid && viewer.labPinch && viewer.labBuzz && viewer.labInterval == 5 && viewer.labCount == 7) { "labs on" }
        snap("v31_3_tab_labs_on")
        rule.onNodeWithTag("rcTab_2").performClick()
        rule.onNodeWithTag("rcAbout", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("rcUpdate").assertExists()
        snap("v31_4_tab_about")
        rule.onAllNodesWithContentDescription("뒤로")[0].performClick()
        rule.runOnUiThread { viewer.analyzeNowForTest(bmp) }
        check(viewer.overlay != null && viewer.histogram != null) { "analysis ran" }
        rule.onNodeWithTag("rcHist").assertExists()
        rule.onNodeWithTag("rcInterval").assertExists()
        snap("v31_5_live_tools")
        rule.runOnUiThread { viewer.updateLab("mirror", true) }
        snap("v31_6_live_mirror")
        // interval: the viewer sends the shutter itself every N seconds while connected
        rule.onNodeWithTag("rcInterval").performClick()
        check(viewer.intervalOn) { "interval starts" }
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(11))
        check(viewer.intervalShots >= 2) { "interval shots: ${viewer.intervalShots}" }
        snap("v31_7_interval_running")
        rule.onNodeWithTag("rcInterval").performClick()
        check(!viewer.intervalOn) { "interval stops" }
        rule.runOnUiThread { viewer.labsOff() }
        check(viewer.labCount == 0 && viewer.overlay == null && viewer.histogram == null) { "labs off clears the overlays" }
        rule.runOnUiThread { UpdateCheck.latest = null; UpdateCheck.current = "" }
    }

    /** 1.4.0: professional filming tools (pro panel tools, speed, aids over the picture, settings). */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun v32ProTools() {
        val vm = setup()
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { CameraScreen(vm, 0) } }
        val snap = snapper()
        rule.runOnUiThread { vm.changeMode(CaptureMode.PRO_VIDEO) }
        check(vm.assist.let { it.hideStatusBar && it.hideNavBar && !it.falseColor && !it.audioMeter && !it.statusStrip && it.lut.isEmpty() }) { "defaults stay as before" }
        rule.onNodeWithTag("monitorBlock", useUnmergedTree = true).assertDoesNotExist()
        snap("v32_00_default")
        for (t in listOf("MONITOR", "LUT", "AUDIO", "MOVE")) { rule.onNodeWithTag("tool_$t").performClick(); snap("v32_01_tool_$t") }
        // A → B
        rule.runOnUiThread { vm.storeMovePoint(true); vm.updateManual(vm.manual.copy(zoom = 3f)); vm.storeMovePoint(false) }
        snap("v32_02_move_points")
        rule.onNodeWithTag("tool_MOVE").performClick()
        rule.runOnUiThread { vm.updateManual(vm.manual.copy(shutterAuto = false, shutterAngle = 180f)) }
        check(kotlin.math.abs(vm.manual.exposureNs - 1_000_000_000L / 60) < 1_000_000) { "180° at 30 fps: ${vm.manual.exposureNs}" }
        rule.onNodeWithText("180°", useUnmergedTree = true).performClick()
        snap("v32_03_angle")
        // a time picked elsewhere ends the angle
        rule.runOnUiThread { vm.updateManual(vm.manual.copy(exposureNs = 4_000_000L)) }
        check(vm.manual.shutterAngle == 0f && vm.manual.exposureNs == 4_000_000L) { "time wins" }
        rule.runOnUiThread { vm.updateAssist(vm.assist.copy(grid = true, gridType = dev.procam.camera.GridType.GOLDEN, safeArea = true, falseColor = true, histogram = true,
            audioMeter = true, statusStrip = true, timecode = dev.procam.camera.TimecodeMode.CLOCK, lut = dev.procam.filter.Lut.LOG709, lutInVideo = true)) }
        snap("v32_04_all_on")
        rule.runOnUiThread { vm.updateVideo(vm.video.copy(speed = dev.procam.camera.VideoSpeed.LAPSE, lapseSec = 5f)) }
        check(!vm.recordsSound) { "time-lapse has no sound" }
        snap("v32_05_lapse")
        val byDesc = rule.onAllNodesWithContentDescription(tx("설정")).fetchSemanticsNodes()
        if (byDesc.isNotEmpty()) rule.onAllNodesWithContentDescription(tx("설정"))[0].performClick() else rule.onNodeWithTag("skinMenu").performClick()
        for (title in listOf("동영상", "촬영 보조", "디자인")) {
            val n = rule.onAllNodesWithText(tx(title)).let { it[it.fetchSemanticsNodes().size - 1] }
            n.performScrollTo().performClick()
            snap("v32_06_${title}_a")
            for ((k, anchor) in when (title) {
                "동영상" -> listOf("촬영 속도", "LUT", "녹음 음량", "타임코드")
                "촬영 보조" -> listOf("격자 모양", "폴스 컬러", "상태 표시")
                else -> listOf("내비게이션 바 숨기기")
            }.withIndex()) {
                rule.onAllNodesWithText(tx(anchor)).let { it[it.fetchSemanticsNodes().size - 1] }.performScrollTo()
                snap("v32_06_${title}_b$k")
            }
            rule.onAllNodesWithContentDescription(tx("뒤로"))[0].performClick()
        }
    }

    /** 1.4.0: every skin with the system bars shown (the insets of a phone with a camera hole and three buttons), upright and both ways sideways. */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun v32SkinsWithBars() {
        val vm = setup()
        val turn = androidx.compose.runtime.mutableStateOf(0)
        rule.setContent {
            val o = turn.value
            // sideways: status bar along the edge that is up, buttons on the phone's own bottom edge
            val i = when (o) {
                90 -> dev.procam.ui.NaturalInsets(32.dp, 48.dp, right = 28.dp)
                270 -> dev.procam.ui.NaturalInsets(32.dp, 48.dp, left = 28.dp)
                else -> dev.procam.ui.NaturalInsets(36.dp, 48.dp)
            }
            androidx.compose.runtime.CompositionLocalProvider(dev.procam.ui.LocalNaturalInsets provides i) {
                MaterialTheme(colorScheme = darkColorScheme()) { CameraScreen(vm, o) }
            }
        }
        rule.mainClock.autoAdvance = true
        val snap = snapper()
        rule.runOnUiThread { vm.updateAssist(vm.assist.copy(statusStrip = true, audioMeter = true)) }
        for (skin in testSkins()) for (o in listOf(0, 90, 270)) {
            rule.runOnUiThread {
                vm.setSkin(skin); turn.value = o
                vm.changeMode(if (CaptureMode.PRO_VIDEO in vm.modes) CaptureMode.PRO_VIDEO else CaptureMode.VIDEO)
            }
            rule.mainClock.advanceTimeBy(1500)
            snap("v32b_${skin.name.lowercase()}_$o")
            if (o == 90 && vm.mode == CaptureMode.PRO_VIDEO) for (t in listOf("AUDIO", "MOVE")) {
                rule.onNodeWithTag("tool_$t").performClick(); rule.mainClock.advanceTimeBy(300)
                snap("v32c_${skin.name.lowercase()}_$t")
                rule.onNodeWithTag("tool_$t").performClick()
            }
        }
    }

    /** 1.5.0 잠금 화면: the viewer over the lock screen lists this session only, in every theme family; the switch and its guide. */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun v33LockViewer() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        setup()   // registers the fake cameras
        val vm = CameraViewModel(app, true)
        vm.reloadLenses()
        val now = System.currentTimeMillis()
        val sample = (0 until 3).map { k ->
            dev.procam.media.RealCamMedia.Item(android.net.Uri.parse("content://media/external/images/media/${100 + k}"), k == 1, "PC_20261222_1200${k}.jpg", now - k * 60_000L, 4000, 3000)
        }
        val withShots = androidx.compose.runtime.mutableStateOf(false)
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) {
            androidx.compose.foundation.layout.Box { CameraScreen(vm, 0); if (withShots.value) dev.procam.ui.PhotoViewer(vm, sample) }
        } }
        rule.mainClock.autoAdvance = true
        val snap = snapper()
        check(vm.assist.galleryTap == dev.procam.camera.GalleryTap.APP && vm.lastUri == null && vm.lastThumb == null)
        rule.onNodeWithTag("gallery").performClick()
        rule.waitUntil(5000) { rule.onAllNodesWithTag("lockAll").fetchSemanticsNodes().isNotEmpty() }
        check(vm.viewerOpen && vm.lockShots.isEmpty())
        snap("v33_lock_empty")
        rule.runOnUiThread { vm.viewerOpen = false; withShots.value = true }
        for (skin in listOf(dev.procam.ui.Skin.STANDARD, dev.procam.ui.Skin.GALAXY, dev.procam.ui.Skin.MIRAGE, dev.procam.ui.Skin.FIND, dev.procam.ui.Skin.TILE)) {
            rule.runOnUiThread { vm.setSkin(skin); vm.setShade(dev.procam.ui.Shade.DARK) }
            snap("v33_lock_viewer_${skin.name.lowercase()}")
        }
    }

    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun v33LockSettings() {
        val vm = setup()
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { CameraScreen(vm, 0) } }
        rule.mainClock.autoAdvance = true
        val snap = snapper()
        check(!vm.lockCamera) { "off by default" }
        rule.runOnUiThread { vm.settingsAsked = true }
        rule.onAllNodesWithText(tx("촬영 보조")).let { it[it.fetchSemanticsNodes().size - 1] }.performScrollTo().performClick()
        rule.onNodeWithTag("lockCamera").performScrollTo()
        snap("v33_lock_settings_off")
        rule.runOnUiThread { vm.updateLockCamera(true) }
        check(vm.lockCamera)
        rule.onNodeWithText(tx("빠른 설정에 타일 추가")).performScrollTo()
        snap("v33_lock_settings_on")
        rule.onNodeWithTag("lockGuide").performScrollTo()
        snap("v33_lock_settings_guide")
        rule.runOnUiThread { vm.updateLockCamera(false) }
        rule.onNodeWithTag("lockGuide").assertDoesNotExist()
    }

    /** "잠금 화면에서 바로 찍기를 켤까요?": upright, sideways, dark, light. */
    @Test
    @Config(qualifiers = "w384dp-h832dp-xxhdpi")
    fun v35LockOffer() {
        val vm = setup()
        dev.procam.Prefs(ApplicationProvider.getApplicationContext()).lockAsked = false
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) {
            androidx.compose.foundation.layout.Box { CameraScreen(vm, vm.deviceOrientation); dev.procam.ui.LockOfferOverlay(vm) }
        } }
        rule.mainClock.autoAdvance = true
        val snap = snapper()
        rule.runOnUiThread { vm.setSkin(dev.procam.ui.Skin.STANDARD); vm.setShade(dev.procam.ui.Shade.DARK); vm.offerLockCamera() }
        rule.onNodeWithTag("lockOffer").assertDoesNotExist()   // never on top of the setup / update notes
        rule.runOnUiThread { vm.dismissIntro() }
        snap("v35_lock_offer_dark")
        rule.runOnUiThread { vm.deviceOrientation = 90; vm.setShade(dev.procam.ui.Shade.LIGHT) }
        snap("v35_lock_offer_land")
        rule.onNodeWithTag("lockOfferYes").performClick()
        check(vm.lockCamera && !vm.lockOffer)
        rule.runOnUiThread { vm.updateLockCamera(false); vm.deviceOrientation = 0 }
    }
}
