package app.hopcrumb.feature.reminder

import app.hopcrumb.core.domain.model.TaskId

internal object ReminderSamples {
    private val id = TaskId("t1")
    val none = ReminderUiState(taskId = id, taskTitle = "Clean my room", showPermissionExplanation = true)
    val set = ReminderUiState(taskId = id, taskTitle = "Clean my room", current = ReminderTime(dayOffset = 1, hour = 9, minute = 0))
    val notificationsOff = set.copy(notificationsOff = true)
    val scheduleError = none.copy(showPermissionExplanation = false, scheduleError = true)
    val picking = none.copy(showPermissionExplanation = false, picker = ReminderTimePicker(tomorrow = false, hour = 17, minute = 30))
}
