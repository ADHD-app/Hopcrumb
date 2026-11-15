package app.hopcrumb.core.testing

import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.model.StepOutcome
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TimingSample
import app.hopcrumb.core.domain.port.TimingRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * The `step_run ⨝ step` query of the data module over [InMemoryDatabase] (docs/plans/TIME_BLINDNESS.md §4.2): one
 * sample per DONE step with an estimate and at least one DONE run, `activeSec` summed over all its runs.
 */
class InMemoryTimingRepository(val db: InMemoryDatabase = InMemoryDatabase()) : TimingRepository {
    override fun observeSamples(since: EpochMs): Flow<List<TimingSample>> =
        combine(db.sessions, db.steps) { sessions, steps ->
            sessions.values.flatMap { it.stepRuns }
                .filter { it.endedAt != null }
                .groupBy { it.stepId }
                .mapNotNull { (stepId, runs) ->
                    val step = steps[stepId] ?: return@mapNotNull null
                    val estimate = step.estimateMin ?: return@mapNotNull null
                    if (step.status != StepStatus.DONE || runs.none { it.outcome == StepOutcome.DONE }) return@mapNotNull null
                    val endedAt = runs.maxOf { it.endedAt!! }
                    if (endedAt <= since) return@mapNotNull null
                    TimingSample(step.source, estimate, runs.sumOf { it.activeSec }, endedAt)
                }
                .sortedByDescending { it.endedAt }
                .take(LIMIT)
        }.distinctUntilChanged()

    private companion object {
        const val LIMIT = 200
    }
}
