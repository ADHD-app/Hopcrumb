package app.hopcrumb.feature.task

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.hopcrumb.core.designsystem.a11y.exposeTestTagsInWindow
import app.hopcrumb.core.designsystem.component.HopcrumbTopBar
import app.hopcrumb.core.designsystem.component.LabeledIconButton
import app.hopcrumb.core.designsystem.component.NoticeCard
import app.hopcrumb.core.designsystem.component.PrimaryButton
import app.hopcrumb.core.designsystem.component.RowAction
import app.hopcrumb.core.designsystem.component.ScreenScaffold
import app.hopcrumb.core.designsystem.component.SecondaryButton
import app.hopcrumb.core.designsystem.component.SkeletonRow
import app.hopcrumb.core.designsystem.component.SkeletonRows
import app.hopcrumb.core.designsystem.component.SourceLabelChip
import app.hopcrumb.core.designsystem.component.StepRow
import app.hopcrumb.core.designsystem.component.SuggestionChip
import app.hopcrumb.core.designsystem.component.TertiaryButton
import app.hopcrumb.core.designsystem.component.TimeChip
import app.hopcrumb.core.designsystem.component.UndoDurationMillis
import app.hopcrumb.core.designsystem.component.UndoSnackbarHost
import app.hopcrumb.core.designsystem.component.sourceLabelText
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.resources.*
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Spacing
import app.hopcrumb.core.domain.model.DetailLevel
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.feature.done.doneSnackbarMessage
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * T1 Task detail (plan §7.2 F4, F5, F13; §6.5.9). Stateless: renders [state] and reports every action as a
 * [TaskDetailEvent]. Hosts the T2 template picker, the estimate picker and the "Replace your edits?" dialog
 * when their state is set.
 */
