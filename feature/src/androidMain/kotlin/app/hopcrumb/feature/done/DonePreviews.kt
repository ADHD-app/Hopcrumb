package app.hopcrumb.feature.done

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.domain.model.ThemeMode

// Light and dark previews with sample states. Sheets are previewed through their content composable.

@Composable
private fun Themed(dark: Boolean, content: @Composable () -> Unit) =
    HopcrumbTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, reducedMotion = true, content = content)

@Preview(name = "DoneFull · Light", showBackground = true)
@Composable
private fun DoneFullLight() = Themed(dark = false) { DoneMomentScreen(DoneMomentSamples.full, {}) }

@Preview(name = "DoneFull · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun DoneFullDark() = Themed(dark = true) { DoneMomentScreen(DoneMomentSamples.full, {}) }

@Preview(name = "DoneSubtle · Light", showBackground = true)
@Composable
private fun DoneSubtleLight() = Themed(dark = false) { DoneMomentScreen(DoneMomentSamples.subtle, {}) }

@Preview(name = "DoneSubtle · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun DoneSubtleDark() = Themed(dark = true) { DoneMomentScreen(DoneMomentSamples.subtle, {}) }
