package app.hopcrumb.feature.task

import androidx.compose.runtime.Composable
import app.hopcrumb.core.designsystem.component.PlaceholderScreen
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.screen_task_detail
import org.jetbrains.compose.resources.stringResource

@Composable
fun TaskDetailScreen(taskId: String, onBack: () -> Unit, onStart: () -> Unit) {
    PlaceholderScreen(title = stringResource(Res.string.screen_task_detail), tag = "task", onBack = onBack, onNext = onStart)
}
