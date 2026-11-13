package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.ReminderPlanner
import app.hopcrumb.core.domain.model.Reminder
import app.hopcrumb.core.domain.model.ReminderId
import app.hopcrumb.core.domain.model.ReminderKind
import app.hopcrumb.core.domain.model.ReminderStatus
import app.hopcrumb.core.domain.port.ReminderRepository
import app.hopcrumb.core.domain.port.SettingsRepository

/** What the system reported about a delivered reminder. "Later" is [SnoozeReminder]. */
enum class ReminderEvent {
    /** The notification was posted (alarm receiver / delivery). */
    FIRED,
    /** **Start** or a tap on the notification. */
    STARTED,
    /** Swiped away (delete intent). */
    DISMISSED,
}

/**
 * The reminder state machine's system-driven edges (05 §4.2): `SCHEDULED/SNOOZED → FIRED`, `FIRED → ACTED` on Start,
 * `FIRED → ENDED` when dismissed. A fired daily check-in counts as ignored until the user acts on it; acting resets
 * the count (AC-F9-7). Invalid edges are ignored. Returns the reminder after the event.
 */
class HandleReminderEvent(
    private val reminders: ReminderRepository,
    private val settings: SettingsRepository,
    private val planner: ReminderPlanner,
) {
    suspend operator fun invoke(id: ReminderId, event: ReminderEvent): Reminder? {
        val reminder = reminders.get(id) ?: return null
        val next = when (event) {
            ReminderEvent.FIRED -> ReminderStatus.FIRED.takeIf {
                reminder.status == ReminderStatus.SCHEDULED || reminder.status == ReminderStatus.SNOOZED
            }
            ReminderEvent.STARTED -> ReminderStatus.ACTED.takeIf {
                reminder.status == ReminderStatus.FIRED || reminder.status == ReminderStatus.SCHEDULED ||
                    reminder.status == ReminderStatus.SNOOZED
            }
            ReminderEvent.DISMISSED -> ReminderStatus.ENDED.takeIf { reminder.status == ReminderStatus.FIRED }
        } ?: return reminder
        reminders.updateStatus(id, next)
        if (reminder.kind == ReminderKind.DAILY_CHECK_IN) {
            when (next) {
                ReminderStatus.FIRED -> settings.update { it.copy(dailyCheckInIgnoredDays = planner.ignoredDaysAfterFire(it)) }
                ReminderStatus.ACTED -> settings.update { it.copy(dailyCheckInIgnoredDays = 0) }
                else -> Unit
            }
        }
        return reminder.copy(status = next)
    }
}
