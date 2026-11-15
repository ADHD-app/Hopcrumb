package app.hopcrumb.feature.task

import app.hopcrumb.feature.common.FinishLine
import androidx.compose.runtime.Immutable
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.DetailLevel
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TemplateId

/** Which body T1 shows (05 §3.1 T1 states). "All steps done" is HAS_STEPS with no step left to do. */
enum class TaskDetailMode { LOADING, NO_STEPS, GENERATING, PAUSED, HAS_STEPS }

/** Status line while steps are written (plan §6.5.9). */
enum class GenerationStage {
    /** "Writing your first step…" (no step yet). */
    FIRST_STEP,

    /** LOCAL cold start: "Waking up the helper…". */
    WAKING_HELPER,

    /** Step 1 is in, more are coming: "Writing the next steps…". */
    MORE_STEPS,

    /** After 10 s with no finished list: "Still writing. You can start step 1 now." (`Stage(STILL_WRITING)`). */
    STILL_WRITING,
}

/** The three starter chips of AC-F5-8 ("Make this smaller" on NONE or after an AI failure). */
enum class StarterChip { GET_WHAT_I_NEED, GO_TO_WHERE, TWO_MINUTES }

/** One step row. */
@Immutable
data class StepItem(
    val id: StepId,
    val text: String,
    /** The typed or generated guess (what the estimate sheet edits). */
    val estimateMin: Int?,
    val status: StepStatus,
    val editedByUser: Boolean = false,
    /** The guess adjusted by the user's real times when that differs from it (docs/plans/TIME_BLINDNESS.md). */
    val learnedMin: Int? = null,
) {
    /** What the chip and totals show. */
    val shownMin: Int? get() = learnedMin ?: estimateMin

    /** The chip adds "≈ you". */
    val learned: Boolean get() = learnedMin != null
}

/** NONE tier, no steps yet: the matched template (AC-F4-6, plan §6.5.6). */
@Immutable
data class TemplateSuggestion(
    val templateId: TemplateId,
    val name: String,
    /** First few step texts for the preview (the screen shows up to 3). */
    val previewSteps: List<String>,
    val stepCount: Int,
)

/**
 * "Make this smaller" in progress or just done (AC-F5-7/8). The new rows are ordinary entries of
 * [TaskDetailUiState.steps]; this only marks them.
 */
@Immutable
data class MakeSmallerUi(
    /** Ids of the replacement rows, in order. */
    val newStepIds: List<StepId>,
    /** AI tiers: replacements are still arriving (a skeleton row and "Making it smaller…" show). */
    val writing: Boolean,
    /** NONE tier or AI failure: show the three starter chips under the new rows. */
    val showStarterChips: Boolean,
)

enum class TaskSnackbarKind {
    /** "Step deleted." [Undo], 6 s (AC-F5-3). */
    STEP_DELETED,

    /** "New steps are in." [Undo], 10 s (AC-F4-5 Try again, AC-F4-4 detail change). */
    STEPS_REPLACED,

    /** "Step made smaller." [Undo], 10 s (AC-F5-7). */
    MADE_SMALLER,

    /** "{n} steps done. That counts." after Focus "End for now" (AC-F6-10); uses [TaskSnackbar.count]. */
    STEPS_DONE_COUNT,

    /**
     * The focus companion's goodbye after "End for now": "{n} steps done." (when n ≥ 1) and the end-for-now line at
     * [TaskSnackbar.doneLineIndex] (docs/plans/FOCUS_COMPANION.md §1 item 4).
     */
    COMPANION_BYE,

    /** F7 snackbar variant after "Mark done" (AC-F7-6); uses [TaskSnackbar.doneLineIndex] and the title. */
    TASK_DONE,
}

/** The routine a task repeats with; [clock] is the reminder time already formatted. */
@Immutable
data class RoutineLabel(val days: Int, val everyWeeks: Int, val clock: String?)

