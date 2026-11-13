package app.hopcrumb.feature.braindump

import androidx.compose.runtime.Composable
import app.hopcrumb.core.designsystem.component.PlaceholderScreen
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.screen_brain_dump
import org.jetbrains.compose.resources.stringResource

@Composable
fun BrainDumpScreen(onBack: () -> Unit, onSortItOut: () -> Unit) {
    PlaceholderScreen(title = stringResource(Res.string.screen_brain_dump), tag = "dump", onBack = onBack, onNext = onSortItOut)
}
