package app.hopcrumb.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.domain.model.ThemeMode

// Light and dark previews with sample states. Sheets are previewed through their content composable.

@Composable
private fun Themed(dark: Boolean, content: @Composable () -> Unit) =
    HopcrumbTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, reducedMotion = true, content = content)

@Preview(name = "HomePopulated · Light", showBackground = true)
@Composable
private fun HomePopulatedLight() = Themed(dark = false) { HomeScreen(HomeSamples.populated, {}) }

@Preview(name = "HomePopulated · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun HomePopulatedDark() = Themed(dark = true) { HomeScreen(HomeSamples.populated, {}) }

@Preview(name = "HomeExpanded · Light", showBackground = true)
@Composable
private fun HomeExpandedLight() = Themed(dark = false) { HomeScreen(HomeSamples.expanded, {}) }

@Preview(name = "HomeExpanded · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun HomeExpandedDark() = Themed(dark = true) { HomeScreen(HomeSamples.expanded, {}) }

@Preview(name = "HomeEmpty · Light", showBackground = true)
@Composable
private fun HomeEmptyLight() = Themed(dark = false) { HomeScreen(HomeSamples.empty, {}) }

@Preview(name = "HomeEmpty · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun HomeEmptyDark() = Themed(dark = true) { HomeScreen(HomeSamples.empty, {}) }

@Preview(name = "HomeAllClear · Light", showBackground = true)
@Composable
private fun HomeAllClearLight() = Themed(dark = false) { HomeScreen(HomeSamples.allClear, {}) }

@Preview(name = "HomeAllClear · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun HomeAllClearDark() = Themed(dark = true) { HomeScreen(HomeSamples.allClear, {}) }

@Preview(name = "HomeError · Light", showBackground = true)
@Composable
private fun HomeErrorLight() = Themed(dark = false) { HomeScreen(HomeSamples.error, {}) }

@Preview(name = "HomeError · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun HomeErrorDark() = Themed(dark = true) { HomeScreen(HomeSamples.error, {}) }

@Preview(name = "HomePlusCard · Light", showBackground = true)
@Composable
private fun HomePlusCardLight() = Themed(dark = false) { HomeScreen(HomeSamples.withPlusCard, {}) }

@Preview(name = "HomePlusCard · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun HomePlusCardDark() = Themed(dark = true) { HomeScreen(HomeSamples.withPlusCard, {}) }
