package app.hopcrumb.feature.done

import androidx.compose.runtime.Composable
import app.hopcrumb.core.designsystem.component.PlaceholderScreen
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.screen_done_moment
import org.jetbrains.compose.resources.stringResource

@Composable
fun DoneMomentScreen(taskId: String, onBack: () -> Unit, onFinish: () -> Unit) {
    PlaceholderScreen(title = stringResource(Res.string.screen_done_moment), tag = "done", onBack = onBack, onNext = onFinish)
}
