package app.hopcrumb.feature.review

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.domain.model.ThemeMode

// Light and dark previews with sample states. Sheets are previewed through their content composable.

@Composable
private fun Themed(dark: Boolean, content: @Composable () -> Unit) =
    HopcrumbTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, reducedMotion = true, content = content)

@Preview(name = "ReviewPopulated · Light", showBackground = true)
@Composable
private fun ReviewPopulatedLight() = Themed(dark = false) { ReviewTasksScreen(ReviewSamples.populated, {}) }

@Preview(name = "ReviewPopulated · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun ReviewPopulatedDark() = Themed(dark = true) { ReviewTasksScreen(ReviewSamples.populated, {}) }

@Preview(name = "ReviewStreaming · Light", showBackground = true)
@Composable
private fun ReviewStreamingLight() = Themed(dark = false) { ReviewTasksScreen(ReviewSamples.streaming, {}) }

@Preview(name = "ReviewStreaming · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun ReviewStreamingDark() = Themed(dark = true) { ReviewTasksScreen(ReviewSamples.streaming, {}) }

@Preview(name = "ReviewNothingDetected · Light", showBackground = true)
@Composable
private fun ReviewNothingDetectedLight() = Themed(dark = false) { ReviewTasksScreen(ReviewSamples.nothingDetected, {}) }

@Preview(name = "ReviewNothingDetected · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun ReviewNothingDetectedDark() = Themed(dark = true) { ReviewTasksScreen(ReviewSamples.nothingDetected, {}) }

@Preview(name = "ReviewEmpty · Light", showBackground = true)
@Composable
private fun ReviewEmptyLight() = Themed(dark = false) { ReviewTasksScreen(ReviewSamples.empty, {}) }

@Preview(name = "ReviewEmpty · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun ReviewEmptyDark() = Themed(dark = true) { ReviewTasksScreen(ReviewSamples.empty, {}) }