@Composable
fun TaskDetailScreen(
    state: TaskDetailUiState,
    onEvent: (TaskDetailEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    ScreenScaffold(
        tag = "task_screen",
        modifier = modifier,
        topBar = { TaskTopBar(state, onEvent) },
        bottomBar = if (hasBottomBar(state)) ({ TaskBottomBar(state, onEvent) }) else null,
        overlay = { TaskSnackbarHost(state, onEvent, Modifier.align(Alignment.BottomCenter)) },
    ) {
        if (state.mode == TaskDetailMode.LOADING) LoadingBody() else TaskBody(state, onEvent)
        ReadyAnnouncer(state.readyAnnouncementCount)
    }
    if (state.pendingDetailLevel != null) ReplaceEditsDialog(onEvent)
    state.templatePicker?.let { picker ->
        TemplatePickerSheet(picker, onEvent = { onEvent(TaskDetailEvent.TemplatePicker(it)) })
    }
    state.estimatePicker?.let { picker ->
        EstimatePickerSheet(picker, onEvent = { onEvent(TaskDetailEvent.EstimatePicker(it)) })
    }
}

// ── Top bar and overflow ────────────────────────────────────────────────────────────────────────────

@Composable
private fun TaskTopBar(state: TaskDetailUiState, onEvent: (TaskDetailEvent) -> Unit) {
    HopcrumbTopBar(title = null, onBack = { onEvent(TaskDetailEvent.Back) }, tagPrefix = "task") {
        if (state.mode != TaskDetailMode.LOADING) TaskOverflowMenu(state, onEvent)
    }
}

@Composable
private fun TaskOverflowMenu(state: TaskDetailUiState, onEvent: (TaskDetailEvent) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val hasSteps = state.steps.isNotEmpty()
    val generating = state.mode == TaskDetailMode.GENERATING
    Box {
        LabeledIconButton(
            icon = HopcrumbIcons.MoreVert,
            contentDescription = stringResource(Res.string.action_more),
            onClick = { open = true },
            modifier = Modifier.testTag("task_overflow_button"),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.exposeTestTagsInWindow()) {
            overflowEntries(state, hasSteps, generating).forEach { (tag, label, event) ->
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    onClick = {
                        open = false
                        onEvent(event)
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("task_menu_$tag"),
                )
            }
        }
    }
}

private fun overflowEntries(
    state: TaskDetailUiState,
    hasSteps: Boolean,
    generating: Boolean,
): List<Triple<String, StringResource, TaskDetailEvent>> = buildList {
    add(Triple("remind", Res.string.task_menu_remind, TaskDetailEvent.RemindMe))
    add(Triple("split", Res.string.task_menu_split, TaskDetailEvent.SplitIntoTasks))
    if (state.isAiTier && hasSteps && !generating) {
        add(Triple("try_again", Res.string.task_menu_try_again, TaskDetailEvent.TryAgain))
    }
    if (!generating) add(Triple("pick_template", Res.string.task_menu_pick_template, TaskDetailEvent.OpenTemplatePicker))
    if (hasSteps && state.mode == TaskDetailMode.HAS_STEPS) {
        add(Triple("save_template", Res.string.task_menu_save_template, TaskDetailEvent.SaveAsTemplate))
    }
    add(Triple("mark_done", Res.string.task_menu_mark_done, TaskDetailEvent.MarkTaskDone))
    add(Triple("let_go", Res.string.task_menu_let_go, TaskDetailEvent.LetGo))
    if (state.isAiWritten && hasSteps) add(Triple("report", Res.string.task_menu_report, TaskDetailEvent.ReportSteps))
}

// ── Bottom bar (the one primary action) ─────────────────────────────────────────────────────────────

private fun hasBottomBar(state: TaskDetailUiState): Boolean = when (state.mode) {
    TaskDetailMode.LOADING -> false
    TaskDetailMode.PAUSED -> state.steps.isNotEmpty()
    TaskDetailMode.HAS_STEPS -> state.steps.isNotEmpty()
    TaskDetailMode.NO_STEPS, TaskDetailMode.GENERATING -> true
}

@Composable
private fun TaskBottomBar(state: TaskDetailUiState, onEvent: (TaskDetailEvent) -> Unit) {
    when (state.mode) {
        TaskDetailMode.GENERATING -> {
            PrimaryButton(
                text = stringResource(Res.string.task_start_step_one),
                onClick = { onEvent(TaskDetailEvent.Start) },
                enabled = state.steps.isNotEmpty(),
                modifier = Modifier.testTag("task_start_button"),
            )
            SecondaryButton(
                text = stringResource(Res.string.action_cancel),
                onClick = { onEvent(TaskDetailEvent.CancelGeneration) },
                modifier = Modifier.fillMaxWidth().testTag("task_cancel_button"),
            )
        }
        TaskDetailMode.PAUSED -> PrimaryButton(
            text = stringResource(Res.string.task_start_step_one),
            onClick = { onEvent(TaskDetailEvent.Start) },
            modifier = Modifier.testTag("task_start_button"),
        )
        TaskDetailMode.NO_STEPS -> if (state.templateSuggestion != null) {
            PrimaryButton(
                text = stringResource(Res.string.task_use_template),
                onClick = { onEvent(TaskDetailEvent.UseSuggestedTemplate) },
                modifier = Modifier.testTag("task_use_template_button"),
            )
        } else {
            PrimaryButton(
                text = stringResource(Res.string.task_break_down),
                onClick = { onEvent(TaskDetailEvent.BreakItDown) },
                modifier = Modifier.testTag("task_break_down_button"),
            )
        }
        TaskDetailMode.HAS_STEPS -> if (state.allStepsDone) {
            PrimaryButton(
                text = stringResource(Res.string.task_mark_task_done),
                onClick = { onEvent(TaskDetailEvent.MarkTaskDone) },
                modifier = Modifier.testTag("task_mark_done_button"),
            )
        } else {
            PrimaryButton(
                text = stringResource(if (state.hasProgress) Res.string.task_continue else Res.string.task_start),
                onClick = { onEvent(TaskDetailEvent.Start) },
                modifier = Modifier.testTag("task_start_button"),
            )
        }
        TaskDetailMode.LOADING -> Unit
    }
}

// ── Body ────────────────────────────────────────────────────────────────────────────────────────────

@Composable
private fun LoadingBody() {
    Column(Modifier.fillMaxSize().padding(Spacing.screenGutter), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Text(
            stringResource(Res.string.task_loading),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("task_loading"),
        )
        SkeletonRows(3)
    }
}

/** Ephemeral drag state of the step list. */
@Stable
private class DragState {
    var stepId by mutableStateOf<StepId?>(null)
    var offset by mutableFloatStateOf(0f)
}

@Composable
private fun TaskBody(state: TaskDetailUiState, onEvent: (TaskDetailEvent) -> Unit) {
    val drag = remember { DragState() }
    val labels = rememberStepLabels()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
    ) {
        item(key = "header") { TaskHeader(state, onEvent) }
        if (state.isAiTier && (state.mode == TaskDetailMode.NO_STEPS || state.mode == TaskDetailMode.HAS_STEPS)) {
            item(key = "detail") { DetailControl(state.detailLevel, onEvent) }
        }
        when (state.mode) {
            TaskDetailMode.NO_STEPS -> item(key = "no_steps") { NoStepsBlock(state, onEvent) }
            TaskDetailMode.GENERATING -> generatingItems(state)
            TaskDetailMode.PAUSED -> pausedItems(state, onEvent)
            TaskDetailMode.HAS_STEPS -> hasStepsItems(state, onEvent, drag, labels)
            TaskDetailMode.LOADING -> Unit
        }
    }
}

