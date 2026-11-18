package app.hopcrumb.feature.focus

import app.hopcrumb.feature.common.text
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.a11y.exposeTestTagsInWindow
import app.hopcrumb.core.designsystem.brand.CelebrateStepClip
import app.hopcrumb.core.designsystem.brand.Mascot
import app.hopcrumb.core.designsystem.brand.MascotState
import app.hopcrumb.core.designsystem.component.FocusDoneButton
import app.hopcrumb.core.designsystem.component.HopcrumbTopBar
import app.hopcrumb.core.designsystem.component.LabeledIconButton
import app.hopcrumb.core.designsystem.component.NoticeCard
import app.hopcrumb.core.designsystem.component.Paragraph
import app.hopcrumb.core.designsystem.component.PrimaryButton
import app.hopcrumb.core.designsystem.component.ProgressDots
import app.hopcrumb.core.designsystem.component.ScreenScaffold
import app.hopcrumb.core.designsystem.component.SecondaryButton
import app.hopcrumb.core.designsystem.component.TimeChip
import app.hopcrumb.core.designsystem.component.TimerRing
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.action_cancel
import app.hopcrumb.core.designsystem.resources.action_more
import app.hopcrumb.core.designsystem.resources.focus_next_in
import app.hopcrumb.core.designsystem.resources.focus_next_wait
import app.hopcrumb.core.designsystem.resources.companion_toggle
import app.hopcrumb.core.designsystem.resources.room_sound_menu
import app.hopcrumb.core.designsystem.resources.focus_add_2
import app.hopcrumb.core.designsystem.resources.focus_add_2_cd
import app.hopcrumb.core.designsystem.resources.focus_add_5
import app.hopcrumb.core.designsystem.resources.focus_add_5_cd
import app.hopcrumb.core.designsystem.resources.focus_ack
import app.hopcrumb.core.designsystem.resources.focus_do_this
import app.hopcrumb.core.designsystem.resources.focus_done
import app.hopcrumb.core.designsystem.resources.focus_edit_hint
import app.hopcrumb.core.designsystem.resources.focus_edit_save
import app.hopcrumb.core.designsystem.resources.focus_edit_timer_note
import app.hopcrumb.core.designsystem.resources.focus_edit_title
import app.hopcrumb.core.designsystem.resources.focus_finish_without
import app.hopcrumb.core.designsystem.resources.focus_menu_all_steps
import app.hopcrumb.core.designsystem.resources.focus_menu_edit
import app.hopcrumb.core.designsystem.resources.focus_menu_end
import app.hopcrumb.core.designsystem.resources.focus_menu_skip
import app.hopcrumb.core.designsystem.resources.focus_overtime
import app.hopcrumb.core.designsystem.resources.focus_pause
import app.hopcrumb.core.designsystem.resources.focus_presence_menu
import app.hopcrumb.core.designsystem.resources.focus_permission_dismiss
import app.hopcrumb.core.designsystem.resources.focus_permission_exact
import app.hopcrumb.core.designsystem.resources.focus_permission_exact_allow
import app.hopcrumb.core.designsystem.resources.focus_permission_timer
import app.hopcrumb.core.designsystem.resources.focus_permission_timer_allow
import app.hopcrumb.core.designsystem.resources.focus_progress
import app.hopcrumb.core.designsystem.resources.focus_resume
import app.hopcrumb.core.designsystem.resources.focus_skipped_body
import app.hopcrumb.core.designsystem.resources.focus_skipped_title
import app.hopcrumb.core.designsystem.resources.focus_stuck
import app.hopcrumb.core.designsystem.resources.focus_two_minutes_over
import app.hopcrumb.core.designsystem.resources.loading_generic
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Motion
import app.hopcrumb.core.designsystem.theme.PillShape
import app.hopcrumb.core.designsystem.theme.Spacing
import app.hopcrumb.core.designsystem.theme.motionTween
import app.hopcrumb.core.domain.model.CelebrationLevel
import app.hopcrumb.core.domain.model.StepId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** Acknowledgement after Done (AC-F6-7: ≤ 600 ms; none with animations off or celebrations off). */
private const val CelebrateStepMillis = 600L
private const val SubtleAckMillis = 450L

/** The step text swap stays short so e2e and screen readers see only the new step almost at once. */
private const val StepSwapMillis = 220

