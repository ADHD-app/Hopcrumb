package app.hopcrumb.feature.focus

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.brand.CrumbTrail
import app.hopcrumb.core.designsystem.brand.Mascot
import app.hopcrumb.core.designsystem.brand.MascotForever
import app.hopcrumb.core.designsystem.brand.MascotState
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
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Motion
import app.hopcrumb.core.designsystem.theme.Spacing
import app.hopcrumb.core.designsystem.theme.motionSpec
import app.hopcrumb.core.designsystem.theme.motionTween
import app.hopcrumb.feature.task.DoingCard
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
    NudgeCard(nudge = nudge, writing = state.nudgeLoading)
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

/**
 * The nudge in a soft peach card. While the nudge is being written the thinking bird sits beside the text (looping
 * only then, mascot README §3); once it is in, a small crumb trail takes its place.
 */
@Composable
private fun NudgeCard(nudge: String, writing: Boolean) {
    DoingCard(
        modifier = Modifier.fillMaxWidth().animateContentSize(motionSpec(Motion.gentle())),
        color = HopcrumbTheme.extendedColors.heroWash,
        border = false,
        contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            AnimatedVisibility(
                visible = writing,
                enter = fadeIn(motionTween(Motion.SHORT)),
                exit = fadeOut(motionTween(Motion.SHORT)) + shrinkHorizontally(motionTween(Motion.MEDIUM)),
            ) {
                Mascot(state = MascotState.Thinking, iterations = MascotForever, modifier = Modifier.width(72.dp))
            }
            if (!writing) CrumbTrail(modifier = Modifier.size(width = 36.dp, height = 22.dp))
            Text(
                text = nudge,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f).testTag("stuck_nudge_text").semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}
