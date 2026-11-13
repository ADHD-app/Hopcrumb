package app.hopcrumb.feature.reminder

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.component.CardDivider
import app.hopcrumb.core.designsystem.component.CrumbDot
import app.hopcrumb.core.designsystem.component.HopcrumbBottomSheet
import app.hopcrumb.core.designsystem.component.HopcrumbCard
import app.hopcrumb.core.designsystem.component.SelectableChip
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Motion
import app.hopcrumb.core.designsystem.theme.Palette
import app.hopcrumb.core.designsystem.theme.motionTween
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.hopcrumb.core.designsystem.component.LabeledIconButton
import app.hopcrumb.core.designsystem.component.NavigationRow
import app.hopcrumb.core.designsystem.component.NoticeCard
import app.hopcrumb.core.designsystem.component.Paragraph
import app.hopcrumb.core.designsystem.component.PrimaryButton
import app.hopcrumb.core.designsystem.component.SheetContent
import app.hopcrumb.core.designsystem.component.TertiaryButton
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.resources.*
import app.hopcrumb.core.designsystem.theme.Sizes
import app.hopcrumb.core.designsystem.theme.Spacing
import org.jetbrains.compose.resources.stringResource

/**
 * R1 reminder sheet (F9), hosted by H1 and T1: brand sheet, quick picks in a card with tinted clock circles, the current
 * reminder as a butter strip, and a time picker with Today/Tomorrow pills and big Fredoka digits.
 * Test tags: `reminder_sheet` (root), `reminder_sheet_close_button`, `reminder_option_in_one_hour`,
 * `reminder_option_this_evening`, `reminder_option_tomorrow_morning`, `reminder_option_pick_time`,
 * `reminder_current`, `reminder_remove_button`, `reminder_permission_line`, `reminder_notifications_off`,
 * `reminder_notifications_off_action`, `reminder_schedule_error`, `reminder_picker_today`, `reminder_picker_tomorrow`,
 * `reminder_picker_hour_down`, `reminder_picker_hour_up`, `reminder_picker_minute_down`, `reminder_picker_minute_up`,
 * `reminder_picker_time`, `reminder_picker_set_button`, `reminder_picker_cancel_button`.
 */
@Composable
fun ReminderSheet(state: ReminderUiState, onEvent: (ReminderEvent) -> Unit, modifier: Modifier = Modifier) {
    HopcrumbBottomSheet(onDismissRequest = { onEvent(ReminderEvent.Dismiss) }) {
        ReminderSheetContent(state, onEvent, modifier)
    }
}

/** Content of R1; renders on its own in tests and previews. */
@Composable
fun ReminderSheetContent(state: ReminderUiState, onEvent: (ReminderEvent) -> Unit, modifier: Modifier = Modifier) {
    val ext = HopcrumbTheme.extendedColors
    SheetContent(
        tag = "reminder_sheet",
        title = stringResource(Res.string.reminder_title),
        onClose = { onEvent(ReminderEvent.Dismiss) },
        modifier = modifier,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            CrumbDot()
            Paragraph(stringResource(Res.string.reminder_for_task, state.taskTitle), muted = true)
        }

        if (state.current != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(ext.crumb.copy(alpha = if (ext.isDark) 0.2f else 0.3f))
                    .testTag("reminder_current")
                    .padding(start = Spacing.lg, end = Spacing.xs, top = Spacing.xs, bottom = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                Icon(HopcrumbIcons.Bell, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                Text(
                    text = stringResource(Res.string.reminder_current, reminderTimeText(state.current)),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                TertiaryButton(
                    text = stringResource(Res.string.action_remove),
                    onClick = { onEvent(ReminderEvent.Remove) },
                    modifier = Modifier.testTag("reminder_remove_button"),
                )
            }
        }

        val reducedMotion = HopcrumbTheme.reducedMotion
        AnimatedContent(
            targetState = state.picker,
            contentKey = { it != null },
            transitionSpec = {
                if (reducedMotion) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    fadeIn(tween(Motion.MEDIUM)) togetherWith fadeOut(tween(Motion.SHORT))
                }
            },
            label = "reminderPicker",
        ) { picker ->
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                if (picker != null) TimePicker(picker, onEvent) else ReminderChoices(onEvent)
            }
        }

        if (state.showPermissionExplanation) {
            Paragraph(
                stringResource(Res.string.reminder_permission_explanation),
                muted = true,
                modifier = Modifier.testTag("reminder_permission_line"),
            )
        }
        if (state.notificationsOff) {
            NoticeCard(
                text = stringResource(Res.string.reminder_notifications_off),
                tag = "reminder_notifications_off",
                actionLabel = stringResource(Res.string.reminder_turn_on),
                onAction = { onEvent(ReminderEvent.TurnOnNotifications) },
            )
        }
        if (state.scheduleError) {
            NoticeCard(text = stringResource(Res.string.reminder_schedule_error), tag = "reminder_schedule_error")
        }
    }
}

