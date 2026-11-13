package app.hopcrumb.feature.focus

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.a11y.exposeTestTagsInWindow
import app.hopcrumb.core.designsystem.component.CheckBadge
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
import app.hopcrumb.core.designsystem.resources.focus_add_2
import app.hopcrumb.core.designsystem.resources.focus_add_2_cd
import app.hopcrumb.core.designsystem.resources.focus_add_5
import app.hopcrumb.core.designsystem.resources.focus_add_5_cd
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
import app.hopcrumb.core.designsystem.theme.Spacing
import app.hopcrumb.core.domain.model.TaskId
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** Acknowledgement time after Done (AC-F6-7: ≤ 600 ms; none with animations off). */
private const val AcknowledgeMillis = 450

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
                        FocusOverflowMenu(expanded = menuOpen, onDismiss = { menuOpen = false }, onEvent = onEvent)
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
                    FocusDoneButton(
                        text = stringResource(Res.string.focus_done),
                        onClick = { onEvent(FocusEvent.Done) },
                        enabled = !state.acknowledging,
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
        if (state.acknowledging) AcknowledgeOverlay(onFinished = { onEvent(FocusEvent.DoneAcknowledged) })
    }
    state.editingText?.let { text -> EditStepDialog(text = text, onEvent = onEvent) }
    state.stuckSheet?.let { sheet -> StuckSheet(state = sheet, onEvent = onEvent) }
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
        Text(
            text = state.taskTitle,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("focus_task_title"),
        )
        Row(
            modifier = Modifier.testTag("focus_progress").semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(progressText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ProgressDots(current = state.stepNumber - 1, total = state.stepCount)
        }
        Text(
            text = state.stepText,
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.fillMaxWidth().testTag("focus_step_text").semantics { heading() },
        )
        TimerRing(
            totalSeconds = state.totalSeconds,
            remainingSeconds = state.remainingSeconds,
            running = state.running,
            showDigits = state.showDigits,
            onToggle = { onEvent(FocusEvent.TogglePause) },
            // Capped so the ring stays a calm size in wide or landscape windows.
            modifier = Modifier.align(Alignment.CenterHorizontally).widthIn(max = 400.dp).fillMaxWidth(0.72f).testTag("focus_timer"),
        )
        if (state.overtime) {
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
private fun FocusOverflowMenu(expanded: Boolean, onDismiss: () -> Unit, onEvent: (FocusEvent) -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, modifier = Modifier.exposeTestTagsInWindow()) {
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

/** Brief check mark after Done; skipped entirely with reduced motion (AC-F6-7). */
@Composable
private fun AcknowledgeOverlay(onFinished: () -> Unit) {
    val reduced = HopcrumbTheme.reducedMotion
    val finished by rememberUpdatedState(onFinished)
    val scale = remember { Animatable(0.7f) }
    LaunchedEffect(Unit) {
        if (!reduced) {
            scale.animateTo(1f, tween(durationMillis = 250))
            delay((AcknowledgeMillis - 250).toLong())
        }
        finished()
    }
    if (!reduced) {
        Box(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = 0.85f))
                .testTag("focus_ack"),
            contentAlignment = Alignment.Center,
        ) {
            CheckBadge(modifier = Modifier.scale(scale.value).alpha(scale.value))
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

/**
 * Temporary nav entry until the ViewModel agent wires FocusViewModel; keeps :shared compiling.
 * Runs a local demo timer and walks through the sample task.
 */
@Composable
fun FocusScreen(taskId: String, onBack: () -> Unit, onTaskDone: () -> Unit) {
    var state by remember(taskId) {
        mutableStateOf(FocusSamples.running.copy(taskId = TaskId(taskId), remainingSeconds = FocusSamples.running.totalSeconds))
    }
    LaunchedEffect(state.running) {
        while (state.running) {
            delay(1_000)
            state = state.copy(remainingSeconds = state.remainingSeconds - 1)
        }
    }
    fun nextStep() {
        state = if (state.stepNumber >= state.stepCount) {
            onTaskDone(); state
        } else {
            state.copy(
                acknowledging = false,
                stepNumber = state.stepNumber + 1,
                totalSeconds = 300,
                remainingSeconds = 300,
                twoMinuteMode = false,
                stuckSheet = null,
            )
        }
    }
    FocusScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                FocusEvent.Done -> state = state.copy(acknowledging = true)
                FocusEvent.DoneAcknowledged -> nextStep()
                FocusEvent.TogglePause -> state = state.copy(running = !state.running)
                is FocusEvent.AddMinutes -> state = state.copy(
                    totalSeconds = state.totalSeconds + event.minutes * 60,
                    remainingSeconds = state.remainingSeconds + event.minutes * 60,
                )
                FocusEvent.OpenStuck -> state = state.copy(stuckSheet = StuckSheetUiState())
                StuckSheetEvent.TwoMinutesOnly -> state = state.copy(
                    stuckSheet = null, twoMinuteMode = true, totalSeconds = 120, remainingSeconds = 120, running = true,
                )
                StuckSheetEvent.SkipForNow, FocusEvent.Skip -> nextStep()
                StuckSheetEvent.MakeSmaller, StuckSheetEvent.Dismiss -> state = state.copy(stuckSheet = null)
                FocusEvent.EditStep -> state = state.copy(editingText = state.stepText)
                is FocusEvent.EditTextChanged -> state = state.copy(editingText = event.text)
                FocusEvent.EditSave -> state = state.copy(stepText = state.editingText ?: state.stepText, editingText = null)
                FocusEvent.EditDismiss -> state = state.copy(editingText = null)
                FocusEvent.SeeAllSteps, FocusEvent.EndForNow -> onBack()
                FocusEvent.FinishWithoutSkipped -> onTaskDone()
                is FocusEvent.DoSkippedStep -> state = state.copy(skippedLeft = emptyList())
                is FocusEvent.PermissionAllow, is FocusEvent.PermissionDismiss -> state = state.copy(permissionCard = null)
            }
        },
    )
}
