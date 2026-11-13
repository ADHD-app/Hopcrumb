package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TransactionRunner

/**
 * Deletes a step (AC-F5-3) and rewrites positions densely; `READY/IN_PROGRESS → INBOX` when no step is left. Returns
 * the previous list for the 5 s Undo ([UndoStepChange]), or null when nothing was deleted.
 */
class DeleteStep(
    private val tasks: TaskRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
) {
    suspend operator fun invoke(taskId: TaskId, stepId: StepId): StepListSnapshot? {
        val task = tasks.getTask(taskId) ?: return null
        val steps = tasks.getSteps(taskId)
        if (steps.none { it.id == stepId }) return null
        tx.inTransaction { tasks.writeSteps(task, steps.filter { it.id != stepId }.sortedBy { it.position }, clock.nowMs()) }
        return snapshotOf(task, steps)
    }
}
