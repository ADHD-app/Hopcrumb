package com.example.steps.feature.focus

import androidx.compose.runtime.Composable
import com.example.steps.core.designsystem.component.PlaceholderScreen
import com.example.steps.core.designsystem.resources.Res
import com.example.steps.core.designsystem.resources.screen_focus
import org.jetbrains.compose.resources.stringResource

@Composable
fun FocusScreen(taskId: String, onBack: () -> Unit, onTaskDone: () -> Unit) {
    PlaceholderScreen(title = stringResource(Res.string.screen_focus), tag = "focus", onBack = onBack, onNext = onTaskDone)
}
