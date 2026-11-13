package app.hopcrumb.feature.braindump

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.domain.model.ThemeMode

// Light and dark previews with sample states. Sheets are previewed through their content composable.

@Composable
private fun Themed(dark: Boolean, content: @Composable () -> Unit) =
    HopcrumbTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, reducedMotion = true, content = content)

@Preview(name = "DumpEmpty · Light", showBackground = true)
@Composable
private fun DumpEmptyLight() = Themed(dark = false) { BrainDumpScreen(BrainDumpSamples.empty, {}, focusOnOpen = false) }

@Preview(name = "DumpEmpty · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun DumpEmptyDark() = Themed(dark = true) { BrainDumpScreen(BrainDumpSamples.empty, {}, focusOnOpen = false) }

@Preview(name = "DumpTyping · Light", showBackground = true)
@Composable
private fun DumpTypingLight() = Themed(dark = false) { BrainDumpScreen(BrainDumpSamples.typing, {}, focusOnOpen = false) }

@Preview(name = "DumpTyping · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun DumpTypingDark() = Themed(dark = true) { BrainDumpScreen(BrainDumpSamples.typing, {}, focusOnOpen = false) }

@Preview(name = "DumpAtLimit · Light", showBackground = true)
@Composable
private fun DumpAtLimitLight() = Themed(dark = false) { BrainDumpScreen(BrainDumpSamples.atLimit, {}, focusOnOpen = false) }

@Preview(name = "DumpAtLimit · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun DumpAtLimitDark() = Themed(dark = true) { BrainDumpScreen(BrainDumpSamples.atLimit, {}, focusOnOpen = false) }

@Preview(name = "DumpListening · Light", showBackground = true)
@Composable
private fun DumpListeningLight() = Themed(dark = false) { BrainDumpScreen(BrainDumpSamples.listening, {}, focusOnOpen = false) }

@Preview(name = "DumpListening · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun DumpListeningDark() = Themed(dark = true) { BrainDumpScreen(BrainDumpSamples.listening, {}, focusOnOpen = false) }

@Preview(name = "DumpSorting · Light", showBackground = true)
@Composable
private fun DumpSortingLight() = Themed(dark = false) { BrainDumpScreen(BrainDumpSamples.sorting, {}, focusOnOpen = false) }

@Preview(name = "DumpSorting · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun DumpSortingDark() = Themed(dark = true) { BrainDumpScreen(BrainDumpSamples.sorting, {}, focusOnOpen = false) }
