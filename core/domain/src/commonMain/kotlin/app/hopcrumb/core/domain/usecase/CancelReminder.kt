package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.model.ReminderId
import app.hopcrumb.core.domain.model.ReminderStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.NotificationScheduler
import app.hopcrumb.core.domain.port.ReminderRepository

/** Removes a reminder from R1 (`SCHEDULED/SNOOZED → CANCELLED`) and from the system. */
class CancelReminder(
    private val reminders: ReminderRepository,
    private val scheduler: NotificationScheduler,
) {
    /** Cancels the task's active nudge. */
    suspend operator fun invoke(taskId: TaskId) = cancelTaskReminders(taskId, reminders, scheduler)

    /** Cancels one reminder by id; returns false when it was not open. */
    suspend fun byId(id: ReminderId): Boolean {
        val reminder = reminders.get(id) ?: return false
        if (reminder.status != ReminderStatus.SCHEDULED && reminder.status != ReminderStatus.SNOOZED) return false
        reminders.updateStatus(id, ReminderStatus.CANCELLED)
        scheduler.cancel(id)
        return true
    }
}
