package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.logic.TaskRules.touched
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TransactionRunner

/** The time chip (AC-F5-9): 1..180 minutes (clamped), or null to clear the estimate. */
class SetEstimate(
    private val tasks: TaskRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
) {
    suspend operator fun invoke(taskId: TaskId, stepId: StepId, minutes: Int?): Boolean {
        val task = tasks.getTask(taskId) ?: return false
        val step = tasks.getSteps(taskId).firstOrNull { it.id == stepId } ?: return false
        tx.inTransaction {
            tasks.upsertStep(step.copy(estimateMin = StepRules.clampEstimate(minutes)))
            tasks.upsertTask(task.touched(clock.nowMs()))
        }
        return true
    }
}
