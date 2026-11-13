package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.ReminderChoice
import app.hopcrumb.core.domain.model.ReminderId
import app.hopcrumb.core.domain.model.ReminderKind
import app.hopcrumb.core.domain.model.ReminderStatus
import app.hopcrumb.core.domain.model.StepStatus.DONE
import app.hopcrumb.core.domain.model.StepStatus.TODO
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.port.NotificationPermission
import app.hopcrumb.core.testing.FakeDomain
import app.hopcrumb.core.testing.FakeLocalTimeCalculator.Companion.at
import app.hopcrumb.core.testing.Fixtures
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReminderUseCasesTest {
    private val d = FakeDomain()
    private val t = TaskId("t1")

    @BeforeTest
    fun setUp() {
        d.clock.now = at(hour = 14)
        d.db.seed(Fixtures.task(title = "Pay rent"), Fixtures.steps("t1", DONE, TODO))
    }

    private fun reminders() = d.db.reminders.value.values.toList()

    // ── SetReminder ──
    @Test
    fun setReminder_schedulesNudge_withNextStepAsTitle() = runTest {
        val result = assertIs<SetReminderResult.Scheduled>(d.setReminder(t, ReminderChoice.InOneHour))
        assertEquals(at(hour = 15), result.reminder.fireAt)
        assertEquals(ReminderKind.TASK_NUDGE, result.reminder.kind)
        assertEquals(ReminderStatus.SCHEDULED, result.reminder.status)
        val scheduled = d.scheduler.pending.getValue(result.reminder.id)
        assertEquals("Step 1", scheduled.title)
        assertEquals("Pay rent", scheduled.body)
        assertEquals(NotificationPermission.GRANTED, result.permission)
    }

    @Test
    fun setReminder_replacesTheActiveOne() = runTest {
        val first = (d.setReminder(t, ReminderChoice.InOneHour) as SetReminderResult.Scheduled).reminder
        val second = (d.setReminder(t, ReminderChoice.TomorrowMorning) as SetReminderResult.Scheduled).reminder
        assertEquals(ReminderStatus.CANCELLED, d.reminders.get(first.id)?.status)
        assertEquals(at(day = 1, hour = 9), second.fireAt)
        assertEquals(1, reminders().count { it.status == ReminderStatus.SCHEDULED })
        assertTrue(first.id in d.scheduler.cancelled)
        assertEquals(setOf(second.id), d.scheduler.pending.keys)
    }

    @Test
    fun setReminder_presetsAvoidQuietHours_pickedTimeIsHonoured() = runTest {
        d.clock.now = at(hour = 20, minute = 30)
        assertEquals(at(day = 1, hour = 8), (d.setReminder(t, ReminderChoice.InOneHour) as SetReminderResult.Scheduled).reminder.fireAt)
        val picked = at(hour = 23)
        assertEquals(picked, (d.setReminder(t, ReminderChoice.At(picked)) as SetReminderResult.Scheduled).reminder.fireAt)
    }

    @Test
    fun setReminder_permissionNotAsked_isReported_andReminderStillSaved() = runTest {
        d.scheduler.setPermission(NotificationPermission.NOT_ASKED)
        val result = assertIs<SetReminderResult.Scheduled>(d.setReminder(t, ReminderChoice.ThisEvening))
        assertEquals(NotificationPermission.NOT_ASKED, result.permission)
        assertEquals(result.reminder, d.reminders.get(result.reminder.id))
    }

    @Test
    fun setReminder_systemRefuses_keepsNothing() = runTest {
        d.scheduler.failNextSchedule = true
        assertEquals(SetReminderResult.CouldNotSchedule, d.setReminder(t, ReminderChoice.InOneHour))
        assertTrue(reminders().isEmpty())
    }

    @Test
    fun setReminder_notForClosedTasks() = runTest {
        d.db.seed(Fixtures.task(id = "t2", status = TaskStatus.DONE))
        assertEquals(SetReminderResult.NotAllowed, d.setReminder(TaskId("t2"), ReminderChoice.InOneHour))
    }

    // ── State machine: fire, start, dismiss, snooze ──
    @Test
    fun scheduledFiredActed_onStart() = runTest {
        val r = (d.setReminder(t, ReminderChoice.InOneHour) as SetReminderResult.Scheduled).reminder
        assertEquals(ReminderStatus.FIRED, d.handleReminderEvent(r.id, ReminderEvent.FIRED)?.status)
        assertEquals(ReminderStatus.ACTED, d.handleReminderEvent(r.id, ReminderEvent.STARTED)?.status)
        // ACTED is final; a late dismiss changes nothing.
        assertEquals(ReminderStatus.ACTED, d.handleReminderEvent(r.id, ReminderEvent.DISMISSED)?.status)
    }

    @Test
    fun fired_dismissedOrIgnored_ends() = runTest {
        val r = (d.setReminder(t, ReminderChoice.InOneHour) as SetReminderResult.Scheduled).reminder
        d.handleReminderEvent(r.id, ReminderEvent.FIRED)
        assertEquals(ReminderStatus.ENDED, d.handleReminderEvent(r.id, ReminderEvent.DISMISSED)?.status)
    }

    @Test
    fun later_snoozesThreeTimes_thenEndsQuietly() = runTest {
        val r = (d.setReminder(t, ReminderChoice.InOneHour) as SetReminderResult.Scheduled).reminder
        repeat(3) { i ->
            d.handleReminderEvent(r.id, ReminderEvent.FIRED)
            val snoozed = d.snoozeReminder(r.id)!!
            assertEquals(ReminderStatus.SNOOZED, snoozed.status)
            assertEquals(i + 1, snoozed.snoozeCount)
            assertEquals(d.clock.now + 3_600_000, snoozed.fireAt)
            assertEquals(snoozed, d.scheduler.pending[r.id]?.reminder)
        }
        d.handleReminderEvent(r.id, ReminderEvent.FIRED)
        val ended = d.snoozeReminder(r.id)!!
        assertEquals(ReminderStatus.ENDED, ended.status)
        assertEquals(3, ended.snoozeCount)
        assertNull(d.scheduler.pending[r.id])
    }

    @Test
    fun later_isIgnoredUnlessFired() = runTest {
        val r = (d.setReminder(t, ReminderChoice.InOneHour) as SetReminderResult.Scheduled).reminder
        assertEquals(ReminderStatus.SCHEDULED, d.snoozeReminder(r.id)?.status)
        assertNull(d.snoozeReminder(ReminderId("missing")))
    }

    @Test
    fun cancelReminder_byTaskAndById() = runTest {
        val r = (d.setReminder(t, ReminderChoice.InOneHour) as SetReminderResult.Scheduled).reminder
        d.cancelReminder(t)
        assertEquals(ReminderStatus.CANCELLED, d.reminders.get(r.id)?.status)
        assertTrue(d.scheduler.pending.isEmpty())
        val r2 = (d.setReminder(t, ReminderChoice.InOneHour) as SetReminderResult.Scheduled).reminder
        assertTrue(d.cancelReminder.byId(r2.id))
        assertEquals(ReminderStatus.CANCELLED, d.reminders.get(r2.id)?.status)
        assertEquals(false, d.cancelReminder.byId(r2.id))
    }

    @Test
    fun completingOrLettingGo_cancelsReminder() = runTest {
        val r = (d.setReminder(t, ReminderChoice.InOneHour) as SetReminderResult.Scheduled).reminder
        d.letGoTask(t)
        assertEquals(ReminderStatus.CANCELLED, d.reminders.get(r.id)?.status)
    }

    @Test
    fun reconcile_endsPastNudges_only() = runTest {
        val r = (d.setReminder(t, ReminderChoice.InOneHour) as SetReminderResult.Scheduled).reminder
        d.planDailyCheckIn.setEnabled(true)
        d.clock.now = at(day = 2, hour = 12)
        assertEquals(1, d.reconcileReminders())
        assertEquals(ReminderStatus.ENDED, d.reminders.get(r.id)?.status)
        assertEquals(ReminderStatus.SCHEDULED, d.reminders.get(PlanDailyCheckIn.DAILY_CHECK_IN_ID)?.status)
    }

    // ── Daily check-in ──
    @Test
    fun dailyCheckIn_offByDefault() = runTest {
        assertEquals(DailyCheckInPlan.Off, d.planDailyCheckIn())
        assertTrue(d.scheduler.pending.isEmpty())
    }

    @Test
    fun dailyCheckIn_enabled_schedulesNextOccurrence_evenInQuietHours() = runTest {
        val plan = assertIs<DailyCheckInPlan.Scheduled>(d.planDailyCheckIn.setEnabled(true, minuteOfDay = 22 * 60))
        assertEquals(at(hour = 22), plan.reminder.fireAt)
        assertEquals(ReminderKind.DAILY_CHECK_IN, plan.reminder.kind)
        assertEquals(PlanDailyCheckIn.DAILY_CHECK_IN_ID, plan.reminder.id)
        d.clock.now = at(hour = 22, minute = 1)
        val next = assertIs<DailyCheckInPlan.Scheduled>(d.planDailyCheckIn())
        assertEquals(at(day = 1, hour = 22), next.reminder.fireAt)
        assertEquals(1, reminders().count { it.kind == ReminderKind.DAILY_CHECK_IN })
    }

    @Test
    fun dailyCheckIn_ignored5DaysInARow_turnsOff_andSaysSoOnce() = runTest {
        d.planDailyCheckIn.setEnabled(true)
        val id = PlanDailyCheckIn.DAILY_CHECK_IN_ID
        repeat(5) {
            d.handleReminderEvent(id, ReminderEvent.FIRED)
            d.clock.advanceDays(1)
            if (it < 4) assertIs<DailyCheckInPlan.Scheduled>(d.planDailyCheckIn())
        }
        assertEquals(5, d.settings.current.dailyCheckInIgnoredDays)
        assertEquals(DailyCheckInPlan.AutoPaused, d.planDailyCheckIn())
        assertEquals(false, d.settings.current.dailyCheckInEnabled)
        assertEquals(ReminderStatus.CANCELLED, d.reminders.get(id)?.status)
        // Still pending until the line was shown…
        assertEquals(DailyCheckInPlan.AutoPaused, d.planDailyCheckIn())
        d.planDailyCheckIn.acknowledgeAutoPause()
        assertEquals(DailyCheckInPlan.Off, d.planDailyCheckIn())
    }

    @Test
    fun dailyCheckIn_actingResetsIgnoredCount() = runTest {
        d.planDailyCheckIn.setEnabled(true)
        val id = PlanDailyCheckIn.DAILY_CHECK_IN_ID
        repeat(4) { d.handleReminderEvent(id, ReminderEvent.FIRED); d.planDailyCheckIn() }
        d.handleReminderEvent(id, ReminderEvent.FIRED)
        d.handleReminderEvent(id, ReminderEvent.STARTED)
        assertEquals(0, d.settings.current.dailyCheckInIgnoredDays)
        assertIs<DailyCheckInPlan.Scheduled>(d.planDailyCheckIn())
    }

    @Test
    fun dailyCheckIn_disabling_cancelsIt() = runTest {
        d.planDailyCheckIn.setEnabled(true)
        assertEquals(DailyCheckInPlan.Off, d.planDailyCheckIn.setEnabled(false))
        assertEquals(ReminderStatus.CANCELLED, d.reminders.get(PlanDailyCheckIn.DAILY_CHECK_IN_ID)?.status)
        assertTrue(d.scheduler.pending.isEmpty())
    }
}
