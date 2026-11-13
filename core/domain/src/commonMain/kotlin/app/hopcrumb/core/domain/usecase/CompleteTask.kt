package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.TaskRules
import app.hopcrumb.core.domain.logic.TaskRules.withStatus
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.FocusSessionRepository
import app.hopcrumb.core.domain.port.NotificationScheduler
import app.hopcrumb.core.domain.port.ReminderRepository
import app.hopcrumb.core.domain.port.StatsRepository
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TransactionRunner

/**
 * "Mark done" from Home or T1 (AC-F7-6) and "Finish without them" (AC-F6-8): any open status `→ DONE`; remaining
 * steps keep their status (SKIPPED stays SKIPPED). Ends the focus session (TASK_COMPLETED) and cancels the reminder
 * (AC-F9-10). Null when the task does not exist or is not open.
 */
class CompleteTask(
    private val tasks: TaskRepository,
    private val sessions: FocusSessionRepository,
    private val reminders: ReminderRepository,
    private val scheduler: NotificationScheduler,
    private val stats: StatsRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
) {
    suspend operator fun invoke(taskId: TaskId): CompletionSummary? {
        val task = tasks.getTask(taskId) ?: return null
        if (!TaskRules.isOpen(task.status)) return null
        val now = clock.nowMs()
        val nudge = reminders.activeNudge(taskId)
        val summary = tx.inTransaction {
            tasks.upsertTask(task.withStatus(TaskStatus.DONE, now))
            val sessionId = sessions.getActive(taskId)?.id
            completeTaskInStore(taskId, sessions, reminders, stats, now)
            val focused = sessionId?.let { sessions.get(it)?.focusedSec() } ?: 0
            val done = tasks.getSteps(taskId).count { it.status == StepStatus.DONE }
            CompletionSummary(taskId, task.title, done, focused)
        }
        cancelWithSystem(nudge, scheduler)
        return summary
    }
}
