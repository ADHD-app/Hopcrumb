package app.hopcrumb.data.repository

import androidx.room3.withWriteTransaction
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.StatCounter
import app.hopcrumb.core.domain.port.TransactionRunner
import app.hopcrumb.data.db.AppDatabase
import app.hopcrumb.data.db.LocalStatsDao

/**
 * Runs [block] in one SQLite write transaction. Every repository call made inside it (and every DAO call) joins the
 * same transaction; nested calls become savepoints. Implements the domain [TransactionRunner] port.
 */
class RoomTransactionRunner(private val db: AppDatabase) : TransactionRunner {
    override suspend fun <R> inTransaction(block: suspend () -> R): R = db.withWriteTransaction { block() }
}

/**
 * Writes `local_stats` counters. Must only be called inside a write transaction so the counter changes together
 * with the row change it counts (plan §5.2).
 */
internal class StatsWriter(private val dao: LocalStatsDao, private val clock: Clock) {
    suspend fun add(counter: StatCounter, by: Int = 1) {
        if (by == 0) return
        dao.ensureRow(clock.nowMs())
        when (counter) {
            StatCounter.TASKS_CREATED -> dao.addTasksCreated(by)
            StatCounter.TASKS_COMPLETED -> dao.addTasksCompleted(by)
            StatCounter.STEPS_COMPLETED -> dao.addStepsCompleted(by)
            StatCounter.MAKE_SMALLER_USES -> dao.addMakeSmallerUses(by)
            StatCounter.STUCK_USES -> dao.addStuckUses(by)
            StatCounter.FOCUS_SESSIONS -> dao.addFocusSessions(by)
        }
    }

    suspend fun addBreakdown(tier: AiTier, fellBackToTemplate: Boolean) {
        dao.ensureRow(clock.nowMs())
        when (tier) {
            AiTier.PLATFORM -> dao.addBreakdownsPlatform(1)
            AiTier.LOCAL -> dao.addBreakdownsLocal(1)
            AiTier.NONE -> dao.addBreakdownsNone(1)
        }
        if (fellBackToTemplate) dao.addFallbacksToTemplate(1)
    }
}
