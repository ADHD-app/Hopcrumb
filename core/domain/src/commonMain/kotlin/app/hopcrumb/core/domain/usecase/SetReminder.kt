package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.ReminderChoice
import app.hopcrumb.core.domain.logic.ReminderPlanner
import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.logic.TaskRules
import app.hopcrumb.core.domain.model.Reminder
import app.hopcrumb.core.domain.model.ReminderId
import app.hopcrumb.core.domain.model.ReminderKind
import app.hopcrumb.core.domain.model.ReminderStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.IdGenerator
import app.hopcrumb.core.domain.port.NotificationPermission
import app.hopcrumb.core.domain.port.NotificationScheduler
import app.hopcrumb.core.domain.port.ReminderRepository
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TransactionRunner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

sealed interface SetReminderResult {
    /**
     * Saved and handed to the system. With [permission] NOT_ASKED the UI asks now, after one line of explanation;
     * with DENIED it shows "Notifications are off…" [Turn on] (AC-F9-5). The reminder stays saved either way.
     */
    data class Scheduled(val reminder: Reminder, val permission: NotificationPermission) : SetReminderResult

    /** The system refused: "Couldn't set that reminder. Try a different time." Nothing is kept. */
    data object CouldNotSchedule : SetReminderResult

    /** The task does not exist or is not open. */
    data object NotAllowed : SetReminderResult
}

/**
 * "Remind me" (AC-F9-1): one TASK_NUDGE per task; a new one replaces the old (old `→ CANCELLED`). Presets never land
 * in quiet hours; a picked time is honoured ([ReminderPlanner]). The notification shows the next step as title and the
 * task title as body (AC-F9-2).
 */
class SetReminder(
    private val tasks: TaskRepository,
    private val reminders: ReminderRepository,
    private val scheduler: NotificationScheduler,
    private val settings: SettingsRepository,
    private val planner: ReminderPlanner,
    private val tx: TransactionRunner,
    private val clock: Clock,
    private val ids: IdGenerator,
) {
    suspend operator fun invoke(taskId: TaskId, choice: ReminderChoice): SetReminderResult {
        val task = tasks.getTask(taskId) ?: return SetReminderResult.NotAllowed
        if (!TaskRules.isOpen(task.status)) return SetReminderResult.NotAllowed
        val now = clock.nowMs()
        val previous = reminders.activeNudge(taskId)
        val reminder = Reminder(
            id = ReminderId(ids.newId()), kind = ReminderKind.TASK_NUDGE, taskId = taskId,
            fireAt = planner.fireAtFor(choice, now, settings.settings.first()),
            status = ReminderStatus.SCHEDULED, snoozeCount = 0, createdAt = now,
        )
        tx.inTransaction {
            cancelTaskRemindersInStore(taskId, reminders)
            reminders.upsert(reminder)
        }
        cancelWithSystem(previous, scheduler)
        val nextStep = StepRules.firstNotDone(tasks.getSteps(taskId))
        try {
            scheduler.schedule(reminder, title = nextStep?.text ?: task.title, body = task.title)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            reminders.delete(reminder.id)
            return SetReminderResult.CouldNotSchedule
        }
        return SetReminderResult.Scheduled(reminder, scheduler.permission.value)
    }
}
