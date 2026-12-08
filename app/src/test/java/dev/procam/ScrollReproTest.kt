package dev.procam

import android.app.Application
import android.hardware.camera2.CameraManager
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.procam.ui.CameraScreen
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowCameraCharacteristics

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w384dp-h832dp-xxhdpi")
class ScrollReproTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun scrollValue(): Float? =
        rule.onNodeWithTag("settingsScroll", useUnmergedTree = true).fetchSemanticsNode().config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.value?.invoke()

    private fun open(orient: Int): androidx.compose.runtime.MutableState<Int> {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val c = ShadowCameraCharacteristics.newCameraCharacteristics()
        shadowOf(app.getSystemService(CameraManager::class.java)).addCamera("0", c)
        val vm = CameraViewModel(app)
        val o = androidx.compose.runtime.mutableStateOf(orient)
        rule.setContent { MaterialTheme { CameraScreen(vm, o.value) } }
        rule.onNodeWithContentDescription("설정").performClick()
        rule.onAllNodesWithText("트윅 · 합성").let { it[it.fetchSemanticsNodes().size - 1] }.performClick()
        rule.waitForIdle()
        return o
    }

    /** Swipe in SCREEN coordinates, the way a finger moves on the glass: content "up" is screen-left at 90°, screen-right at 270°. */
    private fun fingerScroll(orient: Int, ms: Long = 300) {
        rule.onRoot().performTouchInput {
            val c = center
            val d = minOf(width, height) * 0.3f
            val (from, to) = when (orient) {
                90 -> androidx.compose.ui.geometry.Offset(c.x + d, c.y) to androidx.compose.ui.geometry.Offset(c.x - d, c.y)
                270 -> androidx.compose.ui.geometry.Offset(c.x - d, c.y) to androidx.compose.ui.geometry.Offset(c.x + d, c.y)
                else -> androidx.compose.ui.geometry.Offset(c.x, c.y + d) to androidx.compose.ui.geometry.Offset(c.x, c.y - d)
            }
            swipe(from, to, ms)
        }
        rule.waitForIdle()
    }

    private fun check(orient: Int) {
        open(orient)
        val before = scrollValue()!!
        fingerScroll(orient)
        val mid = scrollValue()!!
        fingerScroll(orient)
        val after = scrollValue()!!
        println("orientation=$orient scroll $before -> $mid -> $after")
        check(mid > before + 50 && after > mid + 50) { "orientation $orient: $before -> $mid -> $after" }
    }

    @Test fun portrait() = check(0)
    @Test fun landscapeLeft() = check(90)
    @Test fun landscapeRight() = check(270)

    /** Phone wobbling between portrait and landscape while reading must not throw the page back to the top. */
    @Test
    fun orientationFlipKeepsPosition() {
        val o = open(0)
        fingerScroll(0); fingerScroll(0)
        val before = scrollValue()!!
        rule.runOnUiThread { o.value = 90 }
        rule.waitForIdle()
        rule.runOnUiThread { o.value = 0 }
        rule.waitForIdle()
        val after = scrollValue()!!
        println("flip: $before -> $after")
        check(after >= before - 1) { "flip reset scroll: $before -> $after" }
    }

    /** A quick flick must fling further down, never bounce back up. */
    @Test
    fun flickLandscape() {
        open(90)
        fingerScroll(90, 60)
        rule.mainClock.advanceTimeBy(2000)
        val v = scrollValue()!!
        println("flick90: $v")
        check(v > 100) { "flick went to $v" }
    }

    @Test
    fun flickPortrait() {
        open(0)
        fingerScroll(0, 60)
        rule.mainClock.advanceTimeBy(2000)
        val v = scrollValue()!!
        println("flick0: $v")
        check(v > 100) { "flick went to $v" }
    }

    private fun settingsLandscape(): Boolean {
        val sz = rule.onNodeWithTag("settingsScroll", useUnmergedTree = true).fetchSemanticsNode().size
        return sz.width > sz.height   // measured before the rotation layer: landscape pages are wider than tall
    }

    /** Turning the phone while the settings are open lays them out in landscape (and back), keeping the scroll position. */
    @Test
    fun settingsFollowRotation() {
        val o = open(0)
        if (System.getProperty("noscroll") == null) fingerScroll(0)
        val pos = scrollValue()!!
        check(!settingsLandscape())
        for (turn in listOf(90, 0, 270)) {
            rule.runOnUiThread { o.value = turn }
            rule.mainClock.advanceTimeBy(1000)
            rule.waitForIdle()
            println("turn $turn: landscape=${settingsLandscape()} scroll=${scrollValue()}")
            check(settingsLandscape() == (turn != 0)) { "settings did not follow orientation $turn" }
        }
        rule.runOnUiThread { o.value = 0 }
        rule.mainClock.advanceTimeBy(1000); rule.waitForIdle()
        check(scrollValue()!! >= pos - 1) { "rotation lost the scroll position" }
    }

    /** Frames of the portrait → landscape transition (rotation + fade, not a jump). */
    @Test fun rotationAnimates() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app.getSystemService(CameraManager::class.java)).addCamera("0", ShadowCameraCharacteristics.newCameraCharacteristics())
        val vm = CameraViewModel(app)
        val o = androidx.compose.runtime.mutableStateOf(0)
        rule.setContent { MaterialTheme { CameraScreen(vm, o.value) } }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        o.value = 90
        val dir = java.io.File("build/ui-snapshots").apply { mkdirs() }
        for (t in listOf(0, 80, 160, 240, 400)) {
            if (t > 0) rule.mainClock.advanceTimeBy(80L.coerceAtMost(t.toLong()) + if (t == 400) 80L else 0L)
            rule.onRoot().captureRoboImage("${dir.path}/rot_$t.png")
        }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
    }
}
