package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.EstimateAdjuster
import app.hopcrumb.core.domain.logic.FocusTimerEngine
import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.logic.TaskRules
import app.hopcrumb.core.domain.logic.TaskRules.withStatus
import app.hopcrumb.core.domain.model.FocusEndReason
import app.hopcrumb.core.domain.model.FocusSession
import app.hopcrumb.core.domain.model.FocusSessionId
import app.hopcrumb.core.domain.model.FocusSessionState
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepOutcome
import app.hopcrumb.core.domain.model.StepRun
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.FocusSessionRepository
import app.hopcrumb.core.domain.port.IdGenerator
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.port.StatCounter
import app.hopcrumb.core.domain.port.StatsRepository
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TransactionRunner
import kotlinx.coroutines.flow.first

/**
 * "Start" on T1, "Continue" on Home, reopening Focus after process death (AC-F6-1, AC-F6-12) and "Do this one" on
 * the skipped list ([stepId]).
 *
 * - A task has at most one session with `state != ENDED`: an existing one is resumed (`PAUSED → RUNNING`), never
 *   duplicated. A non-ENDED session of another task is ended (USER_ENDED) so one session runs app-wide.
 * - Focus opens on [stepId] when given, else on the session's current step if it is not DONE, else on the first step
 *   that is not done (TODO first, then SKIPPED).
 * - The timer follows "Start timer automatically"; a resumed step keeps its stored timer (restored from timestamps).
 * - Starting a session moves the task `INBOX/READY → IN_PROGRESS`.
 *
 * Returns null when the task does not exist, is DONE or ARCHIVED, or has no step left to do.
 */
class StartOrResumeFocus(
    private val tasks: TaskRepository,
    private val sessions: FocusSessionRepository,
    private val settings: SettingsRepository,
    private val stats: StatsRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
    private val ids: IdGenerator,
    private val timing: ObserveTiming,
) {
    suspend operator fun invoke(taskId: TaskId, stepId: StepId? = null): FocusSession? {
        val task = tasks.getTask(taskId) ?: return null
        if (!TaskRules.isOpen(task.status)) return null
        val steps = StepRules.sorted(tasks.getSteps(taskId))
        val now = clock.nowMs()
        val autoStart = settings.settings.first().autoStartTimer
        val factors = timing.current()

        val otherSession = sessions.observeActive().first()?.takeIf { it.taskId != taskId }

        val existing = sessions.getActive(taskId)
        val current = existing?.currentStepId?.let { id -> steps.firstOrNull { it.id == id } }
        val target = when {
            stepId != null -> steps.firstOrNull { it.id == stepId && it.status != StepStatus.DONE }
            current != null && current.status != StepStatus.DONE -> current
            else -> StepRules.firstNotDone(steps)
        } ?: return null

        val session = if (existing == null) {
            val timer = FocusTimerEngine.start(EstimateAdjuster.plannedSec(target, factors), now, autoStart)
            FocusSession(
                id = FocusSessionId(ids.newId()), taskId = taskId, state = FocusSessionState.RUNNING, startedAt = now,
                endedAt = null, endReason = null, currentStepId = null, timer = null, stepRuns = emptyList(),
            ).openRun(target, timer, now)
        } else if (target.id == existing.currentStepId && existing.timer != null) {
            val restored = FocusTimerEngine.restore(existing.timer, now)
            val wasPaused = existing.state == FocusSessionState.PAUSED
            val timer = if (wasPaused && autoStart) FocusTimerEngine.resume(restored, now) else restored
            val hasOpenRun = existing.stepRuns.any { it.stepId == target.id && it.endedAt == null }
            val base = existing.copy(state = FocusSessionState.RUNNING, timer = timer)
            if (hasOpenRun) base else base.copy(stepRuns = base.stepRuns + newRun(target.id, timer.plannedSec, now))
        } else {
            val timer = FocusTimerEngine.start(EstimateAdjuster.plannedSec(target, factors), now, autoStart)
            existing.closeCurrentRun(StepOutcome.LEFT, now).copy(state = FocusSessionState.RUNNING).openRun(target, timer, now)
        }
        tx.inTransaction {
            otherSession?.let { sessions.upsert(it.end(FocusEndReason.USER_ENDED, StepOutcome.LEFT, now)) }
            sessions.upsert(session)
            if (existing == null) stats.increment(StatCounter.FOCUS_SESSIONS)
            tasks.upsertTask(task.withStatus(TaskRules.afterSessionStarted(task.status), now))
        }
        return session
    }

    private fun newRun(stepId: StepId, plannedSec: Int, now: Long) =
        StepRun(stepId, now, null, plannedSec, 0, null)
}
