package app.hopcrumb.platform

import android.app.NotificationManager
import android.content.Context
import org.robolectric.RuntimeEnvironment
import app.hopcrumb.platform.notifications.HopcrumbChannels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotificationChannelsTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val manager = context.getSystemService(NotificationManager::class.java)

    @Test
    fun createsTheFourChannelsOfD28() {
        HopcrumbChannels.ensure(context)
        HopcrumbChannels.ensure(context) // idempotent
        val channels = manager.notificationChannels.associateBy { it.id }
        assertEquals(setOf("nudges", "focus_timer", "timer_finished", "downloads"), channels.keys)
        assertEquals("Nudges", channels.getValue("nudges").name)
        assertEquals("Focus timer", channels.getValue("focus_timer").name)
        assertEquals("Timer finished", channels.getValue("timer_finished").name)
        assertEquals("Downloads", channels.getValue("downloads").name)
    }

    @Test
    fun focusTimerIsLowAndSilentAndTimerFinishedChimes() {
        HopcrumbChannels.ensure(context)
        val focus = manager.getNotificationChannel(HopcrumbChannels.FOCUS_TIMER)
        assertEquals(NotificationManager.IMPORTANCE_LOW, focus.importance) // never MIN (Live Updates)
        assertNull(focus.sound)
        assertEquals(false, focus.shouldVibrate())

        val finished = manager.getNotificationChannel(HopcrumbChannels.TIMER_FINISHED)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, finished.importance)
        assertTrue(finished.sound.toString(), finished.sound.toString().endsWith("/raw/hopcrumb_chime"))

        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, manager.getNotificationChannel(HopcrumbChannels.NUDGES).importance)
        val downloads = manager.getNotificationChannel(HopcrumbChannels.DOWNLOADS)
        assertEquals(NotificationManager.IMPORTANCE_LOW, downloads.importance)
        assertNull(downloads.sound)
        assertEquals(false, downloads.shouldVibrate())
    }
}
