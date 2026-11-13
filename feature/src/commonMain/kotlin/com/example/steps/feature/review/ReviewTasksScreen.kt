package com.example.steps.feature.review

import androidx.compose.runtime.Composable
import com.example.steps.core.designsystem.component.PlaceholderScreen
import com.example.steps.core.designsystem.resources.Res
import com.example.steps.core.designsystem.resources.screen_review_tasks
import org.jetbrains.compose.resources.stringResource

@Composable
fun ReviewTasksScreen(onBack: () -> Unit, onSaved: () -> Unit) {
    PlaceholderScreen(title = stringResource(Res.string.screen_review_tasks), tag = "review", onBack = onBack, onNext = onSaved)
}
