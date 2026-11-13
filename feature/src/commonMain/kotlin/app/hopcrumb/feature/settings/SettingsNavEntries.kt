package app.hopcrumb.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

// Temporary nav entries for S1–S6 and Licences until the ViewModel agent wires the settings ViewModels; they keep
// the current `:shared` App() compiling. Each holds its sample state locally so the controls respond, maps Back to
// `onBack` and the one navigation event that matches the old placeholder's "Next" to `onNext`.

@Composable
fun SettingsHomeScreen(onBack: () -> Unit, onNext: () -> Unit) {
    SettingsHomeScreen(state = SettingsSamples.home, onEvent = { event ->
        when (event) {
            SettingsHomeEvent.Back -> onBack()
            SettingsHomeEvent.OpenAi -> onNext()
            else -> Unit
        }
    })
}

@Composable
@Suppress("UNUSED_PARAMETER")
fun SettingsAiScreen(onBack: () -> Unit, onNext: () -> Unit) {
    var state by remember { mutableStateOf(SettingsSamples.aiNone) }
    SettingsAiScreen(state = state, onEvent = { event ->
        when (event) {
            SettingsAiEvent.Back -> onBack()
            is SettingsAiEvent.SelectMode -> state = state.copy(preference = event.preference)
            is SettingsAiEvent.SetWifiOnly -> state = state.copy(helper = state.helper.copy(wifiOnly = event.wifiOnly))
            else -> Unit
        }
    })
}

@Composable
@Suppress("UNUSED_PARAMETER")
fun SettingsNotificationsScreen(onBack: () -> Unit, onNext: () -> Unit) {
    var state by remember { mutableStateOf(SettingsSamples.notifications) }
    SettingsNotificationsScreen(state = state, onEvent = { event ->
        state = when (event) {
            SettingsNotificationsEvent.Back -> state.also { onBack() }
            is SettingsNotificationsEvent.SetDailyCheckIn -> state.copy(dailyCheckInEnabled = event.enabled)
            is SettingsNotificationsEvent.EditTime -> state.copy(editingTime = event.field)
            SettingsNotificationsEvent.DismissTimePicker -> state.copy(editingTime = null)
            is SettingsNotificationsEvent.SetTime -> when (event.field) {
                NotificationTimeField.DAILY_CHECK_IN -> state.copy(dailyCheckInMinuteOfDay = event.minuteOfDay)
                NotificationTimeField.QUIET_START -> state.copy(quietStartMinuteOfDay = event.minuteOfDay)
                NotificationTimeField.QUIET_END -> state.copy(quietEndMinuteOfDay = event.minuteOfDay)
            }.copy(editingTime = null)
            is SettingsNotificationsEvent.SetTimerSound -> state.copy(timerSound = event.enabled)
            is SettingsNotificationsEvent.SetVibration -> state.copy(vibration = event.enabled)
            is SettingsNotificationsEvent.SetCelebrationSound -> state.copy(celebrationSound = event.enabled)
            SettingsNotificationsEvent.OpenSystemNotificationSettings, SettingsNotificationsEvent.OpenBatterySettings -> state
        }
    })
}

@Composable
@Suppress("UNUSED_PARAMETER")
fun SettingsAppearanceScreen(onBack: () -> Unit, onNext: () -> Unit) {
    var state by remember { mutableStateOf(SettingsSamples.appearance) }
    SettingsAppearanceScreen(state = state, onEvent = { event ->
        state = when (event) {
            SettingsAppearanceEvent.Back -> state.also { onBack() }
            is SettingsAppearanceEvent.SetTheme -> state.copy(themeMode = event.mode)
            is SettingsAppearanceEvent.SetCelebration -> state.copy(celebration = event.level)
            is SettingsAppearanceEvent.SetShowTimerDigits -> state.copy(showTimerDigits = event.show)
            is SettingsAppearanceEvent.SetAutoStartTimer -> state.copy(autoStartTimer = event.enabled)
            is SettingsAppearanceEvent.SetKeepScreenOn -> state.copy(keepScreenOn = event.enabled)
            is SettingsAppearanceEvent.SetDefaultDetail -> state.copy(defaultDetail = event.level)
            is SettingsAppearanceEvent.OpenLocked -> state
        }
    })
}

@Composable
@Suppress("UNUSED_PARAMETER")
fun SettingsDataScreen(onBack: () -> Unit, onNext: () -> Unit) {
    var state by remember { mutableStateOf(SettingsSamples.data) }
    SettingsDataScreen(state = state, onEvent = { event ->
        state = when (event) {
            SettingsDataEvent.Back -> state.also { onBack() }
            SettingsDataEvent.DeleteAll -> state.copy(deleteStep = DeleteAllStep.CONFIRM_FIRST)
            SettingsDataEvent.ConfirmDeleteFirst -> state.copy(deleteStep = DeleteAllStep.CONFIRM_SECOND)
            SettingsDataEvent.ConfirmDeleteSecond, SettingsDataEvent.CancelDelete -> state.copy(deleteStep = DeleteAllStep.NONE)
            SettingsDataEvent.CopySummary -> state.copy(summaryCopied = true)
            SettingsDataEvent.ExportJson, SettingsDataEvent.ExportMarkdown -> state
        }
    })
}

@Composable
fun AboutScreen(onBack: () -> Unit, onNext: () -> Unit) {
    AboutScreen(state = SettingsSamples.about, onEvent = { event ->
        when (event) {
            AboutEvent.Back -> onBack()
            AboutEvent.OpenLicences -> onNext()
            else -> Unit
        }
    })
}

@Composable
fun LicencesScreen(onBack: () -> Unit) {
    var state by remember { mutableStateOf(SettingsSamples.licences) }
    LicencesScreen(state = state, onEvent = { event ->
        when (event) {
            LicencesEvent.Back -> onBack()
            is LicencesEvent.ToggleEntry -> state = state.copy(
                expandedIds = if (event.id in state.expandedIds) state.expandedIds - event.id else state.expandedIds + event.id,
            )
        }
    })
}