/**
 * F1 Focus (F6): task title (small), progress, the step text (large), the visual timer, +2 / +5, Done, I'm stuck and an
 * overflow menu (Skip, Edit this step, See all steps, End for now). No other step is visible (AC-F6-2).
 * Hosts the "I'm stuck" sheet and the "Edit this step" dialog from [state].
 */
@Composable
fun FocusScreen(state: FocusUiState, onEvent: (FocusEvent) -> Unit, modifier: Modifier = Modifier) {
    var menuOpen by remember { mutableStateOf(false) }
    ScreenScaffold(
        tag = "focus_screen",
        modifier = modifier,
        topBar = {
            HopcrumbTopBar(title = null, onBack = { onEvent(FocusEvent.EndForNow) }, tagPrefix = "focus") {
                if (!state.onlySkippedLeft && !state.loading) {
                    Box {
                        LabeledIconButton(
                            icon = HopcrumbIcons.MoreVert,
                            contentDescription = stringResource(Res.string.action_more),
                            onClick = { menuOpen = true },
                            modifier = Modifier.testTag("focus_overflow_button"),
                        )
                        FocusOverflowMenu(
                            expanded = menuOpen,
                            companionOn = state.companion != null,
                            presenceOn = state.presence != null,
                            roomSound = state.roomSound,
                            onDismiss = { menuOpen = false },
                            onEvent = onEvent,
                        )
                    }
                }
            }
        },
        bottomBar = when {
            state.loading -> null
            state.onlySkippedLeft -> {
                {
                    PrimaryButton(
                        text = stringResource(Res.string.focus_finish_without),
                        onClick = { onEvent(FocusEvent.FinishWithoutSkipped) },
                        modifier = Modifier.testTag("focus_finish_without_button"),
                    )
                }
            }
            else -> {
                {
                    SecondaryButton(
                        text = stringResource(Res.string.focus_stuck),
                        onClick = { onEvent(FocusEvent.OpenStuck) },
                        modifier = Modifier.fillMaxWidth().testTag("focus_stuck_button"),
                    )
                    // Never disabled or moved by the celebration: a second tap while it plays is ignored by the ViewModel.
                    FocusDoneButton(
                        text = stringResource(Res.string.focus_done),
                        onClick = { onEvent(FocusEvent.Done) },
                        modifier = Modifier.testTag("focus_done_button"),
                    )
                }
            }
        },
    ) {
        when {
            state.loading -> Text(
                stringResource(Res.string.loading_generic),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(Spacing.screenGutter),
            )
            state.onlySkippedLeft -> OnlySkippedContent(state, onEvent)
            else -> StepContent(state, onEvent)
        }
        if (state.acknowledging) {
            StepDoneCelebration(level = state.celebration, onFinished = { onEvent(FocusEvent.DoneAcknowledged) })
        }
    }
    state.editingText?.let { text -> EditStepDialog(text = text, onEvent = onEvent) }
    state.stuckSheet?.let { sheet -> StuckSheet(state = sheet, onEvent = onEvent) }
    if (state.roomSoundOpen) RoomSoundSheet(state.roomSound, state.roomVolume, onEvent)
    state.presenceSheet?.let { PresenceSheet(it, onEvent) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StepContent(state: FocusUiState, onEvent: (FocusEvent) -> Unit) {
    val progressText = stringResource(Res.string.focus_progress, state.stepNumber.toString(), state.stepCount.toString())
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.screenGutter, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(
                text = state.taskTitle,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("focus_task_title"),
            )
            // "Done around 4:35" for the whole task: same quiet colour in overtime, never "late" (AC-V2-2-4).
            state.finish?.let { finish ->
                Text(
                    text = finish.text(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("focus_finish_time"),
                )
            }
        }
        Row(
            modifier = Modifier.testTag("focus_progress").semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                progressText,
                style = MaterialTheme.typography.labelLarge,
                color = HopcrumbTheme.extendedColors.onCrumb,
                modifier = Modifier
                    .background(HopcrumbTheme.extendedColors.crumb, PillShape)
                    .padding(horizontal = Spacing.md, vertical = Spacing.xs),
            )
            ProgressDots(current = state.stepNumber - 1, total = state.stepCount)
        }
        state.companion?.let { CompanionPanel(it, onEvent) }
        state.presence?.let { PresencePanel(it, onEvent) }
        FocusStepText(stepId = state.stepId, text = state.stepText)
        val halo = HopcrumbTheme.extendedColors.heroWash
        TimerRing(
            totalSeconds = state.totalSeconds,
            remainingSeconds = state.remainingSeconds,
            running = state.running,
            showDigits = state.showDigits,
            onToggle = { onEvent(FocusEvent.TogglePause) },
            // Capped so the ring stays a calm size in wide or landscape windows.
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(vertical = Spacing.sm)
                .widthIn(max = 400.dp)
                .fillMaxWidth(0.72f)
                // A still, soft wash behind the ring (no motion).
                .drawBehind {
                    val r = size.minDimension * 0.68f
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to halo,
                            0.62f to halo.copy(alpha = 0.6f),
                            1f to halo.copy(alpha = 0f),
                            center = center,
                            radius = r,
                        ),
                        radius = r,
                    )
                }
                .testTag("focus_timer"),
        )
        // Routine mode (docs/plans/ROUTINES.md R10): a quiet countdown with Wait. Text only, so reduced motion needs nothing.
        state.autoAdvanceIn?.let { seconds ->
            NoticeCard(
                text = stringResource(Res.string.focus_next_in, seconds.toString()),
                tag = "focus_auto_advance",
                actionLabel = stringResource(Res.string.focus_next_wait),
                onAction = { onEvent(FocusEvent.CancelAutoAdvance) },
            )
        }
        AnimatedVisibility(
            visible = state.overtime,
            enter = fadeIn(motionTween(Motion.MEDIUM)) + expandVertically(motionTween(Motion.MEDIUM)),
            exit = fadeOut(motionTween(Motion.SHORT)) + shrinkVertically(motionTween(Motion.SHORT)),
        ) {
            Paragraph(
                text = stringResource(if (state.twoMinuteMode) Res.string.focus_two_minutes_over else Res.string.focus_overtime),
                modifier = Modifier.fillMaxWidth().testTag("focus_overtime_text"),
            )
        }
        val add2Cd = stringResource(Res.string.focus_add_2_cd)
        val add5Cd = stringResource(Res.string.focus_add_5_cd)
        FlowRow(
            modifier = Modifier.align(Alignment.CenterHorizontally),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            SecondaryButton(
                text = stringResource(Res.string.focus_add_2),
                onClick = { onEvent(FocusEvent.AddMinutes(2)) },
                modifier = Modifier.testTag("focus_add_2_button").semantics { contentDescription = add2Cd },
            )
            SecondaryButton(
                text = stringResource(Res.string.focus_add_5),
                onClick = { onEvent(FocusEvent.AddMinutes(5)) },
                modifier = Modifier.testTag("focus_add_5_button").semantics { contentDescription = add5Cd },
            )
            SecondaryButton(
                text = stringResource(if (state.running) Res.string.focus_pause else Res.string.focus_resume),
                onClick = { onEvent(FocusEvent.TogglePause) },
                icon = if (state.running) HopcrumbIcons.Pause else HopcrumbIcons.Play,
                modifier = Modifier.testTag("focus_pause_button"),
            )
        }
        state.permissionCard?.let { card ->
            NoticeCard(
                text = stringResource(
                    when (card) {
                        FocusPermissionCard.SHOW_TIMER_OUTSIDE -> Res.string.focus_permission_timer
                        FocusPermissionCard.EXACT_ALARM -> Res.string.focus_permission_exact
                    },
                ),
                tag = "focus_permission_card",
                actionLabel = stringResource(
                    when (card) {
                        FocusPermissionCard.SHOW_TIMER_OUTSIDE -> Res.string.focus_permission_timer_allow
                        FocusPermissionCard.EXACT_ALARM -> Res.string.focus_permission_exact_allow
                    },
                ),
                onAction = { onEvent(FocusEvent.PermissionAllow(card)) },
                secondaryActionLabel = stringResource(Res.string.focus_permission_dismiss),
                onSecondaryAction = { onEvent(FocusEvent.PermissionDismiss(card)) },
            )
        }
    }
}

