package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.TaskRules
import app.hopcrumb.core.domain.model.FocusEndReason
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.FocusSessionRepository
import app.hopcrumb.core.domain.port.NotificationScheduler
import app.hopcrumb.core.domain.port.ReminderRepository
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TransactionRunner

/**
 * "Let go" (AC-F8-4): any open status `→ ARCHIVED`; the repository remembers the previous status
 * (`status_before_archive`) for Undo and "Bring back". Cancels the reminder (AC-F9-10) and ends the focus session
 * (TASK_REMOVED). Never shown as failed. Returns false when the task is not open.
 */
class LetGoTask(
    private val tasks: TaskRepository,
    private val sessions: FocusSessionRepository,
    private val reminders: ReminderRepository,
    private val scheduler: NotificationScheduler,
    private val tx: TransactionRunner,
    private val clock: Clock,
) {
    suspend operator fun invoke(taskId: TaskId): Boolean {
        val task = tasks.getTask(taskId) ?: return false
        if (!TaskRules.isOpen(task.status)) return false
        val now = clock.nowMs()
        val nudge = reminders.activeNudge(taskId)
        tx.inTransaction {
            tasks.archiveTask(taskId, now)
            cancelTaskRemindersInStore(taskId, reminders)
            endActiveSession(taskId, sessions, FocusEndReason.TASK_REMOVED, now)
        }
        cancelWithSystem(nudge, scheduler)
        return true
    }
}