/** One snackbar; a new [id] shows a new bar. */
@Immutable
data class TaskSnackbar(
    val id: Long,
    val kind: TaskSnackbarKind,
    val count: Int = 0,
    val doneLineIndex: Int? = null,
)

/**
 * T1 Task detail. Everything the screen shows; the screen only adds ephemeral UI state (menus open, the notes
 * section expanded, a row being dragged, the cursor in the editing field).
 */
@Immutable
data class TaskDetailUiState(
    val taskId: TaskId,
    /** "Repeats: Weekdays · at 7:30" for a routine's occurrence (docs/plans/ROUTINES.md R3); null for a one-off task. */
    val repeats: RoutineLabel? = null,
    /** "Repeat…" is offered (routines are available and the task has steps). */
    val canRepeat: Boolean = false,
    /** The Repeat sheet while it is open. */
    val repeatSheet: app.hopcrumb.feature.routines.RepeatSheetUiState? = null,
    val mode: TaskDetailMode = TaskDetailMode.LOADING,
    val title: String = "",
    val notes: String = "",
    /** Formatted date of the source dump ("12 Nov"); null hides "From your dump on {date}". */
    val dumpDateLabel: String? = null,
    /** Resolved tier; the detail control and "Try again" show only on PLATFORM / LOCAL. */
    val tier: AiTier = AiTier.NONE,
    val detailLevel: DetailLevel = DetailLevel.REGULAR,
    /** Set when a detail change would replace edited steps: shows "Replace your edits with new steps?". */
    val pendingDetailLevel: DetailLevel? = null,
    val steps: List<StepItem> = emptyList(),
    /** Source of the list; null while there is no list. */
    val source: StepSource? = null,
    /** Template name for "Steps from a template: {name}". */
    val templateName: String? = null,
    /** NO_STEPS on NONE: the suggested template. */
    val templateSuggestion: TemplateSuggestion? = null,
    val generationStage: GenerationStage = GenerationStage.FIRST_STEP,
    /** The AI fallback notice (AC-F4-10). */
    val showFallbackNotice: Boolean = false,
    /** The step being edited in place; null = none. Editing is ignored while GENERATING. */
    val editingStepId: StepId? = null,
    /** Shows the "Write my own steps" hint in the empty editing row (AC-F4-7). */
    val writingOwnSteps: Boolean = false,
    val makeSmaller: MakeSmallerUi? = null,
    /** At least one step was started or done, or a focus session is paused: label "Continue". */
    val hasProgress: Boolean = false,
    /** Set once when generation finishes: the screen reader hears "{n} steps ready." (plan §6.5.9 item 4). */
    val readyAnnouncementCount: Int? = null,
    val snackbar: TaskSnackbar? = null,
    /** Non-null shows the T2 sheet. */
    val templatePicker: TemplatePickerUiState? = null,
    /** Non-null shows the estimate sheet. */
    val estimatePicker: EstimatePickerUiState? = null,
    /** "Done around 4:35" next to the total (docs/plans/TIME_BLINDNESS.md §4.3); null hides it. */
    val finish: FinishLine? = null,
) {
    val isAiTier: Boolean get() = tier != AiTier.NONE
    val isAiWritten: Boolean get() = source == StepSource.AI_PLATFORM || source == StepSource.AI_LOCAL
    val atStepLimit: Boolean get() = steps.size >= MAX_STEPS
    val allStepsDone: Boolean get() = steps.isNotEmpty() && steps.all { it.status == StepStatus.DONE }
    val hasStepToDo: Boolean get() = steps.any { it.status != StepStatus.DONE }

    /** Minutes left over steps not done; [totalIsPartial] adds the "+" (AC-F4-8). */
    val totalMinutes: Int get() = steps.filter { it.status != StepStatus.DONE }.sumOf { it.shownMin ?: 0 }
    val totalIsPartial: Boolean get() = steps.any { it.status != StepStatus.DONE && it.shownMin == null }

    companion object {
        /** AC-F5-11. */
        const val MAX_STEPS = 30
        const val MAX_STEP_CHARS = 140
        const val MAX_TITLE_CHARS = 120
        const val MAX_NOTES_CHARS = 500
    }
}

