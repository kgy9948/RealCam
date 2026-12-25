package dev.procam

import android.app.Activity
import android.app.KeyguardManager
import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.os.PowerManager
import android.provider.MediaStore
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * 잠금 화면에서 쓰기 (설정 › 촬영 보조 › 잠금 화면, off by default). The camera opens over the lock screen the way Android offers it to
 * camera apps (STILL_IMAGE_CAMERA_SECURE + showWhenLocked); the phone itself stays locked. The switch IS the enabled state of the two
 * components, so while it is off nothing of this exists for the system.
 */
object LockCamera {
    /** What the full app opens after the unlock ([SETTINGS], [GALLERY] or nothing). */
    const val EXTRA_OPEN = "dev.procam.OPEN"
    const val SETTINGS = "settings"
    const val GALLERY = "gallery"
    /** The full app was opened by an unlock that 잠금 화면에서 쓰기 would have spared: ask once whether to turn it on. */
    const val EXTRA_ASK = "dev.procam.ASK_LOCK"
    /** Open in the video mode (VIDEO_CAMERA). */
    const val EXTRA_VIDEO = "dev.procam.VIDEO"
    /** Reopening by itself after an update: while locked neither the camera nor the PIN screen may pop up. */
    const val EXTRA_QUIET = "dev.procam.QUIET"

    /** What [MainActivity] opens. */
    enum class Route { APP, LOCK_CAMERA, UNLOCK }

    /** Every start from outside. Shared text ([Intent.ACTION_SEND]) belongs to the full app, so it always waits for the owner. */
    fun route(action: String?, locked: Boolean, enabled: Boolean, quiet: Boolean): Route = when {
        !locked || quiet -> Route.APP      // [CameraActivity] simply stays behind the lock screen
        enabled && action != Intent.ACTION_SEND -> Route.LOCK_CAMERA
        else -> Route.UNLOCK
    }

    fun locked(ctx: Context): Boolean = ctx.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
    fun lockedOrOff(ctx: Context): Boolean = ctx.getSystemService(PowerManager::class.java)?.isInteractive == false || locked(ctx)
    fun wantsVideo(action: String?) = action == MediaStore.INTENT_ACTION_VIDEO_CAMERA

    /** The start [i] handed on to the full app: only what it understands, nothing else a stranger may have put in. */
    fun forApp(ctx: Context, i: Intent?): Intent = Intent(ctx, CameraActivity::class.java).apply {
        action = i?.action
        if (i == null) return@apply
        if (i.action == Intent.ACTION_SEND) putExtra(Intent.EXTRA_TEXT, i.getStringExtra(Intent.EXTRA_TEXT))
        putExtra(CameraActivity.EXTRA_CAMERA, i.getBooleanExtra(CameraActivity.EXTRA_CAMERA, false))
        putExtra(EXTRA_VIDEO, wantsVideo(i.action))
    }

    /** The full app was on screen when the phone was locked: after the unlock it belongs in front again. */
    var fullAppWasInFront = false

    private val parts = listOf(LockCameraActivity::class.java, LockTileService::class.java)

    fun enabled(ctx: Context): Boolean =
        ctx.packageManager.getComponentEnabledSetting(ComponentName(ctx, LockCameraActivity::class.java)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    fun setEnabled(ctx: Context, on: Boolean) {
        val st = if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        parts.forEach { ctx.packageManager.setComponentEnabledSetting(ComponentName(ctx, it), st, PackageManager.DONT_KILL_APP) }
    }

    /** Android's own "add this tile?" window. */
    fun addTile(ctx: Context, done: (added: Boolean) -> Unit) {
        val sb = ctx.getSystemService(StatusBarManager::class.java) ?: return done(false)
        try {
            sb.requestAddTileService(ComponentName(ctx, LockTileService::class.java), "RawEye",
                Icon.createWithResource(ctx, R.drawable.ic_tile), ctx.mainExecutor) { r ->
                done(r == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED || r == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED)
            }
        } catch (_: Throwable) { done(false) }
    }

    fun intent(ctx: Context): Intent = Intent(ctx, LockCameraActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private tailrec fun hostOf(ctx: Context?): Activity? = when (ctx) {
        is Activity -> ctx
        is ContextWrapper -> hostOf(ctx.baseContext)
        else -> null
    }

    /**
     * Everything that leaves the camera (sharing, other apps, links) goes through here: on the lock screen the phone has to be
     * unlocked first, anywhere else [action] simply runs.
     */
    fun guard(ctx: Context, action: () -> Unit) {
        val host = hostOf(ctx)
        if (host is LockCameraActivity) host.unlockThen(action) else action()
    }

    /** For things only the full app does (settings, older photos, presets): unlock, then carry on in [CameraActivity]. */
    fun inApp(ctx: Context, open: String?, action: () -> Unit) {
        val host = hostOf(ctx)
        if (host is LockCameraActivity) host.unlockThen { host.toApp(open) } else action()
    }
}

/**
 * The camera over the lock screen. It is a [CameraActivity] with its own task and its own view model in lock mode: no older photos, no
 * settings, no RealConnect. Turning the screen off closes it, so the list of shots never outlives the session.
 */
class LockCameraActivity : CameraActivity() {
    override val lockMode get() = true

    private val power by lazy { getSystemService(PowerManager::class.java) }
    private var started = false
    private var unlocking = false
    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { finish() }
    }

    override fun onStart() {
        super.onStart()
        started = true
        // only while on screen: a stopped app gets its broadcasts late, which would close the next session instead
        registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
    }

    override fun onStop() {
        started = false
        try { unregisterReceiver(screenOff) } catch (_: IllegalArgumentException) {}
        super.onStop()
        if (isChangingConfigurations) return
        if (!power.isInteractive) finish()
        else if (!unlocking) vm?.endLockSession()
    }

    /** Runs [action] once the phone is unlocked by its owner; nothing happens when that is cancelled. */
    fun unlockThen(action: () -> Unit) {
        if (vm?.recording == true) { vm?.toast(tx("녹화를 마친 뒤 잠금을 해제해 주세요")); return }
        val km = getSystemService(KeyguardManager::class.java)
        if (!km.isKeyguardLocked) { action(); return }
        unlocking = true
        km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() { unlocking = false; action() }
            override fun onDismissCancelled() = closed()
            override fun onDismissError() = closed()
            private fun closed() { unlocking = false; if (!started) vm?.endLockSession() }
        })
    }

    fun toApp(open: String?) {
        startActivity(Intent(this, CameraActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(EXTRA_CAMERA, true).putExtra(LockCamera.EXTRA_OPEN, open))
        finish()
    }
}

/** 빠른 설정 타일: the camera over the lock screen while locked, the full app otherwise. */
class LockTileService : TileService() {
    override fun onStartListening() {
        qsTile?.run { state = Tile.STATE_INACTIVE; label = "RawEye"; updateTile() }
    }

    @Suppress("DEPRECATION")
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val i = if (isLocked) LockCamera.intent(this)
        else Intent(this, CameraActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(CameraActivity.EXTRA_CAMERA, true)
        if (Build.VERSION.SDK_INT >= 34)
            startActivityAndCollapse(PendingIntent.getActivity(this, if (isLocked) 1 else 0, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        else startActivityAndCollapse(i)
    }
}
