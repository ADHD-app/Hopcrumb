package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.TimingModel
import app.hopcrumb.core.domain.model.TimingFactors
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.port.TimingRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * The user's [TimingFactors] (docs/plans/TIME_BLINDNESS.md D3, D4), recomputed whenever a step finishes.
 * "Use my real times" off gives [TimingFactors.NONE] at once (AC-V2-2-5); "Reset my timing" starts from scratch.
 */
class ObserveTiming(
    private val timing: TimingRepository,
    private val settings: SettingsRepository,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<TimingFactors> = settings.settings
        .map { if (it.useRealTimes) (it.timingResetAt ?: 0L) else null }
        .distinctUntilChanged()
        .flatMapLatest { since ->
            if (since == null) flowOf(TimingFactors.NONE) else timing.observeSamples(since).map { TimingModel.factors(it, since) }
        }
        .distinctUntilChanged()

    /** The factors right now, for planning a Focus timer. */
    suspend fun current(): TimingFactors = invoke().first()
}

/** "Reset my timing": forget every sample so far. */
class ResetTiming(
    private val settings: SettingsRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke() {
        val now = clock.nowMs()
        settings.update { it.copy(timingResetAt = now) }
    }
}
