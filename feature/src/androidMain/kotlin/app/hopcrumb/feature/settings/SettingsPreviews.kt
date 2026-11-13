package app.hopcrumb.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.domain.model.ThemeMode

// Light and dark previews with sample states. Sheets are previewed through their content composable.

@Composable
private fun Themed(dark: Boolean, content: @Composable () -> Unit) =
    HopcrumbTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, reducedMotion = true, content = content)

@Preview(name = "SettingsHome · Light", showBackground = true)
@Composable
private fun SettingsHomeLight() = Themed(dark = false) { SettingsHomeScreen(SettingsSamples.home, {}) }

@Preview(name = "SettingsHome · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun SettingsHomeDark() = Themed(dark = true) { SettingsHomeScreen(SettingsSamples.home, {}) }

@Preview(name = "SettingsAiNone · Light", showBackground = true)
@Composable
private fun SettingsAiNoneLight() = Themed(dark = false) { SettingsAiScreen(SettingsSamples.aiNone, {}) }

@Preview(name = "SettingsAiNone · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun SettingsAiNoneDark() = Themed(dark = true) { SettingsAiScreen(SettingsSamples.aiNone, {}) }

@Preview(name = "SettingsAiDownloading · Light", showBackground = true)
@Composable
private fun SettingsAiDownloadingLight() = Themed(dark = false) { SettingsAiScreen(SettingsSamples.aiDownloading, {}) }

@Preview(name = "SettingsAiDownloading · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun SettingsAiDownloadingDark() = Themed(dark = true) { SettingsAiScreen(SettingsSamples.aiDownloading, {}) }

@Preview(name = "SettingsNotifications · Light", showBackground = true)
@Composable
private fun SettingsNotificationsLight() = Themed(dark = false) { SettingsNotificationsScreen(SettingsSamples.notificationsOff, {}) }

@Preview(name = "SettingsNotifications · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun SettingsNotificationsDark() = Themed(dark = true) { SettingsNotificationsScreen(SettingsSamples.notificationsOff, {}) }

@Preview(name = "SettingsAppearance · Light", showBackground = true)
@Composable
private fun SettingsAppearanceLight() = Themed(dark = false) { SettingsAppearanceScreen(SettingsSamples.appearance, {}) }

@Preview(name = "SettingsAppearance · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun SettingsAppearanceDark() = Themed(dark = true) { SettingsAppearanceScreen(SettingsSamples.appearance, {}) }

@Preview(name = "SettingsData · Light", showBackground = true)
@Composable
private fun SettingsDataLight() = Themed(dark = false) { SettingsDataScreen(SettingsSamples.data, {}) }

@Preview(name = "SettingsData · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun SettingsDataDark() = Themed(dark = true) { SettingsDataScreen(SettingsSamples.data, {}) }

@Preview(name = "About · Light", showBackground = true)
@Composable
private fun AboutLight() = Themed(dark = false) { AboutScreen(SettingsSamples.about, {}) }

@Preview(name = "About · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun AboutDark() = Themed(dark = true) { AboutScreen(SettingsSamples.about, {}) }

@Preview(name = "Licences · Light", showBackground = true)
@Composable
private fun LicencesLight() = Themed(dark = false) { LicencesScreen(SettingsSamples.licencesExpanded, {}) }

@Preview(name = "Licences · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun LicencesDark() = Themed(dark = true) { LicencesScreen(SettingsSamples.licencesExpanded, {}) }
