package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.logic.TaskRules
import app.hopcrumb.core.domain.logic.TaskRules.withStatus
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TransactionRunner

/**
 * "Reopen" from the Done section: `DONE → IN_PROGRESS` when any step is not DONE, else `READY` with every step reset
 * to TODO (a task with no steps goes back to INBOX). Returns the new status, or null when the task is not DONE.
 */
class ReopenTask(
    private val tasks: TaskRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
) {
    suspend operator fun invoke(taskId: TaskId): TaskStatus? {
        val task = tasks.getTask(taskId) ?: return null
        if (task.status != TaskStatus.DONE) return null
        val steps = StepRules.sorted(tasks.getSteps(taskId))
        val status = TaskRules.reopenedStatus(steps)
        tx.inTransaction {
            if (status == TaskStatus.READY) {
                tasks.replaceSteps(taskId, StepRules.dense(steps.map { it.copy(status = StepStatus.TODO, completedAt = null) }))
            }
            tasks.upsertTask(task.withStatus(status, clock.nowMs()))
        }
        return status
    }
}
