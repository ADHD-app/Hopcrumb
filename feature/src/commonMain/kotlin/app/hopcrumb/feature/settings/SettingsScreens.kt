package app.hopcrumb.feature.settings

import androidx.compose.runtime.Composable
import app.hopcrumb.core.designsystem.component.PlaceholderScreen
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.screen_about
import app.hopcrumb.core.designsystem.resources.screen_licences
import app.hopcrumb.core.designsystem.resources.screen_settings
import app.hopcrumb.core.designsystem.resources.screen_settings_ai
import app.hopcrumb.core.designsystem.resources.screen_settings_appearance
import app.hopcrumb.core.designsystem.resources.screen_settings_data
import app.hopcrumb.core.designsystem.resources.screen_settings_notifications
import org.jetbrains.compose.resources.stringResource

// S1–S6 and Licences placeholders. `onNext` walks the settings screens in order until each gets real content.

@Composable
fun SettingsHomeScreen(onBack: () -> Unit, onNext: () -> Unit) =
    PlaceholderScreen(stringResource(Res.string.screen_settings), "settings", onBack, onNext)

@Composable
fun SettingsAiScreen(onBack: () -> Unit, onNext: () -> Unit) =
    PlaceholderScreen(stringResource(Res.string.screen_settings_ai), "settings_ai", onBack, onNext)

@Composable
fun SettingsNotificationsScreen(onBack: () -> Unit, onNext: () -> Unit) =
    PlaceholderScreen(stringResource(Res.string.screen_settings_notifications), "settings_notifications", onBack, onNext)

@Composable
fun SettingsAppearanceScreen(onBack: () -> Unit, onNext: () -> Unit) =
    PlaceholderScreen(stringResource(Res.string.screen_settings_appearance), "settings_appearance", onBack, onNext)

@Composable
fun SettingsDataScreen(onBack: () -> Unit, onNext: () -> Unit) =
    PlaceholderScreen(stringResource(Res.string.screen_settings_data), "settings_data", onBack, onNext)

@Composable
fun AboutScreen(onBack: () -> Unit, onNext: () -> Unit) =
    PlaceholderScreen(stringResource(Res.string.screen_about), "about", onBack, onNext)

@Composable
fun LicencesScreen(onBack: () -> Unit) =
    PlaceholderScreen(stringResource(Res.string.screen_licences), "licences", onBack, onNext = null)
