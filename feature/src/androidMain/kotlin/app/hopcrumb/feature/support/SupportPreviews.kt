package app.hopcrumb.feature.support

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.domain.model.ThemeMode

// Light and dark previews with sample states. Sheets are previewed through their content composable.

@Composable
private fun Themed(dark: Boolean, content: @Composable () -> Unit) =
    HopcrumbTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, reducedMotion = true, content = content)

@Preview(name = "SupportUs · Light", showBackground = true)
@Composable
private fun SupportUsLight() = Themed(dark = false) { SupportSheetContent(SupportSamples.us, {}) }

@Preview(name = "SupportUs · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun SupportUsDark() = Themed(dark = true) { SupportSheetContent(SupportSamples.us, {}) }

@Preview(name = "SupportUk · Light", showBackground = true)
@Composable
private fun SupportUkLight() = Themed(dark = false) { SupportSheetContent(SupportSamples.uk, {}) }

@Preview(name = "SupportUk · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun SupportUkDark() = Themed(dark = true) { SupportSheetContent(SupportSamples.uk, {}) }

@Preview(name = "SupportOther · Light", showBackground = true)
@Composable
private fun SupportOtherLight() = Themed(dark = false) { SupportSheetContent(SupportSamples.other, {}) }

@Preview(name = "SupportOther · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun SupportOtherDark() = Themed(dark = true) { SupportSheetContent(SupportSamples.other, {}) }

@Preview(name = "SupportNothingLeft · Light", showBackground = true)
@Composable
private fun SupportNothingLeftLight() = Themed(dark = false) { SupportSheetContent(SupportSamples.usNothingLeft, {}) }

@Preview(name = "SupportNothingLeft · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun SupportNothingLeftDark() = Themed(dark = true) { SupportSheetContent(SupportSamples.usNothingLeft, {}) }
