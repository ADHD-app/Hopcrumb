package app.hopcrumb.feature.review

import androidx.compose.runtime.Composable
import app.hopcrumb.core.designsystem.component.PlaceholderScreen
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.screen_review_tasks
import org.jetbrains.compose.resources.stringResource

@Composable
fun ReviewTasksScreen(onBack: () -> Unit, onSaved: () -> Unit) {
    PlaceholderScreen(title = stringResource(Res.string.screen_review_tasks), tag = "review", onBack = onBack, onNext = onSaved)
}