@Composable
private fun TaskHeader(state: TaskDetailUiState, onEvent: (TaskDetailEvent) -> Unit) {
    var notesOpen by rememberSaveable { mutableStateOf(false) }
    val titleLabel = stringResource(Res.string.task_title_label)
    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        BasicTextField(
            value = state.title,
            onValueChange = { onEvent(TaskDetailEvent.TitleChanged(it.take(TaskDetailUiState.MAX_TITLE_CHARS))) },
            textStyle = MaterialTheme.typography.headlineSmall.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(vertical = Spacing.sm)
                .semantics { contentDescription = titleLabel; heading() }
                .testTag("task_title_field"),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            val toggleLabel = when {
                notesOpen -> Res.string.task_notes_hide
                state.notes.isBlank() -> Res.string.task_notes_add
                else -> Res.string.task_notes_show
            }
            TertiaryButton(
                text = stringResource(toggleLabel),
                onClick = { notesOpen = !notesOpen },
                modifier = Modifier.testTag("task_notes_toggle"),
            )
            if (state.dumpDateLabel != null) {
                TertiaryButton(
                    text = stringResource(Res.string.task_from_dump, state.dumpDateLabel),
                    onClick = { onEvent(TaskDetailEvent.OpenDump) },
                    modifier = Modifier.testTag("task_dump_link"),
                )
            }
        }
        if (notesOpen) {
            OutlinedTextField(
                value = state.notes,
                onValueChange = { onEvent(TaskDetailEvent.NotesChanged(it.take(TaskDetailUiState.MAX_NOTES_CHARS))) },
                label = { Text(stringResource(Res.string.task_notes_label)) },
                minLines = 2,
                maxLines = 6,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().testTag("task_notes_field"),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailControl(selected: DetailLevel, onEvent: (TaskDetailEvent) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.sm, vertical = Spacing.xs)) {
        Text(
            stringResource(Res.string.task_detail_label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            DetailLevel.entries.forEach { level ->
                val label = when (level) {
                    DetailLevel.FEWER -> Res.string.task_detail_fewer
                    DetailLevel.REGULAR -> Res.string.task_detail_regular
                    DetailLevel.TINIER -> Res.string.task_detail_tinier
                }
                FilterChip(
                    selected = level == selected,
                    onClick = { if (level != selected) onEvent(TaskDetailEvent.DetailLevelSelected(level)) },
                    label = { Text(stringResource(label)) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("task_detail_${level.name.lowercase()}"),
                )
            }
        }
    }
}

@Composable
private fun NoStepsBlock(state: TaskDetailUiState, onEvent: (TaskDetailEvent) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.sm, vertical = Spacing.md).testTag("task_no_steps"),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Text(
            stringResource(Res.string.task_no_steps_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        val suggestion = state.templateSuggestion
        if (suggestion != null) TemplateSuggestionCard(suggestion)
        if (!state.isAiTier) {
            SecondaryButton(
                text = stringResource(Res.string.task_pick_template),
                onClick = { onEvent(TaskDetailEvent.OpenTemplatePicker) },
                modifier = Modifier.fillMaxWidth().testTag("task_pick_template_button"),
            )
        }
        SecondaryButton(
            text = stringResource(Res.string.task_write_own),
            onClick = { onEvent(TaskDetailEvent.WriteOwnSteps) },
            modifier = Modifier.fillMaxWidth().testTag("task_write_own_button"),
        )
    }
}

@Composable
private fun TemplateSuggestionCard(suggestion: TemplateSuggestion) {
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("task_template_suggestion"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(
                sourceLabelText(StepSource.TEMPLATE, suggestion.name),
                style = MaterialTheme.typography.titleMedium,
            )
            val shown = suggestion.previewSteps.take(3)
            shown.forEachIndexed { i, text ->
                Text("${i + 1}. $text", style = MaterialTheme.typography.bodyMedium)
            }
            val more = suggestion.stepCount - shown.size
            if (more > 0) {
                Text(
                    pluralStringResource(Res.plurals.task_suggestion_more, more, more.toString()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun LazyListScope.generatingItems(state: TaskDetailUiState) {
    item(key = "gen_status") {
        val text = when {
            state.generationStage == GenerationStage.STILL_WRITING && state.steps.isNotEmpty() -> Res.string.task_generating_still
            state.steps.isNotEmpty() -> Res.string.task_generating_more
            state.generationStage == GenerationStage.WAKING_HELPER -> Res.string.task_generating_waking
            else -> Res.string.task_generating_first
        }
        Text(
            stringResource(text),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.sm).testTag("task_generating_status"),
        )
    }
    readOnlySteps(state)
    item(key = "gen_skeleton") {
        if (state.steps.isEmpty()) SkeletonRows(3, Modifier.testTag("task_skeleton")) else SkeletonRow(Modifier.testTag("task_skeleton"))
    }
}

private fun LazyListScope.pausedItems(state: TaskDetailUiState, onEvent: (TaskDetailEvent) -> Unit) {
    item(key = "paused") {
        Column(Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            NoticeCard(text = stringResource(Res.string.task_paused), tag = "task_paused_notice")
            SecondaryButton(
                text = stringResource(Res.string.task_finish_writing),
                onClick = { onEvent(TaskDetailEvent.FinishWritingSteps) },
                modifier = Modifier.fillMaxWidth().testTag("task_finish_writing_button"),
            )
        }
    }
    readOnlySteps(state)
    if (state.steps.isNotEmpty()) listFooter(state)
}

private fun LazyListScope.readOnlySteps(state: TaskDetailUiState) {
    itemsIndexed(state.steps, key = { _, s -> s.id.value }) { index, step ->
        StepRow(
            text = step.text,
            estimateMin = step.estimateMin,
            status = step.status,
            number = index + 1,
            tag = "task_step_row_$index",
            modifier = if (HopcrumbTheme.reducedMotion) Modifier else Modifier.animateItem(),
        )
    }
}

private fun LazyListScope.hasStepsItems(
    state: TaskDetailUiState,
    onEvent: (TaskDetailEvent) -> Unit,
    drag: DragState,
    labels: StepLabels,
) {
    if (state.showFallbackNotice) {
        item(key = "fallback") {
            NoticeCard(
                text = stringResource(Res.string.task_fallback_notice),
                tag = "task_fallback_notice",
                modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs),
            )
        }
    }
    if (state.allStepsDone) {
        item(key = "all_done") {
            NoticeCard(
                text = stringResource(Res.string.task_all_done),
                tag = "task_all_done_notice",
                modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs),
            )
        }
    }
    item(key = "steps_header") { StepsHeader(state) }
    val count = state.steps.size
    itemsIndexed(state.steps, key = { _, s -> s.id.value }) { index, step ->
        val itemModifier = if (HopcrumbTheme.reducedMotion || drag.stepId != null) Modifier else Modifier.animateItem()
        Column(itemModifier) {
            if (state.editingStepId == step.id) {
                StepEditRow(
                    index = index,
                    step = step,
                    hint = stringResource(
                        if (state.writingOwnSteps && index == 0) Res.string.task_write_own_hint else Res.string.task_step_hint,
                    ),
                    onEvent = onEvent,
                )
            } else {
                EditableStepRow(index, count, step, state.atStepLimit, onEvent, drag, labels)
            }
            val ms = state.makeSmaller
            if (ms != null && ms.newStepIds.lastOrNull() == step.id) MakeSmallerExtras(ms, onEvent)
        }
    }
    item(key = "add_step") {
        Column(Modifier.padding(horizontal = Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            TertiaryButton(
                text = stringResource(Res.string.task_add_step),
                icon = HopcrumbIcons.Add,
                enabled = !state.atStepLimit,
                onClick = { onEvent(TaskDetailEvent.AddStep(afterStepId = null)) },
                modifier = Modifier.testTag("task_add_step_button"),
            )
            if (state.atStepLimit) {
                NoticeCard(text = stringResource(Res.string.task_step_limit), tag = "task_step_limit_notice")
            }
        }
    }
    listFooter(state)
    if (!state.isAiTier) {
        item(key = "none_actions") {
            Column(Modifier.padding(horizontal = Spacing.xs)) {
                TertiaryButton(
                    text = stringResource(Res.string.task_pick_template),
                    onClick = { onEvent(TaskDetailEvent.OpenTemplatePicker) },
                    modifier = Modifier.testTag("task_pick_template_button"),
                )
                TertiaryButton(
                    text = stringResource(Res.string.task_write_own),
                    onClick = { onEvent(TaskDetailEvent.WriteOwnSteps) },
                    modifier = Modifier.testTag("task_write_own_button"),
                )
            }
        }
    }
}

@Composable
private fun StepsHeader(state: TaskDetailUiState) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(Res.string.task_steps_header),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        // No estimate on any step left: nothing to add up (never "About 0 min+").
        if (state.hasStepToDo && state.totalMinutes > 0) {
            Text(
                text = stringResource(
                    if (state.totalIsPartial) Res.string.time_total_about_plus else Res.string.time_total_about,
                    state.totalMinutes.toString(),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("task_total_time"),
            )
        }
    }
}

/** Source label (always under a finished list, AC-F4-9). */
private fun LazyListScope.listFooter(state: TaskDetailUiState) {
    val source = state.source ?: return
    item(key = "source") {
        Box(Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.sm)) {
            SourceLabelChip(source, state.templateName, Modifier.testTag("task_source_label"))
        }
    }
}

// ── Step rows ───────────────────────────────────────────────────────────────────────────────────────

/** Resolved accessibility/menu labels, read once per screen. */
private class StepLabels(
    val markDone: String,
    val markNotDone: String,
    val edit: String,
    val moveUp: String,
    val moveDown: String,
    val makeSmaller: String,
    val mergeNext: String,
    val addBelow: String,
    val delete: String,
)

@Composable
private fun rememberStepLabels(): StepLabels {
    val markDone = stringResource(Res.string.step_action_mark_done)
    val markNotDone = stringResource(Res.string.step_action_mark_not_done)
    val edit = stringResource(Res.string.step_action_edit)
    val moveUp = stringResource(Res.string.step_action_move_up)
    val moveDown = stringResource(Res.string.step_action_move_down)
    val makeSmaller = stringResource(Res.string.step_action_make_smaller)
    val mergeNext = stringResource(Res.string.step_action_merge_next)
    val addBelow = stringResource(Res.string.step_action_add_below)
    val delete = stringResource(Res.string.step_action_delete)
    return remember(markDone, edit, moveUp, delete) {
        StepLabels(markDone, markNotDone, edit, moveUp, moveDown, makeSmaller, mergeNext, addBelow, delete)
    }
}

private data class StepMenuEntry(val key: String, val label: String, val event: TaskDetailEvent)

private fun stepMenuEntries(index: Int, count: Int, step: StepItem, atLimit: Boolean, l: StepLabels): List<StepMenuEntry> =
    buildList {
        val id = step.id
        add(
            StepMenuEntry(
                "toggle_done",
                if (step.status == StepStatus.DONE) l.markNotDone else l.markDone,
                TaskDetailEvent.ToggleStepDone(id),
            ),
        )
        add(StepMenuEntry("edit", l.edit, TaskDetailEvent.EditStep(id)))
        if (!atLimit) add(StepMenuEntry("add_below", l.addBelow, TaskDetailEvent.AddStep(afterStepId = id)))
        if (step.status != StepStatus.DONE) add(StepMenuEntry("make_smaller", l.makeSmaller, TaskDetailEvent.MakeSmaller(id)))
        if (index < count - 1) add(StepMenuEntry("merge", l.mergeNext, TaskDetailEvent.MergeWithNext(id)))
        if (index > 0) add(StepMenuEntry("move_up", l.moveUp, TaskDetailEvent.MoveStep(id, index - 1)))
        if (index < count - 1) add(StepMenuEntry("move_down", l.moveDown, TaskDetailEvent.MoveStep(id, index + 1)))
        add(StepMenuEntry("delete", l.delete, TaskDetailEvent.DeleteStep(id)))
    }

@Composable
private fun EditableStepRow(
    index: Int,
    count: Int,
    step: StepItem,
    atLimit: Boolean,
    onEvent: (TaskDetailEvent) -> Unit,
    drag: DragState,
    labels: StepLabels,
) {
    val entries = stepMenuEntries(index, count, step, atLimit, labels)
    var rowHeight by remember { mutableIntStateOf(0) }
    var menuOpen by remember { mutableStateOf(false) }
    val dragging = drag.stepId == step.id
    val handle = if (count > 1) {
        Modifier.pointerInput(step.id, index, count) {
            detectVerticalDragGestures(
                onDragStart = {
                    drag.stepId = step.id
                    drag.offset = 0f
                },
                onDragEnd = {
                    val delta = if (rowHeight > 0) (drag.offset / rowHeight).roundToInt() else 0
                    val target = (index + delta).coerceIn(0, count - 1)
                    drag.stepId = null
                    drag.offset = 0f
                    if (target != index) onEvent(TaskDetailEvent.MoveStep(step.id, target))
                },
                onDragCancel = {
                    drag.stepId = null
                    drag.offset = 0f
                },
                onVerticalDrag = { change, amount ->
                    change.consume()
                    drag.offset += amount
                },
            )
        }
    } else {
        null
    }
    StepRow(
        text = step.text,
        estimateMin = step.estimateMin,
        status = step.status,
        number = index + 1,
        tag = "task_step_row_$index",
        onClick = { onEvent(TaskDetailEvent.EditStep(step.id)) },
        onToggleDone = { onEvent(TaskDetailEvent.ToggleStepDone(step.id)) },
        onTimeClick = { onEvent(TaskDetailEvent.OpenEstimatePicker(step.id)) },
        actions = entries.map { e -> RowAction(e.label) { onEvent(e.event) } },
        dragHandleModifier = handle,
        modifier = Modifier
            .onSizeChanged { rowHeight = it.height }
            .zIndex(if (dragging) 1f else 0f)
            .graphicsLayer { translationY = if (dragging) drag.offset else 0f },
        trailing = {
            Box {
                LabeledIconButton(
                    icon = HopcrumbIcons.MoreVert,
                    contentDescription = stringResource(Res.string.task_step_menu_cd, (index + 1).toString()),
                    onClick = { menuOpen = true },
                    modifier = Modifier.testTag("task_step_menu_$index"),
                )
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, modifier = Modifier.exposeTestTagsInWindow()) {
                    entries.forEach { e ->
                        DropdownMenuItem(
                            text = { Text(e.label) },
                            onClick = {
                                menuOpen = false
                                onEvent(e.event)
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("task_step_menu_${index}_${e.key}"),
                        )
                    }
                }
            }
        },
    )
}

/** Sent texts kept to recognise late echoes; far more than the keystrokes a frame can lag behind. */
private const val MAX_PENDING_ECHOES = 64

@Composable
private fun StepEditRow(index: Int, step: StepItem, hint: String, onEvent: (TaskDetailEvent) -> Unit) {
    var value by remember(step.id) { mutableStateOf(TextFieldValue(step.text, TextRange(step.text.length))) }
    // Texts this field already sent up. The state can hand one of them back after newer keystrokes (it lags a frame,
    // more when typing fast); taking such an echo as an outside change would drop the newer keys.
    val sent = remember(step.id) { ArrayDeque<String>() }
    LaunchedEffect(step.text) {
        val echo = sent.indexOf(step.text)
        when {
            step.text == value.text -> sent.clear()
            echo >= 0 -> repeat(echo + 1) { sent.removeFirst() }
            else -> {
                // Changed from outside (undo, merge, split): show it.
                sent.clear()
                value = TextFieldValue(step.text, TextRange(step.text.length))
            }
        }
    }
    fun sendText(text: String) {
        sent.addLast(text)
        if (sent.size > MAX_PENDING_ECHOES) sent.removeFirst()
    }
    val focusRequester = remember { FocusRequester() }
    var hadFocus by remember { mutableStateOf(false) }
    LaunchedEffect(step.id) { runCatching { focusRequester.requestFocus() } }
    val fieldLabel = stringResource(Res.string.task_step_edit_cd, (index + 1).toString())
    Row(
        Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = { v ->
                val newline = v.text.indexOf('\n')
                if (newline >= 0) {
                    // Enter splits at the cursor (AC-F5-6): this step keeps the text before it.
                    val joined = (v.text.substring(0, newline) + v.text.substring(newline + 1)).take(TaskDetailUiState.MAX_STEP_CHARS)
                    val cursor = newline.coerceAtMost(joined.length)
                    value = TextFieldValue(joined.substring(0, cursor), TextRange(cursor))
                    sendText(joined)
                    onEvent(TaskDetailEvent.SplitStepAt(step.id, joined, cursor))
                } else {
                    val text = v.text.take(TaskDetailUiState.MAX_STEP_CHARS)
                    val changed = text != value.text
                    value = if (text == v.text) v else TextFieldValue(text, TextRange(text.length))
                    if (changed) {
                        sendText(text)
                        onEvent(TaskDetailEvent.StepTextChanged(step.id, text))
                    }
                }
            },
            placeholder = { Text(hint) },
            maxLines = 4,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester)
                .onFocusChanged { f ->
                    if (f.isFocused) {
                        hadFocus = true
                    } else if (hadFocus) {
                        hadFocus = false
                        onEvent(TaskDetailEvent.StepEditDone(step.id))
                    }
                }
                .semantics { contentDescription = fieldLabel }
                .testTag("task_step_edit_field_$index"),
        )
        TimeChip(
            minutes = step.estimateMin,
            onClick = { onEvent(TaskDetailEvent.OpenEstimatePicker(step.id)) },
            modifier = Modifier.testTag("task_step_row_${index}_time"),
        )
        LabeledIconButton(
            icon = HopcrumbIcons.Check,
            contentDescription = stringResource(Res.string.task_step_edit_done),
            onClick = { onEvent(TaskDetailEvent.StepEditDone(step.id)) },
            modifier = Modifier.testTag("task_step_edit_done_$index"),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MakeSmallerExtras(ms: MakeSmallerUi, onEvent: (TaskDetailEvent) -> Unit) {
    Column(Modifier.padding(start = Spacing.xxxl, end = Spacing.sm, bottom = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        if (ms.writing) {
            Text(
                stringResource(Res.string.task_make_smaller_writing),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("task_make_smaller_status"),
            )
            SkeletonRow()
        }
        if (ms.showStarterChips) {
            Text(
                stringResource(Res.string.task_make_smaller_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                StarterChip.entries.forEachIndexed { i, chip ->
                    val label = when (chip) {
                        StarterChip.GET_WHAT_I_NEED -> Res.string.task_starter_get
                        StarterChip.GO_TO_WHERE -> Res.string.task_starter_go
                        StarterChip.TWO_MINUTES -> Res.string.task_starter_two
                    }
                    SuggestionChip(
                        text = stringResource(label),
                        onClick = { onEvent(TaskDetailEvent.StarterChipTapped(chip)) },
                        modifier = Modifier.testTag("task_make_smaller_chip_$i"),
                    )
                }
            }
        }
    }
}

// ── Dialog, snackbar, announcer ─────────────────────────────────────────────────────────────────────

@Composable
private fun ReplaceEditsDialog(onEvent: (TaskDetailEvent) -> Unit) {
    AlertDialog(
        onDismissRequest = { onEvent(TaskDetailEvent.ReplaceEditsDismissed) },
        title = { Text(stringResource(Res.string.task_replace_title)) },
        confirmButton = {
            TextButton(
                onClick = { onEvent(TaskDetailEvent.ReplaceEditsConfirmed) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("task_replace_confirm_button"),
            ) { Text(stringResource(Res.string.task_replace_confirm)) }
        },
        dismissButton = {
            TextButton(
                onClick = { onEvent(TaskDetailEvent.ReplaceEditsDismissed) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("task_replace_keep_button"),
            ) { Text(stringResource(Res.string.task_replace_keep)) }
        },
        modifier = Modifier.exposeTestTagsInWindow().testTag("task_replace_dialog"),
    )
}

@Composable
private fun TaskSnackbarHost(state: TaskDetailUiState, onEvent: (TaskDetailEvent) -> Unit, modifier: Modifier) {
    val sb = state.snackbar
    val message: String? = if (sb == null) {
        null
    } else {
        when (sb.kind) {
            TaskSnackbarKind.STEP_DELETED -> stringResource(Res.string.snackbar_step_deleted)
            TaskSnackbarKind.STEPS_REPLACED -> stringResource(Res.string.snackbar_steps_replaced)
            TaskSnackbarKind.MADE_SMALLER -> stringResource(Res.string.task_snackbar_made_smaller)
            TaskSnackbarKind.STEPS_DONE_COUNT ->
                pluralStringResource(Res.plurals.snackbar_steps_done_counts, sb.count, sb.count.toString())
            TaskSnackbarKind.TASK_DONE -> doneSnackbarMessage(state.title, sb.doneLineIndex)
        }
    }
    val undoable = sb?.kind == TaskSnackbarKind.STEP_DELETED || sb?.kind == TaskSnackbarKind.STEPS_REPLACED ||
        sb?.kind == TaskSnackbarKind.MADE_SMALLER
    val longUndo = sb?.kind == TaskSnackbarKind.STEPS_REPLACED || sb?.kind == TaskSnackbarKind.MADE_SMALLER
    UndoSnackbarHost(
        message = message,
        messageKey = sb?.id,
        actionLabel = if (undoable) stringResource(Res.string.action_undo) else null,
        onAction = { onEvent(TaskDetailEvent.Undo) },
        onDismissed = { onEvent(TaskDetailEvent.SnackbarDismissed) },
        tag = "task_snackbar",
        durationMillis = if (longUndo) 10_000 else UndoDurationMillis,
        modifier = modifier,
    )
}

/** Speaks "{n} steps ready." once when generation finishes (plan §6.5.9 item 4). */
@Composable
private fun ReadyAnnouncer(count: Int?) {
    if (count == null) return
    val text = pluralStringResource(Res.plurals.task_steps_ready, count, count.toString())
    Box(
        Modifier.size(1.dp).testTag("task_ready_announcement").semantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = text
        },
    )
}
