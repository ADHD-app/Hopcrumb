package app.hopcrumb.core.domain.logic

import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.model.FocusSession
import app.hopcrumb.core.domain.model.FocusSessionState
import app.hopcrumb.core.domain.model.Settings
import app.hopcrumb.core.domain.model.Step
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.Task
import app.hopcrumb.core.domain.model.TimingFactors
import app.hopcrumb.core.domain.port.FocusSurfaceState

/**
 * The one mapping from a Focus session to what the lock screen shows (docs/plans/FOCUS_LOCK_SCREEN.md §5.1), used by
 * the Focus screen, lock-screen actions and boot re-registration so they can never disagree.
 */
object FocusSurfaceMapper {
    /**
     * Null when there is nothing to show: no active session, no timer, or no current step. A paused *timer* in a
     * running session maps to a paused surface (lock-screen Pause); a PAUSED *session* ("End for now") maps to null.
     */
    fun from(
        task: Task?,
        steps: List<Step>,
        session: FocusSession?,
        settings: Settings,
        now: EpochMs,
        factors: TimingFactors = TimingFactors.NONE,
    ): FocusSurfaceState? {
        if (task == null || session == null || session.state != FocusSessionState.RUNNING) return null
        val timer = session.timer ?: return null
        val sorted = StepRules.sorted(steps)
        val index = sorted.indexOfFirst { it.id == session.currentStepId }
        if (index < 0) return null
        val step = sorted[index]
        val snap = FocusTimerEngine.snapshot(timer, now)
        val endAt = snap.endAtMs
        return FocusSurfaceState(
            taskId = task.id.value,
            taskTitle = task.title,
            stepText = step.text,
            stepIndex = index,
            stepCount = sorted.size,
            endAtMs = endAt,
            paused = !snap.running,
            remainingSec = snap.remainingSec,
            stepId = step.id.value,
            startedAtMs = endAt?.let { it - timer.plannedSec * 1000L },
            plannedSec = timer.plannedSec,
            stepsDone = sorted.count { it.status == StepStatus.DONE },
            showStepText = settings.lockScreenShowsStep,
            sessionId = session.id.value,
            finishAtMs = if (!snap.running || !settings.lockScreenShowsStep) {
                null
            } else {
                FinishTimeCalculator.atMs(now, EstimateAdjuster.remainingMinutes(sorted, factors, step.id, snap.remainingSec))
            },
        )
    }
}
