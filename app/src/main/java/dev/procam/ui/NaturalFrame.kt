package dev.procam.ui

import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.view.Surface
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * What covers the edges of the phone's natural (portrait) frame, whichever way the window is turned: the camera hole and
 * the bars that are shown. Held sideways, a visible status bar lies along the frame's [left] or [right] edge.
 */
data class NaturalInsets(val top: Dp, val bottom: Dp, val left: Dp = 0.dp, val right: Dp = 0.dp) {
    /** The same edges as seen by a panel turned with [rotateLayout] by [degrees] (0 / ±90 / 180). */
    fun turned(degrees: Int): NaturalInsets = when (((degrees % 360) + 360) % 360) {
        90 -> NaturalInsets(top = right, bottom = left, left = top, right = bottom)
        180 -> NaturalInsets(top = bottom, bottom = top, left = right, right = left)
        270 -> NaturalInsets(top = left, bottom = right, left = bottom, right = top)
        else -> this
    }
}

/** Set by [NaturalFrame]; null where the window never turns (previews, tests): read the window insets directly then. */
val LocalNaturalInsets = staticCompositionLocalOf<NaturalInsets?> { null }

/** How far [NaturalFrame] turns the app back (0, ±90, 180); null where the window never turns. */
val LocalWindowTurn = staticCompositionLocalOf<Int?> { null }

/**
 * The phone orientation the UI is laid out for (0 / 90 / 270), with 화면 방향 applied: a portrait lock keeps 0, a
 * landscape lock follows the side the (landscape-locked) window actually took so the screen and screenshots agree.
 */
@Composable
fun lockedOrientation(lock: dev.procam.camera.ScreenOrient, sensor: Int): Int {
    val turn = LocalWindowTurn.current
    return when (lock) {
        dev.procam.camera.ScreenOrient.PORTRAIT -> 0
        dev.procam.camera.ScreenOrient.LANDSCAPE -> when {
            turn == -90 -> 270
            turn == 90 -> 90
            sensor == 90 || sensor == 270 -> sensor
            else -> 270
        }
        else -> sensor
    }
}

/**
 * The window turns with the phone (so system screenshots and screen recordings come out the way the phone is held),
 * but the app keeps drawing in the phone's natural portrait frame: everything is turned back by the display rotation.
 * The look is the same as a portrait-locked window — landscape is still done by [rotateLayout] on the panels.
 * The angle is derived from the window's actual shape, so a frame where the rotation and the new size disagree
 * never lays the screen out sideways.
 */
@Composable
fun NaturalFrame(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    var rotation by remember { mutableIntStateOf(view.display?.rotation ?: Surface.ROTATION_0) }
    DisposableEffect(view) {
        val dm = ctx.getSystemService(DisplayManager::class.java)
        val l = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(id: Int) {}
            override fun onDisplayRemoved(id: Int) {}
            override fun onDisplayChanged(id: Int) { view.display?.rotation?.let { rotation = it } }
        }
        dm?.registerDisplayListener(l, Handler(Looper.getMainLooper()))
        onDispose { dm?.unregisterDisplayListener(l) }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val land = constraints.maxWidth > constraints.maxHeight
        // The new size arrives with the configuration change, the display listener a little later: read the rotation
        // now, so a turn to 270° never has frames laid out with the old (0° → -90°) guess, i.e. upside down.
        val rot = view.display?.rotation ?: rotation
        // ROTATION_90: the phone's top is at the window's left → turn the content a quarter anticlockwise.
        val counter = if (land) (if (rot == Surface.ROTATION_270) 90 else -90) else (if (rot == Surface.ROTATION_180) 180 else 0)
        val d = LocalDensity.current
        val ld = LocalLayoutDirection.current
        val cut = WindowInsets.displayCutout
        val bars = WindowInsets.statusBars
        val nav = WindowInsets.navigationBars
        fun edge(side: Int): Int = when (side) {   // 0 top, 1 right, 2 bottom, 3 left of the window
            0 -> maxOf(cut.getTop(d), bars.getTop(d), nav.getTop(d))
            1 -> maxOf(cut.getRight(d, ld), bars.getRight(d, ld), nav.getRight(d, ld))
            2 -> maxOf(cut.getBottom(d), bars.getBottom(d), nav.getBottom(d))
            else -> maxOf(cut.getLeft(d, ld), bars.getLeft(d, ld), nav.getLeft(d, ld))
        }
        val topSide = when (counter) { -90 -> 3; 90 -> 1; 180 -> 2; else -> 0 }
        val insets = with(d) { NaturalInsets(edge(topSide).toDp(), if (counter == 0) nav.getBottom(d).toDp() else edge((topSide + 2) % 4).toDp(),
            left = edge((topSide + 3) % 4).toDp(), right = edge((topSide + 1) % 4).toDp()) }
        Box(Modifier.fillMaxSize().rotateLayout(counter)) {
            CompositionLocalProvider(LocalNaturalInsets provides insets, LocalWindowTurn provides counter) { content() }
        }
    }
}
