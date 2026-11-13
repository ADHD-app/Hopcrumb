package app.hopcrumb.platform

import app.hopcrumb.core.domain.model.ReminderId
import app.hopcrumb.core.domain.model.ReminderKind
import app.hopcrumb.core.domain.model.ReminderStatus
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.model.TimerState
import app.hopcrumb.core.domain.usecase.PlanDailyCheckIn
import app.hopcrumb.core.testing.FakeClock
import app.hopcrumb.core.testing.FakeLocalTimeCalculator
import app.hopcrumb.core.testing.FakeNotificationScheduler
import app.hopcrumb.core.testing.Fixtures
import app.hopcrumb.core.testing.InMemoryDatabase
import app.hopcrumb.core.testing.InMemoryFocusSessionRepository
import app.hopcrumb.core.testing.InMemoryReminderRepository
import app.hopcrumb.core.testing.InMemorySettingsRepository
import app.hopcrumb.core.testing.InMemoryTaskRepository
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReminderEventHandlerTest {
    private val db = InMemoryDatabase()
    private val clock = FakeClock(FakeLocalTimeCalculator.at(day = 0, hour = 10))
    private val scheduler = FakeNotificationScheduler()
    private val reminders = InMemoryReminderRepository(db)
    private val nav = PendingNavigation()
    private val handler = ReminderEventHandler(
        reminders = reminders, tasks = InMemoryTaskRepository(db), sessions = InMemoryFocusSessionRepository(db),
        settings = InMemorySettingsRepository(db), scheduler = scheduler, pendingNavigation = nav,
        localTime = FakeLocalTimeCalculator(), clock = clock,
    )

    private fun seedTask(status: TaskStatus = TaskStatus.READY) = db.seed(
        Fixtures.task(title = "Clean my room", status = status),
        listOf(
            Fixtures.step(position = 0, status = StepStatus.DONE, text = "Open the window"),
            Fixtures.step(position = 1, text = "Grab one trash bag"),
        ),
    )

    @Test
    fun nudgeContentIsNextStepAndTaskTitle() = runTest {
        seedTask()
        reminders.upsert(Fixtures.reminder(fireAt = clock.now))
        val content = assertIs<ReminderContent.Nudge>(handler.dueContent(ReminderId("r1")))
        assertEquals("Grab one trash bag", content.stepText)
        assertEquals("Clean my room", content.taskTitle)
        assertEquals("t1", content.taskId)
    }

    @Test
    fun noContentForCancelledReminderOrClosedTask() = runTest {
        seedTask()
        reminders.upsert(Fixtures.reminder(status = ReminderStatus.CANCELLED))
        assertNull(handler.dueContent(ReminderId("r1")))
        assertNull(handler.dueContent(ReminderId("missing")))

        seedTask(status = TaskStatus.DONE)
        reminders.upsert(Fixtures.reminder(id = "r2"))
        assertNull(handler.dueContent(ReminderId("r2")))
    }

    @Test
    fun firedThenStartedPostsFocusTarget() = runTest {
        seedTask()
        reminders.upsert(Fixtures.reminder(fireAt = clock.now))
        handler.onFired(ReminderId("r1"))
        assertEquals(ReminderStatus.FIRED, reminders.get(ReminderId("r1"))?.status)
        assertEquals(LaunchTarget.Focus("t1"), handler.onStarted(ReminderId("r1")))
        assertEquals(ReminderStatus.ACTED, reminders.get(ReminderId("r1"))?.status)
        assertEquals(LaunchTarget.Focus("t1"), nav.target.value)
    }

    @Test
    fun laterBeforeFiredStillSnoozes() = runTest {
        seedTask()
        reminders.upsert(Fixtures.reminder(fireAt = clock.now))
        val snoozed = handler.onLater(ReminderId("r1"))
        assertEquals(ReminderStatus.SNOOZED, snoozed?.status)
        assertEquals(1, snoozed?.snoozeCount)
        assertTrue(snoozed!!.fireAt >= clock.now + 60 * 60 * 1000)
        assertEquals(snoozed, scheduler.pending[ReminderId("r1")]?.reminder)
    }

    @Test
    fun fourthLaterEndsQuietly() = runTest {
        seedTask()
        reminders.upsert(Fixtures.reminder(status = ReminderStatus.FIRED, snoozeCount = 3))
        assertEquals(ReminderStatus.ENDED, handler.onLater(ReminderId("r1"))?.status)
        assertTrue(ReminderId("r1") in scheduler.cancelled)
    }

    @Test
    fun firedCheckInPlansTheNextDay() = runTest {
        db.settings.value = db.settings.value.copy(dailyCheckInEnabled = true, dailyCheckInMinuteOfDay = 9 * 60)
        reminders.upsert(
            Fixtures.reminder(id = PlanDailyCheckIn.DAILY_CHECK_IN_ID.value, taskId = null, kind = ReminderKind.DAILY_CHECK_IN, fireAt = clock.now),
        )
        assertIs<ReminderContent.CheckIn>(handler.dueContent(PlanDailyCheckIn.DAILY_CHECK_IN_ID))
        handler.onFired(PlanDailyCheckIn.DAILY_CHECK_IN_ID)
        val next = reminders.get(PlanDailyCheckIn.DAILY_CHECK_IN_ID)!!
        assertEquals(ReminderStatus.SCHEDULED, next.status)
        assertEquals(FakeLocalTimeCalculator.at(day = 1, hour = 9), next.fireAt)
        assertEquals(1, db.settings.value.dailyCheckInIgnoredDays)

        assertEquals(LaunchTarget.BrainDump, handler.onStarted(PlanDailyCheckIn.DAILY_CHECK_IN_ID))
        assertEquals(0, db.settings.value.dailyCheckInIgnoredDays)
        assertEquals(ReminderStatus.SCHEDULED, reminders.get(PlanDailyCheckIn.DAILY_CHECK_IN_ID)?.status)
    }

    @Test
    fun rescheduleAllEndsPastNudgesAndReRegistersOpenOnes() = runTest {
        seedTask()
        reminders.upsert(Fixtures.reminder(id = "past", fireAt = clock.now - 60 * 60 * 1000))
        reminders.upsert(Fixtures.reminder(id = "soon", fireAt = clock.now + 5 * 60 * 1000))
        reminders.upsert(Fixtures.reminder(id = "late", status = ReminderStatus.SNOOZED, fireAt = clock.now + 60 * 60 * 1000))

        assertEquals(2, handler.rescheduleAll())
        assertEquals(ReminderStatus.ENDED, reminders.get(ReminderId("past"))?.status)
        assertEquals(setOf(ReminderId("soon"), ReminderId("late")), scheduler.pending.keys)
        assertEquals("Grab one trash bag", scheduler.pending[ReminderId("soon")]?.title)
        assertEquals("Clean my room", scheduler.pending[ReminderId("soon")]?.body)
    }

    @Test
    fun activeFocusStateDescribesTheRunningSession() = runTest {
        seedTask()
        db.sessions.value = mapOf(
            Fixtures.session(currentStepId = "t1-s1", timer = TimerState(300, running = true, lastStartedAt = clock.now, accumulatedSec = 60))
                .let { it.id to it },
        )
        val state = handler.activeFocusState()!!
        assertEquals("Grab one trash bag", state.stepText)
        assertEquals(1, state.stepIndex)
        assertEquals(2, state.stepCount)
        assertEquals(clock.now + 240_000, state.endAtMs)
        assertEquals(false, state.paused)
    }
}
