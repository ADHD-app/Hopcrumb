package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.logic.TaskRules
import app.hopcrumb.core.domain.model.Template
import app.hopcrumb.core.domain.model.TemplateId
import app.hopcrumb.core.domain.model.TemplateOrigin
import app.hopcrumb.core.domain.model.TemplateStep
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.IdGenerator
import app.hopcrumb.core.domain.port.PurchaseRepository
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TemplateRepository
import kotlinx.coroutines.flow.first

sealed interface SaveTemplateResult {
    data class Saved(val template: Template) : SaveTemplateResult
    /** Free users keep [SaveAsTemplate.FREE_USER_TEMPLATES] own templates (AC-F4-13, F12). */
    data object LimitReached : SaveTemplateResult
    /** The task does not exist or has no steps. */
    data object NothingToSave : SaveTemplateResult
}

/**
 * "Save as my template" (AC-F4-13): a USER template from the task's steps (text and estimate), named after the task
 * unless [name] is given. Keywords are the distinct lower-case words of 3+ letters of the name, so the template can
 * match similar titles later.
 */
class SaveAsTemplate(
    private val tasks: TaskRepository,
    private val templates: TemplateRepository,
    private val purchases: PurchaseRepository,
    private val clock: Clock,
    private val ids: IdGenerator,
) {
    suspend operator fun invoke(taskId: TaskId, name: String? = null): SaveTemplateResult {
        val task = tasks.getTask(taskId) ?: return SaveTemplateResult.NothingToSave
        val steps = StepRules.sorted(tasks.getSteps(taskId))
        if (steps.isEmpty()) return SaveTemplateResult.NothingToSave
        val own = templates.observeAll().first().count { it.origin == TemplateOrigin.USER }
        if (!purchases.entitlement.value.plus && own >= FREE_USER_TEMPLATES) return SaveTemplateResult.LimitReached
        val templateName = TaskRules.cleanTitle(name?.takeIf { it.isNotBlank() } ?: task.title)
        val template = Template(
            id = TemplateId(ids.newId()),
            name = templateName,
            keywords = keywordsOf(templateName),
            steps = steps.map { TemplateStep(it.text, it.estimateMin) },
            origin = TemplateOrigin.USER,
            packId = null,
            createdAt = clock.nowMs(),
            useCount = 0,
        )
        templates.saveUserTemplate(template)
        return SaveTemplateResult.Saved(template)
    }

    companion object {
        const val FREE_USER_TEMPLATES: Int = 3

        /** The distinct lower-case words of 3+ letters of [name] (also used for imported templates). */
        fun keywordsOf(name: String): List<String> =
            name.lowercase().split(NON_LETTERS).filter { it.length >= 3 }.distinct()

        private val NON_LETTERS = Regex("[^a-z0-9]+")
    }
}
