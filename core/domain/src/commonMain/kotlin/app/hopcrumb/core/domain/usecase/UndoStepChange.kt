package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.TaskRules.withStatus
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TransactionRunner

/**
 * Undo for destructive step changes (delete 5 s, "Try again" 10 s, "Make this smaller" 10 s): writes the snapshot's
 * list back and restores the task status it had. Does nothing when the task is gone or was let go meanwhile.
 */
class UndoStepChange(
    private val tasks: TaskRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
) {
    suspend operator fun invoke(snapshot: StepListSnapshot): Boolean {
        val task = tasks.getTask(snapshot.taskId) ?: return false
        if (task.status == TaskStatus.ARCHIVED) return false
        tx.inTransaction {
            tasks.replaceSteps(snapshot.taskId, snapshot.steps.mapIndexed { i, s -> s.copy(position = i) })
            tasks.upsertTask(task.withStatus(snapshot.taskStatus, clock.nowMs()))
        }
        return true
    }
}
