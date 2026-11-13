package app.hopcrumb.core.testing

import app.cash.turbine.test
import app.hopcrumb.core.domain.ai.AiEvent
import app.hopcrumb.core.domain.ai.AiRequest
import app.hopcrumb.core.domain.model.AiAction
import app.hopcrumb.core.domain.model.BrainDumpId
import app.hopcrumb.core.domain.model.InputMethod
import app.hopcrumb.core.domain.model.ReminderStatus
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepStatus.TODO
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FakesTest {
    private val db = InMemoryDatabase()
    private val tasks = InMemoryTaskRepository(db)

    @Test
    fun deleteTask_cascadesToStepsSessionsAndReminders() = runTest {
        db.seed(Fixtures.task(), Fixtures.steps("t1", TODO, TODO))
        InMemoryFocusSessionRepository(db).upsert(Fixtures.session())
        InMemoryReminderRepository(db).upsert(Fixtures.reminder())
        tasks.deleteTask(TaskId("t1"))
        assertTrue(db.steps.value.isEmpty() && db.sessions.value.isEmpty() && db.reminders.value.isEmpty())
    }

    @Test
    fun deleteDump_keepsTasks_andUnlinksThem() = runTest {
        val dumps = InMemoryBrainDumpRepository(db)
        val dump = dumps.saveDraft("x", InputMethod.TYPED, 0)
        db.seed(Fixtures.task(brainDumpId = dump.id.value))
        dumps.delete(dump.id)
        assertNull(db.task(TaskId("t1")).brainDumpId)
        assertNull(dumps.get(BrainDumpId(dump.id.value)))
    }

    @Test
    fun archiveAndBringBack_rememberPreviousStatus() = runTest {
        db.seed(Fixtures.task(status = TaskStatus.IN_PROGRESS))
        tasks.archiveTask(TaskId("t1"), 5)
        assertEquals(TaskStatus.ARCHIVED, db.task(TaskId("t1")).status)
        tasks.bringBackTask(TaskId("t1"), 6)
        assertEquals(TaskStatus.IN_PROGRESS, db.task(TaskId("t1")).status)
    }

    @Test
    fun replaceAndDeleteSteps_keepPositionsDense() = runTest {
        db.seed(Fixtures.task(), Fixtures.steps("t1", TODO, TODO, TODO))
        tasks.deleteStep(StepId("t1-s0"))
        assertEquals(listOf(0, 1), db.stepsOf(TaskId("t1")).map { it.position })
        tasks.replaceSteps(TaskId("t1"), db.stepsOf(TaskId("t1")).reversed())
        assertEquals(listOf("t1-s2", "t1-s1"), db.stepsOf(TaskId("t1")).map { it.id.value })
    }

    @Test
    fun observeTasks_emitsOnChange() = runTest {
        tasks.observeTasks().test {
            assertEquals(emptyList(), awaitItem())
            tasks.upsertTask(Fixtures.task())
            assertEquals(1, awaitItem().size)
        }
    }

    @Test
    fun reminderRepository_activeNudgeAndCancel() = runTest {
        val reminders = InMemoryReminderRepository(db)
        reminders.upsert(Fixtures.reminder())
        assertEquals("r1", reminders.observeForTask(TaskId("t1")).first()?.id?.value)
        reminders.cancelForTask(TaskId("t1"))
        assertEquals(ReminderStatus.CANCELLED, reminders.get(Fixtures.reminder().id)?.status)
        assertNull(reminders.observeForTask(TaskId("t1")).first())
    }

    @Test
    fun localTimeCalculator_fixedOffset() {
        val utc = FakeLocalTimeCalculator()
        val nine = FakeLocalTimeCalculator.at(day = 3, hour = 9)
        assertEquals(9 * 60, utc.minuteOfDay(nine))
        assertEquals(FakeLocalTimeCalculator.at(day = 4, hour = 18), utc.atMinuteOfDay(nine, 18 * 60, 1))
        assertEquals(FakeLocalTimeCalculator.at(day = 3), utc.startOfDay(nine))
        val plusTwo = FakeLocalTimeCalculator(offsetMinutes = 120)
        assertEquals(11 * 60, plusTwo.minuteOfDay(nine))
        assertEquals(nine, plusTwo.atMinuteOfDay(nine, 11 * 60))
    }

    @Test
    fun stepWriter_replaysScript_andRecordsRequests() = runTest {
        val writer = FakeStepWriter()
        writer.script(AiAction.STUCK_NUDGE, AiEvent.NudgeReady("Stand up."))
        val request = AiRequest(AiAction.STUCK_NUDGE, "t", null, null, "s", null, null, null)
        assertEquals(listOf<AiEvent>(AiEvent.NudgeReady("Stand up.")), writer.run(request).toList())
        assertEquals(listOf(request), writer.requests)
    }

    @Test
    fun ids_clock_scheduler() = runTest {
        val ids = FakeIdGenerator()
        assertEquals(listOf("id-1", "id-2"), listOf(ids.newId(), ids.newId()))
        val clock = FakeClock(0)
        clock.advanceMinutes(2)
        assertEquals(120_000L, clock.nowMs())
        val scheduler = FakeNotificationScheduler()
        scheduler.schedule(Fixtures.reminder(), "title", "body")
        scheduler.cancel(Fixtures.reminder().id)
        assertTrue(scheduler.pending.isEmpty())
        assertEquals(1, scheduler.scheduleCalls.size)
    }

    @Test
    fun fakeDomain_wiresEveryUseCase() = runTest {
        val domain = FakeDomain()
        domain.db.seed(Fixtures.task(status = TaskStatus.INBOX))
        domain.addStep(TaskId("t1"), "Open the laptop")
        assertEquals(TaskStatus.READY, domain.db.task(TaskId("t1")).status)
        assertEquals("generic", domain.matchTemplate("anything")?.id?.value)
    }
}
