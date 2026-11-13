package com.example.steps.feature.done

import androidx.compose.runtime.Composable
import com.example.steps.core.designsystem.component.PlaceholderScreen
import com.example.steps.core.designsystem.resources.Res
import com.example.steps.core.designsystem.resources.screen_done_moment
import org.jetbrains.compose.resources.stringResource

@Composable
fun DoneMomentScreen(taskId: String, onBack: () -> Unit, onFinish: () -> Unit) {
    PlaceholderScreen(title = stringResource(Res.string.screen_done_moment), tag = "done", onBack = onBack, onNext = onFinish)
}
