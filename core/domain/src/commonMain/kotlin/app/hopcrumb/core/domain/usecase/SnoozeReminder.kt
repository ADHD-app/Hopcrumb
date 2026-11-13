package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.ReminderPlanner
import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.model.Reminder
import app.hopcrumb.core.domain.model.ReminderId
import app.hopcrumb.core.domain.model.ReminderKind
import app.hopcrumb.core.domain.model.ReminderStatus
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.NotificationScheduler
import app.hopcrumb.core.domain.port.ReminderRepository
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.port.TaskRepository
import kotlinx.coroutines.flow.first

/**
 * **Later** on a fired nudge (AC-F9-2, AC-F9-3): `FIRED → SNOOZED` one hour later (moved out of quiet hours) while
 * `snoozeCount < 3`, else `FIRED → ENDED` quietly. Returns the updated reminder, or null when it does not exist.
 */
class SnoozeReminder(
    private val reminders: ReminderRepository,
    private val tasks: TaskRepository,
    private val scheduler: NotificationScheduler,
    private val settings: SettingsRepository,
    private val planner: ReminderPlanner,
    private val clock: Clock,
) {
    suspend operator fun invoke(id: ReminderId): Reminder? {
        val reminder = reminders.get(id) ?: return null
        val updated = planner.later(reminder, clock.nowMs(), settings.settings.first())
        if (updated == reminder) return reminder
        reminders.upsert(updated)
        if (updated.status == ReminderStatus.SNOOZED) {
            val task = updated.taskId?.let { tasks.getTask(it) }
            val title = when {
                updated.kind == ReminderKind.TASK_NUDGE && task != null ->
                    StepRules.firstNotDone(tasks.getSteps(task.id))?.text ?: task.title
                else -> ""
            }
            scheduler.schedule(updated, title = title, body = task?.title.orEmpty())
        } else {
            scheduler.cancel(id)
        }
        return updated
    }
}