@Composable
private fun OnlySkippedContent(state: FocusUiState, onEvent: (FocusEvent) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.screenGutter, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Text(
            text = state.taskTitle,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("focus_task_title"),
        )
        Text(
            text = stringResource(Res.string.focus_skipped_title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
        Paragraph(stringResource(Res.string.focus_skipped_body), muted = true)
        state.skippedLeft.forEachIndexed { index, item ->
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("focus_skipped_row_$index"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Text(item.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                TimeChip(minutes = item.estimateMin, onClick = null)
                SecondaryButton(
                    text = stringResource(Res.string.focus_do_this),
                    onClick = { onEvent(FocusEvent.DoSkippedStep(item.stepId)) },
                    modifier = Modifier.testTag("focus_do_this_button_$index"),
                )
            }
        }
    }
}

@Composable
private fun FocusOverflowMenu(
    expanded: Boolean,
    companionOn: Boolean,
    presenceOn: Boolean,
    roomSound: app.hopcrumb.core.domain.model.AmbientSound?,
    onDismiss: () -> Unit,
    onEvent: (FocusEvent) -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, modifier = Modifier.exposeTestTagsInWindow()) {
        DropdownMenuItem(
            text = { Text(stringResource(Res.string.room_sound_menu) + " · " + stringResource(roomSound.label())) },
            onClick = { onDismiss(); onEvent(RoomSoundEvent.Open) },
            modifier = Modifier.testTag("focus_menu_room_sound"),
        )
        // Ambient co-presence: opt-in, local-only and simulated. A checkable item like the companion.
        DropdownMenuItem(
            text = { Text(stringResource(Res.string.focus_presence_menu)) },
            onClick = { onDismiss(); onEvent(PresenceEvent.Open) },
            trailingIcon = if (presenceOn) {
                { Icon(HopcrumbIcons.Check, contentDescription = null) }
            } else {
                null
            },
            modifier = Modifier.testTag("focus_presence_button").semantics {
                role = Role.Checkbox
                toggleableState = ToggleableState(presenceOn)
            },
        )
        // "Work with me" (docs/plans/FOCUS_COMPANION.md §1 item 1): a checkable item, remembered as the Settings default.
        val toggleLabel = stringResource(Res.string.companion_toggle)
        DropdownMenuItem(
            text = { Text(toggleLabel) },
            onClick = { onDismiss(); onEvent(CompanionEvent.Toggle) },
            trailingIcon = if (companionOn) {
                { Icon(HopcrumbIcons.Check, contentDescription = null) }
            } else {
                null
            },
            modifier = Modifier.testTag("focus_menu_companion").semantics {
                role = Role.Checkbox
                toggleableState = ToggleableState(companionOn)
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(Res.string.focus_menu_skip)) },
            onClick = { onDismiss(); onEvent(FocusEvent.Skip) },
            modifier = Modifier.testTag("focus_skip_button"),
        )
        DropdownMenuItem(
            text = { Text(stringResource(Res.string.focus_menu_edit)) },
            onClick = { onDismiss(); onEvent(FocusEvent.EditStep) },
            modifier = Modifier.testTag("focus_menu_edit"),
        )
        DropdownMenuItem(
            text = { Text(stringResource(Res.string.focus_menu_all_steps)) },
            onClick = { onDismiss(); onEvent(FocusEvent.SeeAllSteps) },
            modifier = Modifier.testTag("focus_menu_all_steps"),
        )
        DropdownMenuItem(
            text = { Text(stringResource(Res.string.focus_menu_end)) },
            onClick = { onDismiss(); onEvent(FocusEvent.EndForNow) },
            modifier = Modifier.testTag("focus_menu_end"),
        )
    }
}

