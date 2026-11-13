package com.example.steps.feature.debug

import androidx.compose.runtime.Composable
import com.example.steps.core.designsystem.component.PlaceholderScreen
import com.example.steps.core.designsystem.resources.Res
import com.example.steps.core.designsystem.resources.screen_eval_runner
import org.jetbrains.compose.resources.stringResource

@Composable
fun EvalRunnerScreen(onBack: () -> Unit) {
    PlaceholderScreen(title = stringResource(Res.string.screen_eval_runner), tag = "eval", onBack = onBack, onNext = null)
}
