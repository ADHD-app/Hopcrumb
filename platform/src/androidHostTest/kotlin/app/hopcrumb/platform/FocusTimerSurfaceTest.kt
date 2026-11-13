package app.hopcrumb.platform

import android.Manifest
import android.app.Application
import android.app.Notification
import app.hopcrumb.core.domain.port.FocusSurfaceState
import app.hopcrumb.platform.notifications.AlarmMode
import app.hopcrumb.platform.notifications.AlarmScheduler
import app.hopcrumb.platform.notifications.AndroidFocusTimerSurface
import app.hopcrumb.platform.notifications.HopcrumbChannels
import app.hopcrumb.platform.notifications.NotificationIntents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FocusTimerSurfaceTest {
    @get:Rule val rule = PlatformTestRule()

    private val surface: AndroidFocusTimerSurface get() = GlobalContext.get().get()

    private fun state(endAt: Long? = rule.clock.now + 300_000, paused: Boolean = false) = FocusSurfaceState(
        taskId = "t1", taskTitle = "Clean my room", stepText = "Grab one trash bag", stepIndex = 1, stepCount = 4,
        endAtMs = if (paused) null else endAt, paused = paused, remainingSec = 300,
    )

    @Before
    fun allowNotifications() {
        shadowOf(rule.context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun ongoing(): Notification? =
        rule.notifications.allNotifications.firstOrNull { it.channelId == HopcrumbChannels.FOCUS_TIMER }

    @Test
    fun runningTimerPostsCountdownAndExactEndAlarmWhenAllowed() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val s = state()
        surface.show(s)

        val n = ongoing()!!
        assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals(s.endAtMs, n.`when`)
        assertTrue(n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertTrue(n.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertEquals("Grab one trash bag", n.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals("Clean my room", n.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals("Step 2 of 4", n.extras.getCharSequence(Notification.EXTRA_SUB_TEXT).toString())

        assertEquals(AlarmMode.EXACT, surface.lastAlarmMode)
        val alarm = rule.alarms.scheduledAlarms.single()
        assertEquals(s.endAtMs, alarm.triggerAtMs)
        assertTrue(alarm.isAllowWhileIdle)
        assertEquals(NotificationIntents.ACTION_TIMER_END, shadowOf(alarm.operation).savedIntent.action)
    }

    @Test
    fun withoutExactPermissionFallsBackToWindow() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        surface.show(state())
        assertEquals(AlarmMode.WINDOW, surface.lastAlarmMode)
        assertEquals(AlarmScheduler.WINDOW_MS, rule.alarms.scheduledAlarms.single().windowLengthMs)
    }

    @Test
    fun updateReplacesTheAlarmAndPauseCancelsIt() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        surface.show(state())
        surface.update(state(endAt = rule.clock.now + 420_000)) // +2
        assertEquals(listOf(rule.clock.now + 420_000), rule.alarms.scheduledAlarms.map { it.triggerAtMs })

        surface.update(state(paused = true))
        assertTrue(rule.alarms.scheduledAlarms.isEmpty())
        val n = ongoing()!!
        assertFalse(n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertEquals("Paused · Clean my room", n.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
    }

    @Test
    fun clearRemovesNotificationAndAlarm() {
        surface.show(state())
        surface.clear()
        assertTrue(rule.alarms.scheduledAlarms.isEmpty())
        assertNull(ongoing())
        assertNull(surface.lastState)
    }

    @Test
    fun overtimeCountsUp() {
        surface.show(state(endAt = rule.clock.now - 1_000))
        assertFalse(ongoing()!!.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
    }
}
