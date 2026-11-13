package app.hopcrumb.feature.reminder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.DeviceStateRepository
import app.hopcrumb.core.domain.port.LocalTimeCalculator
import app.hopcrumb.core.domain.port.NotificationPermission
import app.hopcrumb.core.domain.port.NotificationScheduler
import app.hopcrumb.core.domain.port.ReminderRepository
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.usecase.CancelReminder
import app.hopcrumb.core.domain.usecase.SetReminder
import app.hopcrumb.core.domain.usecase.SetReminderResult
import app.hopcrumb.feature.common.daysBetween
import app.hopcrumb.platform.ExternalActions
import app.hopcrumb.platform.PermissionRequester
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import app.hopcrumb.core.domain.logic.ReminderChoice as PlannerChoice

/**
 * R1 reminder sheet (F9), hosted by H1 and T1 for one task. One active nudge per task (AC-F9-1). The notification
 * permission is asked the first time a reminder is saved, after one line of explanation; denied keeps the reminder
 * and shows "Notifications are off" [Turn on] (AC-F9-5).
 */
class ReminderViewModel(
    private val taskId: TaskId,
    tasks: TaskRepository,
    reminders: ReminderRepository,
    private val setReminder: SetReminder,
    private val cancelReminder: CancelReminder,
    private val scheduler: NotificationScheduler,
    private val permissions: PermissionRequester,
    private val deviceState: DeviceStateRepository,
    private val externalActions: ExternalActions,
    private val localTime: LocalTimeCalculator,
    private val clock: Clock,
) : ViewModel() {
    private val local = MutableStateFlow(Local())
    private val closeChannel = Channel<Unit>(Channel.CONFLATED)

    /** The sheet asks its host to close. */
    val closeRequests: Flow<Unit> = closeChannel.receiveAsFlow()

    val uiState: StateFlow<ReminderUiState> = combine(
        tasks.observeTask(taskId),
        reminders.observeForTask(taskId),
        scheduler.permission,
        local,
    ) { task, reminder, permission, l ->
        ReminderUiState(
            taskId = taskId,
            taskTitle = task?.title.orEmpty(),
            current = reminder?.let { toTime(it.fireAt) },
            showPermissionExplanation = l.explaining,
            notificationsOff = l.saved && (permission == NotificationPermission.DENIED || l.denied),
            scheduleError = l.scheduleError,
            picker = l.picker,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ReminderUiState(taskId, ""))

    private fun toTime(fireAt: Long): ReminderTime {
        val minute = localTime.minuteOfDay(fireAt)
        return ReminderTime(localTime.daysBetween(clock.nowMs(), fireAt).coerceAtLeast(0), minute / 60, minute % 60)
    }

    fun onEvent(event: ReminderEvent) {
        when (event) {
            is ReminderEvent.Choose -> when (event.choice) {
                ReminderChoice.IN_ONE_HOUR -> save(PlannerChoice.InOneHour)
                ReminderChoice.THIS_EVENING -> save(PlannerChoice.ThisEvening)
                ReminderChoice.TOMORROW_MORNING -> save(PlannerChoice.TomorrowMorning)
                ReminderChoice.PICK_TIME -> {
                    val minute = localTime.minuteOfDay(clock.nowMs())
                    val nextHour = (minute / 60 + 1) % 24
                    local.update { it.copy(picker = ReminderTimePicker(tomorrow = nextHour == 0, hour = nextHour, minute = 0)) }
                }
            }
            is ReminderEvent.PickerDayChanged -> local.update { it.copy(picker = it.picker?.copy(tomorrow = event.tomorrow)) }
            is ReminderEvent.PickerHourChanged -> local.update {
                it.copy(picker = it.picker?.copy(hour = ((event.hour % 24) + 24) % 24))
            }
            is ReminderEvent.PickerMinuteChanged -> local.update {
                it.copy(picker = it.picker?.copy(minute = (((event.minute % 60) + 60) % 60) / 15 * 15))
            }
            ReminderEvent.ConfirmPickedTime -> {
                val picker = local.value.picker ?: return
                val fireAt = localTime.atMinuteOfDay(clock.nowMs(), picker.hour * 60 + picker.minute, if (picker.tomorrow) 1 else 0)
                local.update { it.copy(picker = null) }
                save(PlannerChoice.At(fireAt))
            }
            ReminderEvent.CancelPicker -> local.update { it.copy(picker = null) }
            ReminderEvent.Remove -> viewModelScope.launch { cancelReminder(taskId) }
            ReminderEvent.TurnOnNotifications -> externalActions.openNotificationSettings()
            ReminderEvent.Dismiss -> close()
        }
    }

    private fun save(choice: PlannerChoice) {
        viewModelScope.launch {
            local.update { it.copy(scheduleError = false) }
            when (val result = setReminder(taskId, choice)) {
                is SetReminderResult.Scheduled -> {
                    local.update { it.copy(saved = true) }
                    val asked = deviceState.state.first().notificationsAsked
                    if (result.permission == NotificationPermission.NOT_ASKED && !asked) {
                        local.update { it.copy(explaining = true) }
                        deviceState.update { it.copy(notificationsAsked = true) }
                        val granted = runCatching { permissions.requestNotifications() }.getOrDefault(false)
                        local.update { it.copy(explaining = false, denied = !granted) }
                        if (granted) close()
                    } else if (scheduler.permission.value != NotificationPermission.DENIED) {
                        close()
                    }
                }
                SetReminderResult.CouldNotSchedule -> local.update { it.copy(scheduleError = true) }
                SetReminderResult.NotAllowed -> close()
            }
        }
    }

    private fun close() {
        local.value = Local()
        closeChannel.trySend(Unit)
    }

    private data class Local(
        val explaining: Boolean = false,
        val saved: Boolean = false,
        val denied: Boolean = false,
        val scheduleError: Boolean = false,
        val picker: ReminderTimePicker? = null,
    )
}
