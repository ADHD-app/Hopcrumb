package app.hopcrumb.feature.debug

import androidx.compose.runtime.Composable
import app.hopcrumb.core.designsystem.component.PlaceholderScreen
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.screen_eval_runner
import org.jetbrains.compose.resources.stringResource

@Composable
fun EvalRunnerScreen(onBack: () -> Unit) {
    PlaceholderScreen(title = stringResource(Res.string.screen_eval_runner), tag = "eval", onBack = onBack, onNext = null)
}
