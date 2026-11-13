package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.TaskRules
import app.hopcrumb.core.domain.model.BrainDumpId
import app.hopcrumb.core.domain.model.BrainDumpStatus
import app.hopcrumb.core.domain.model.SplitMethod
import app.hopcrumb.core.domain.model.Task
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.port.BrainDumpRepository
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.IdGenerator
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.port.StatCounter
import app.hopcrumb.core.domain.port.StatsRepository
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TransactionRunner
import kotlinx.coroutines.flow.first

/**
 * "Save {n} tasks" on D2 (AC-F3-6..8): inserts one INBOX task per non-blank title in one transaction, links each to
 * the dump (AC-F3-7) and marks the dump PROCESSED. The first title gets the latest `lastTouchedAt` (1 ms apart) so
 * Home lists the new tasks first, in review order. Returns the new ids; an empty list when there was nothing to save.
 */
class SaveReviewedTasks(
    private val tasks: TaskRepository,
    private val dumps: BrainDumpRepository,
    private val settings: SettingsRepository,
    private val stats: StatsRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
    private val ids: IdGenerator,
) {
    suspend operator fun invoke(dumpId: BrainDumpId?, titles: List<String>, splitMethod: SplitMethod): List<TaskId> {
        val clean = titles.map(TaskRules::cleanTitle).filter { it.isNotEmpty() }
        if (clean.isEmpty()) return emptyList()
        val now = clock.nowMs()
        val detail = settings.settings.first().defaultDetail
        val newTasks = clean.mapIndexed { i, title ->
            val at = now - i
            Task(
                id = TaskId(ids.newId()), title = title, notes = null, status = TaskStatus.INBOX, brainDumpId = dumpId,
                detailLevel = detail, templateId = null, createdAt = at, updatedAt = at, lastTouchedAt = at,
                completedAt = null, archivedAt = null,
            )
        }
        tx.inTransaction {
            tasks.insertTasks(newTasks)
            stats.increment(StatCounter.TASKS_CREATED, newTasks.size)
            if (dumpId != null) {
                dumps.get(dumpId)?.let {
                    dumps.upsert(it.copy(status = BrainDumpStatus.PROCESSED, splitMethod = splitMethod, processedAt = now))
                }
            }
        }
        return newTasks.map { it.id }
    }
}
