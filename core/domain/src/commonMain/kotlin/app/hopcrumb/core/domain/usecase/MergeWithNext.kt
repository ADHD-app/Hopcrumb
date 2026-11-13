package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TransactionRunner

/**
 * "Merge with next" (AC-F5-5): joins the two texts with " and " and adds the minutes (an unknown estimate counts as
 * nothing; both unknown stays unknown; capped at 180). The merged step is DONE only when both were DONE, else TODO.
 * Returns the previous list for Undo, or null when there is no next step.
 */
class MergeWithNext(
    private val tasks: TaskRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
) {
    suspend operator fun invoke(taskId: TaskId, stepId: StepId): StepListSnapshot? {
        val task = tasks.getTask(taskId) ?: return null
        val steps = StepRules.sorted(tasks.getSteps(taskId))
        val index = steps.indexOfFirst { it.id == stepId }
        if (index < 0 || index == steps.lastIndex) return null
        val first = steps[index]
        val second = steps[index + 1]
        val bothDone = first.status == StepStatus.DONE && second.status == StepStatus.DONE
        val estimate = if (first.estimateMin == null && second.estimateMin == null) {
            null
        } else {
            StepRules.clampEstimate((first.estimateMin ?: 0) + (second.estimateMin ?: 0))
        }
        val merged = first.copy(
            text = "${first.text} and ${second.text}",
            estimateMin = estimate,
            editedByUser = true,
            status = if (bothDone) StepStatus.DONE else StepStatus.TODO,
            completedAt = if (bothDone) first.completedAt else null,
        )
        val updated = steps.toMutableList().apply {
            set(index, merged)
            removeAt(index + 1)
        }
        tx.inTransaction { tasks.writeSteps(task, updated, clock.nowMs()) }
        return snapshotOf(task, steps)
    }
}
