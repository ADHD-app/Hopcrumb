package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.TaskRules
import app.hopcrumb.core.domain.model.DetailLevel
import app.hopcrumb.core.domain.model.Task
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.model.TemplateId
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.IdGenerator
import app.hopcrumb.core.domain.port.StatCounter
import app.hopcrumb.core.domain.port.StatsRepository
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TemplateRepository
import app.hopcrumb.core.domain.port.TransactionRunner

/**
 * "Start from a template" on Brain dump (e.g. while the AI helper is still downloading): inserts a new task titled
 * after the template and counts it as created in one transaction, then fills it through [ApplyTemplate] (TEMPLATE
 * steps, `templateId`, use count, `INBOX → READY`).
 */
class StartFromTemplate(
    private val tasks: TaskRepository,
    private val templates: TemplateRepository,
    private val applyTemplate: ApplyTemplate,
    private val stats: StatsRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
    private val ids: IdGenerator,
) {
    /** Creates a READY task titled after the template with its steps; returns the new task id, or null if the template does not exist. */
    suspend operator fun invoke(templateId: TemplateId): TaskId? {
        val template = templates.get(templateId) ?: return null
        val now = clock.nowMs()
        val title = TaskRules.cleanTitle(template.name).ifEmpty { template.name }
        val task = Task(
            id = TaskId(ids.newId()), title = title, notes = null, status = TaskStatus.INBOX, brainDumpId = null,
            detailLevel = DetailLevel.REGULAR, templateId = null, createdAt = now, updatedAt = now, lastTouchedAt = now,
            completedAt = null, archivedAt = null,
        )
        tx.inTransaction {
            tasks.insertTasks(listOf(task))
            stats.increment(StatCounter.TASKS_CREATED)
        }
        applyTemplate(task.id, templateId)
        return task.id
    }
}
