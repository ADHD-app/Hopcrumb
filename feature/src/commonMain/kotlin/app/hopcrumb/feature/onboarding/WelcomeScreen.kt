package app.hopcrumb.feature.onboarding

import androidx.compose.runtime.Composable
import app.hopcrumb.core.designsystem.component.PlaceholderScreen
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.screen_welcome
import org.jetbrains.compose.resources.stringResource

@Composable
fun WelcomeScreen(onStart: () -> Unit) {
    PlaceholderScreen(title = stringResource(Res.string.screen_welcome), tag = "welcome", onBack = null, onNext = onStart)
}
