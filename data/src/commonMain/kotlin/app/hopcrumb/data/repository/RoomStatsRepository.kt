package app.hopcrumb.data.repository

import androidx.room3.withWriteTransaction
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.LocalStats
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.StatCounter
import app.hopcrumb.core.domain.port.StatsRepository
import app.hopcrumb.data.db.AppDatabase
import app.hopcrumb.data.db.LocalStatsEntity
import app.hopcrumb.data.db.toDomain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * The single `local_stats` row, created on the first increment with `first_use_at = now`; before that [observe]
 * emits zeros with `firstUseAt = now`. Every counter is written here. Called inside
 * [RoomTransactionRunner.inTransaction], the increment joins that transaction and commits or rolls back together with
 * the change it counts (plan §5.2).
 */
internal class RoomStatsRepository(
    private val db: AppDatabase,
    private val writer: StatsWriter,
    private val clock: Clock,
) : StatsRepository {
    private val dao = db.localStatsDao()

    override fun observe(): Flow<LocalStats> =
        dao.observe().map { (it ?: LocalStatsEntity(firstUseAt = clock.nowMs())).toDomain() }

    override suspend fun increment(counter: StatCounter, by: Int) = db.withWriteTransaction { writer.add(counter, by) }

    override suspend fun recordBreakdown(tier: AiTier, fellBackToTemplate: Boolean) =
        db.withWriteTransaction { writer.addBreakdown(tier, fellBackToTemplate) }

    suspend fun get(): LocalStats = (dao.get() ?: LocalStatsEntity(firstUseAt = clock.nowMs())).toDomain()
}