@Composable
private fun ReminderChoices(onEvent: (ReminderEvent) -> Unit) {
    val evening = stringResource(Res.string.reminder_this_evening_time)
    val morning = stringResource(Res.string.reminder_tomorrow_morning_time)
    HopcrumbCard(contentPadding = PaddingValues(vertical = Spacing.xs), verticalArrangement = Arrangement.Top) {
        listOf(
            Triple(ReminderChoice.IN_ONE_HOUR, stringResource(Res.string.reminder_in_one_hour), null),
            Triple(ReminderChoice.THIS_EVENING, stringResource(Res.string.reminder_this_evening), evening),
            Triple(ReminderChoice.TOMORROW_MORNING, stringResource(Res.string.reminder_tomorrow_morning), morning),
            Triple(ReminderChoice.PICK_TIME, stringResource(Res.string.reminder_pick_time), null),
        ).forEachIndexed { i, (choice, label, time) ->
            if (i > 0) CardDivider(startIndent = Spacing.screenGutter + 40.dp + Spacing.lg)
            NavigationRow(
                title = label,
                subtitle = time,
                icon = if (choice == ReminderChoice.PICK_TIME) HopcrumbIcons.Edit else HopcrumbIcons.Schedule,
                iconContainer = when (choice) {
                    ReminderChoice.IN_ONE_HOUR -> Palette.Butter
                    ReminderChoice.THIS_EVENING -> Palette.Peach
                    ReminderChoice.TOMORROW_MORNING -> Palette.Sage
                    ReminderChoice.PICK_TIME -> Palette.PeachSoft
                },
                onClick = { onEvent(ReminderEvent.Choose(choice)) },
                showChevron = choice == ReminderChoice.PICK_TIME,
                modifier = Modifier.testTag("reminder_option_${choice.name.lowercase()}"),
            )
        }
    }
}

@Composable
private fun TimePicker(picker: ReminderTimePicker, onEvent: (ReminderEvent) -> Unit) {
    Text(
        text = stringResource(Res.string.reminder_picker_title),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.semantics { heading() },
    )
    Row(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        SelectableChip(
            text = stringResource(Res.string.reminder_picker_today),
            selected = !picker.tomorrow,
            onClick = { onEvent(ReminderEvent.PickerDayChanged(tomorrow = false)) },
            modifier = Modifier.weight(1f).testTag("reminder_picker_today"),
        )
        SelectableChip(
            text = stringResource(Res.string.reminder_picker_tomorrow),
            selected = picker.tomorrow,
            onClick = { onEvent(ReminderEvent.PickerDayChanged(tomorrow = true)) },
            modifier = Modifier.weight(1f).testTag("reminder_picker_tomorrow"),
        )
    }
    HopcrumbCard(contentPadding = PaddingValues(Spacing.sm)) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = Sizes.minTouch),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                LabeledIconButton(
                    icon = HopcrumbIcons.ExpandLess,
                    contentDescription = stringResource(Res.string.reminder_picker_hour_up),
                    onClick = { onEvent(ReminderEvent.PickerHourChanged((picker.hour + 1) % 24)) },
                    modifier = Modifier.testTag("reminder_picker_hour_up"),
                )
                LabeledIconButton(
                    icon = HopcrumbIcons.ExpandMore,
                    contentDescription = stringResource(Res.string.reminder_picker_hour_down),
                    onClick = { onEvent(ReminderEvent.PickerHourChanged((picker.hour + 23) % 24)) },
                    modifier = Modifier.testTag("reminder_picker_hour_down"),
                )
            }
            Text(
                text = clock(picker.hour, picker.minute),
                style = HopcrumbTheme.timerDigits,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = Spacing.lg).testTag("reminder_picker_time"),
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                LabeledIconButton(
                    icon = HopcrumbIcons.ExpandLess,
                    contentDescription = stringResource(Res.string.reminder_picker_minute_up),
                    onClick = { onEvent(ReminderEvent.PickerMinuteChanged((picker.minute + 15) % 60)) },
                    modifier = Modifier.testTag("reminder_picker_minute_up"),
                )
                LabeledIconButton(
                    icon = HopcrumbIcons.ExpandMore,
                    contentDescription = stringResource(Res.string.reminder_picker_minute_down),
                    onClick = { onEvent(ReminderEvent.PickerMinuteChanged((picker.minute + 45) % 60)) },
                    modifier = Modifier.testTag("reminder_picker_minute_down"),
                )
            }
        }
    }
    PrimaryButton(
        text = stringResource(Res.string.reminder_picker_set),
        onClick = { onEvent(ReminderEvent.ConfirmPickedTime) },
        icon = HopcrumbIcons.Bell,
        modifier = Modifier.testTag("reminder_picker_set_button"),
    )
    TertiaryButton(
        text = stringResource(Res.string.action_back),
        onClick = { onEvent(ReminderEvent.CancelPicker) },
        modifier = Modifier.fillMaxWidth().testTag("reminder_picker_cancel_button"),
    )
}

/** "today at 18:00" / "tomorrow at 09:00" / "in 3 days at 09:00". */
@Composable
internal fun reminderTimeText(time: ReminderTime): String {
    val clock = clock(time.hour, time.minute)
    return when (time.dayOffset) {
        0 -> stringResource(Res.string.reminder_today_at, clock)
        1 -> stringResource(Res.string.reminder_tomorrow_at, clock)
        else -> stringResource(Res.string.reminder_in_days_at, time.dayOffset.toString(), clock)
    }
}

/** 24-hour "HH:mm". */
internal fun clock(hour: Int, minute: Int): String =
    "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
