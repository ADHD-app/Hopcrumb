package app.hopcrumb.platform

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import app.hopcrumb.core.domain.model.ReminderId
import app.hopcrumb.core.domain.port.NotificationPermission
import app.hopcrumb.core.testing.Fixtures
import app.hopcrumb.platform.notifications.AlarmScheduler
import app.hopcrumb.platform.notifications.AndroidNotificationScheduler
import app.hopcrumb.platform.notifications.NotificationIntents
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotificationSchedulerTest {
    @get:Rule val rule = PlatformTestRule()

    private val scheduler: AndroidNotificationScheduler get() = GlobalContext.get().get()

    @Test
    fun nudgeUsesTenMinuteWindowNeverExact() = runTest {
        val fireAt = rule.clock.now + 3_600_000
        scheduler.schedule(Fixtures.reminder(fireAt = fireAt), "Grab one trash bag", "Clean my room")

        val alarm = rule.alarms.scheduledAlarms.single()
        assertEquals(AlarmManager.RTC_WAKEUP, alarm.type)
        assertEquals(fireAt, alarm.triggerAtMs)
        assertEquals(AlarmScheduler.WINDOW_MS, alarm.windowLengthMs)
        val intent = shadowOf(alarm.operation).savedIntent
        assertEquals(NotificationIntents.ACTION_FIRE_REMINDER, intent.action)
        assertEquals("r1", NotificationIntents.reminderIdOf(intent)?.value)
        // No user text in the system-held Intent.
        assertTrue(intent.extras!!.keySet().none { it.contains("TITLE") || it.contains("TEXT") })
    }

    @Test
    fun rescheduleReplacesAndCancelRemoves() = runTest {
        scheduler.schedule(Fixtures.reminder(fireAt = 1_000), "a", "b")
        scheduler.schedule(Fixtures.reminder(fireAt = 2_000), "a", "b")
        scheduler.schedule(Fixtures.reminder(id = "r2", fireAt = 3_000), "a", "b")
        assertEquals(listOf(2_000L, 3_000L), rule.alarms.scheduledAlarms.map { it.triggerAtMs }.sorted())

        scheduler.cancel(ReminderId("r1"))
        assertEquals(listOf(3_000L), rule.alarms.scheduledAlarms.map { it.triggerAtMs })

        scheduler.cancelAll()
        assertTrue(rule.alarms.scheduledAlarms.isEmpty())
    }

    @Test
    fun permissionStates() = runTest {
        val app = rule.context as Application
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        rule.notifications.setNotificationsEnabled(false)
        scheduler.refresh()
        assertEquals(NotificationPermission.NOT_ASKED, scheduler.permission.value)

        rule.deviceState.update { it.copy(notificationsAsked = true) }
        assertEquals(NotificationPermission.DENIED, scheduler.permission.value)

        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        rule.notifications.setNotificationsEnabled(true)
        rule.foreground.set(true) // returning from system settings refreshes
        assertEquals(NotificationPermission.GRANTED, scheduler.permission.value)
    }

    @Test
    fun exactAlarmStateFollowsTheSystem() {
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(false)
        scheduler.refresh()
        assertEquals(false, scheduler.canScheduleExact.value)
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        scheduler.refresh()
        assertEquals(true, scheduler.canScheduleExact.value)
    }
}
