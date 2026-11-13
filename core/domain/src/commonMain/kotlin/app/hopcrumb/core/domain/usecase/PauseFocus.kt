package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.FocusTimerEngine
import app.hopcrumb.core.domain.logic.TaskRules.touched
import app.hopcrumb.core.domain.model.FocusSessionState
import app.hopcrumb.core.domain.model.StepOutcome
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.FocusSessionRepository
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TransactionRunner

/**
 * Back or "End for now" (AC-F6-10): the session `RUNNING → PAUSED`, the timer pauses (its remaining time is kept for
 * [StartOrResumeFocus]), the current run ends with LEFT. No dialog, no "giving up" wording; the result carries the
 * snackbar count. Null when there is no active session.
 */
class PauseFocus(
    private val tasks: TaskRepository,
    private val sessions: FocusSessionRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
) {
    suspend operator fun invoke(taskId: TaskId): PauseResult? {
        val session = sessions.getActive(taskId) ?: return null
        val now = clock.nowMs()
        val paused = if (session.state == FocusSessionState.PAUSED) {
            session
        } else {
            session.closeCurrentRun(StepOutcome.LEFT, now).copy(
                state = FocusSessionState.PAUSED,
                timer = session.timer?.let { FocusTimerEngine.pause(it, now) },
            )
        }
        tx.inTransaction {
            sessions.upsert(paused)
            tasks.getTask(taskId)?.let { tasks.upsertTask(it.touched(now)) }
        }
        return PauseResult(paused, paused.stepRuns.count { it.outcome == StepOutcome.DONE })
    }
}
