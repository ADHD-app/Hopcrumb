package app.hopcrumb.core.domain.usecase

import app.cash.turbine.test
import app.hopcrumb.core.domain.model.BrainDumpStatus
import app.hopcrumb.core.domain.model.StepStatus.DONE
import app.hopcrumb.core.domain.model.StepStatus.TODO
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.model.TemplateId
import app.hopcrumb.core.domain.model.TemplateOrigin
import app.hopcrumb.core.testing.FakeDomain
import app.hopcrumb.core.testing.FakeLocalTimeCalculator.Companion.at
import app.hopcrumb.core.testing.Fixtures
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HomeExportTest {
    private val d = FakeDomain()
    private val day = 86_400_000L

    @Test
    fun home_empty() = runTest {
        val home = d.observeHome().first()
        assertTrue(home.isEmpty)
        assertNull(home.now)
    }

    @Test
    fun home_sectionsAndOrder() = runTest {
        val now = at(day = 10, hour = 12)
        d.clock.now = now
        d.db.seed(Fixtures.task(id = "ip_old", status = TaskStatus.IN_PROGRESS, touchedAt = now - 3 * day), Fixtures.steps("ip_old", DONE, TODO, TODO))
        d.db.seed(Fixtures.task(id = "ip_new", status = TaskStatus.IN_PROGRESS, touchedAt = now - day), Fixtures.steps("ip_new", DONE, TODO))
        d.db.seed(Fixtures.task(id = "ready_a", status = TaskStatus.READY, touchedAt = now - 2 * day), Fixtures.steps("ready_a", TODO))
        d.db.seed(Fixtures.task(id = "ready_b", status = TaskStatus.READY, touchedAt = now - 5 * day), Fixtures.steps("ready_b", TODO))
        d.db.seed(Fixtures.task(id = "inbox", status = TaskStatus.INBOX, touchedAt = now - day))
        d.db.seed(Fixtures.task(id = "resting", status = TaskStatus.READY, touchedAt = now - 8 * day), Fixtures.steps("resting", TODO))
        d.db.seed(Fixtures.task(id = "done_today", status = TaskStatus.DONE, touchedAt = at(day = 10, hour = 9)))
        d.db.seed(Fixtures.task(id = "done_old", status = TaskStatus.DONE, touchedAt = at(day = 9, hour = 23)))
        d.db.seed(Fixtures.task(id = "archived", status = TaskStatus.ARCHIVED, touchedAt = now))
        d.db.reminders.value = mapOf(Fixtures.reminder(taskId = "ready_a").let { it.id to it })
        d.dumps.saveDraft("half a thought", app.hopcrumb.core.domain.model.InputMethod.TYPED, now)

        val home = d.observeHome().first()
        assertEquals("half a thought", home.unfinishedDump?.rawText)
        assertEquals("ip_new", home.now?.task?.id?.value)
        assertEquals(listOf("ip_old", "ready_a", "ready_b"), home.ready.map { it.task.id.value })
        assertEquals(2, home.ready.first().nextStepNumber) // "Paused at step 2"
        assertEquals(listOf("inbox"), home.toBreakDown.map { it.task.id.value })
        assertEquals(listOf("resting"), home.resting.map { it.task.id.value })
        assertEquals(listOf("done_today", "done_old"), home.done.map { it.task.id.value })
        assertEquals(1, home.doneToday)
        assertTrue(home.ready.single { it.task.id.value == "ready_a" }.hasReminder)
        val ipOld = home.ready.first()
        assertEquals(3, ipOld.stepCount)
        assertEquals(1, ipOld.doneCount)
        assertEquals(4, ipOld.remaining.minutes)
    }

    @Test
    fun home_updatesWhenATaskChanges_andAllClear() = runTest {
        d.clock.now = at(day = 1, hour = 10)
        d.db.seed(Fixtures.task(status = TaskStatus.READY, touchedAt = d.clock.now), Fixtures.steps("t1", TODO))
        d.observeHome().test {
            assertEquals(listOf("t1"), awaitItem().ready.map { it.task.id.value })
            d.completeTask(TaskId("t1"))
            var latest = awaitItem()
            while (latest.done.isEmpty()) latest = awaitItem()
            assertTrue(latest.isAllClear)
            assertEquals(1, latest.doneToday)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun home_restingTaskReturnsAfterBringBack() = runTest {
        d.clock.now = at(day = 20)
        d.db.seed(Fixtures.task(status = TaskStatus.INBOX, touchedAt = at(day = 1)))
        assertEquals(1, d.observeHome().first().resting.size)
        d.bringBackTask(TaskId("t1"))
        val home = d.observeHome().first()
        assertTrue(home.resting.isEmpty())
        assertEquals(1, home.toBreakDown.size)
    }

    @Test
    fun export_containsEverything_exceptDiscardedDrafts() = runTest {
        d.db.seed(Fixtures.task(id = "a", status = TaskStatus.ARCHIVED, createdAt = 1), Fixtures.steps("a", TODO))
        d.db.seed(Fixtures.task(id = "b", status = TaskStatus.READY, createdAt = 2), Fixtures.steps("b", DONE, TODO))
        d.db.dumps.value = listOf(
            Fixtures.dump(id = "d1", status = BrainDumpStatus.PROCESSED, createdAt = 1),
            Fixtures.dump(id = "d2", status = BrainDumpStatus.DISCARDED, createdAt = 2),
        ).associateBy { it.id }
        d.db.seed(Fixtures.task(id = "c", status = TaskStatus.DONE, createdAt = 3))
        d.saveAsTemplate(TaskId("b"))
        d.stats.increment(app.hopcrumb.core.domain.port.StatCounter.TASKS_COMPLETED)

        val snapshot = d.exportData()
        assertEquals(1, snapshot.schemaVersion)
        assertEquals(d.clock.now, snapshot.exportedAt)
        assertEquals(listOf("a", "b", "c"), snapshot.tasks.map { it.task.id.value })
        assertEquals(2, snapshot.tasks[1].steps.size)
        assertEquals(listOf("d1"), snapshot.brainDumps.map { it.id.value })
        assertEquals(1, snapshot.userTemplates.size)
        assertTrue(snapshot.userTemplates.all { it.origin == TemplateOrigin.USER })
        assertEquals(1, snapshot.stats.tasksCompleted)
    }

    @Test
    fun deleteAll_wipesData_cancelsNotifications_clearsTimerSurface() = runTest {
        d.db.seed(Fixtures.task(), Fixtures.steps("t1", TODO))
        d.saveAsTemplate(TaskId("t1"))
        d.deleteAllData()
        assertTrue(d.db.tasks.value.isEmpty())
        assertTrue(d.db.steps.value.isEmpty())
        assertTrue(d.db.userTemplates.value.isEmpty())
        assertEquals(1, d.eraser.calls)
        assertEquals(1, d.scheduler.cancelAllCalls)
        assertNull(d.timerSurface.current)
        // Built-in templates are constants and survive.
        assertEquals("generic", d.templates.get(TemplateId("generic"))?.id?.value)
    }
}