/** What [AnimatedContent] swaps on F1: the step id is the key, so editing the text in place does not animate. */
private data class StepView(val id: StepId?, val text: String)

/**
 * The current step, large (headlineMedium, Fredoka). A new step slides up and fades in over ≤ 220 ms. Only the
 * entering text carries `focus_step_text` and semantics, so tests and screen readers never see two steps at once.
 */
@Composable
private fun FocusStepText(stepId: StepId?, text: String) {
    val reduced = HopcrumbTheme.reducedMotion
    AnimatedContent(
        targetState = StepView(stepId, text),
        contentKey = { it.id },
        transitionSpec = {
            if (reduced) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                (
                    fadeIn(tween(StepSwapMillis, delayMillis = 40)) +
                        slideInVertically(tween(StepSwapMillis, easing = Motion.EmphasizedDecelerate)) { it / 3 }
                    ) togetherWith (
                    fadeOut(tween(StepSwapMillis / 2)) +
                        slideOutVertically(tween(StepSwapMillis / 2, easing = Motion.EmphasizedAccelerate)) { -it / 4 }
                    ) using SizeTransform(clip = false) { _, _ -> tween(StepSwapMillis) }
            }
        },
        label = "focusStep",
        modifier = Modifier.fillMaxWidth(),
    ) { step ->
        val entering = transition.targetState == EnterExitState.Visible
        Text(
            text = step.text,
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (entering) {
                        Modifier.testTag("focus_step_text").semantics { heading() }
                    } else {
                        Modifier.clearAndSetSemantics { }
                    },
                ),
        )
    }
}

