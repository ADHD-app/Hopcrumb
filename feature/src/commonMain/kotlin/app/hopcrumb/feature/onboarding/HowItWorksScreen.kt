package app.hopcrumb.feature.onboarding

import androidx.compose.runtime.Composable
import app.hopcrumb.core.designsystem.component.PlaceholderScreen
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.screen_how_it_works
import org.jetbrains.compose.resources.stringResource

@Composable
fun HowItWorksScreen(onBack: () -> Unit, onContinue: () -> Unit) {
    PlaceholderScreen(title = stringResource(Res.string.screen_how_it_works), tag = "how_it_works", onBack = onBack, onNext = onContinue)
}
