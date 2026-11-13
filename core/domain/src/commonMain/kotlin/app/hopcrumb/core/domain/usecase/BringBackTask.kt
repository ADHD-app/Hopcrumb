package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.TaskRules
import app.hopcrumb.core.domain.logic.TaskRules.touched
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TransactionRunner

/**
 * Undo of "Let go" and "Bring back" (AC-F8-4, AC-F8-7): an ARCHIVED task returns to the status it had before; a
 * Resting task (open, untouched > 7 days) is touched so it returns to its normal section. Returns false otherwise.
 */
class BringBackTask(
    private val tasks: TaskRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
) {
    suspend operator fun invoke(taskId: TaskId): Boolean {
        val task = tasks.getTask(taskId) ?: return false
        val now = clock.nowMs()
        if (task.status != TaskStatus.ARCHIVED && !TaskRules.isOpen(task.status)) return false
        return tx.inTransaction {
            if (task.status == TaskStatus.ARCHIVED) tasks.bringBackTask(taskId, now)
            val restored = tasks.getTask(taskId) ?: return@inTransaction false
            tasks.upsertTask(restored.touched(now).copy(archivedAt = null))
            true
        }
    }
}
