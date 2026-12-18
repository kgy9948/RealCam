package dev.procam

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 실험실 2차 시스템 튜닝: exact backup / restore of the values SystemLabs touches (Robolectric's own settings store). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class SystemLabsTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val cr get() = app.contentResolver
    private val nm get() = app.getSystemService(NotificationManager::class.java)
    private val win = Settings.Global.WINDOW_ANIMATION_SCALE
    private val tr = Settings.Global.TRANSITION_ANIMATION_SCALE

    @Test fun animNeedsPermission() {
        Settings.Global.putString(cr, win, "1.0")
        assertFalse(SystemLabs.animOn(app))
        assertEquals("1.0", Settings.Global.getString(cr, win))
        assertNull(SystemLabs.animSaved(app))
    }

    @Test fun animBackupAndExactRestore() {
        shadowOf(app).grantPermissions(Manifest.permission.WRITE_SECURE_SETTINGS)
        Settings.Global.putString(cr, win, "0.5")
        Settings.Global.putString(cr, tr, "1.5")
        SystemLabs.sync(app, anim = true, dnd = false, foreground = true, recording = false)
        assertEquals("0", Settings.Global.getString(cr, win))
        assertEquals("0", Settings.Global.getString(cr, tr))
        assertEquals(listOf("0.5", "1.5"), SystemLabs.animSaved(app))
        // a second start must not overwrite the backup with RealCam's own 0
        SystemLabs.sync(app, anim = true, dnd = false, foreground = true, recording = false)
        assertEquals(listOf("0.5", "1.5"), SystemLabs.animSaved(app))
        // leaving the screen puts the user's values back exactly
        SystemLabs.sync(app, anim = true, dnd = false, foreground = false, recording = false)
        assertEquals("0.5", Settings.Global.getString(cr, win))
        assertEquals("1.5", Settings.Global.getString(cr, tr))
        assertNull(SystemLabs.animSaved(app))
        assertFalse(SystemLabs.pending(app))
    }

    @Test fun animRespectsUserChangeUnlessForced() {
        shadowOf(app).grantPermissions(Manifest.permission.WRITE_SECURE_SETTINGS)
        Settings.Global.putString(cr, win, "1.0")
        Settings.Global.putString(cr, tr, "1.0")
        SystemLabs.animOn(app)
        Settings.Global.putString(cr, win, "2.0")   // the user changed it in 개발자 옵션 meanwhile
        SystemLabs.animOff(app)
        assertEquals("2.0", Settings.Global.getString(cr, win))
        assertEquals("1.0", Settings.Global.getString(cr, tr))
        // 모두 되돌리기 writes the saved value back whatever happened
        SystemLabs.animOn(app)
        Settings.Global.putString(cr, win, "2.0")
        assertTrue(SystemLabs.restoreAll(app))
        assertEquals("2.0", Settings.Global.getString(cr, win))   // backup taken at this animOn was 2.0
        assertFalse(SystemLabs.pending(app))
    }

    @Test fun dndOnlyWhileRecordingAndRestored() {
        shadowOf(nm).setNotificationPolicyAccessGranted(true)
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        SystemLabs.sync(app, anim = false, dnd = true, foreground = true, recording = false)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, nm.currentInterruptionFilter)
        SystemLabs.sync(app, anim = false, dnd = true, foreground = true, recording = true)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_PRIORITY, nm.currentInterruptionFilter)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, SystemLabs.dndSaved(app))
        SystemLabs.sync(app, anim = false, dnd = true, foreground = true, recording = false)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, nm.currentInterruptionFilter)
        assertNull(SystemLabs.dndSaved(app))
    }

    @Test fun dndLeavesQuietPhoneAlone() {
        shadowOf(nm).setNotificationPolicyAccessGranted(true)
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS)
        SystemLabs.sync(app, anim = false, dnd = true, foreground = true, recording = true)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALARMS, nm.currentInterruptionFilter)
        assertNull(SystemLabs.dndSaved(app))
        SystemLabs.sync(app, anim = false, dnd = true, foreground = true, recording = false)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALARMS, nm.currentInterruptionFilter)
    }

    @Test fun dndWithoutAccessDoesNothing() {
        shadowOf(nm).setNotificationPolicyAccessGranted(false)
        assertFalse(SystemLabs.dndOn(app))
        assertNull(SystemLabs.dndSaved(app))
    }
}
