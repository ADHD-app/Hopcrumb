package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.TaskRules
import app.hopcrumb.core.domain.logic.TaskRules.withStatus
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.FocusSessionRepository
import app.hopcrumb.core.domain.port.NotificationScheduler
import app.hopcrumb.core.domain.port.ReminderRepository
import app.hopcrumb.core.domain.port.StatCounter
import app.hopcrumb.core.domain.port.StatsRepository
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TransactionRunner

/**
 * Ticks or unticks a step from T1 (AC-F5-10; plan §5.1 status rules):
 * step `TODO/SKIPPED → DONE`, `DONE → TODO`;
 * task `INBOX/READY → IN_PROGRESS` when a step is done, `→ DONE` when every step is done,
 * `DONE → IN_PROGRESS` (or `READY` if nothing is done) when a step is unticked.
 * A task that turns DONE cancels its reminder and ends its focus session. The step, the task and the counters change
 * in one transaction.
 *
 * @return the task's new status, or null when the task or step does not exist.
 */
class ToggleStepDone(
    private val tasks: TaskRepository,
    private val sessions: FocusSessionRepository,
    private val reminders: ReminderRepository,
    private val scheduler: NotificationScheduler,
    private val stats: StatsRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
) {
    suspend operator fun invoke(taskId: TaskId, stepId: StepId): TaskStatus? {
        val task = tasks.getTask(taskId) ?: return null
        val steps = tasks.getSteps(taskId)
        val step = steps.firstOrNull { it.id == stepId } ?: return null
        val now = clock.nowMs()

        val toggled = if (step.status == StepStatus.DONE) {
            step.copy(status = StepStatus.TODO, completedAt = null)
        } else {
            step.copy(status = StepStatus.DONE, completedAt = now)
        }
        val after = steps.map { if (it.id == stepId) toggled else it }
        val newStatus = TaskRules.afterStepToggled(task.status, after)
        val completes = newStatus == TaskStatus.DONE && task.status != TaskStatus.DONE
        val nudge = if (completes) reminders.activeNudge(taskId) else null

        tx.inTransaction {
            tasks.upsertStep(toggled)
            if (toggled.status == StepStatus.DONE) stats.increment(StatCounter.STEPS_COMPLETED)
            tasks.upsertTask(task.withStatus(newStatus, now))
            if (completes) completeTaskInStore(taskId, sessions, reminders, stats, now)
        }
        if (completes) cancelWithSystem(nudge, scheduler)
        return newStatus
    }
}
