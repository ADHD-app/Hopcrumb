package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.logic.TaskRules
import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TemplateId
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.IdGenerator
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TemplateRepository
import app.hopcrumb.core.domain.port.TransactionRunner

/**
 * Applies a template's steps as an editable list (AC-F4-6, T2 "Pick another template"): replaces the task's steps
 * with TEMPLATE steps (at most 30), records `templateId`, bumps the template's use count; `INBOX → READY`.
 * Returns the previous list for Undo, or null when the task or template does not exist.
 */
class ApplyTemplate(
    private val tasks: TaskRepository,
    private val templates: TemplateRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
    private val ids: IdGenerator,
) {
    suspend operator fun invoke(taskId: TaskId, templateId: TemplateId): StepListSnapshot? {
        val task = tasks.getTask(taskId) ?: return null
        val template = templates.get(templateId) ?: return null
        val before = tasks.getSteps(taskId)
        val now = clock.nowMs()
        val steps = template.steps.mapNotNull { ts -> StepRules.cleanText(ts.text)?.let { it to ts.estimateMin } }
            .take(TaskRules.MAX_STEPS)
            .mapIndexed { i, (text, estimate) -> newStep(ids, taskId, i, text, estimate, StepSource.TEMPLATE, now) }
        tx.inTransaction {
            val updated = tasks.writeSteps(task, steps, now)
            tasks.upsertTask(updated.copy(templateId = template.id))
            templates.incrementUseCount(template.id)
        }
        return snapshotOf(task, before)
    }
}