/** Every user action on T1. Sheet events arrive wrapped. */
sealed interface TaskDetailEvent {
    data object Back : TaskDetailEvent
    data class TitleChanged(val title: String) : TaskDetailEvent
    data class NotesChanged(val notes: String) : TaskDetailEvent
    /** "From your dump on {date}". */
    data object OpenDump : TaskDetailEvent
    /** The VM sets `pendingDetailLevel` instead of regenerating when edited steps would be lost. */
    data class DetailLevelSelected(val level: DetailLevel) : TaskDetailEvent
    data object ReplaceEditsConfirmed : TaskDetailEvent
    /** "Keep mine" or dialog dismissed. */
    data object ReplaceEditsDismissed : TaskDetailEvent

    // No steps / generation
    data object BreakItDown : TaskDetailEvent
    data object UseSuggestedTemplate : TaskDetailEvent
    /** "Pick another template" and the overflow "Pick a template". */
    data object OpenTemplatePicker : TaskDetailEvent
    data object WriteOwnSteps : TaskDetailEvent
    data object CancelGeneration : TaskDetailEvent
    /** "Paused. [Finish writing steps]". */
    data object FinishWritingSteps : TaskDetailEvent
    /** [Start] / [Continue] / [Start step 1]. */
    data object Start : TaskDetailEvent

    // Steps (F5)
    data class ToggleStepDone(val stepId: StepId) : TaskDetailEvent
    data class EditStep(val stepId: StepId) : TaskDetailEvent
    /** Autosave of the editing row (≤ 140 characters). */
    data class StepTextChanged(val stepId: StepId, val text: String) : TaskDetailEvent
    /** Editing ends (Done button or focus left). Ignore when [stepId] is no longer the editing step. */
    data class StepEditDone(val stepId: StepId) : TaskDetailEvent
    /**
     * Enter inside a step (AC-F5-6): [text] is the full text without the line break; the step keeps
     * `text[0, cursor)` and a new step below gets `text[cursor, end)` and becomes the editing step.
     */
    data class SplitStepAt(val stepId: StepId, val text: String, val cursor: Int) : TaskDetailEvent
    /** Add an empty step and edit it; [afterStepId] null = at the end (AC-F5-2). */
    data class AddStep(val afterStepId: StepId?) : TaskDetailEvent
    data class DeleteStep(val stepId: StepId) : TaskDetailEvent
    /** Reorder by drag or by Move up / Move down ([toIndex] is the new 0-based position). */
    data class MoveStep(val stepId: StepId, val toIndex: Int) : TaskDetailEvent
    data class MergeWithNext(val stepId: StepId) : TaskDetailEvent
    data class MakeSmaller(val stepId: StepId) : TaskDetailEvent
    data class StarterChipTapped(val chip: StarterChip) : TaskDetailEvent
    data class OpenEstimatePicker(val stepId: StepId) : TaskDetailEvent

    // Snackbar
    data object Undo : TaskDetailEvent
    data object SnackbarDismissed : TaskDetailEvent

    // Overflow menu
    data object RemindMe : TaskDetailEvent
    data object SplitIntoTasks : TaskDetailEvent
    data object TryAgain : TaskDetailEvent
    data object SaveAsTemplate : TaskDetailEvent
    data object MarkTaskDone : TaskDetailEvent
    data object LetGo : TaskDetailEvent

    /** Overflow → "Repeat…" (docs/plans/ROUTINES.md R3). */
    data object OpenRepeat : TaskDetailEvent

    /** Actions inside the Repeat sheet. */
    data class Repeat(val event: app.hopcrumb.feature.routines.RepeatEvent) : TaskDetailEvent
    data object ReportSteps : TaskDetailEvent

    // Sheets
    data class TemplatePicker(val event: TemplatePickerEvent) : TaskDetailEvent
    data class EstimatePicker(val event: EstimatePickerEvent) : TaskDetailEvent
}
