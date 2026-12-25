package dev.procam

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings

/**
 * 🧪 시스템 튜닝 (실험실 2차): Android values RealCam changes only while it needs them, each with an exact backup.
 *
 * - 화면 전환 애니메이션 끄기 (`lab.sysAnim`): Settings.Global window_animation_scale / transition_animation_scale → 0
 *   while RealCam is on screen (CameraActivity onStart → onStop). Needs WRITE_SECURE_SETTINGS (adb pm grant, [ADB_GRANT]).
 *   animator_duration_scale is left alone: RealCam's own panel rotation runs on it.
 * - 녹화 중 방해 금지 (`lab.sysDnd`): NotificationManager interruption filter ALL → PRIORITY while recording.
 *   Needs notification policy access. Nothing happens when the phone is already in a quieter mode.
 *
 * Backups sit in their own prefs file ("syslab"), so 모든 설정 초기화 (Prefs.clearAll) cannot lose them before [restoreAll].
 * A restore only writes back when the value is still the one RealCam put there (the user may have changed it since),
 * except [restoreAll] (실험실 › 모두 되돌리기), which always writes the saved values back.
 */
object SystemLabs {
    const val ADB_GRANT = "adb shell pm grant dev.procam android.permission.WRITE_SECURE_SETTINGS"
    const val ADB_REVOKE = "adb shell pm revoke dev.procam android.permission.WRITE_SECURE_SETTINGS"
    val ANIM_KEYS = listOf(Settings.Global.WINDOW_ANIMATION_SCALE, Settings.Global.TRANSITION_ANIMATION_SCALE)
    /** The value written while RealCam is on screen. */
    const val ANIM_OFF = "0"
    /** Saved for a key that had no value at all (restored as "no value"). */
    private const val UNSET = "\u0000unset"

    private fun sp(ctx: Context) = ctx.getSharedPreferences("syslab", Context.MODE_PRIVATE)

    fun canWriteSecure(ctx: Context): Boolean =
        ctx.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    fun hasDndAccess(ctx: Context): Boolean =
        try { ctx.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true } catch (_: Throwable) { false }

    /** Current values of the animation keys (null = not set), for the warning text. */
    fun animNow(ctx: Context): List<String?> = ANIM_KEYS.map { k ->
        try { Settings.Global.getString(ctx.contentResolver, k) } catch (_: Throwable) { null }
    }

    /** The saved originals, or null when RealCam has nothing changed. */
    fun animSaved(ctx: Context): List<String?>? {
        val s = sp(ctx)
        if (!s.getBoolean("anim.saved", false)) return null
        return ANIM_KEYS.map { k -> s.getString("anim.$k", UNSET).takeIf { it != UNSET } }
    }

    /** Back up (first time only) and set the scales to 0. false = no permission / refused. */
    fun animOn(ctx: Context): Boolean {
        if (!canWriteSecure(ctx)) return false
        val cr = ctx.contentResolver
        val s = sp(ctx)
        return try {
            if (!s.getBoolean("anim.saved", false)) {
                val e = s.edit()
                ANIM_KEYS.forEach { k -> e.putString("anim.$k", Settings.Global.getString(cr, k) ?: UNSET) }
                e.putBoolean("anim.saved", true).commit()   // the backup is on disk before anything is changed
            }
            ANIM_KEYS.forEach { k -> Settings.Global.putString(cr, k, ANIM_OFF) }
            true
        } catch (_: Throwable) {
            animOff(ctx, force = true)
            false
        }
    }

    /** Write the saved values back. [force] = even if the value is no longer RealCam's 0. Returns false if it could not. */
    fun animOff(ctx: Context, force: Boolean = false): Boolean {
        val s = sp(ctx)
        if (!s.getBoolean("anim.saved", false)) return true
        val cr = ctx.contentResolver
        return try {
            ANIM_KEYS.forEach { k ->
                val old = s.getString("anim.$k", UNSET)
                val cur = Settings.Global.getString(cr, k)
                if (force || cur == ANIM_OFF) Settings.Global.putString(cr, k, if (old == UNSET) null else old)
            }
            val e = s.edit()
            ANIM_KEYS.forEach { k -> e.remove("anim.$k") }
            e.remove("anim.saved").commit()
            true
        } catch (_: Throwable) {
            false   // permission revoked: keep the backup, the warning box shows how to undo by hand
        }
    }

    /** The filter saved before recording, or null when RealCam has not changed it. */
    fun dndSaved(ctx: Context): Int? = sp(ctx).takeIf { it.contains("dnd.prev") }?.getInt("dnd.prev", NotificationManager.INTERRUPTION_FILTER_ALL)

    /** Recording started: everything → priority only. Leaves a phone that is already quieter alone. */
    fun dndOn(ctx: Context): Boolean {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return false
        if (!hasDndAccess(ctx)) return false
        val s = sp(ctx)
        return try {
            if (s.contains("dnd.prev")) return true
            val cur = nm.currentInterruptionFilter
            if (cur != NotificationManager.INTERRUPTION_FILTER_ALL) return true   // already in 방해 금지 (or unknown): not ours
            s.edit().putInt("dnd.prev", cur).commit()
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            true
        } catch (_: Throwable) {
            dndOff(ctx, force = true)
            false
        }
    }

    fun dndOff(ctx: Context, force: Boolean = false): Boolean {
        val s = sp(ctx)
        if (!s.contains("dnd.prev")) return true
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return false
        return try {
            val prev = s.getInt("dnd.prev", NotificationManager.INTERRUPTION_FILTER_ALL)
            if (force || nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_PRIORITY) nm.setInterruptionFilter(prev)
            s.edit().remove("dnd.prev").commit()
            true
        } catch (_: Throwable) {
            false
        }
    }

    /** Anything RealCam has changed and not yet put back. */
    fun pending(ctx: Context): Boolean = animSaved(ctx) != null || dndSaved(ctx) != null

    /** 실험실 › 모두 되돌리기 / 모든 설정 초기화: every saved value back, whoever changed it since. true = all restored. */
    fun restoreAll(ctx: Context): Boolean {
        val a = animOff(ctx, force = true)
        val d = dndOff(ctx, force = true)
        return a && d
    }

    /**
     * Bring the system in line with the switches: [foreground] = RealCam is on screen, [recording] = a video is being recorded.
     * Called by CameraActivity on start / stop and whenever the switches or the recording state change.
     */
    fun sync(ctx: Context, anim: Boolean, dnd: Boolean, foreground: Boolean, recording: Boolean) {
        if (anim && foreground) animOn(ctx) else animOff(ctx)
        if (dnd && foreground && recording) dndOn(ctx) else dndOff(ctx)
    }
}
