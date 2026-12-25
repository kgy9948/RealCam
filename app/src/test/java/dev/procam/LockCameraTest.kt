package dev.procam

import android.Manifest
import android.app.Application
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 잠금 화면에서 쓰기: what is visible while the phone is locked, and what asks for the unlock first. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w384dp-h832dp-xxhdpi")
class LockCameraTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val km get() = shadowOf(app.getSystemService(KeyguardManager::class.java))
    private val shot = Uri.parse("content://media/external/images/media/501")

    @Before fun ready() {
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
        Prefs(app).launchAnimation = false
        Prefs(app).screenOrient = dev.procam.camera.ScreenOrient.PORTRAIT   // Robolectric activities have no display to ask
        androidx.test.espresso.IdlingPolicies.setMasterPolicyTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
        LockCamera.setEnabled(app, true)
        km.setKeyguardLocked(true)
        km.setIsDeviceSecure(true)
    }

    /** Left open at the end: Robolectric has no GL, so the renderer's thread is gone and the view model cannot be released there. */
    private fun open(block: (ActivityScenario<LockCameraActivity>) -> Unit) =
        block(ActivityScenario.launch(Intent(app, LockCameraActivity::class.java).setAction(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE)))

    private fun vm(s: ActivityScenario<LockCameraActivity>): CameraViewModel {
        rule.waitForIdle()
        var m: CameraViewModel? = null
        s.onActivity { a -> m = CameraActivity::class.java.getDeclaredField("vm").apply { isAccessible = true }.get(a) as CameraViewModel? }
        return m!!
    }

    /** Next activity RealCam tried to open (null = none). */
    private fun started(): Intent? = shadowOf(app).nextStartedActivity

    @Test fun offByDefaultAndSwitch() {
        val pm = app.packageManager
        LockCamera.setEnabled(app, false)
        assertFalse(LockCamera.enabled(app))
        for (c in listOf(LockCameraActivity::class.java, LockTileService::class.java))
            assertEquals(android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED, pm.getComponentEnabledSetting(ComponentName(app, c)))
        LockCamera.setEnabled(app, true)
        assertTrue(LockCamera.enabled(app))
        // the manifest itself ships both switched off, and only the lock-screen camera shows over the lock screen
        val all = pm.getPackageInfo(app.packageName, android.content.pm.PackageManager.GET_ACTIVITIES or android.content.pm.PackageManager.GET_SERVICES or
            android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS)
        assertFalse(all.activities!!.first { it.name.endsWith("LockCameraActivity") }.enabled)
        assertFalse(all.services!!.first { it.name.endsWith("LockTileService") }.enabled)
    }

    @Test fun nothingOldIsListed() = open { s ->
        val m = vm(s)
        assertTrue(m.lockMode)
        assertNull(m.lastUri); assertNull(m.lastThumb); assertNull(m.intro)
        assertTrue(m.lockShots.isEmpty())
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("gallery").performClick()
        rule.mainClock.advanceTimeBy(1000)
        assertTrue(m.viewerOpen)                 // RealCam's own viewer, although the button is set to the gallery app
        assertNull(started())
        // (what the viewer then lists: UiSnapshotTest.v33LockViewer)
    }

    @Test fun realConnectStaysOff() {
        Prefs(app).remoteEnabled = true
        open { s -> assertEquals(0, vm(s).remotePort); assertNull(vm(s).remoteLink()) }
        Prefs(app).remoteEnabled = false
    }

    @Test fun settingsNeedUnlock() = open { s ->
        vm(s)
        rule.onAllNodesWithContentDescription(tx("설정"))[0].performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("settingsRoot").assertDoesNotExist()
        assertNull(started())
        km.setKeyguardLocked(false)              // the owner entered the PIN
        rule.waitForIdle()
        val i = started()
        assertEquals(CameraActivity::class.java.name, i?.component?.className)
        assertEquals(LockCamera.SETTINGS, i?.getStringExtra(LockCamera.EXTRA_OPEN))
    }

    @Test fun sharingAndOtherAppsNeedUnlock() = open { s ->
        val m = vm(s)
        val leave = listOf<(Context) -> Unit>(
            { dev.procam.ui.shareMedia(it, shot) },
            { dev.procam.ui.shareText(it, "x", "y") },
            { dev.procam.ui.openExternally(it, m, shot) },
            { dev.procam.ui.openGalleryApp(it, m) },
            { RemoteViewerActivity.open(it, null) },
        )
        for ((k, go) in leave.withIndex()) {
            km.setKeyguardLocked(true)
            s.onActivity { go(it) }
            assertNull("way out $k is closed while locked", started())
            km.setKeyguardLocked(false)
            rule.waitForIdle()
            assertNotNull("way out $k opens after the unlock", started())
        }
    }

    @Test fun leavingForgetsTheShots() = open { s ->
        val m = vm(s)
        s.onActivity { CameraViewModel::class.java.getDeclaredMethod("addLockShot", Uri::class.java).apply { isAccessible = true }.invoke(m, shot) }
        assertEquals(listOf(shot), m.lockShots)
        s.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        assertTrue(m.lockShots.isEmpty()); assertNull(m.lastUri); assertFalse(m.viewerOpen)
        // a photo that finishes saving afterwards is not listed either
        CameraViewModel::class.java.getDeclaredMethod("addLockShot", Uri::class.java).apply { isAccessible = true }.invoke(m, shot)
        assertTrue(m.lockShots.isEmpty())
    }

    @Test fun screenOffCloses() = open { s ->
        vm(s)
        s.onActivity { a ->
            app.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
            shadowOf(android.os.Looper.getMainLooper()).idle()
            assertTrue(a.isFinishing)
        }
    }

    @Test fun noPermissionAsksToUnlock() {
        shadowOf(app).denyPermissions(Manifest.permission.CAMERA)
        open { s ->
            rule.waitForIdle()
            assertNull(started())                // no permission window behind the lock screen
            rule.onNodeWithTag("lockPermButton").performClick()
            assertNull(started())
            km.setKeyguardLocked(false)
            rule.waitForIdle()
            assertEquals(CameraActivity::class.java.name, started()?.component?.className)
        }
    }

    /** Starts the entry like the system does and tells what it opened (null = nothing yet: it waits for the unlock). */
    private fun enter(action: String, edit: Intent.() -> Unit = {}): Intent? {
        while (started() != null) Unit
        ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java).setAction(action).apply(edit))
        shadowOf(android.os.Looper.getMainLooper()).idle()
        return started()
    }
    private val Intent?.opens get() = this?.component?.className?.substringAfterLast('.')
    private val cameraStarts = listOf(Intent.ACTION_MAIN, MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA, MediaStore.INTENT_ACTION_VIDEO_CAMERA)

    /** The lock screen reads these flags before the app runs: the entry may show, the full app and the RealConnect viewer never. */
    @Test fun onlyTheEntryAndTheLockCameraShowOverTheLockScreen() {
        val xml = java.io.File("src/main/AndroidManifest.xml").readText()
        val blocks = Regex("<activity\\b[^>]*>").findAll(xml).map { it.value }.toList()
        val shown = blocks.filter { "showWhenLocked=\"true\"" in it }.map { Regex("name=\"\\.(\\w+)\"").find(it)!!.groupValues[1] }
        assertEquals(setOf("MainActivity", "LockCameraActivity"), shown.toSet())
        assertTrue(blocks.none { "inheritShowWhenLocked" in it || "turnScreenOn" in it })
        assertTrue(blocks.first { ".CameraActivity\"" in it }.contains("exported=\"false\""))
        // home screens, button settings and "always" choices remember this name
        assertEquals("dev.procam.MainActivity", app.packageManager.getLaunchIntentForPackage(app.packageName)?.component?.className)
    }

    @Test fun everyCameraStartOpensTheLockCamera() {
        for (a in cameraStarts) {
            val i = enter(a)
            assertEquals(a, "LockCameraActivity", i.opens)
            assertEquals(a, a == MediaStore.INTENT_ACTION_VIDEO_CAMERA, i!!.getBooleanExtra(LockCamera.EXTRA_VIDEO, false))
        }
    }

    @Test fun switchedOffItWaitsForTheOwnerAndThenAsks() {
        LockCamera.setEnabled(app, false)
        for (a in cameraStarts) {
            km.setKeyguardLocked(true)
            assertNull(a, enter(a))
            km.setKeyguardLocked(false)          // the owner entered the PIN
            shadowOf(android.os.Looper.getMainLooper()).idle()
            val i = started()
            assertEquals(a, "CameraActivity", i.opens)
            assertTrue(a, i!!.getBooleanExtra(LockCamera.EXTRA_ASK, false))
        }
    }

    @Test fun sharedTextAlwaysWaitsForTheOwner() {
        assertNull(enter(Intent.ACTION_SEND) { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "code") })
        km.setKeyguardLocked(false)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        val i = started()
        assertEquals("CameraActivity", i.opens)
        assertEquals("code", i!!.getStringExtra(Intent.EXTRA_TEXT))
        assertFalse(i.getBooleanExtra(LockCamera.EXTRA_ASK, false))
    }

    /** Unlocked it is just the app; nothing foreign is handed on. */
    @Test fun unlockedOpensTheApp() {
        km.setKeyguardLocked(false)
        for (a in cameraStarts) {
            val i = enter(a) { putExtra(LockCamera.EXTRA_OPEN, LockCamera.GALLERY); putExtra(LockCamera.EXTRA_ASK, true) }
            assertEquals(a, "CameraActivity", i.opens)
            assertFalse(i!!.hasExtra(LockCamera.EXTRA_OPEN)); assertFalse(i.hasExtra(LockCamera.EXTRA_ASK))
        }
    }

    /** Reopening after an update while the phone is locked: no camera and no PIN window out of nowhere. */
    @Test fun reopeningAfterAnUpdateStaysQuiet() {
        for (on in listOf(true, false)) for (a in cameraStarts)
            assertEquals(LockCamera.Route.APP, LockCamera.route(a, locked = true, enabled = on, quiet = true))
        assertEquals("CameraActivity", enter(Intent.ACTION_MAIN) { putExtra(LockCamera.EXTRA_QUIET, true) }.opens)
    }

    @Test fun theQuestionComesOnce() {
        LockCamera.setEnabled(app, false)
        Prefs(app).lockAsked = false
        val m = CameraViewModel(app)
        m.offerLockCamera(); assertTrue(m.lockOffer)
        m.answerLockOffer(false)
        assertFalse(m.lockOffer); assertFalse(LockCamera.enabled(app))
        m.offerLockCamera(); assertFalse("asked only once", m.lockOffer)
        assertFalse(CameraViewModel(app).apply { offerLockCamera() }.lockOffer)
        Prefs(app).lockAsked = false
        m.offerLockCamera(); m.answerLockOffer(true)
        assertTrue(LockCamera.enabled(app)); assertTrue(m.lockCamera)
        Prefs(app).lockAsked = false
        m.offerLockCamera(); assertFalse("already on", m.lockOffer)
        assertFalse("never over the lock screen", CameraViewModel(app, true).apply { offerLockCamera() }.lockOffer)
    }
}
