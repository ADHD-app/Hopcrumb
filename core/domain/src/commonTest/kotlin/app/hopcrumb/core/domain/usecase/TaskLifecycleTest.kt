package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.model.FocusEndReason
import app.hopcrumb.core.domain.model.ReminderStatus
import app.hopcrumb.core.domain.model.StepStatus.DONE
import app.hopcrumb.core.domain.model.StepStatus.SKIPPED
import app.hopcrumb.core.domain.model.StepStatus.TODO
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.testing.FakeDomain
import app.hopcrumb.core.testing.Fixtures
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TaskLifecycleTest {
    private val d = FakeDomain()
    private val t = TaskId("t1")

    @Test
    fun markDone_fromAnyOpenStatus_keepsStepStatuses() = runTest {
        for (status in listOf(TaskStatus.INBOX, TaskStatus.READY, TaskStatus.IN_PROGRESS)) {
            d.db.seed(Fixtures.task(status = status), Fixtures.steps("t1", DONE, TODO, SKIPPED))
            assertNotNull(d.completeTask(t))
            assertEquals(TaskStatus.DONE, d.db.task(t).status)
            assertEquals(listOf(DONE, TODO, SKIPPED), d.db.stepsOf(t).map { it.status })
            assertEquals(d.clock.now, d.db.task(t).completedAt)
        }
    }

    @Test
    fun markDone_cancelsReminder_andEndsSession() = runTest {
        d.db.seed(Fixtures.task(), Fixtures.steps("t1", TODO))
        d.db.reminders.value = mapOf(Fixtures.reminder().id to Fixtures.reminder())
        d.startOrResumeFocus(t)
        d.completeTask(t)
        assertEquals(ReminderStatus.CANCELLED, d.db.reminders.value.values.single().status)
        assertTrue(d.scheduler.cancelled.isNotEmpty())
        assertEquals(FocusEndReason.TASK_COMPLETED, d.db.sessions.value.values.single().endReason)
    }

    @Test
    fun markDone_onDoneOrArchived_isRefused() = runTest {
        d.db.seed(Fixtures.task(status = TaskStatus.ARCHIVED))
        assertNull(d.completeTask(t))
        assertEquals(TaskStatus.ARCHIVED, d.db.task(t).status)
    }

    @Test
    fun letGo_archives_andBringBackRestoresPreviousStatus() = runTest {
        for (status in listOf(TaskStatus.INBOX, TaskStatus.READY, TaskStatus.IN_PROGRESS)) {
            d.db.seed(Fixtures.task(status = status))
            assertTrue(d.letGoTask(t))
            assertEquals(TaskStatus.ARCHIVED, d.db.task(t).status)
            assertNotNull(d.db.task(t).archivedAt)
            assertTrue(d.bringBackTask(t))
            assertEquals(status, d.db.task(t).status)
            assertNull(d.db.task(t).archivedAt)
        }
    }

    @Test
    fun letGo_cancelsReminder_endsSession_andRefusesDoneTask() = runTest {
        d.db.seed(Fixtures.task(), Fixtures.steps("t1", TODO))
        d.db.reminders.value = mapOf(Fixtures.reminder().id to Fixtures.reminder())
        d.startOrResumeFocus(t)
        d.letGoTask(t)
        assertEquals(ReminderStatus.CANCELLED, d.db.reminders.value.values.single().status)
        assertEquals(FocusEndReason.TASK_REMOVED, d.db.sessions.value.values.single().endReason)
        d.db.seed(Fixtures.task(id = "t2", status = TaskStatus.DONE))
        assertFalse(d.letGoTask(TaskId("t2")))
    }

    @Test
    fun bringBack_restingTask_touchesItSoItLeavesResting() = runTest {
        d.db.seed(Fixtures.task(status = TaskStatus.READY, touchedAt = 0))
        d.clock.now = 30L * 86_400_000L
        assertTrue(d.bringBackTask(t))
        assertEquals(TaskStatus.READY, d.db.task(t).status)
        assertEquals(d.clock.now, d.db.task(t).lastTouchedAt)
        d.db.seed(Fixtures.task(id = "t2", status = TaskStatus.DONE))
        assertFalse(d.bringBackTask(TaskId("t2")))
    }

    @Test
    fun reopen_withUnfinishedSteps_isInProgress() = runTest {
        d.db.seed(Fixtures.task(status = TaskStatus.DONE), Fixtures.steps("t1", DONE, SKIPPED))
        assertEquals(TaskStatus.IN_PROGRESS, d.reopenTask(t))
        assertNull(d.db.task(t).completedAt)
        assertEquals(listOf(DONE, SKIPPED), d.db.stepsOf(t).map { it.status })
    }

    @Test
    fun reopen_allDone_isReadyWithStepsReset() = runTest {
        d.db.seed(Fixtures.task(status = TaskStatus.DONE), Fixtures.steps("t1", DONE, DONE))
        assertEquals(TaskStatus.READY, d.reopenTask(t))
        assertTrue(d.db.stepsOf(t).all { it.status == TODO && it.completedAt == null })
    }

    @Test
    fun reopen_onlyFromDone() = runTest {
        d.db.seed(Fixtures.task(status = TaskStatus.READY))
        assertNull(d.reopenTask(t))
        d.db.seed(Fixtures.task(status = TaskStatus.DONE))
        assertEquals(TaskStatus.INBOX, d.reopenTask(t))
    }
}
