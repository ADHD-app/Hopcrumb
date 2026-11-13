package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.logic.TaskRules.touched
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TransactionRunner

/**
 * Edits a step's text in place (AC-F5-1, autosave; AC-F6-14 keeps the timer running): trimmed, ≤ 140 characters,
 * `editedByUser = true` (AC-F5-12). Blank text is rejected (returns false); the UI deletes the step instead.
 */
class EditStep(
    private val tasks: TaskRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
) {
    suspend operator fun invoke(taskId: TaskId, stepId: StepId, text: String): Boolean {
        val clean = StepRules.cleanText(text) ?: return false
        val task = tasks.getTask(taskId) ?: return false
        val step = tasks.getSteps(taskId).firstOrNull { it.id == stepId } ?: return false
        if (step.text == clean) return true
        val now = clock.nowMs()
        tx.inTransaction {
            tasks.upsertStep(step.copy(text = clean, editedByUser = true))
            tasks.upsertTask(task.touched(now))
        }
        return true
    }
}
