package com.example.steps.feature.onboarding

import androidx.compose.runtime.Composable
import com.example.steps.core.designsystem.component.PlaceholderScreen
import com.example.steps.core.designsystem.resources.Res
import com.example.steps.core.designsystem.resources.screen_welcome
import org.jetbrains.compose.resources.stringResource

@Composable
fun WelcomeScreen(onStart: () -> Unit) {
    PlaceholderScreen(title = stringResource(Res.string.screen_welcome), tag = "welcome", onBack = null, onNext = onStart)
}
