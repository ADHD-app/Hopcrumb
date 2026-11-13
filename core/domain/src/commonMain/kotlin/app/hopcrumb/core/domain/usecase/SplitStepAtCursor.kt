package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.logic.TaskRules
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.IdGenerator
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TransactionRunner

/**
 * Enter inside a step's text (AC-F5-6): the text before [cursor] stays (with the estimate), the text after it becomes
 * a new MANUAL step right below. When either side is blank nothing changes ([AddStepResult.Invalid]); the UI then
 * shows an empty row and saves it with [AddStep] once the user types.
 */
class SplitStepAtCursor(
    private val tasks: TaskRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
    private val ids: IdGenerator,
) {
    suspend operator fun invoke(taskId: TaskId, stepId: StepId, cursor: Int): AddStepResult {
        val task = tasks.getTask(taskId) ?: return AddStepResult.Invalid
        val steps = StepRules.sorted(tasks.getSteps(taskId))
        val index = steps.indexOfFirst { it.id == stepId }
        if (index < 0) return AddStepResult.Invalid
        val step = steps[index]
        val at = cursor.coerceIn(0, step.text.length)
        val before = StepRules.cleanText(step.text.substring(0, at)) ?: return AddStepResult.Invalid
        val after = StepRules.cleanText(step.text.substring(at)) ?: return AddStepResult.Invalid
        if (steps.size >= TaskRules.MAX_STEPS) return AddStepResult.LimitReached
        val now = clock.nowMs()
        val created = newStep(ids, taskId, index + 1, after, null, StepSource.MANUAL, now)
        val updated = steps.toMutableList().apply {
            set(index, step.copy(text = before, editedByUser = true))
            add(index + 1, created)
        }
        tx.inTransaction { tasks.writeSteps(task, updated, now) }
        return AddStepResult.Added(created.copy(position = index + 1))
    }
}
