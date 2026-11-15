package app.hopcrumb.feature.done

import app.hopcrumb.core.designsystem.resources.done_estimate_line
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.brand.BrandBackdrop
import app.hopcrumb.core.designsystem.brand.ConfettiBurst
import app.hopcrumb.core.designsystem.brand.Mascot
import app.hopcrumb.core.designsystem.brand.MascotState
import app.hopcrumb.core.designsystem.brand.enterStagger
import app.hopcrumb.core.designsystem.component.PrimaryButton
import app.hopcrumb.core.designsystem.component.ScreenScaffold
import app.hopcrumb.core.designsystem.component.SecondaryButton
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.companion_finish
import app.hopcrumb.core.designsystem.resources.companion_finish_short
import app.hopcrumb.core.designsystem.resources.done_back_to_list
import app.hopcrumb.core.designsystem.resources.done_check_cd
import app.hopcrumb.core.designsystem.resources.done_facts_join
import app.hopcrumb.core.designsystem.resources.done_facts_minutes
import app.hopcrumb.core.designsystem.resources.done_facts_steps
import app.hopcrumb.core.designsystem.resources.done_facts_under_minute
import app.hopcrumb.core.designsystem.resources.done_stat_minutes
import app.hopcrumb.core.designsystem.resources.done_stat_steps
import app.hopcrumb.core.designsystem.resources.done_stat_under_minute
import app.hopcrumb.core.designsystem.resources.done_warm_note
import app.hopcrumb.core.designsystem.resources.done_whats_next
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Motion
import app.hopcrumb.core.designsystem.theme.Sizes
import app.hopcrumb.core.designsystem.theme.Spacing
import app.hopcrumb.core.domain.model.CelebrationLevel
import app.hopcrumb.feature.task.DoingCard
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** Count-up of the stat tiles; with its delay it ends inside the 1.5 s Done moment (mascot README §3). */
private const val CountUpMillis = 900
private const val CountUpDelayMillis = 300

/**
 * C1 Done moment (F7): the `celebrate` bird (all 45 frames, 1.5 s) with one confetti burst, one celebration line,
 * the task title in a card, the facts as two stat tiles that count up, a warm note, [Back to my list] (Coral pill,
 * primary) and [What's next?]. No share, rating prompt or paywall (AC-F7-4).
 *
 * Celebrations setting: FULL plays the bird, the confetti and the count-up; SUBTLE shows the bird's still frame and
 * the final numbers; reduced motion behaves like SUBTLE. Nothing gates the buttons.
 */
