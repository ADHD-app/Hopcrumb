package app.hopcrumb.feature.reminder

import androidx.compose.runtime.Immutable
import app.hopcrumb.core.domain.model.TaskId

/** The four choices of R1 (AC-F9-1). Presets move out of quiet hours; a hand-picked time is honoured (AC-F9-8). */
enum class ReminderChoice { IN_ONE_HOUR, THIS_EVENING, TOMORROW_MORNING, PICK_TIME }

/**
 * A reminder time in local terms, so the screen formats it without the ViewModel producing copy.
 * @param dayOffset 0 = today, 1 = tomorrow, n = in n days.
 */
@Immutable
data class ReminderTime(val dayOffset: Int, val hour: Int, val minute: Int)

/** The simple "Pick a time…" picker: today or tomorrow, hour and minute (15-minute steps). */
@Immutable
data class ReminderTimePicker(val tomorrow: Boolean = false, val hour: Int = 18, val minute: Int = 0)

/** R1 reminder sheet (F9). One active reminder per task; a new one replaces the old. */
@Immutable
data class ReminderUiState(
    val taskId: TaskId,
    val taskTitle: String,
    /** The active reminder, shown with [Remove]; null when none is set. */
    val current: ReminderTime? = null,
    /** One line of explanation before the first-ever save triggers the permission request (AC-F9-5). */
    val showPermissionExplanation: Boolean = false,
    /** Notifications are off for the app: "Notifications are off for Hopcrumb." [Turn on]. The reminder is still saved. */
    val notificationsOff: Boolean = false,
    /** Scheduling the alarm did not work ("Schedule error" state). */
    val scheduleError: Boolean = false,
    /** Non-null while "Pick a time…" is open. */
    val picker: ReminderTimePicker? = null,
)

sealed interface ReminderEvent {
    /** One of the four choices. [ReminderChoice.PICK_TIME] opens the picker (the ViewModel sets `picker`). */
    data class Choose(val choice: ReminderChoice) : ReminderEvent

    /** Picker: today / tomorrow. */
    data class PickerDayChanged(val tomorrow: Boolean) : ReminderEvent

    /** Picker: hour 0..23 (wraps). */
    data class PickerHourChanged(val hour: Int) : ReminderEvent

    /** Picker: minute 0, 15, 30, 45 (wraps). */
    data class PickerMinuteChanged(val minute: Int) : ReminderEvent

    /** Picker: "Set reminder" with the picked time. */
    data object ConfirmPickedTime : ReminderEvent

    /** Picker: back to the four choices. */
    data object CancelPicker : ReminderEvent

    /** Remove the current reminder. */
    data object Remove : ReminderEvent

    /** "Turn on" in the notifications-off notice (opens the system settings). */
    data object TurnOnNotifications : ReminderEvent

    /** Close button, swipe down or back. */
    data object Dismiss : ReminderEvent
}
