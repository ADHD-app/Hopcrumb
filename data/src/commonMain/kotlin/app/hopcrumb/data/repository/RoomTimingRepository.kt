package app.hopcrumb.data.repository

import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.TimingSample
import app.hopcrumb.core.domain.port.TimingRepository
import app.hopcrumb.data.db.AppDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Timing samples from `step_run ⨝ step` (docs/plans/TIME_BLINDNESS.md §4.2). Re-emits when either table changes. */
internal class RoomTimingRepository(private val db: AppDatabase) : TimingRepository {
    override fun observeSamples(since: Long): Flow<List<TimingSample>> =
        db.focusSessionDao().observeTimingRows(since).map { rows ->
            rows.mapNotNull { row ->
                val source = StepSource.entries.firstOrNull { it.name == row.source } ?: return@mapNotNull null
                TimingSample(source, row.estimateMin, row.activeSec, row.endedAt)
            }
        }.distinctUntilChanged()
}
