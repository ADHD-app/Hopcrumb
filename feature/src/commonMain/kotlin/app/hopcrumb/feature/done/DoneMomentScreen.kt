package app.hopcrumb.feature.done

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.hopcrumb.core.designsystem.component.CheckBadge
import app.hopcrumb.core.designsystem.component.PrimaryButton
import app.hopcrumb.core.designsystem.component.ScreenScaffold
import app.hopcrumb.core.designsystem.component.SecondaryButton
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.done_back_to_list
import app.hopcrumb.core.designsystem.resources.done_check_cd
import app.hopcrumb.core.designsystem.resources.done_facts_join
import app.hopcrumb.core.designsystem.resources.done_facts_minutes
import app.hopcrumb.core.designsystem.resources.done_facts_steps
import app.hopcrumb.core.designsystem.resources.done_facts_under_minute
import app.hopcrumb.core.designsystem.resources.done_whats_next
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Spacing
import app.hopcrumb.core.domain.model.CelebrationLevel
import app.hopcrumb.core.domain.model.TaskId
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * C1 Done moment (F7): one celebration line, the task title, facts ("6 steps · 23 minutes"), [Back to my list]
 * (primary) and [What's next?]. No share, rating prompt or paywall (AC-F7-4).
 */
@Composable
fun DoneMomentScreen(state: DoneMomentUiState, onEvent: (DoneMomentEvent) -> Unit, modifier: Modifier = Modifier) {
    ScreenScaffold(
        tag = "done_screen",
        modifier = modifier,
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
                .padding(horizontal = Spacing.screenGutter, vertical = Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            CelebrationMark(animate = state.celebration == CelebrationLevel.FULL && !HopcrumbTheme.reducedMotion)
            Text(
                text = doneLine(state.lineIndex),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.testTag("done_line").semantics { heading() },
            )
            Text(
                text = state.taskTitle,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.testTag("done_task_title"),
            )
            Text(
                text = doneFacts(state.stepsDone, state.minutesTaken),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("done_facts"),
            )
        }
    }
}

/** "6 steps · 23 minutes"; "1 step · under a minute". */
@Composable
fun doneFacts(stepsDone: Int, minutesTaken: Int): String {
    val steps = pluralStringResource(Res.plurals.done_facts_steps, stepsDone, stepsDone.toString())
    val minutes = if (minutesTaken <= 0) stringResource(Res.string.done_facts_under_minute)
    else pluralStringResource(Res.plurals.done_facts_minutes, minutesTaken, minutesTaken.toString())
    return stringResource(Res.string.done_facts_join, steps, minutes)
}

/** Check mark: scales in over 600 ms when [animate] (FULL and motion allowed, ≤ 1.5 s), otherwise still. */
@Composable
private fun CelebrationMark(animate: Boolean) {
    val progress = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(animate) {
        if (animate) progress.animateTo(1f, tween(durationMillis = 600)) else progress.snapTo(1f)
    }
    val cd = stringResource(Res.string.done_check_cd)
    CheckBadge(
        modifier = Modifier
            .scale(0.6f + 0.4f * progress.value)
            .alpha(progress.value)
            .semantics { contentDescription = cd },
    )
}

/**
 * Temporary nav entry until the ViewModel agent wires DoneMomentViewModel; keeps :shared compiling.
 */
@Composable
fun DoneMomentScreen(taskId: String, onBack: () -> Unit, onFinish: () -> Unit) {
    val state = remember(taskId) { DoneMomentSamples.full.copy(taskId = TaskId(taskId)) }
    DoneMomentScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                DoneMomentEvent.BackToList -> onFinish()
                DoneMomentEvent.WhatsNext -> onBack()
            }
        },
    )
}
