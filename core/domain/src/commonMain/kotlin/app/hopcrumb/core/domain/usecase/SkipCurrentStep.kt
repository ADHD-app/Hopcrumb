package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.logic.TaskRules.touched
import app.hopcrumb.core.domain.model.StepOutcome
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.FocusSessionRepository
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TransactionRunner
import kotlinx.coroutines.flow.first

/**
 * Skip (AC-F6-8, "Skip for now" in the stuck sheet): the current step `→ SKIPPED` and moves to the end of the list
 * (positions dense), its run ends with SKIPPED, the next TODO step starts. When only skipped steps remain,
 * [FocusAdvance.OnlySkippedLeft]. A skipped step never fails or advances by itself.
 */
class SkipCurrentStep(
    private val tasks: TaskRepository,
    private val sessions: FocusSessionRepository,
    private val settings: SettingsRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
    private val timing: ObserveTiming,
) {
    suspend operator fun invoke(taskId: TaskId): FocusAdvance {
        val task = tasks.getTask(taskId) ?: return FocusAdvance.NoSession
        val session = sessions.getActive(taskId) ?: return FocusAdvance.NoSession
        val steps = StepRules.sorted(tasks.getSteps(taskId))
        val now = clock.nowMs()
        val autoStart = settings.settings.first().autoStartTimer
        val factors = timing.current()
        val current = steps.firstOrNull { it.id == session.currentStepId }
            ?: return tx.inTransaction { advanceTo(session, steps, autoStart, now, sessions, factors) }

        val reordered = StepRules.skipToEnd(steps, current)
        return tx.inTransaction {
            tasks.replaceSteps(taskId, reordered)
            tasks.upsertTask(task.touched(now))
            advanceTo(session.closeCurrentRun(StepOutcome.SKIPPED, now), reordered, autoStart, now, sessions, factors)
        }
    }
}
