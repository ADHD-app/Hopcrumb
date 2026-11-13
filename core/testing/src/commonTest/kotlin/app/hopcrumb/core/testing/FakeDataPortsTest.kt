package app.hopcrumb.core.testing

import app.cash.turbine.test
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.Entitlement
import app.hopcrumb.core.domain.model.LocalModelStatus
import app.hopcrumb.core.domain.model.ModelFailure
import app.hopcrumb.core.domain.model.PlatformAiStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.port.StatCounter
import app.hopcrumb.core.domain.usecase.ExportSnapshot
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FakeDataPortsTest {
    private val db = InMemoryDatabase()
    private val tasks = InMemoryTaskRepository(db)

    @Test
    fun transactionRunner_passesThroughAndCountsOutermostBlocks() = runTest {
        val tx = FakeTransactionRunner(db)
        val result = tx.inTransaction {
            assertTrue(tx.inTransaction)
            tx.inTransaction { 21 } * 2
        }
        assertEquals(42, result)
        assertEquals(1, tx.transactions)
        assertFalse(tx.inTransaction)
    }

    @Test
    fun transactionRunner_rollsBackOnFailure() = runTest {
        val tx = FakeTransactionRunner(db)
        db.seed(Fixtures.task(status = TaskStatus.READY))
        assertFailsWith<IllegalStateException> {
            tx.inTransaction {
                tasks.upsertTask(db.task(TaskId("t1")).copy(status = TaskStatus.DONE))
                InMemoryStatsRepository(db).increment(StatCounter.TASKS_COMPLETED)
                error("boom")
            }
        }
        assertEquals(TaskStatus.READY, db.task(TaskId("t1")).status)
        assertEquals(0, db.stats.value.tasksCompleted)
        assertEquals(1, tx.rollbacks)
    }

    @Test
    fun statsRepository_recordsIncrementsOutsideATransaction() = runTest {
        val tx = FakeTransactionRunner(db)
        val stats = InMemoryStatsRepository(db, tx)
        stats.increment(StatCounter.STUCK_USES)
        tx.inTransaction { stats.increment(StatCounter.TASKS_CREATED) }
        assertEquals(listOf(StatCounter.STUCK_USES), stats.incrementsOutsideTransaction)
    }

    @Test
    fun deviceState_updatesAndResetKeepsDeviceFacts() = runTest {
        val repo = InMemoryDeviceStateRepository()
        val plus = Entitlement(plus = true, purchasedAt = 1, lastVerifiedAt = 2, pending = false)
        repo.state.test {
            assertEquals(0, awaitItem().sessionCount)
            repo.setEntitlement(plus)
            assertEquals(plus, awaitItem().entitlement)
            repo.update { it.copy(micAsked = true, sessionCount = 4) }
            assertEquals(4, awaitItem().sessionCount)
            repo.resetKeepingDeviceFacts()
            val reset = awaitItem()
            assertEquals(plus, reset.entitlement)
            assertFalse(reset.micAsked)
            assertEquals(0, reset.sessionCount)
        }
    }

    @Test
    fun exportWriter_recordsSnapshots() = runTest {
        val writer = FakeExportWriter()
        val snapshot = ExportSnapshot(1, 7L, emptyList(), emptyList(), emptyList(), InMemoryDatabase.emptyStats(0))
        val path = writer.writeMarkdown(snapshot)
        assertTrue(path.endsWith("hopcrumb-export-7.md"))
        assertEquals(snapshot, writer.written.single().snapshot)
    }

    @Test
    fun aiStatus_andLocalModelController_areScriptable() = runTest {
        val status = FakeAiStatusRepository(tier = AiTier.PLATFORM)
        assertEquals(listOf(0, 50, 100), status.setUpPlatformModel().toList())
        assertEquals(PlatformAiStatus.AVAILABLE, status.modelState.value.platform)
        status.refresh()
        assertEquals(1, status.refreshCalls)

        val controller = FakeLocalModelController()
        controller.download("m1", wifiOnly = true)
        assertEquals(LocalModelStatus.INSTALLED, controller.model.value.status)
        controller.failDownloadWith = ModelFailure.NO_SPACE
        controller.download("m1", wifiOnly = true)
        assertEquals(ModelFailure.NO_SPACE, controller.model.value.failure)
        controller.delete()
        assertEquals(LocalModelStatus.NOT_INSTALLED, controller.model.value.status)
    }
}