@Composable
fun DoneMomentScreen(state: DoneMomentUiState, onEvent: (DoneMomentEvent) -> Unit, modifier: Modifier = Modifier) {
    val reduced = HopcrumbTheme.reducedMotion
    val full = state.celebration == CelebrationLevel.FULL && !reduced
    ScreenScaffold(
        tag = "done_screen",
        modifier = modifier,
        // Full-bleed brand gradient with a few slowly drifting crumbs (still under reduced motion).
        backdrop = { BrandBackdrop(Modifier.fillMaxSize()) {} },
        bottomBar = {
            SecondaryButton(
                text = stringResource(Res.string.done_whats_next),
                onClick = { onEvent(DoneMomentEvent.WhatsNext) },
                modifier = Modifier.fillMaxWidth().testTag("done_whats_next_button"),
            )
            PrimaryButton(
                text = stringResource(Res.string.done_back_to_list),
                onClick = { onEvent(DoneMomentEvent.BackToList) },
                modifier = Modifier.testTag("done_home_button"),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screenGutter, vertical = Spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            // Centred in the space above the buttons (the scroll keeps the viewport as the minimum height).
            verticalArrangement = Arrangement.spacedBy(Spacing.lg, Alignment.CenterVertically),
        ) {
            CelebrationBird(loaded = state.loaded, play = full)
            Text(
                text = doneLine(state.lineIndex),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().enterStagger(1).testTag("done_line").semantics { heading() },
            )
            TitleCard(state.taskTitle, Modifier.enterStagger(2))
            StatTiles(
                stepsDone = state.stepsDone,
                minutesTaken = state.minutesTaken,
                countUp = full && state.loaded,
                modifier = Modifier.enterStagger(3),
            )
            if (state.companion) {
                Text(
                    text = if (state.minutesTaken >= 1) {
                        pluralStringResource(Res.plurals.companion_finish, state.minutesTaken, state.minutesTaken.toString())
                    } else {
                        stringResource(Res.string.companion_finish_short)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().enterStagger(3).testTag("done_companion_line"),
                )
            }
            state.guessMinutes?.let { guess ->
                Text(
                    text = stringResource(Res.string.done_estimate_line, guess.toString()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().enterStagger(3).testTag("done_estimate_line"),
                )
            }
            Text(
                text = stringResource(Res.string.done_warm_note),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().enterStagger(4),
            )
        }
        // One burst, over the content but never in the way of a tap (a Canvas takes no input).
        if (full && state.loaded) ConfettiBurst(trigger = state.taskId, origin = Offset(0.5f, 0.2f))
    }
}

/**
 * The `celebrate` bird, once and whole (45 frames = 1.5 s), when [play]; otherwise its still frame (top of the hop).
 * Nothing is drawn until the setting is known, so a SUBTLE user never sees the hop start. Decoration only.
 */
@Composable
private fun CelebrationBird(loaded: Boolean, play: Boolean) {
    val doneCd = stringResource(Res.string.done_check_cd)
    Box(
        modifier = Modifier
            .widthIn(max = 320.dp)
            .fillMaxWidth(0.78f)
            .aspectRatio(MascotState.Celebrate.aspect)
            .semantics { contentDescription = doneCd },
        contentAlignment = Alignment.Center,
    ) {
        if (loaded) {
            Mascot(state = MascotState.Celebrate, still = !play, iterations = 1, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun TitleCard(title: String, modifier: Modifier = Modifier) {
    DoingCard(
        modifier = modifier.fillMaxWidth().widthIn(max = Sizes.maxContentWidth),
        contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(36.dp).background(HopcrumbTheme.extendedColors.crumb, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    HopcrumbIcons.Check,
                    contentDescription = null,
                    tint = HopcrumbTheme.extendedColors.onCrumb,
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).padding(start = Spacing.md).testTag("done_task_title"),
            )
        }
    }
}

/**
 * Two tiles, steps and minutes, whose numbers count up when [countUp]. Screen readers and tests read one line,
 * the facts ("6 steps · 23 minutes"), from the row itself (`done_facts`).
 */
@Composable
private fun StatTiles(stepsDone: Int, minutesTaken: Int, countUp: Boolean, modifier: Modifier = Modifier) {
    val facts = doneFacts(stepsDone, minutesTaken)
    val steps = rememberCountUp(stepsDone, countUp)
    val minutes = rememberCountUp(minutesTaken, countUp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = Sizes.maxContentWidth)
            .testTag("done_facts")
            .clearAndSetSemantics { text = AnnotatedString(facts) },
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        StatTile(
            value = steps.toString(),
            label = pluralStringResource(Res.plurals.done_stat_steps, stepsDone),
            modifier = Modifier.weight(1f),
        )
        StatTile(
            value = if (minutesTaken <= 0) stringResource(Res.string.done_stat_under_minute) else minutes.toString(),
            label = pluralStringResource(Res.plurals.done_stat_minutes, if (minutesTaken <= 0) 1 else minutesTaken),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier = Modifier) {
    DoingCard(modifier = modifier, contentPadding = PaddingValues(vertical = Spacing.md, horizontal = Spacing.sm)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = value,
                style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Counts from 0 to [target] when [animate] (ends within the 1.5 s moment); otherwise shows [target] at once. */
@Composable
private fun rememberCountUp(target: Int, animate: Boolean): Int {
    val value = remember { Animatable(if (animate) 0f else target.toFloat()) }
    LaunchedEffect(target, animate) {
        if (animate) {
            value.animateTo(target.toFloat(), tween(CountUpMillis, CountUpDelayMillis, Motion.EmphasizedDecelerate))
        } else {
            value.snapTo(target.toFloat())
        }
    }
    return value.value.roundToInt()
}

/** "6 steps · 23 minutes"; "1 step · under a minute". */
@Composable
fun doneFacts(stepsDone: Int, minutesTaken: Int): String {
    val steps = pluralStringResource(Res.plurals.done_facts_steps, stepsDone, stepsDone.toString())
    val minutes = if (minutesTaken <= 0) stringResource(Res.string.done_facts_under_minute)
    else pluralStringResource(Res.plurals.done_facts_minutes, minutesTaken, minutesTaken.toString())
    return stringResource(Res.string.done_facts_join, steps, minutes)
}
