package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.logic.TaskRules
import app.hopcrumb.core.domain.model.Step
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.IdGenerator
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TransactionRunner

sealed interface AddStepResult {
    data class Added(val step: Step) : AddStepResult
    /** 30 steps (AC-F5-11): "That's a lot of steps. Consider splitting this into two tasks." */
    data object LimitReached : AddStepResult
    /** Blank text, or the task or anchor step does not exist. */
    data object Invalid : AddStepResult
}

/**
 * Adds a MANUAL step at the end or below [afterStepId] (AC-F5-2), positions rewritten densely; `INBOX → READY`.
 */
class AddStep(
    private val tasks: TaskRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
    private val ids: IdGenerator,
) {
    suspend operator fun invoke(
        taskId: TaskId,
        text: String,
        afterStepId: StepId? = null,
        estimateMin: Int? = null,
    ): AddStepResult {
        val clean = StepRules.cleanText(text) ?: return AddStepResult.Invalid
        val task = tasks.getTask(taskId) ?: return AddStepResult.Invalid
        val steps = StepRules.sorted(tasks.getSteps(taskId))
        if (steps.size >= TaskRules.MAX_STEPS) return AddStepResult.LimitReached
        val insertAt = if (afterStepId == null) {
            steps.size
        } else {
            val anchor = steps.indexOfFirst { it.id == afterStepId }
            if (anchor < 0) return AddStepResult.Invalid
            anchor + 1
        }
        val now = clock.nowMs()
        val step = newStep(ids, taskId, insertAt, clean, estimateMin, StepSource.MANUAL, now)
        val updated = steps.toMutableList().apply { add(insertAt, step) }
        tx.inTransaction { tasks.writeSteps(task, updated, now) }
        return AddStepResult.Added(step)
    }
}
