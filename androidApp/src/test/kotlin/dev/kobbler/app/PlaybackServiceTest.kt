package dev.kobbler.app

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import dev.kobbler.app.platform.PlaybackBridge
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Android ends the app when a service asked to the foreground goes, or is asked again, without showing its notification. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlaybackServiceTest {

    private val app: Application get() = RuntimeEnvironment.getApplication()

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    @Before
    fun attach() {
        PlaybackBridge.init(app)
        val launcher = ComponentName(app, "Launcher")
        shadowOf(app.packageManager).run {
            addActivityIfNotPresent(launcher)
            addIntentFilterForActivity(launcher, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        }
    }

    @After
    fun clear() {
        PlaybackBridge.stopService()
        PlaybackBridge.clearNowPlaying()
    }

    @Test
    fun `calling playback off never stops a service still on its way up`() {
        PlaybackBridge.startService()
        PlaybackBridge.stopService()
        assertNull(shadowOf(app).nextStoppedService)

        val service = Robolectric.buildService(PlaybackService::class.java).create().get()
        idle()
        assertTrue(shadowOf(service).isStoppedBySelf)
    }

    @Test
    fun `a service asked for again on its way out is back in the foreground`() {
        PlaybackBridge.startService()
        val controller = Robolectric.buildService(PlaybackService::class.java).create().startCommand(0, 1)
        val shadow = shadowOf(controller.get())
        idle()
        assertNotNull(shadow.lastForegroundNotification)

        PlaybackBridge.stopService()
        idle()
        assertNull(shadow.lastForegroundNotification)

        PlaybackBridge.startService()
        controller.get().onStartCommand(Intent(), 0, 2)
        idle()
        assertNotNull(shadow.lastForegroundNotification)
    }
}
