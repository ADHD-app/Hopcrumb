package app.hopcrumb.feature.focus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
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
import app.hopcrumb.core.designsystem.brand.Mascot
import app.hopcrumb.core.designsystem.brand.MascotForever
import app.hopcrumb.core.designsystem.brand.MascotState
import app.hopcrumb.core.designsystem.component.SecondaryButton
import app.hopcrumb.core.designsystem.component.SpeechBubble
import app.hopcrumb.core.designsystem.component.TertiaryButton
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.companion_back_to_it
import app.hopcrumb.core.designsystem.resources.companion_break
import app.hopcrumb.core.designsystem.resources.companion_break_line
import app.hopcrumb.core.designsystem.resources.companion_checkin_1
import app.hopcrumb.core.designsystem.resources.companion_checkin_2
import app.hopcrumb.core.designsystem.resources.companion_checkin_3
import app.hopcrumb.core.designsystem.resources.companion_checkin_4
import app.hopcrumb.core.designsystem.resources.companion_dismiss
import app.hopcrumb.core.designsystem.resources.companion_end_1
import app.hopcrumb.core.designsystem.resources.companion_end_2
import app.hopcrumb.core.designsystem.resources.companion_end_3
import app.hopcrumb.core.designsystem.resources.companion_smaller
import app.hopcrumb.core.designsystem.resources.companion_start_1
import app.hopcrumb.core.designsystem.resources.companion_start_2
import app.hopcrumb.core.designsystem.resources.companion_start_3
import app.hopcrumb.core.designsystem.resources.companion_start_4
import app.hopcrumb.core.designsystem.resources.companion_steps_done
import app.hopcrumb.core.designsystem.resources.companion_yes
import app.hopcrumb.core.designsystem.theme.Spacing
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val StartLines = listOf(Res.string.companion_start_1, Res.string.companion_start_2, Res.string.companion_start_3, Res.string.companion_start_4)
private val CheckInLines = listOf(Res.string.companion_checkin_1, Res.string.companion_checkin_2, Res.string.companion_checkin_3, Res.string.companion_checkin_4)
private val EndLines = listOf(Res.string.companion_end_1, Res.string.companion_end_2, Res.string.companion_end_3)

private fun List<StringResource>.at(index: Int) = this[index.mod(size)]

/** T1's snackbar after "End for now" with the companion on: "2 steps done. Good stopping point. I'll be here." */
@Composable
fun companionByeMessage(count: Int, line: Int?): String {
    val bye = stringResource(EndLines.at(line ?: 0))
    return if (count >= 1) pluralStringResource(Res.plurals.companion_steps_done, count, count.toString()) + " " + bye else bye
}

/**
 * The focus companion beside the step (docs/plans/FOCUS_COMPANION.md C6): a 72 dp bird tile and its speech bubble,
 * under the progress row so it never covers the step text or the timer. The bird is decoration (no description);
 * the bubble is a polite live region so a screen reader hears a check-in without losing its place.
 * Tags: `focus_companion`, `focus_companion_bubble`, `focus_companion_yes|smaller|break|back|dismiss`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CompanionPanel(companion: CompanionUi, onEvent: (FocusEvent) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().testTag("focus_companion"),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
            val state = when (companion.mascot) {
                CompanionMascot.WORKING -> MascotState.Focus
                CompanionMascot.RESTING -> MascotState.Idle
                CompanionMascot.NAPPING -> MascotState.Sleepy
            }
            // Focus and Sleepy barely move, so they may loop for as long as the work or the nap lasts.
            Mascot(
                state = state,
                iterations = if (state == MascotState.Idle) 1 else MascotForever,
                modifier = Modifier.size(72.dp).testTag("focus_companion_bird_${companion.mascot.name.lowercase()}"),
            )
        }
        val bubble = companion.bubble
        SpeechBubble(
            visible = bubble != null,
            modifier = Modifier.weight(1f).testTag("focus_companion_bubble"),
        ) {
            if (bubble != null) BubbleContent(bubble, onEvent)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BubbleContent(bubble: CompanionBubble, onEvent: (FocusEvent) -> Unit) {
    val text = when (bubble) {
        is CompanionBubble.Start -> stringResource(StartLines.at(bubble.line))
        is CompanionBubble.CheckIn -> stringResource(CheckInLines.at(bubble.line))
        is CompanionBubble.Break -> stringResource(Res.string.companion_break_line, clock(bubble.remainingSec))
    }
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        // A check-in is announced politely; the break countdown is not (it changes every second).
        modifier = Modifier.testTag("focus_companion_text")
            .then(if (bubble is CompanionBubble.Break) Modifier else Modifier.semantics { liveRegion = LiveRegionMode.Polite }),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        when (bubble) {
            is CompanionBubble.Start -> TertiaryButton(
                text = stringResource(Res.string.companion_dismiss),
                onClick = { onEvent(CompanionEvent.DismissBubble) },
                modifier = Modifier.testTag("focus_companion_dismiss"),
            )
            is CompanionBubble.CheckIn -> {
                SecondaryButton(
                    text = stringResource(Res.string.companion_yes),
                    onClick = { onEvent(CompanionEvent.CheckInYes) },
                    modifier = Modifier.testTag("focus_companion_yes"),
                )
                TertiaryButton(
                    text = stringResource(Res.string.companion_smaller),
                    onClick = { onEvent(CompanionEvent.CheckInSmaller) },
                    modifier = Modifier.testTag("focus_companion_smaller"),
                )
                TertiaryButton(
                    text = stringResource(Res.string.companion_break),
                    onClick = { onEvent(CompanionEvent.CheckInBreak) },
                    modifier = Modifier.testTag("focus_companion_break"),
                )
            }
            is CompanionBubble.Break -> SecondaryButton(
                text = stringResource(Res.string.companion_back_to_it),
                onClick = { onEvent(CompanionEvent.EndBreak) },
                modifier = Modifier.testTag("focus_companion_back"),
            )
        }
    }
}

/** "4:05" for the break countdown. */
private fun clock(sec: Int): String {
    val s = sec.coerceAtLeast(0)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}
