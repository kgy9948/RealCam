package dev.procam

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The door of the app: launcher icon, side button, lock-screen shortcuts, camera intents and shared text all start this component
 * (its name must not change, home screens and button settings remember it). It shows nothing of its own and only decides what opens.
 *
 * It is declared showWhenLocked because the phone reads that from the manifest BEFORE the app runs: without it the lock screen asks
 * for the PIN first, and an app that is already running is not even told that it was started. The camera itself ([CameraActivity])
 * is not declared so and can never appear over the lock screen.
 */
class MainActivity : Activity() {
    private var waiting: Intent? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(null)   // nothing to restore; a saved state may still be the one of the old camera screen
        route(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        route(intent)
    }

    private fun route(i: Intent?) {
        when (LockCamera.route(i?.action, LockCamera.locked(this), LockCamera.enabled(this), i?.getBooleanExtra(LockCamera.EXTRA_QUIET, false) == true)) {
            LockCamera.Route.APP -> open(LockCamera.forApp(this, i).putExtra(CameraActivity.EXTRA_ICON, FreeDroidWarn.normal(i)))
            LockCamera.Route.LOCK_CAMERA -> {
                open(LockCamera.intent(this).putExtra(LockCamera.EXTRA_VIDEO, LockCamera.wantsVideo(i?.action)))
            }
            // the function is off (or something shared to RawEye): the owner unlocks, then the camera opens
            LockCamera.Route.UNLOCK -> { waiting = LockCamera.forApp(this, i); setContentView(lockedView()) }
        }
    }

    private fun open(i: Intent) {
        try { startActivity(i) } catch (_: Throwable) {}
        leave()
    }

    /** Starting over the lock screen pulled the app's task to the front: put it back, so that the unlock returns to where the owner was. */
    private fun leave() {
        if (LockCamera.locked(this) && !isTaskRoot && !LockCamera.fullAppWasInFront) moveTaskToBack(true)
        finish()
    }

    override fun onResume() {
        super.onResume()
        if (waiting != null) handler.postDelayed(ask, 700)   // in case the focus never comes
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && waiting != null && !asking && tries == 0) { handler.removeCallbacks(ask); handler.post(ask) }
    }

    override fun onDestroy() {
        handler.removeCallbacks(ask)
        super.onDestroy()
    }

    private val handler = Handler(Looper.getMainLooper())
    private var asking = false
    private var tries = 0
    private var askedAt = 0L
    /** The phone's own PIN window. It refuses at once while this window is still sliding over the lock screen: then ask again a moment later. */
    private val ask = Runnable { askUnlock() }

    private fun askUnlock() {
        if (waiting == null || asking || isFinishing) return
        asking = true
        tries++
        askedAt = SystemClock.elapsedRealtime()
        getSystemService(KeyguardManager::class.java).requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() {
                val i = waiting ?: return
                if (!isFinishing) open(i.putExtra(LockCamera.EXTRA_ASK, i.action != Intent.ACTION_SEND))
            }
            override fun onDismissCancelled() = refused()
            override fun onDismissError() = refused()
            private fun refused() {
                asking = false
                val atOnce = SystemClock.elapsedRealtime() - askedAt < 700
                if (atOnce && tries < 5 && !isFinishing) handler.postDelayed(ask, 400) else leave()
            }
        })
    }

    override fun onStop() {
        super.onStop()
        // the screen went off while waiting for the PIN: nothing stays behind on the lock screen
        if (waiting != null && !isFinishing && getSystemService(PowerManager::class.java)?.isInteractive == false) leave()
    }

    /** Behind the phone's own PIN screen: the name and one line, nothing of the camera. */
    private fun lockedView() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setBackgroundColor(Color.BLACK)
        val dp = resources.displayMetrics.density
        addView(ImageView(context).apply { setImageResource(R.mipmap.ic_launcher) }, LinearLayout.LayoutParams((72 * dp).toInt(), (72 * dp).toInt()))
        addView(TextView(context).apply {
            text = tx("잠금을 해제하면 카메라가 열립니다")
            setTextColor(0xFFE8EAED.toInt()); textSize = 16f; gravity = Gravity.CENTER
            setPadding((32 * dp).toInt(), (20 * dp).toInt(), (32 * dp).toInt(), 0)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
}
