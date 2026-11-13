package com.example.steps.feature.task

import androidx.compose.runtime.Composable
import com.example.steps.core.designsystem.component.PlaceholderScreen
import com.example.steps.core.designsystem.resources.Res
import com.example.steps.core.designsystem.resources.screen_task_detail
import org.jetbrains.compose.resources.stringResource

@Composable
fun TaskDetailScreen(taskId: String, onBack: () -> Unit, onStart: () -> Unit) {
    PlaceholderScreen(title = stringResource(Res.string.screen_task_detail), tag = "task", onBack = onBack, onNext = onStart)
}
