package app.hopcrumb.platform

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.content.Intent
import app.hopcrumb.core.domain.model.ReminderId
import app.hopcrumb.core.domain.model.ReminderStatus
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.port.FocusSurfaceState
import app.hopcrumb.core.domain.port.ReminderRepository
import app.hopcrumb.core.testing.Fixtures
import app.hopcrumb.platform.notifications.HopcrumbChannels
import app.hopcrumb.platform.notifications.NotificationActionReceiver
import app.hopcrumb.platform.notifications.NotificationIntents
import app.hopcrumb.platform.notifications.NotificationLaunchHandler
import app.hopcrumb.platform.notifications.HopcrumbNotifier
import app.hopcrumb.platform.notifications.ReminderAlarmReceiver
import app.hopcrumb.platform.notifications.SystemEventsReceiver
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReceiversTest {
    @get:Rule val rule = PlatformTestRule()

    private val reminders: ReminderRepository get() = GlobalContext.get().get()

    @Before
    fun seed() {
        shadowOf(rule.context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        rule.db.seed(
            Fixtures.task(title = "Clean my room"),
            listOf(
                Fixtures.step(position = 0, status = StepStatus.DONE, text = "Open the window"),
                Fixtures.step(position = 1, text = "Grab one trash bag"),
            ),
        )
    }

    private fun fireIntent(id: String) = Intent(NotificationIntents.ACTION_FIRE_REMINDER)
        .putExtra(NotificationIntents.EXTRA_REMINDER_ID, id)

    private fun nudges(): List<Notification> =
        rule.notifications.allNotifications.filter { it.channelId == HopcrumbChannels.NUDGES }

    @Test
    fun dueNudgePostsNextStepWithStartAndLaterThenFired() = runTest {
        reminders.upsert(Fixtures.reminder(fireAt = rule.clock.now))
        ReminderAlarmReceiver().handle(fireIntent("r1"))

        val n = nudges().single()
        assertEquals("Grab one trash bag", n.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals("For: Clean my room", n.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals(listOf("Start", "Later"), n.actions.map { it.title.toString() })
        assertTrue(n.deleteIntent != null)
        assertEquals(ReminderStatus.FIRED, reminders.get(ReminderId("r1"))?.status)
    }

    @Test
    fun cancelledReminderPostsNothing() = runTest {
        reminders.upsert(Fixtures.reminder(status = ReminderStatus.CANCELLED))
        ReminderAlarmReceiver().handle(fireIntent("r1"))
        assertTrue(nudges().isEmpty())
        assertEquals(ReminderStatus.CANCELLED, reminders.get(ReminderId("r1"))?.status)
    }

    @Test
    fun laterSnoozesOneHourAndReArmsTheAlarm() = runTest {
        reminders.upsert(Fixtures.reminder(fireAt = rule.clock.now))
        ReminderAlarmReceiver().handle(fireIntent("r1"))
        NotificationActionReceiver().handle(Intent(NotificationIntents.ACTION_LATER).putExtra(NotificationIntents.EXTRA_REMINDER_ID, "r1"))

        val snoozed = reminders.get(ReminderId("r1"))!!
        assertEquals(ReminderStatus.SNOOZED, snoozed.status)
        assertEquals(1, snoozed.snoozeCount)
        assertEquals(rule.clock.now + 3_600_000, snoozed.fireAt) // 11:00 UTC, outside quiet hours
        assertEquals(listOf(snoozed.fireAt), rule.alarms.scheduledAlarms.map { it.triggerAtMs })
        assertTrue(nudges().isEmpty())
    }

    @Test
    fun dismissEndsTheReminder() = runTest {
        reminders.upsert(Fixtures.reminder(fireAt = rule.clock.now))
        ReminderAlarmReceiver().handle(fireIntent("r1"))
        NotificationActionReceiver().handle(Intent(NotificationIntents.ACTION_DISMISSED).putExtra(NotificationIntents.EXTRA_REMINDER_ID, "r1"))
        assertEquals(ReminderStatus.ENDED, reminders.get(ReminderId("r1"))?.status)
    }

    @Test
    fun timerEndInBackgroundPostsTimesUpAndCountsUp() = runTest {
        val state = FocusSurfaceState("t1", "Clean my room", "Grab one trash bag", 1, 2, rule.clock.now, false, 0)
        val intent = shadowOf(NotificationIntents.timerEnd(rule.context, state)).savedIntent
        ReminderAlarmReceiver().handle(intent)

        val finished = rule.notifications.allNotifications.single { it.channelId == HopcrumbChannels.TIMER_FINISHED }
        assertEquals("Time's up on this step.", finished.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        val ongoing = rule.notifications.allNotifications.single { it.channelId == HopcrumbChannels.FOCUS_TIMER }
        assertEquals(false, ongoing.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
    }

    @Test
    fun timerEndInForegroundIsLeftToTheFocusScreen() = runTest {
        rule.foreground.set(true)
        val state = FocusSurfaceState("t1", "Clean my room", "Grab one trash bag", 1, 2, rule.clock.now, false, 0)
        ReminderAlarmReceiver().handle(shadowOf(NotificationIntents.timerEnd(rule.context, state)).savedIntent)
        assertTrue(rule.notifications.allNotifications.isEmpty())
    }

    @Test
    fun bootReRegistersOpenRemindersAndRunningTimer() = runTest {
        reminders.upsert(Fixtures.reminder(id = "future", fireAt = rule.clock.now + 7_200_000))
        reminders.upsert(Fixtures.reminder(id = "stale", fireAt = rule.clock.now - 3_600_000))
        rule.db.sessions.value = Fixtures.session(
            currentStepId = "t1-s1",
            timer = app.hopcrumb.core.domain.model.TimerState(600, running = true, lastStartedAt = rule.clock.now, accumulatedSec = 0),
        ).let { mapOf(it.id to it) }

        SystemEventsReceiver().handle(Intent(Intent.ACTION_BOOT_COMPLETED))

        assertEquals(ReminderStatus.ENDED, reminders.get(ReminderId("stale"))?.status)
        val actions = rule.alarms.scheduledAlarms.associate { shadowOf(it.operation).savedIntent.action to it.triggerAtMs }
        assertEquals(rule.clock.now + 7_200_000, actions[NotificationIntents.ACTION_FIRE_REMINDER])
        assertEquals(rule.clock.now + 600_000, actions[NotificationIntents.ACTION_TIMER_END])
        assertTrue(rule.notifications.allNotifications.any { it.channelId == HopcrumbChannels.FOCUS_TIMER })
    }

    @Test
    fun exactAlarmGrantReArmsTheTimerExactly() = runTest {
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(false)
        val surface: app.hopcrumb.platform.notifications.AndroidFocusTimerSurface = GlobalContext.get().get()
        surface.show(FocusSurfaceState("t1", "Clean my room", "Grab one trash bag", 1, 2, rule.clock.now + 60_000, false, 60))
        assertEquals(app.hopcrumb.platform.notifications.AlarmMode.WINDOW, surface.lastAlarmMode)

        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        SystemEventsReceiver().handle(Intent(AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED))
        assertEquals(app.hopcrumb.platform.notifications.AlarmMode.EXACT, surface.lastAlarmMode)
    }

    @Test
    fun notificationTapPostsFocusTargetAndMarksActed() = runTest {
        reminders.upsert(Fixtures.reminder(fireAt = rule.clock.now))
        ReminderAlarmReceiver().handle(fireIntent("r1"))
        val koin = GlobalContext.get()
        val launch = NotificationLaunchHandler(koin.get(), koin.get<HopcrumbNotifier>(), lazy { koin.get() }, koin.get())

        val tap = NotificationIntents.openAppIntent(rule.context, LaunchTarget.Focus("t1"), ReminderId("r1"))
        assertTrue(launch.handle(tap))
        assertEquals(LaunchTarget.Focus("t1"), koin.get<PendingNavigation>().target.value)
        assertEquals(ReminderStatus.ACTED, reminders.get(ReminderId("r1"))?.status)
        assertTrue(nudges().isEmpty())
        assertEquals(false, launch.handle(Intent(Intent.ACTION_MAIN)))
    }
}
