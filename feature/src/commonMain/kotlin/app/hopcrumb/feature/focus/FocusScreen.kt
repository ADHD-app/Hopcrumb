package app.hopcrumb.feature.focus

import androidx.compose.runtime.Composable
import app.hopcrumb.core.designsystem.component.PlaceholderScreen
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.screen_focus
import org.jetbrains.compose.resources.stringResource

@Composable
fun FocusScreen(taskId: String, onBack: () -> Unit, onTaskDone: () -> Unit) {
    PlaceholderScreen(title = stringResource(Res.string.screen_focus), tag = "focus", onBack = onBack, onNext = onTaskDone)
}
