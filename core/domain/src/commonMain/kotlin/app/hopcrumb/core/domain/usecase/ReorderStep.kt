package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TransactionRunner

/** Drag reorder and the "Move up" / "Move down" accessibility actions (AC-F5-4). Positions stay dense. */
class ReorderStep(
    private val tasks: TaskRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
) {
    /** Moves the step to [toIndex] (clamped to the list). Returns false when nothing moved. */
    suspend operator fun invoke(taskId: TaskId, stepId: StepId, toIndex: Int): Boolean {
        val task = tasks.getTask(taskId) ?: return false
        val steps = StepRules.sorted(tasks.getSteps(taskId))
        val step = steps.firstOrNull { it.id == stepId } ?: return false
        val target = toIndex.coerceIn(0, steps.lastIndex)
        if (target == steps.indexOf(step)) return false
        tx.inTransaction { tasks.writeSteps(task, StepRules.move(steps, step, target), clock.nowMs()) }
        return true
    }

    suspend fun moveUp(taskId: TaskId, stepId: StepId): Boolean = moveBy(taskId, stepId, -1)

    suspend fun moveDown(taskId: TaskId, stepId: StepId): Boolean = moveBy(taskId, stepId, +1)

    private suspend fun moveBy(taskId: TaskId, stepId: StepId, delta: Int): Boolean {
        val index = StepRules.sorted(tasks.getSteps(taskId)).indexOfFirst { it.id == stepId }
        if (index < 0) return false
        return invoke(taskId, stepId, index + delta)
    }
}
