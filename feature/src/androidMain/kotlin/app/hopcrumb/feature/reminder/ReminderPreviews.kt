package app.hopcrumb.feature.reminder

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.domain.model.ThemeMode

// Light and dark previews with sample states. Sheets are previewed through their content composable.

@Composable
private fun Themed(dark: Boolean, content: @Composable () -> Unit) =
    HopcrumbTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, reducedMotion = true, content = content)

@Preview(name = "ReminderNone · Light", showBackground = true)
@Composable
private fun ReminderNoneLight() = Themed(dark = false) { ReminderSheetContent(ReminderSamples.none, {}) }

@Preview(name = "ReminderNone · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun ReminderNoneDark() = Themed(dark = true) { ReminderSheetContent(ReminderSamples.none, {}) }

@Preview(name = "ReminderSet · Light", showBackground = true)
@Composable
private fun ReminderSetLight() = Themed(dark = false) { ReminderSheetContent(ReminderSamples.set, {}) }

@Preview(name = "ReminderSet · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun ReminderSetDark() = Themed(dark = true) { ReminderSheetContent(ReminderSamples.set, {}) }

@Preview(name = "ReminderNotificationsOff · Light", showBackground = true)
@Composable
private fun ReminderNotificationsOffLight() = Themed(dark = false) { ReminderSheetContent(ReminderSamples.notificationsOff, {}) }

@Preview(name = "ReminderNotificationsOff · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun ReminderNotificationsOffDark() = Themed(dark = true) { ReminderSheetContent(ReminderSamples.notificationsOff, {}) }

@Preview(name = "ReminderPicking · Light", showBackground = true)
@Composable
private fun ReminderPickingLight() = Themed(dark = false) { ReminderSheetContent(ReminderSamples.picking, {}) }

@Preview(name = "ReminderPicking · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun ReminderPickingDark() = Themed(dark = true) { ReminderSheetContent(ReminderSamples.picking, {}) }
