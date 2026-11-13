package com.example.steps.feature.braindump

import androidx.compose.runtime.Composable
import com.example.steps.core.designsystem.component.PlaceholderScreen
import com.example.steps.core.designsystem.resources.Res
import com.example.steps.core.designsystem.resources.screen_brain_dump
import org.jetbrains.compose.resources.stringResource

@Composable
fun BrainDumpScreen(onBack: () -> Unit, onSortItOut: () -> Unit) {
    PlaceholderScreen(title = stringResource(Res.string.screen_brain_dump), tag = "dump", onBack = onBack, onNext = onSortItOut)
}
