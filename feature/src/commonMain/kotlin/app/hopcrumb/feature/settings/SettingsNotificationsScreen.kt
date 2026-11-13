package app.hopcrumb.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.a11y.exposeTestTagsInWindow
import app.hopcrumb.core.designsystem.component.HopcrumbTopBar
import app.hopcrumb.core.designsystem.brand.enterStagger
import app.hopcrumb.core.designsystem.component.CardDivider
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.component.NavigationRow
import app.hopcrumb.core.designsystem.component.NoticeCard
import app.hopcrumb.core.designsystem.component.ScreenScaffold
import app.hopcrumb.core.designsystem.component.SectionHeader
import app.hopcrumb.core.designsystem.component.SwitchRow
import app.hopcrumb.core.designsystem.resources.*
import app.hopcrumb.core.designsystem.theme.Spacing
import org.jetbrains.compose.resources.stringResource

/** S3 Notifications: daily check-in and time, quiet hours, timer sound, vibration (AC-F11-1). */
@Composable
fun SettingsNotificationsScreen(
    state: SettingsNotificationsUiState,
    onEvent: (SettingsNotificationsEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    ScreenScaffold(
        tag = "settings_notifications_screen",
        modifier = modifier,
        topBar = {
            HopcrumbTopBar(
                title = stringResource(Res.string.screen_settings_notifications),
                onBack = { onEvent(SettingsNotificationsEvent.Back) },
                tagPrefix = "settings_notifications",
            )
        },
    ) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            if (!state.notificationsAllowed) {
                NoticeCard(
                    text = stringResource(Res.string.settings_notif_off),
                    tag = "settings_notifications_off_notice",
                    actionLabel = stringResource(Res.string.settings_notif_open_settings),
                    onAction = { onEvent(SettingsNotificationsEvent.OpenSystemNotificationSettings) },
                    modifier = Modifier.padding(horizontal = Spacing.screenGutter, vertical = Spacing.sm),
                )
            }
            SettingsCard(modifier = Modifier.padding(top = Spacing.sm).enterStagger(0)) {
                SwitchRow(
                    title = stringResource(Res.string.settings_notif_checkin),
                    subtitle = stringResource(Res.string.settings_notif_checkin_sub),
                    checked = state.dailyCheckInEnabled,
                    onCheckedChange = { onEvent(SettingsNotificationsEvent.SetDailyCheckIn(it)) },
                    modifier = Modifier.testTag("settings_checkin_switch"),
                )
                if (state.dailyCheckInEnabled) {
                    CardDivider()
                    NavigationRow(
                        title = stringResource(Res.string.settings_notif_checkin_time),
                        subtitle = formatMinuteOfDay(state.dailyCheckInMinuteOfDay),
                        icon = HopcrumbIcons.Schedule,
                        iconContainer = SettingsTints.peach,
                        onClick = { onEvent(SettingsNotificationsEvent.EditTime(NotificationTimeField.DAILY_CHECK_IN)) },
                        showChevron = false,
                        modifier = Modifier.testTag("settings_checkin_time_row"),
                    )
                }
            }
            SectionHeader(stringResource(Res.string.settings_notif_quiet_title), modifier = Modifier.padding(top = Spacing.sm))
            SettingsCard(modifier = Modifier.enterStagger(1)) {
                Text(
                    stringResource(Res.string.settings_notif_quiet_sub),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Spacing.screenGutter, vertical = Spacing.xs),
                )
                NavigationRow(
                    title = stringResource(Res.string.settings_notif_quiet_start),
                    subtitle = formatMinuteOfDay(state.quietStartMinuteOfDay),
                    icon = HopcrumbIcons.Schedule,
                    iconContainer = SettingsTints.mist,
                    onClick = { onEvent(SettingsNotificationsEvent.EditTime(NotificationTimeField.QUIET_START)) },
                    showChevron = false,
                    modifier = Modifier.testTag("settings_quiet_start_row"),
                )
                CardDivider(startIndent = RowTextIndent)
                NavigationRow(
                    title = stringResource(Res.string.settings_notif_quiet_end),
                    subtitle = formatMinuteOfDay(state.quietEndMinuteOfDay),
                    icon = HopcrumbIcons.Schedule,
                    iconContainer = SettingsTints.butter,
                    onClick = { onEvent(SettingsNotificationsEvent.EditTime(NotificationTimeField.QUIET_END)) },
                    showChevron = false,
                    modifier = Modifier.testTag("settings_quiet_end_row"),
                )
            }
            SectionHeader(stringResource(Res.string.settings_notif_sounds_title), modifier = Modifier.padding(top = Spacing.sm))
            SettingsCard(modifier = Modifier.enterStagger(2)) {
                SwitchRow(
                    title = stringResource(Res.string.settings_notif_timer_sound),
                    subtitle = stringResource(Res.string.settings_notif_timer_sound_sub),
                    checked = state.timerSound,
                    onCheckedChange = { onEvent(SettingsNotificationsEvent.SetTimerSound(it)) },
                    modifier = Modifier.testTag("settings_timer_sound_switch"),
                )
                CardDivider()
                SwitchRow(
                    title = stringResource(Res.string.settings_notif_vibration),
                    checked = state.vibration,
                    onCheckedChange = { onEvent(SettingsNotificationsEvent.SetVibration(it)) },
                    modifier = Modifier.testTag("settings_vibration_switch"),
                )
                CardDivider()
                SwitchRow(
                    title = stringResource(Res.string.settings_notif_celebration_sound),
                    checked = state.celebrationSound,
                    onCheckedChange = { onEvent(SettingsNotificationsEvent.SetCelebrationSound(it)) },
                    modifier = Modifier.testTag("settings_celebration_sound_switch"),
                )
            }
            if (state.showBatteryHelp) {
                NoticeCard(
                    text = stringResource(Res.string.settings_notif_battery),
                    tag = "settings_battery_notice",
                    actionLabel = stringResource(Res.string.settings_notif_open_settings),
                    onAction = { onEvent(SettingsNotificationsEvent.OpenBatterySettings) },
                    modifier = Modifier.padding(horizontal = Spacing.screenGutter, vertical = Spacing.sm),
                )
            }
        }
    }
    state.editingTime?.let { field ->
        val minute = when (field) {
            NotificationTimeField.DAILY_CHECK_IN -> state.dailyCheckInMinuteOfDay
            NotificationTimeField.QUIET_START -> state.quietStartMinuteOfDay
            NotificationTimeField.QUIET_END -> state.quietEndMinuteOfDay
        }
        TimeDialog(
            initialMinuteOfDay = minute,
            onSet = { onEvent(SettingsNotificationsEvent.SetTime(field, it)) },
            onDismiss = { onEvent(SettingsNotificationsEvent.DismissTimePicker) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(initialMinuteOfDay: Int, onSet: (Int) -> Unit, onDismiss: () -> Unit) {
    val pickerState = rememberTimePickerState(
        initialHour = initialMinuteOfDay / 60,
        initialMinute = initialMinuteOfDay % 60,
        is24Hour = true,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.exposeTestTagsInWindow(),
        title = { Text(stringResource(Res.string.settings_time_pick_title)) },
        text = { TimeInput(state = pickerState, modifier = Modifier.testTag("settings_time_input")) },
        confirmButton = {
            TextButton(
                onClick = { onSet(pickerState.hour * 60 + pickerState.minute) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("settings_time_set_button"),
            ) { Text(stringResource(Res.string.settings_time_set)) }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp).testTag("settings_time_cancel_button"),
            ) { Text(stringResource(Res.string.action_cancel)) }
        },
    )
}
