package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.EstimateAdjuster
import app.hopcrumb.core.domain.logic.FocusTimerEngine
import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.model.FocusSession
import app.hopcrumb.core.domain.model.Step
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TimingFactors
import app.hopcrumb.core.domain.port.FocusSessionRepository

/** Where Focus goes after Done or Skip. */
sealed interface FocusAdvance {
    /** The next step is current; [index] is its 0-based position ("Step index+1 of count"). */
    data class NextStep(val session: FocusSession, val step: Step, val index: Int, val count: Int) : FocusAdvance

    /** Only skipped steps remain (AC-F6-8): list them with [Do this one] and offer [Finish without them]. */
    data class OnlySkippedLeft(val session: FocusSession, val skipped: List<Step>) : FocusAdvance

    /** The last step was done: open the Done moment (AC-F7-1). */
    data class TaskCompleted(val summary: CompletionSummary) : FocusAdvance

    /** No active session or task (e.g. the task was deleted): open Home with no message. */
    data object NoSession : FocusAdvance
}

/** Facts for the Done moment, no judgement ("6 steps · 23 minutes"). */
data class CompletionSummary(val taskId: TaskId, val taskTitle: String, val stepsDone: Int, val focusedSec: Int)

/** After "End for now" (AC-F6-10): "{n} steps done. That counts." when [stepsDoneInSession] ≥ 1. */
data class PauseResult(val session: FocusSession, val stepsDoneInSession: Int)

/** Moves the session to the first step not done after a Done or Skip, or reports that only skipped steps are left. */
internal suspend fun advanceTo(
    session: FocusSession,
    steps: List<Step>,
    autoStart: Boolean,
    now: EpochMs,
    sessions: FocusSessionRepository,
    factors: TimingFactors,
): FocusAdvance {
    val sorted = StepRules.sorted(steps)
    val next = sorted.firstOrNull { it.status == StepStatus.TODO }
    return if (next != null) {
        val timer = FocusTimerEngine.start(EstimateAdjuster.plannedSec(next, factors), now, autoStart)
        val updated = session.openRun(next, timer, now)
        sessions.upsert(updated)
        FocusAdvance.NextStep(updated, next, sorted.indexOf(next), sorted.size)
    } else {
        val updated = session.copy(currentStepId = null, timer = null)
        sessions.upsert(updated)
        FocusAdvance.OnlySkippedLeft(updated, sorted.filter { it.status == StepStatus.SKIPPED })
    }
}
