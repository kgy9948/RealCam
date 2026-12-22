package dev.procam

import android.view.Window
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * 알림바 / 내비게이션 바 숨기기 (AssistSettings.hideStatusBar / hideNavBar), the same for every RealCam window. The app always
 * draws edge to edge; a bar that is shown lies over the app's own background and NaturalFrame keeps the controls clear of it.
 */
object SystemBars {
    /** Set by the camera screen: something light lies behind the bars, so their icons must be dark. */
    var lightBehind by mutableStateOf(false)

    /** Once per window: edge to edge, bars see-through. */
    @Suppress("DEPRECATION")
    fun setup(w: Window) {
        WindowCompat.setDecorFitsSystemWindows(w, false)
        w.statusBarColor = android.graphics.Color.TRANSPARENT
        w.navigationBarColor = android.graphics.Color.TRANSPARENT
        w.isStatusBarContrastEnforced = false
        w.isNavigationBarContrastEnforced = false
    }

    /** Call again whenever the window comes back to the front: the system forgets hidden bars behind dialogs and other apps. */
    fun apply(w: Window, hideStatus: Boolean, hideNav: Boolean) {
        WindowInsetsControllerCompat(w, w.decorView).run {
            // a swipe from the edge shows a hidden bar for a moment
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (hideStatus) hide(WindowInsetsCompat.Type.statusBars()) else show(WindowInsetsCompat.Type.statusBars())
            if (hideNav) hide(WindowInsetsCompat.Type.navigationBars()) else show(WindowInsetsCompat.Type.navigationBars())
        }
    }

    fun icons(w: Window, light: Boolean) {
        WindowInsetsControllerCompat(w, w.decorView).run { isAppearanceLightStatusBars = light; isAppearanceLightNavigationBars = light }
    }
}
