package com.example.steps.core.domain.usecase

import com.example.steps.core.domain.model.StepId
import com.example.steps.core.domain.model.StepStatus
import com.example.steps.core.domain.model.TaskId
import com.example.steps.core.domain.model.TaskStatus
import com.example.steps.core.domain.port.Clock
import com.example.steps.core.domain.port.TaskRepository

/**
 * Ticks or unticks a step (plan §5.1 status rules):
 * step `TODO/SKIPPED → DONE`, `DONE → TODO`;
 * task `INBOX/READY → IN_PROGRESS` when a step is done, `→ DONE` when every step is done,
 * `DONE → IN_PROGRESS` (or `READY` if nothing is done) when a step is unticked.
 */
class ToggleStepDone(
    private val tasks: TaskRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(taskId: TaskId, stepId: StepId) {
        val task = tasks.getTask(taskId) ?: return
        val steps = tasks.getSteps(taskId)
        val step = steps.firstOrNull { it.id == stepId } ?: return
        val now = clock.nowMs()

        val toggled = if (step.status == StepStatus.DONE) {
            step.copy(status = StepStatus.TODO, completedAt = null)
        } else {
            step.copy(status = StepStatus.DONE, completedAt = now)
        }
        tasks.upsertStep(toggled)

        val after = steps.map { if (it.id == stepId) toggled else it }
        val doneCount = after.count { it.status == StepStatus.DONE }
        val newStatus = when {
            task.status == TaskStatus.ARCHIVED -> TaskStatus.ARCHIVED
            doneCount == after.size -> TaskStatus.DONE
            doneCount > 0 -> TaskStatus.IN_PROGRESS
            task.status == TaskStatus.DONE || task.status == TaskStatus.IN_PROGRESS -> TaskStatus.READY
            else -> task.status
        }
        tasks.upsertTask(
            task.copy(
                status = newStatus,
                completedAt = if (newStatus == TaskStatus.DONE) task.completedAt ?: now else null,
                updatedAt = now,
                lastTouchedAt = now,
            ),
        )
    }
}
