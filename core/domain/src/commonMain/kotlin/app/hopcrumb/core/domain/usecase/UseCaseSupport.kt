package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.FocusTimerEngine
import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.logic.TaskRules
import app.hopcrumb.core.domain.logic.TaskRules.withStatus
import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.model.FocusEndReason
import app.hopcrumb.core.domain.model.FocusSession
import app.hopcrumb.core.domain.model.FocusSessionState
import app.hopcrumb.core.domain.model.Reminder
import app.hopcrumb.core.domain.model.ReminderStatus
import app.hopcrumb.core.domain.model.Step
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepOutcome
import app.hopcrumb.core.domain.model.StepRun
import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.Task
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.model.TimerState
import app.hopcrumb.core.domain.port.FocusSessionRepository
import app.hopcrumb.core.domain.port.IdGenerator
import app.hopcrumb.core.domain.port.NotificationScheduler
import app.hopcrumb.core.domain.port.ReminderRepository
import app.hopcrumb.core.domain.port.StatCounter
import app.hopcrumb.core.domain.port.StatsRepository
import app.hopcrumb.core.domain.port.TaskRepository
import kotlinx.coroutines.flow.first

/** The whole step list of a task before a destructive change, for Undo (AC-F4-5, AC-F5-3, AC-F5-7). See [UndoStepChange]. */
data class StepListSnapshot(val taskId: TaskId, val taskStatus: TaskStatus, val steps: List<Step>)

internal fun snapshotOf(task: Task, steps: List<Step>) = StepListSnapshot(task.id, task.status, StepRules.sorted(steps))

internal fun newStep(
    ids: IdGenerator,
    taskId: TaskId,
    position: Int,
    text: String,
    estimateMin: Int?,
    source: StepSource,
    now: EpochMs,
    editedByUser: Boolean = false,
    parentStepId: StepId? = null,
) = Step(
    id = StepId(ids.newId()), taskId = taskId, position = position, text = text,
    estimateMin = StepRules.clampEstimate(estimateMin), status = StepStatus.TODO, source = source,
    editedByUser = editedByUser, parentStepId = parentStepId, createdAt = now, completedAt = null,
)

/** Writes [steps] densely and applies [TaskRules.afterStepsEdited] to the task. Returns the updated task. */
internal suspend fun TaskRepository.writeSteps(task: Task, steps: List<Step>, now: EpochMs): Task {
    val dense = StepRules.dense(steps)
    replaceSteps(task.id, dense)
    val updated = task.withStatus(TaskRules.afterStepsEdited(task.status, dense), now)
    upsertTask(updated)
    return updated
}

/** Reminder statuses the system still holds a pending or delivered notification for. */
private val SYSTEM_HELD = setOf(ReminderStatus.SCHEDULED, ReminderStatus.SNOOZED, ReminderStatus.FIRED)

/**
 * The task's active TASK_NUDGE, if any. Read it before a [TransactionRunner] block (it collects a Flow) and hand it to
 * [cancelTaskRemindersInStore] / [cancelWithSystem].
 */
internal suspend fun ReminderRepository.activeNudge(taskId: TaskId): Reminder? = observeForTask(taskId).first()

/** Store half of cancelling a task's reminders (`→ CANCELLED`); safe inside a transaction. */
internal suspend fun cancelTaskRemindersInStore(taskId: TaskId, reminders: ReminderRepository) {
    reminders.cancelForTask(taskId)
}

/** System half: removes the pending or delivered notification of [active]. Call after the transaction commits. */
internal suspend fun cancelWithSystem(active: Reminder?, scheduler: NotificationScheduler) {
    if (active != null && active.status in SYSTEM_HELD) scheduler.cancel(active.id)
}

/** Cancels the task's active nudge in the store and with the system (AC-F9-10, reminder `→ CANCELLED`). */
internal suspend fun cancelTaskReminders(taskId: TaskId, reminders: ReminderRepository, scheduler: NotificationScheduler) {
    val active = reminders.activeNudge(taskId)
    cancelTaskRemindersInStore(taskId, reminders)
    cancelWithSystem(active, scheduler)
}

/** Ends the task's non-ENDED focus session, if any. */
internal suspend fun endActiveSession(taskId: TaskId, sessions: FocusSessionRepository, reason: FocusEndReason, now: EpochMs) {
    val active = sessions.getActive(taskId) ?: return
    sessions.upsert(active.end(reason, if (reason == FocusEndReason.TASK_COMPLETED) StepOutcome.DONE else StepOutcome.LEFT, now))
}

/**
 * Store side effects of a task turning DONE, to run inside the same transaction as the status change: reminder
 * cancelled, focus session ended (TASK_COMPLETED), `tasksCompleted` counter bumped. The caller then cancels the
 * notification with [cancelWithSystem].
 */
internal suspend fun completeTaskInStore(
    taskId: TaskId,
    sessions: FocusSessionRepository,
    reminders: ReminderRepository,
    stats: StatsRepository,
    now: EpochMs,
) {
    cancelTaskRemindersInStore(taskId, reminders)
    endActiveSession(taskId, sessions, FocusEndReason.TASK_COMPLETED, now)
    stats.increment(StatCounter.TASKS_COMPLETED)
}

// ── Focus session helpers ──────────────────────────────────────────────────────────────────────

internal fun FocusSession.openRun(step: Step, timer: TimerState, now: EpochMs): FocusSession = copy(
    currentStepId = step.id,
    timer = timer,
    stepRuns = stepRuns + StepRun(step.id, now, null, timer.plannedSec, 0, null),
)

/**
 * Closes the open run of the current step. `activeSec` is the timer's elapsed time minus what earlier runs of the same
 * step in this session already counted (a step resumed after "End for now" has several runs).
 */
internal fun FocusSession.closeCurrentRun(outcome: StepOutcome, now: EpochMs): FocusSession {
    val stepId = currentStepId ?: return this
    val index = stepRuns.indexOfLast { it.stepId == stepId && it.endedAt == null }
    if (index < 0) return this
    val elapsed = timer?.let { FocusTimerEngine.elapsedSec(it, now) } ?: 0
    val earlier = stepRuns.filterIndexed { i, r -> i != index && r.stepId == stepId }.sumOf { it.activeSec }
    val run = stepRuns[index].copy(endedAt = now, activeSec = (elapsed - earlier).coerceAtLeast(0), outcome = outcome)
    return copy(stepRuns = stepRuns.toMutableList().also { it[index] = run })
}

internal fun FocusSession.end(reason: FocusEndReason, outcome: StepOutcome, now: EpochMs): FocusSession =
    closeCurrentRun(outcome, now).copy(
        state = FocusSessionState.ENDED,
        endedAt = now,
        endReason = reason,
        timer = timer?.let { FocusTimerEngine.pause(it, now) },
    )

internal fun FocusSession.focusedSec(): Int = stepRuns.sumOf { it.activeSec }