/**
 * Step-done acknowledgement over the step area (AC-F6-7, ≤ 600 ms), following the Celebrations setting: FULL plays
 * the short `celebrate` hop (clip `step`) with a small butter crumb pop, SUBTLE shows the bird's still frame, OFF
 * and reduced motion show nothing and advance at once. No loop and no confetti on F1. The bottom bar (Done) is not
 * covered and never changes.
 */
@Composable
private fun StepDoneCelebration(level: CelebrationLevel, onFinished: () -> Unit) {
    val reduced = HopcrumbTheme.reducedMotion
    val show = !reduced && level != CelebrationLevel.OFF
    val full = level == CelebrationLevel.FULL
    val finished by rememberUpdatedState(onFinished)
    LaunchedEffect(Unit) {
        if (show) delay(if (full) CelebrateStepMillis else SubtleAckMillis)
        finished()
    }
    if (!show) return
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(Motion.SHORT, easing = Motion.EmphasizedDecelerate)) }
    val scrim = MaterialTheme.colorScheme.background
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = appear.value }
            .background(scrim.copy(alpha = 0.8f))
            .testTag("focus_ack"),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Box(contentAlignment = Alignment.Center) {
                if (full) CrumbPop(Modifier.size(220.dp))
                Mascot(
                    state = MascotState.Celebrate,
                    still = !full,
                    clip = if (full) CelebrateStepClip else null,
                    modifier = Modifier.width(160.dp),
                )
            }
            Text(
                text = stringResource(Res.string.focus_ack),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/** Eight butter and peach crumbs that pop out from the bird and fade (≈ 500 ms, once). Decorative. */
@Composable
private fun CrumbPop(modifier: Modifier = Modifier) {
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(520, easing = LinearEasing)) }
    val colors = listOf(HopcrumbTheme.extendedColors.crumb, HopcrumbTheme.extendedColors.confetti[2])
    Canvas(modifier) {
        val p = t.value
        if (p >= 1f) return@Canvas
        val ease = 1f - (1f - p) * (1f - p) * (1f - p)
        val alpha = if (p < 0.6f) 1f else 1f - (p - 0.6f) / 0.4f
        val reach = size.minDimension * 0.46f
        val inner = size.minDimension * 0.18f
        repeat(8) { i ->
            val angle = (i * PI / 4 + PI / 8).toFloat()
            val d = inner + (reach - inner) * ease
            val c = Offset(center.x + cos(angle) * d, center.y + sin(angle) * d)
            val s = (9f + (i % 3) * 3f) * density * (1f - 0.35f * p)
            rotate(i * 23f + p * 90f, pivot = c) {
                drawRoundRect(
                    color = colors[i % 2].copy(alpha = alpha),
                    topLeft = Offset(c.x - s / 2, c.y - s / 2),
                    size = Size(s, s),
                    cornerRadius = CornerRadius(s * 0.3f),
                )
            }
        }
    }
}

@Composable
private fun EditStepDialog(text: String, onEvent: (FocusEvent) -> Unit) {
    AlertDialog(
        onDismissRequest = { onEvent(FocusEvent.EditDismiss) },
        title = { Text(stringResource(Res.string.focus_edit_title)) },
        text = {
            Column(Modifier.exposeTestTagsInWindow(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { onEvent(FocusEvent.EditTextChanged(it.take(MaxStepChars))) },
                    label = { Text(stringResource(Res.string.focus_edit_hint)) },
                    modifier = Modifier.fillMaxWidth().testTag("focus_edit_field"),
                )
                Text(
                    stringResource(Res.string.focus_edit_timer_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onEvent(FocusEvent.EditSave) },
                enabled = text.isNotBlank(),
                modifier = Modifier.heightIn(min = 48.dp).testTag("focus_edit_save_button"),
            ) { Text(stringResource(Res.string.focus_edit_save)) }
        },
        dismissButton = {
            TextButton(
                onClick = { onEvent(FocusEvent.EditDismiss) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("focus_edit_cancel_button"),
            ) { Text(stringResource(Res.string.action_cancel)) }
        },
    )
}

/** AC-F5-11: 140 characters per typed step. */
private const val MaxStepChars = 140
