package app.hopcrumb.feature.routines

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.a11y.exposeTestTagsInWindow
import app.hopcrumb.core.designsystem.component.Paragraph
import app.hopcrumb.core.designsystem.component.PrimaryButton
import app.hopcrumb.core.designsystem.component.SelectableChip
import app.hopcrumb.core.designsystem.component.SheetScaffold
import app.hopcrumb.core.designsystem.component.SwitchRow
import app.hopcrumb.core.designsystem.component.TertiaryButton
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.action_cancel
import app.hopcrumb.core.designsystem.resources.repeat_auto_advance
import app.hopcrumb.core.designsystem.resources.repeat_auto_advance_sub
import app.hopcrumb.core.designsystem.resources.repeat_days
import app.hopcrumb.core.designsystem.resources.repeat_every_n_weeks
import app.hopcrumb.core.designsystem.resources.repeat_every_week
import app.hopcrumb.core.designsystem.resources.repeat_how_often
import app.hopcrumb.core.designsystem.resources.repeat_reminder
import app.hopcrumb.core.designsystem.resources.repeat_reminder_at
import app.hopcrumb.core.designsystem.resources.repeat_reminder_sub
import app.hopcrumb.core.designsystem.resources.repeat_save
import app.hopcrumb.core.designsystem.resources.repeat_saved_note
import app.hopcrumb.core.designsystem.resources.repeat_stop
import app.hopcrumb.core.designsystem.resources.repeat_sub
import app.hopcrumb.core.designsystem.resources.repeat_title
import app.hopcrumb.core.designsystem.resources.routine_every_day
import app.hopcrumb.core.designsystem.resources.routine_weekdays
import app.hopcrumb.core.designsystem.resources.settings_time_pick_title
import app.hopcrumb.core.designsystem.resources.settings_time_set
import app.hopcrumb.core.designsystem.theme.Spacing
import app.hopcrumb.core.domain.model.RecurrenceRule
import org.jetbrains.compose.resources.stringResource

/** The Repeat sheet on T1 (docs/plans/ROUTINES.md R3). [clock] is the reminder time already formatted. */
@Immutable
data class RepeatSheetUiState(
    val days: Int = RecurrenceRule.ALL,
    val everyWeeks: Int = 1,
    val reminderMinute: Int? = null,
    val clock: String? = null,
    val autoAdvance: Boolean = false,
    /** The task already repeats: show "Stop repeating". */
    val existing: Boolean = false,
    val timePickerOpen: Boolean = false,
)

sealed interface RepeatEvent {
    data class ToggleDay(val index: Int) : RepeatEvent
    data class SetDays(val days: Int) : RepeatEvent
    data class SetEveryWeeks(val weeks: Int) : RepeatEvent
    data class SetReminder(val on: Boolean) : RepeatEvent
    data object OpenTimePicker : RepeatEvent
    data class SetTime(val minuteOfDay: Int) : RepeatEvent
    data object DismissTimePicker : RepeatEvent
    data class SetAutoAdvance(val on: Boolean) : RepeatEvent
    data object Save : RepeatEvent
    data object Stop : RepeatEvent
    data object Dismiss : RepeatEvent
}

/** Applies the pure edits of [event] (the ViewModel handles Save, Stop and Dismiss). */
fun RepeatSheetUiState.reduce(event: RepeatEvent, defaultMinute: Int = 7 * 60 + 30): RepeatSheetUiState = when (event) {
    is RepeatEvent.ToggleDay -> {
        val next = days xor (1 shl event.index)
        if (next == 0) this else copy(days = next) // at least one day
    }
    is RepeatEvent.SetDays -> copy(days = event.days)
    is RepeatEvent.SetEveryWeeks -> copy(everyWeeks = event.weeks.coerceIn(1, RecurrenceRule.MAX_WEEKS))
    is RepeatEvent.SetReminder -> if (event.on) copy(reminderMinute = reminderMinute ?: defaultMinute, timePickerOpen = true) else copy(reminderMinute = null)
    RepeatEvent.OpenTimePicker -> copy(timePickerOpen = true)
    is RepeatEvent.SetTime -> copy(reminderMinute = event.minuteOfDay, timePickerOpen = false)
    RepeatEvent.DismissTimePicker -> copy(timePickerOpen = false)
    is RepeatEvent.SetAutoAdvance -> copy(autoAdvance = event.on)
    RepeatEvent.Save, RepeatEvent.Stop, RepeatEvent.Dismiss -> this
}

