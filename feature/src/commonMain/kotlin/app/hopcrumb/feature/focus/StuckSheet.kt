package app.hopcrumb.feature.focus

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.hopcrumb.core.designsystem.component.PrimaryButton
import app.hopcrumb.core.designsystem.component.SecondaryButton
import app.hopcrumb.core.designsystem.component.SheetContent
import app.hopcrumb.core.designsystem.component.SheetScaffold
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.canned_nudges
import app.hopcrumb.core.designsystem.resources.stuck_make_smaller
import app.hopcrumb.core.designsystem.resources.stuck_nudge_loading
import app.hopcrumb.core.designsystem.resources.stuck_skip
import app.hopcrumb.core.designsystem.resources.stuck_title
import app.hopcrumb.core.designsystem.resources.stuck_two_minutes
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

/** F2 "I'm stuck" as a modal bottom sheet hosted by Focus (plan §7.3). */
@Composable
fun StuckSheet(state: StuckSheetUiState, onEvent: (StuckSheetEvent) -> Unit, modifier: Modifier = Modifier) {
    SheetScaffold(
        tag = "stuck_sheet",
        title = stringResource(Res.string.stuck_title),
        onDismiss = { onEvent(StuckSheetEvent.Dismiss) },
        modifier = modifier,
    ) {
        StuckSheetBody(state, onEvent)
    }
}

/** Sheet content without the modal window, for tests and previews. Test tags: see [StuckSheet]. */
@Composable
fun StuckSheetContent(state: StuckSheetUiState, onEvent: (StuckSheetEvent) -> Unit, modifier: Modifier = Modifier) {
    SheetContent(
        tag = "stuck_sheet",
        title = stringResource(Res.string.stuck_title),
        onClose = { onEvent(StuckSheetEvent.Dismiss) },
        modifier = modifier,
    ) {
        StuckSheetBody(state, onEvent)
    }
}

@Composable
private fun StuckSheetBody(state: StuckSheetUiState, onEvent: (StuckSheetEvent) -> Unit) {
    val nudges = stringArrayResource(Res.array.canned_nudges)
    val nudge = when {
        state.nudgeLoading -> stringResource(Res.string.stuck_nudge_loading)
        state.nudgeText != null -> state.nudgeText
        nudges.isEmpty() -> ""
        else -> nudges[((state.cannedNudgeIndex % nudges.size) + nudges.size) % nudges.size]
    }
    Text(
        text = nudge,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.fillMaxWidth().testTag("stuck_nudge_text").semantics { liveRegion = LiveRegionMode.Polite },
    )
    PrimaryButton(
        text = stringResource(Res.string.stuck_make_smaller),
        onClick = { onEvent(StuckSheetEvent.MakeSmaller) },
        modifier = Modifier.testTag("stuck_make_smaller_button"),
    )
    SecondaryButton(
        text = stringResource(Res.string.stuck_two_minutes),
        onClick = { onEvent(StuckSheetEvent.TwoMinutesOnly) },
        modifier = Modifier.fillMaxWidth().testTag("stuck_two_minutes_button"),
    )
    SecondaryButton(
        text = stringResource(Res.string.stuck_skip),
        onClick = { onEvent(StuckSheetEvent.SkipForNow) },
        modifier = Modifier.fillMaxWidth().testTag("stuck_skip_button"),
    )
}
