package app.hopcrumb.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.domain.model.ThemeMode

// Light and dark previews with sample states. Sheets are previewed through their content composable.

@Composable
private fun Themed(dark: Boolean, content: @Composable () -> Unit) =
    HopcrumbTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, reducedMotion = true, content = content)

@Preview(name = "Welcome · Light", showBackground = true)
@Composable
private fun WelcomeLight() = Themed(dark = false) { WelcomeScreen(OnboardingSamples.welcome, {}) }

@Preview(name = "Welcome · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun WelcomeDark() = Themed(dark = true) { WelcomeScreen(OnboardingSamples.welcome, {}) }

@Preview(name = "HowItWorksDetecting · Light", showBackground = true)
@Composable
private fun HowItWorksDetectingLight() = Themed(dark = false) { HowItWorksScreen(OnboardingSamples.detecting, {}) }

@Preview(name = "HowItWorksDetecting · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun HowItWorksDetectingDark() = Themed(dark = true) { HowItWorksScreen(OnboardingSamples.detecting, {}) }

@Preview(name = "HowItWorksPlatform · Light", showBackground = true)
@Composable
private fun HowItWorksPlatformLight() = Themed(dark = false) { HowItWorksScreen(OnboardingSamples.platform, {}) }

@Preview(name = "HowItWorksPlatform · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun HowItWorksPlatformDark() = Themed(dark = true) { HowItWorksScreen(OnboardingSamples.platform, {}) }

@Preview(name = "HowItWorksNeedsSetup · Light", showBackground = true)
@Composable
private fun HowItWorksNeedsSetupLight() = Themed(dark = false) { HowItWorksScreen(OnboardingSamples.needsSetup, {}) }

@Preview(name = "HowItWorksNeedsSetup · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun HowItWorksNeedsSetupDark() = Themed(dark = true) { HowItWorksScreen(OnboardingSamples.needsSetup, {}) }

@Preview(name = "HowItWorksLocal · Light", showBackground = true)
@Composable
private fun HowItWorksLocalLight() = Themed(dark = false) { HowItWorksScreen(OnboardingSamples.local, {}) }

@Preview(name = "HowItWorksLocal · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun HowItWorksLocalDark() = Themed(dark = true) { HowItWorksScreen(OnboardingSamples.local, {}) }

@Preview(name = "HowItWorksNone · Light", showBackground = true)
@Composable
private fun HowItWorksNoneLight() = Themed(dark = false) { HowItWorksScreen(OnboardingSamples.none, {}) }

@Preview(name = "HowItWorksNone · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun HowItWorksNoneDark() = Themed(dark = true) { HowItWorksScreen(OnboardingSamples.none, {}) }

@Preview(name = "HowItWorksNoSpace · Light", showBackground = true)
@Composable
private fun HowItWorksNoSpaceLight() = Themed(dark = false) { HowItWorksScreen(OnboardingSamples.noSpace, {}) }

@Preview(name = "HowItWorksNoSpace · Dark", showBackground = true, backgroundColor = 0xFF121413)
@Composable
private fun HowItWorksNoSpaceDark() = Themed(dark = true) { HowItWorksScreen(OnboardingSamples.noSpace, {}) }
