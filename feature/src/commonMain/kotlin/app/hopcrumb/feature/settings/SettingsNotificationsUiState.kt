package app.hopcrumb.feature.settings

import androidx.compose.runtime.Immutable

/** S3 Notifications (AC-F11-1, AC-F9-6/8, plan §8.1). Times are minutes of the day. */
@Immutable
data class SettingsNotificationsUiState(
    /** False when notifications are off at system level: show the notice with [Open settings]. */
    val notificationsAllowed: Boolean = true,
    val dailyCheckInEnabled: Boolean = false,
    val dailyCheckInMinuteOfDay: Int = 9 * 60,
    val quietStartMinuteOfDay: Int = 21 * 60,
    val quietEndMinuteOfDay: Int = 8 * 60,
    val timerSound: Boolean = true,
    val vibration: Boolean = true,
    val celebrationSound: Boolean = true,
    /** Android only: the OEM battery help line (plan §8.1). */
    val showBatteryHelp: Boolean = true,
    /** The time field being edited, or null. */
    val editingTime: NotificationTimeField? = null,
)

enum class NotificationTimeField { DAILY_CHECK_IN, QUIET_START, QUIET_END }

sealed interface SettingsNotificationsEvent {
    data object Back : SettingsNotificationsEvent
    data class SetDailyCheckIn(val enabled: Boolean) : SettingsNotificationsEvent
    data class EditTime(val field: NotificationTimeField) : SettingsNotificationsEvent
    data class SetTime(val field: NotificationTimeField, val minuteOfDay: Int) : SettingsNotificationsEvent
    data object DismissTimePicker : SettingsNotificationsEvent
    data class SetTimerSound(val enabled: Boolean) : SettingsNotificationsEvent
    data class SetVibration(val enabled: Boolean) : SettingsNotificationsEvent
    data class SetCelebrationSound(val enabled: Boolean) : SettingsNotificationsEvent
    data object OpenSystemNotificationSettings : SettingsNotificationsEvent
    data object OpenBatterySettings : SettingsNotificationsEvent
}
