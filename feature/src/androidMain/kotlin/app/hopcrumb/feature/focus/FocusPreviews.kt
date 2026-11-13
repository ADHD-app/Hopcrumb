package app.hopcrumb.feature.focus

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.domain.model.ThemeMode

// Light and dark previews with sample states. Sheets are previewed through their content composable.

@Composable
private fun Themed(dark: Boolean, content: @Composable () -> Unit) =
    HopcrumbTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, reducedMotion = true, content = content)

@Preview(name = "FocusRunning · Light", showBackground = true)
@Composable
private fun FocusRunningLight() = Themed(dark = false) { FocusScreen(FocusSamples.running, {}) }

@Preview(name = "FocusRunning · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun FocusRunningDark() = Themed(dark = true) { FocusScreen(FocusSamples.running, {}) }

@Preview(name = "FocusPaused · Light", showBackground = true)
@Composable
private fun FocusPausedLight() = Themed(dark = false) { FocusScreen(FocusSamples.paused, {}) }

@Preview(name = "FocusPaused · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun FocusPausedDark() = Themed(dark = true) { FocusScreen(FocusSamples.paused, {}) }

@Preview(name = "FocusOvertime · Light", showBackground = true)
@Composable
private fun FocusOvertimeLight() = Themed(dark = false) { FocusScreen(FocusSamples.overtime, {}) }

@Preview(name = "FocusOvertime · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun FocusOvertimeDark() = Themed(dark = true) { FocusScreen(FocusSamples.overtime, {}) }

@Preview(name = "FocusTwoMinutesOver · Light", showBackground = true)
@Composable
private fun FocusTwoMinutesOverLight() = Themed(dark = false) { FocusScreen(FocusSamples.twoMinutesOver, {}) }

@Preview(name = "FocusTwoMinutesOver · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun FocusTwoMinutesOverDark() = Themed(dark = true) { FocusScreen(FocusSamples.twoMinutesOver, {}) }

@Preview(name = "FocusOnlySkipped · Light", showBackground = true)
@Composable
private fun FocusOnlySkippedLight() = Themed(dark = false) { FocusScreen(FocusSamples.onlySkipped, {}) }

@Preview(name = "FocusOnlySkipped · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun FocusOnlySkippedDark() = Themed(dark = true) { FocusScreen(FocusSamples.onlySkipped, {}) }

@Preview(name = "StuckSheet · Light", showBackground = true)
@Composable
private fun StuckSheetLight() = Themed(dark = false) { StuckSheetContent(StuckSheetUiState(cannedNudgeIndex = 3), {}) }

@Preview(name = "StuckSheet · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun StuckSheetDark() = Themed(dark = true) { StuckSheetContent(StuckSheetUiState(cannedNudgeIndex = 3), {}) }
