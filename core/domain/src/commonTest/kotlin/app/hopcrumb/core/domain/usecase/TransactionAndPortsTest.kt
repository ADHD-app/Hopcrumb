package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.ReminderChoice
import app.hopcrumb.core.domain.model.AiGuards
import app.hopcrumb.core.domain.model.Entitlement
import app.hopcrumb.core.domain.model.InputMethod
import app.hopcrumb.core.domain.model.LocalModelStatus
import app.hopcrumb.core.domain.model.ReminderStatus
import app.hopcrumb.core.domain.model.SplitMethod
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepStatus.DONE
import app.hopcrumb.core.domain.model.StepStatus.TODO
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.port.ExportWriter
import app.hopcrumb.core.domain.port.StatCounter
import app.hopcrumb.core.domain.port.StatsRepository
import app.hopcrumb.core.testing.FakeDomain
import app.hopcrumb.core.testing.Fixtures
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Use cases commit "row change + counter" in one [app.hopcrumb.core.domain.port.TransactionRunner] block. */
class TransactionAndPortsTest {
    private val d = FakeDomain()
    private val t1 = TaskId("t1")

    private fun assertCountedInsideTransaction() =
        assertEquals(emptyList(), d.stats.incrementsOutsideTransaction, "stats incremented outside a transaction")

    @Test
    fun toggleLastStep_countsStepAndTaskInsideOneTransaction() = runTest {
        d.db.seed(Fixtures.task(status = TaskStatus.IN_PROGRESS), Fixtures.steps("t1", DONE, TODO))
        d.toggleStepDone(t1, StepId("t1-s1"))
        assertEquals(1, d.tx.transactions)
        assertEquals(1, d.stats.current.stepsCompleted)
        assertEquals(1, d.stats.current.tasksCompleted)
        assertCountedInsideTransaction()
    }

    @Test
    fun focusDoneAndStart_countInsideTransactions() = runTest {
        d.db.seed(Fixtures.task(), Fixtures.steps("t1", TODO))
        d.startOrResumeFocus(t1)
        d.completeCurrentStep(t1)
        assertEquals(1, d.stats.current.focusSessions)
        assertEquals(1, d.stats.current.stepsCompleted)
        assertEquals(1, d.stats.current.tasksCompleted)
        assertCountedInsideTransaction()
    }

    @Test
    fun markDone_andSavingTasks_countInsideTransactions() = runTest {
        d.db.seed(Fixtures.task())
        d.completeTask(t1)
        d.saveReviewedTasks(null, listOf("a", "b"), SplitMethod.RULES)
        d.processDump("call mom").toList()
        assertEquals(3, d.stats.current.tasksCreated)
        assertEquals(1, d.stats.current.tasksCompleted)
        assertCountedInsideTransaction()
    }

    @Test
    fun failingCounter_rollsBackTheRowChange_andLeavesTheNotification() = runTest {
        d.db.seed(Fixtures.task(status = TaskStatus.IN_PROGRESS), Fixtures.steps("t1", DONE, TODO))
        d.setReminder(t1, ReminderChoice.InOneHour)
        val failingStats = object : StatsRepository by d.stats {
            override suspend fun increment(counter: StatCounter, by: Int) {
                if (counter == StatCounter.TASKS_COMPLETED) error("disk full")
                d.stats.increment(counter, by)
            }
        }
        val toggle = ToggleStepDone(d.tasks, d.sessions, d.reminders, d.scheduler, failingStats, d.tx, d.clock)
        assertFailsWith<IllegalStateException> { toggle(t1, StepId("t1-s1")) }

        assertEquals(TaskStatus.IN_PROGRESS, d.db.task(t1).status)
        assertEquals(TODO, d.db.stepsOf(t1)[1].status)
        assertEquals(0, d.stats.current.stepsCompleted)
        assertEquals(ReminderStatus.SCHEDULED, d.db.reminders.value.values.single().status)
        assertTrue(d.scheduler.cancelled.isEmpty(), "the system notification is only cancelled after a commit")
        assertEquals(1, d.tx.rollbacks)
    }

    @Test
    fun letGo_cancelsNotificationAfterCommit() = runTest {
        d.db.seed(Fixtures.task(), Fixtures.steps("t1", TODO))
        d.setReminder(t1, ReminderChoice.InOneHour)
        val reminderId = d.db.reminders.value.keys.single()
        d.letGoTask(t1)
        assertEquals(TaskStatus.ARCHIVED, d.db.task(t1).status)
        assertEquals(ReminderStatus.CANCELLED, d.db.reminders.value.getValue(reminderId).status)
        assertEquals(listOf(reminderId), d.scheduler.cancelled)
    }

    @Test
    fun exportData_writesThroughTheExportWriterPort() = runTest {
        d.db.seed(Fixtures.task(), Fixtures.steps("t1", TODO, DONE))
        d.dumps.saveDraft("call mom", InputMethod.TYPED, 0)

        val json = d.exportData.writeFile(ExportFileFormat.JSON)
        val md = d.exportData.writeFile(ExportFileFormat.MARKDOWN)

        assertTrue(json.endsWith(".json"))
        assertTrue(md.endsWith(".md"))
        assertEquals(listOf(json, md), d.exportWriter.written.map { it.path })
        val snapshot = d.exportWriter.written.first().snapshot
        assertEquals(ExportSnapshot.SCHEMA_VERSION, snapshot.schemaVersion)
        assertEquals(d.clock.now, snapshot.exportedAt)
        assertEquals(2, snapshot.tasks.single().steps.size)
        assertEquals(1, snapshot.brainDumps.size)
    }

    @Test
    fun exportData_usesTheGivenWriter() = runTest {
        val calls = mutableListOf<String>()
        val writer = object : ExportWriter {
            override suspend fun writeJson(snapshot: ExportSnapshot) = "j".also { calls += it }
            override suspend fun writeMarkdown(snapshot: ExportSnapshot) = "m".also { calls += it }
        }
        val export = ExportData(d.tasks, d.dumps, d.templates, d.stats, writer, d.clock, d.routines)
        assertEquals("m", export.writeFile(ExportFileFormat.MARKDOWN))
        assertEquals(listOf("m"), calls)
    }

    @Test
    fun deleteAllData_keepsPurchaseModelAndGuards_resetsTheRest() = runTest {
        val plus = Entitlement(plus = true, purchasedAt = 5, lastVerifiedAt = 6, pending = false)
        d.deviceState.update {
            it.copy(
                entitlement = plus,
                localModel = it.localModel.copy(status = LocalModelStatus.INSTALLED, modelId = "m1"),
                aiGuards = AiGuards(localCrashCount = 1),
                notificationsAsked = true,
                sessionCount = 9,
            )
        }
        d.db.seed(Fixtures.task())

        d.deleteAllData()

        val state = d.deviceState.state.first()
        assertEquals(plus, state.entitlement)
        assertEquals(LocalModelStatus.INSTALLED, state.localModel.status)
        assertEquals(1, state.aiGuards.localCrashCount)
        assertEquals(false, state.notificationsAsked)
        assertEquals(0, state.sessionCount)
        assertTrue(d.db.tasks.value.isEmpty())
    }

    @Test
    fun deviceStatePort_incrementsSessionCount() = runTest {
        assertEquals(1, d.deviceState.incrementSessionCount())
        assertEquals(2, d.deviceState.incrementSessionCount())
        d.deviceState.updateAiGuards { it.copy(generationInFlight = true) }
        assertTrue(d.deviceState.state.first().aiGuards.generationInFlight)
    }
}