/**
 * Days (presets plus one chip per day), how often (every 1–4 weeks), an optional reminder time and auto-advance.
 * Tags: `repeat_sheet`, `repeat_preset_<daily|weekdays>`, `repeat_day_<1..7>`, `repeat_weeks_<1..4>`,
 * `repeat_reminder_switch`, `repeat_time_button`, `repeat_auto_advance_switch`, `repeat_save_button`, `repeat_stop_button`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RepeatSheet(state: RepeatSheetUiState, onEvent: (RepeatEvent) -> Unit) {
    SheetScaffold(tag = "repeat_sheet", title = stringResource(Res.string.repeat_title), onDismiss = { onEvent(RepeatEvent.Dismiss) }) {
        Paragraph(stringResource(Res.string.repeat_sub), muted = true)
        Text(stringResource(Res.string.repeat_days), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            SelectableChip(
                text = stringResource(Res.string.routine_every_day),
                selected = state.days == RecurrenceRule.ALL,
                onClick = { onEvent(RepeatEvent.SetDays(RecurrenceRule.ALL)) },
                modifier = Modifier.testTag("repeat_preset_daily"),
            )
            SelectableChip(
                text = stringResource(Res.string.routine_weekdays),
                selected = state.days == RecurrenceRule.WEEKDAYS,
                onClick = { onEvent(RepeatEvent.SetDays(RecurrenceRule.WEEKDAYS)) },
                modifier = Modifier.testTag("repeat_preset_weekdays"),
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            DayNames.forEachIndexed { i, name ->
                SelectableChip(
                    text = stringResource(name),
                    selected = state.days and (1 shl i) != 0,
                    onClick = { onEvent(RepeatEvent.ToggleDay(i)) },
                    role = Role.Checkbox,
                    modifier = Modifier.testTag("repeat_day_${i + 1}"),
                )
            }
        }
        Text(stringResource(Res.string.repeat_how_often), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            (1..RecurrenceRule.MAX_WEEKS).forEach { n ->
                SelectableChip(
                    text = if (n == 1) stringResource(Res.string.repeat_every_week) else stringResource(Res.string.repeat_every_n_weeks, n.toString()),
                    selected = state.everyWeeks == n,
                    onClick = { onEvent(RepeatEvent.SetEveryWeeks(n)) },
                    modifier = Modifier.testTag("repeat_weeks_$n"),
                )
            }
        }
        SwitchRow(
            title = stringResource(Res.string.repeat_reminder),
            subtitle = state.clock?.let { stringResource(Res.string.repeat_reminder_at, it) } ?: stringResource(Res.string.repeat_reminder_sub),
            checked = state.reminderMinute != null,
            onCheckedChange = { onEvent(RepeatEvent.SetReminder(it)) },
            modifier = Modifier.testTag("repeat_reminder_switch"),
        )
        if (state.reminderMinute != null && state.clock != null) {
            TertiaryButton(
                text = state.clock,
                onClick = { onEvent(RepeatEvent.OpenTimePicker) },
                modifier = Modifier.testTag("repeat_time_button"),
            )
        }
        SwitchRow(
            title = stringResource(Res.string.repeat_auto_advance),
            subtitle = stringResource(Res.string.repeat_auto_advance_sub),
            checked = state.autoAdvance,
            onCheckedChange = { onEvent(RepeatEvent.SetAutoAdvance(it)) },
            modifier = Modifier.testTag("repeat_auto_advance_switch"),
        )
        Paragraph(stringResource(Res.string.repeat_saved_note), muted = true)
        PrimaryButton(
            text = stringResource(Res.string.repeat_save),
            onClick = { onEvent(RepeatEvent.Save) },
            modifier = Modifier.testTag("repeat_save_button"),
        )
        if (state.existing) {
            TertiaryButton(
                text = stringResource(Res.string.repeat_stop),
                onClick = { onEvent(RepeatEvent.Stop) },
                modifier = Modifier.fillMaxWidth().testTag("repeat_stop_button"),
            )
        }
    }
    if (state.timePickerOpen) {
        RepeatTimeDialog(
            initialMinuteOfDay = state.reminderMinute ?: (7 * 60 + 30),
            onSet = { onEvent(RepeatEvent.SetTime(it)) },
            onDismiss = { onEvent(RepeatEvent.DismissTimePicker) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RepeatTimeDialog(initialMinuteOfDay: Int, onSet: (Int) -> Unit, onDismiss: () -> Unit) {
    val picker = rememberTimePickerState(initialHour = initialMinuteOfDay / 60, initialMinute = initialMinuteOfDay % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.exposeTestTagsInWindow(),
        title = { Text(stringResource(Res.string.settings_time_pick_title)) },
        text = { TimeInput(state = picker, modifier = Modifier.testTag("repeat_time_input")) },
        confirmButton = {
            TextButton(
                onClick = { onSet(picker.hour * 60 + picker.minute) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("repeat_time_set_button"),
            ) { Text(stringResource(Res.string.settings_time_set)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(Res.string.action_cancel)) }
        },
    )
}
