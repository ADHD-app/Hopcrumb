package app.hopcrumb.feature.task

import app.hopcrumb.feature.routines.reduce

import app.hopcrumb.core.domain.logic.EstimateAdjuster
import app.hopcrumb.core.domain.model.TimingFactors
import app.hopcrumb.core.domain.usecase.ObserveTiming
import app.hopcrumb.feature.common.finishLine
import kotlin.math.abs
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.task_starter_get
import app.hopcrumb.core.designsystem.resources.task_starter_go
import app.hopcrumb.core.designsystem.resources.task_starter_two
import app.hopcrumb.core.domain.ai.StageKind
import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.logic.TaskRules
import app.hopcrumb.core.domain.logic.TaskRules.touched
import app.hopcrumb.core.domain.model.AiFailure
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.CelebrationLevel
import app.hopcrumb.core.domain.model.DetailLevel
import app.hopcrumb.core.domain.model.FocusSession
import app.hopcrumb.core.domain.model.Step
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.Task
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.model.Template
import app.hopcrumb.core.domain.model.TemplateOrigin
import app.hopcrumb.core.domain.port.AiStatusRepository
import app.hopcrumb.core.domain.port.BrainDumpRepository
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.FocusSessionRepository
import app.hopcrumb.core.domain.port.LocalTimeCalculator
import app.hopcrumb.core.domain.port.PurchaseRepository
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TemplateRepository
import app.hopcrumb.core.domain.usecase.AddStep
import app.hopcrumb.core.domain.usecase.AddStepResult
import app.hopcrumb.core.domain.usecase.ApplyTemplate
import app.hopcrumb.core.domain.usecase.BreakDownTask
import app.hopcrumb.core.domain.usecase.BreakdownProgress
import app.hopcrumb.core.domain.usecase.CompleteTask
import app.hopcrumb.core.domain.usecase.DeleteStep
import app.hopcrumb.core.domain.usecase.EditStep
import app.hopcrumb.core.domain.usecase.LetGoTask
import app.hopcrumb.core.domain.usecase.MakeSmallerProgress
import app.hopcrumb.core.domain.usecase.MakeStepSmaller
import app.hopcrumb.core.domain.usecase.MatchTemplate
import app.hopcrumb.core.domain.usecase.MergeWithNext
import app.hopcrumb.core.domain.usecase.ReorderStep
import app.hopcrumb.core.domain.usecase.SaveAsTemplate
import app.hopcrumb.core.domain.usecase.SetEstimate
import app.hopcrumb.core.domain.usecase.SplitStepAtCursor
import app.hopcrumb.core.domain.usecase.StepListSnapshot
import app.hopcrumb.core.domain.usecase.ToggleStepDone
import app.hopcrumb.core.domain.usecase.UndoStepChange
import app.hopcrumb.core.domain.usecase.WriteOwnSteps
import app.hopcrumb.feature.common.AppContact
import app.hopcrumb.feature.common.AppScope
import app.hopcrumb.feature.common.DoneLineRotation
import app.hopcrumb.feature.common.UiMessage
import app.hopcrumb.feature.common.UiMessageRelay
import app.hopcrumb.feature.common.shortDate
import app.hopcrumb.feature.navigation.Focus
import app.hopcrumb.feature.navigation.NavAction
import app.hopcrumb.feature.navigation.NavEffects
import app.hopcrumb.feature.navigation.ReviewTasks
import app.hopcrumb.feature.navigation.TaskDetail
import app.hopcrumb.platform.ExternalActions
import app.hopcrumb.platform.Haptics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.getString

/** The use cases T1 drives, grouped so the constructor stays readable. */
class TaskDetailUseCases(
    val matchTemplate: MatchTemplate,
    val applyTemplate: ApplyTemplate,
    val writeOwnSteps: WriteOwnSteps,
    val breakDownTask: BreakDownTask,
    val editStep: EditStep,
    val addStep: AddStep,
    val deleteStep: DeleteStep,
    val reorderStep: ReorderStep,
    val mergeWithNext: MergeWithNext,
    val splitStepAtCursor: SplitStepAtCursor,
    val makeStepSmaller: MakeStepSmaller,
    val setEstimate: SetEstimate,
    val toggleStepDone: ToggleStepDone,
    val undoStepChange: UndoStepChange,
    val completeTask: CompleteTask,
    val letGoTask: LetGoTask,
    val saveAsTemplate: SaveAsTemplate,
)

/**
 * T1 Task detail (F4, F5). Task, steps and the focus session come from Room; everything the user is in the middle of
 * (an edit not saved yet, an empty new row, the manual "Make this smaller" rows, sheets, snackbars) is local.
 *
 * Empty rows: the domain never stores a blank step, so "Add a step", "Write my own steps" and the manual
 * "Make this smaller" editor show local draft rows that become real steps once they have text.
 */
class TaskDetailViewModel(
    private val key: TaskDetail,
    private val tasks: TaskRepository,
    private val sessions: FocusSessionRepository,
    private val templates: TemplateRepository,
    private val dumps: BrainDumpRepository,
    private val aiStatus: AiStatusRepository,
    private val purchases: PurchaseRepository,
    private val settings: SettingsRepository,
    private val localTime: LocalTimeCalculator,
    private val clock: Clock,
    private val useCases: TaskDetailUseCases,
    private val relay: UiMessageRelay,
    private val doneLines: DoneLineRotation,
    private val externalActions: ExternalActions,
    private val haptics: Haptics,
    private val appScope: AppScope,
    private val timing: ObserveTiming,
    /** Routines (docs/plans/ROUTINES.md R3); null leaves "Repeat…" out (tests that do not need it). */
    private val routines: app.hopcrumb.core.domain.port.RoutineRepository? = null,
    private val saveRoutine: app.hopcrumb.core.domain.usecase.SaveRoutine? = null,
    private val stopRoutine: app.hopcrumb.core.domain.usecase.StopRoutine? = null,
) : ViewModel() {
    private val taskId = TaskId(key.taskId)
    private val repeatSheet = MutableStateFlow<app.hopcrumb.feature.routines.RepeatSheetUiState?>(null)
    private val nav = NavEffects()
    val navigation: Flow<NavAction> = nav.actions

    private val local = MutableStateFlow(Local())
    private val suggestion = MutableStateFlow<TemplateSuggestion?>(null)
    private val dumpDate = MutableStateFlow<String?>(null)
    private val reminder = MutableStateFlow(false)

    /** Bumped every 30 s while the screen is visible so "done around …" follows the clock (AC-V2-2-3). */
    private val minuteTick = MutableStateFlow(0)
    private var tickJob: Job? = null

    /** True shows R1 for this task. */
    val reminderOpen: StateFlow<Boolean> = reminder.asStateFlow()

    private val data: StateFlow<TaskData?> = combine(
        tasks.observeTask(taskId),
        tasks.observeSteps(taskId),
        sessions.observeActive(taskId),
    ) { task, steps, session -> TaskData(task, StepRules.sorted(steps), session) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val catalog: StateFlow<List<Template>> = templates.observeAll()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val uiState: StateFlow<TaskDetailUiState> = combine(
        data,
        local,
        aiStatus.activeTier,
        catalog,
        combine(suggestion, dumpDate, purchases.entitlement, timing(), minuteTick) { s, d, e, f, _ -> Extras(s, d, e.plus, f) },
    ) { d, l, tier, templateList, x -> buildState(d, l, tier, templateList, x.suggestion, x.dumpDate, x.plus, x.factors) }
        .let { base -> combine(base, routineLabel(), repeatSheet) { s, label, sheet ->
            s.copy(repeats = label, repeatSheet = sheet, canRepeat = routines != null && s.steps.isNotEmpty())
        } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, TaskDetailUiState(taskId))

    /** The routine of this task, as the header shows it; follows edits and "Stop repeating". */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun routineLabel(): Flow<RoutineLabel?> {
        val repo = routines ?: return kotlinx.coroutines.flow.flowOf(null)
        return combine(tasks.observeTask(taskId), repo.observeActive()) { task, active ->
            val r = active.firstOrNull { it.id == task?.routineId } ?: return@combine null
            RoutineLabel(r.rule.days, r.rule.everyWeeks, r.reminderMinute?.let { clockText(it) })
        }
    }

    private fun clockText(minute: Int) = app.hopcrumb.core.domain.logic.FinishTimeCalculator.clockText(minute, localTime.is24HourClock())

    private fun openRepeat() = op {
        val task = tasks.getTask(taskId) ?: return@op
        val routine = task.routineId?.let { routines?.get(it) }?.takeIf { it.archivedAt == null }
        repeatSheet.value = app.hopcrumb.feature.routines.RepeatSheetUiState(
            days = routine?.rule?.days ?: app.hopcrumb.core.domain.model.RecurrenceRule.ALL,
            everyWeeks = routine?.rule?.everyWeeks ?: 1,
            reminderMinute = routine?.reminderMinute,
            clock = routine?.reminderMinute?.let { clockText(it) },
            autoAdvance = routine?.autoAdvance ?: false,
            existing = routine != null,
        )
    }

    private fun onRepeat(event: app.hopcrumb.feature.routines.RepeatEvent) {
        val sheet = repeatSheet.value ?: return
        when (event) {
            app.hopcrumb.feature.routines.RepeatEvent.Dismiss -> repeatSheet.value = null
            app.hopcrumb.feature.routines.RepeatEvent.Save -> op {
                flushNow()
                repeatSheet.value = null
                saveRoutine?.invoke(
                    taskId,
                    app.hopcrumb.core.domain.usecase.RepeatChoice(sheet.days, sheet.everyWeeks, sheet.reminderMinute, sheet.autoAdvance),
                )
            }
            app.hopcrumb.feature.routines.RepeatEvent.Stop -> op {
                repeatSheet.value = null
                tasks.getTask(taskId)?.routineId?.let { stopRoutine?.invoke(it) }
            }
            else -> {
                val next = sheet.reduce(event)
                repeatSheet.value = next.copy(clock = next.reminderMinute?.let { clockText(it) })
            }
        }
    }

    private data class Extras(val suggestion: TemplateSuggestion?, val dumpDate: String?, val plus: Boolean, val factors: TimingFactors)

    private val ops = Mutex()
    private var breakdownJob: Job? = null
    private var titleJob: Job? = null
    private var notesJob: Job? = null
    private var stepTextJob: Job? = null
    private var pendingStepText: Pair<StepId, String>? = null
    private var pendingTitle: String? = null
    private var pendingNotes: String? = null
    private var undoSnapshot: StepListSnapshot? = null
    private var nextDraft = 0
    private var nextSnackbar = 0L
    private var seenTask = false

    init {
        viewModelScope.launch { firstLoad() }
        viewModelScope.launch {
            data.collect { d ->
                if (d == null) return@collect
                if (d.task != null) seenTask = true
                val gone = d.task == null || d.task.status == TaskStatus.ARCHIVED
                if (seenTask && gone) nav.send(NavAction.Back)
            }
        }
        viewModelScope.launch {
            relay.messages.collect {
                while (true) {
                    val m = relay.take { m ->
                        (m is UiMessage.StepsDone && m.taskId == taskId) || (m is UiMessage.MakeSmaller && m.taskId == taskId)
                    } ?: break
                    when (m) {
                        is UiMessage.StepsDone -> if (m.companionLine != null) {
                            showSnackbar(TaskSnackbarKind.COMPANION_BYE, count = m.count, doneLine = m.companionLine)
                        } else {
                            showSnackbar(TaskSnackbarKind.STEPS_DONE_COUNT, count = m.count)
                        }
                        is UiMessage.MakeSmaller -> openManualSmaller(m.stepId)
                        else -> Unit
                    }
                }
            }
        }
    }

    private suspend fun firstLoad() {
        val task = tasks.getTask(taskId) ?: return
        task.brainDumpId?.let { id -> dumps.get(id)?.let { dumpDate.value = localTime.shortDate(it.createdAt) } }
        refreshSuggestion(task.title)
        if (key.autoBreakdown && tasks.getSteps(taskId).isEmpty()) runBreakdown(detail = null, keepFirst = false, replacing = false)
    }

    private suspend fun refreshSuggestion(title: String) {
        val template = useCases.matchTemplate(title) ?: return run { suggestion.value = null }
        suggestion.value = TemplateSuggestion(
            templateId = template.id,
            name = template.name,
            previewSteps = template.steps.take(3).map { it.text },
            stepCount = template.steps.size,
        )
    }

    // ── State ──────────────────────────────────────────────────────────────────────────────────────

    private fun buildState(
        d: TaskData?,
        l: Local,
        tier: AiTier,
        templateList: List<Template>,
        sugg: TemplateSuggestion?,
        date: String?,
        plus: Boolean,
        factors: TimingFactors,
    ): TaskDetailUiState {
        val task = d?.task ?: return TaskDetailUiState(taskId)
        val real = d.steps
        val items = displaySteps(real, l, factors)
        val mode = when {
            l.generating -> TaskDetailMode.GENERATING
            l.paused -> TaskDetailMode.PAUSED
            items.isEmpty() -> TaskDetailMode.NO_STEPS
            else -> TaskDetailMode.HAS_STEPS
        }
        val templateName = task.templateId?.let { id -> templateList.firstOrNull { it.id == id }?.name } ?: l.generatedTemplateName
        return TaskDetailUiState(
            taskId = taskId,
            mode = mode,
            title = l.titleDraft ?: task.title,
            notes = l.notesDraft ?: task.notes.orEmpty(),
            dumpDateLabel = date,
            tier = tier,
            detailLevel = task.detailLevel,
            pendingDetailLevel = l.pendingDetail,
            steps = items,
            source = StepRules.sourceLabel(real),
            templateName = templateName,
            templateSuggestion = if (tier == AiTier.NONE && real.isEmpty()) sugg else null,
            generationStage = l.stage,
            showFallbackNotice = l.showFallbackNotice,
            editingStepId = if (mode == TaskDetailMode.GENERATING) null else l.editingStepId,
            writingOwnSteps = l.writingOwnSteps,
            makeSmaller = l.makeSmaller,
            hasProgress = real.any { it.status == StepStatus.DONE } || d.session != null,
            readyAnnouncementCount = l.readyCount,
            snackbar = l.snackbar,
            templatePicker = l.pickerQuery?.let { pickerState(it, templateList, plus) },
            estimatePicker = l.estimateFor?.let { id ->
                real.firstOrNull { it.id == id }?.let { step ->
                    val factor = factors.factorFor(step.source)?.takeIf { abs(it - 1.0) >= SHOWN_FACTOR_DELTA }
                    EstimatePickerUiState(id, step.estimateMin, factor)
                }
            },
            finish = if (mode == TaskDetailMode.HAS_STEPS) {
                localTime.finishLine(clock.nowMs(), EstimateAdjuster.remainingMinutes(real, factors))
            } else {
                null
            },
        )
    }

    private fun displaySteps(real: List<Step>, l: Local, factors: TimingFactors): List<StepItem> {
        val out = mutableListOf<StepItem>()
        val byAnchor = l.drafts.groupBy { it.anchor }
        for (step in real) {
            val text = if (l.editingStepId == step.id && l.editingText != null) l.editingText else step.text
            val estimate = EstimateAdjuster.adjust(step, factors)
            out += StepItem(
                step.id, text, step.estimateMin, step.status, step.editedByUser,
                learnedMin = estimate?.takeIf { it.learned }?.minutes,
            )
            byAnchor[step.id]?.forEach { out += it.toItem() }
        }
        // Drafts whose anchor is gone or null go to the end.
        val realIds = real.map { it.id }.toSet()
        l.drafts.filter { it.anchor == null || it.anchor !in realIds }.forEach { out += it.toItem() }
        return out
    }

    private fun pickerState(query: String, list: List<Template>, plus: Boolean): TemplatePickerUiState {
        val q = query.trim().lowercase()
        fun matches(t: Template) = q.isEmpty() || t.name.lowercase().contains(q)
        fun item(t: Template) = TemplateItem(
            id = t.id,
            name = t.name,
            stepCount = t.steps.size,
            totalMinutes = t.steps.mapNotNull { it.estimateMin }.takeIf { it.isNotEmpty() }?.sum(),
        )
        val free = list.filter { (it.origin == TemplateOrigin.BUILT_IN_FREE || (plus && it.origin == TemplateOrigin.BUILT_IN_PLUS)) && matches(it) }
        val own = list.filter { it.origin == TemplateOrigin.USER && matches(it) }
        val locked = if (plus) {
            emptyList()
        } else {
            list.filter { it.origin == TemplateOrigin.BUILT_IN_PLUS && matches(it) }
                .groupBy { it.packId ?: "plus" }
                .map { (packId, ts) -> LockedPackItem(packId, packId, ts.map { it.name }) }
        }
        return TemplatePickerUiState(query, free.map(::item), own.map(::item), locked)
    }

    // ── Lifecycle from the entry ───────────────────────────────────────────────────────────────────

    fun onStart() {
        tickJob?.cancel()
        tickJob = viewModelScope.launch {
            while (true) {
                delay(MINUTE_TICK_MS)
                minuteTick.update { it + 1 }
            }
        }
    }

    fun onStop() {
        tickJob?.cancel()
        flush()
    }

    // ── Events ─────────────────────────────────────────────────────────────────────────────────────

    fun onEvent(event: TaskDetailEvent) {
        when (event) {
            TaskDetailEvent.Back -> {
                flush()
                nav.send(NavAction.Back)
            }
            is TaskDetailEvent.TitleChanged -> titleChanged(event.title)
            is TaskDetailEvent.NotesChanged -> notesChanged(event.notes)
            // The dump text is not a screen of its own in v1.0.
            TaskDetailEvent.OpenDump -> Unit
            is TaskDetailEvent.DetailLevelSelected -> detailSelected(event.level)
            TaskDetailEvent.ReplaceEditsConfirmed -> {
                val level = local.value.pendingDetail ?: return
                local.update { it.copy(pendingDetail = null) }
                runBreakdown(level, keepFirst = false, replacing = true)
            }
            TaskDetailEvent.ReplaceEditsDismissed -> local.update { it.copy(pendingDetail = null) }
            TaskDetailEvent.BreakItDown -> runBreakdown(null, keepFirst = false, replacing = false)
            TaskDetailEvent.UseSuggestedTemplate -> {
                val id = uiState.value.templateSuggestion?.templateId ?: return
                op { applyTemplateWithUndo(id) }
            }
            TaskDetailEvent.OpenTemplatePicker -> local.update { it.copy(pickerQuery = "") }
            TaskDetailEvent.WriteOwnSteps -> op { writeOwn() }
            TaskDetailEvent.CancelGeneration -> {
                breakdownJob?.cancel()
                local.update { it.copy(generating = false) }
            }
            TaskDetailEvent.FinishWritingSteps -> op {
                val d = data.value ?: return@op
                val first = d.steps.firstOrNull()
                val started = first != null && (first.status == StepStatus.DONE || d.session?.currentStepId == first.id)
                runBreakdown(null, keepFirst = started, replacing = false)
            }
            TaskDetailEvent.Start -> {
                flush()
                nav.send(NavAction.Push(Focus(taskId.value)))
            }
            is TaskDetailEvent.ToggleStepDone -> op { toggle(event.stepId) }
            is TaskDetailEvent.EditStep -> op {
                commitEditing()
                val text = data.value?.steps?.firstOrNull { it.id == event.stepId }?.text
                    ?: local.value.drafts.firstOrNull { it.id == event.stepId }?.text
                    ?: return@op
                local.update { it.copy(editingStepId = event.stepId, editingText = text) }
            }
            is TaskDetailEvent.StepTextChanged -> stepTextChanged(event.stepId, event.text)
            is TaskDetailEvent.StepEditDone -> op {
                if (local.value.editingStepId == event.stepId) editDone(event.stepId)
            }
            is TaskDetailEvent.SplitStepAt -> op { splitAt(event.stepId, event.text, event.cursor) }
            is TaskDetailEvent.AddStep -> op {
                commitEditing()
                addDraft(anchor = event.afterStepId)
            }
            is TaskDetailEvent.DeleteStep -> op { delete(event.stepId) }
            is TaskDetailEvent.MoveStep -> op {
                commitEditing()
                useCases.reorderStep(taskId, event.stepId, event.toIndex)
            }
            is TaskDetailEvent.MergeWithNext -> op {
                commitEditing()
                useCases.mergeWithNext(taskId, event.stepId)
            }
            is TaskDetailEvent.MakeSmaller -> makeSmaller(event.stepId)
            is TaskDetailEvent.StarterChipTapped -> op { starterChip(event.chip) }
            is TaskDetailEvent.OpenEstimatePicker -> {
                if (data.value?.steps?.any { it.id == event.stepId } == true) local.update { it.copy(estimateFor = event.stepId) }
            }
            TaskDetailEvent.Undo -> op {
                val snapshot = undoSnapshot ?: return@op
                undoSnapshot = null
                local.update { it.copy(snackbar = null) }
                useCases.undoStepChange(snapshot)
            }
            TaskDetailEvent.SnackbarDismissed -> {
                undoSnapshot = null
                local.update { it.copy(snackbar = null) }
            }
            TaskDetailEvent.RemindMe -> reminder.value = true
            TaskDetailEvent.SplitIntoTasks -> {
                flush()
                nav.send(NavAction.Push(ReviewTasks(fromTaskId = taskId.value)))
            }
            TaskDetailEvent.TryAgain -> runBreakdown(null, keepFirst = false, replacing = true)
            TaskDetailEvent.SaveAsTemplate -> op { useCases.saveAsTemplate(taskId) }
            TaskDetailEvent.MarkTaskDone -> op { markDone() }
            TaskDetailEvent.OpenRepeat -> openRepeat()
            is TaskDetailEvent.Repeat -> onRepeat(event.event)
            TaskDetailEvent.LetGo -> op {
                flushNow()
                if (useCases.letGoTask(taskId)) {
                    relay.post(UiMessage.LetGo(taskId))
                    nav.send(NavAction.PopToHome)
                }
            }
            TaskDetailEvent.ReportSteps -> reportSteps()
            is TaskDetailEvent.TemplatePicker -> when (val e = event.event) {
                is TemplatePickerEvent.QueryChanged -> local.update { it.copy(pickerQuery = e.query) }
                is TemplatePickerEvent.TemplateChosen -> {
                    local.update { it.copy(pickerQuery = null) }
                    op { applyTemplateWithUndo(e.templateId) }
                }
                // Plus packs are not in this build.
                is TemplatePickerEvent.LockedPackTapped -> Unit
                TemplatePickerEvent.Dismiss -> local.update { it.copy(pickerQuery = null) }
            }
            is TaskDetailEvent.EstimatePicker -> when (val e = event.event) {
                is EstimatePickerEvent.MinutesChosen -> {
                    local.update { it.copy(estimateFor = null) }
                    op { useCases.setEstimate(taskId, e.stepId, e.minutes) }
                }
                EstimatePickerEvent.Dismiss -> local.update { it.copy(estimateFor = null) }
            }
        }
    }

    fun dismissReminder() {
        reminder.value = false
    }

    // ── Title and notes (autosave, no Save button) ────────────────────────────────────────────────

    private fun titleChanged(title: String) {
        local.update { it.copy(titleDraft = title) }
        pendingTitle = title
        titleJob?.cancel()
        titleJob = viewModelScope.launch {
            delay(SAVE_DEBOUNCE_MS)
            saveTitleAndNotes()
        }
    }

    private fun notesChanged(notes: String) {
        val capped = notes.take(TaskRules.MAX_NOTES_CHARS)
        local.update { it.copy(notesDraft = capped) }
        pendingNotes = capped
        notesJob?.cancel()
        notesJob = viewModelScope.launch {
            delay(SAVE_DEBOUNCE_MS)
            saveTitleAndNotes()
        }
    }

    private suspend fun saveTitleAndNotes() {
        val title = pendingTitle?.let(TaskRules::cleanTitle)?.takeIf { it.isNotEmpty() }
        val notes = pendingNotes
        pendingTitle = null
        pendingNotes = null
        if (title == null && notes == null) return
        val task = tasks.getTask(taskId) ?: return
        val updated = task.copy(
            title = title ?: task.title,
            notes = if (notes != null) notes.trim().ifEmpty { null } else task.notes,
        )
        if (updated != task) tasks.upsertTask(updated.touched(clock.nowMs()))
        if (title != null && title != task.title) refreshSuggestion(title)
    }

    // ── Breakdown ─────────────────────────────────────────────────────────────────────────────────

    private fun detailSelected(level: DetailLevel) {
        val d = data.value ?: return
        if (d.task?.detailLevel == level && d.steps.isNotEmpty()) return
        if (d.steps.any { it.editedByUser }) {
            local.update { it.copy(pendingDetail = level) }
        } else {
            runBreakdown(level, keepFirst = false, replacing = d.steps.isNotEmpty())
        }
    }

    private fun runBreakdown(detail: DetailLevel?, keepFirst: Boolean, replacing: Boolean) {
        breakdownJob?.cancel()
        local.update {
            it.copy(
                generating = true, paused = false, stage = GenerationStage.FIRST_STEP, showFallbackNotice = false,
                readyCount = null, editingStepId = null, editingText = null, drafts = emptyList(), makeSmaller = null,
            )
        }
        breakdownJob = viewModelScope.launch {
            var previous: StepListSnapshot? = null
            var saved = 0
            try {
                useCases.breakDownTask(taskId, detail, keepFirst).collect { p ->
                    when (p) {
                        is BreakdownProgress.Started -> previous = p.previous
                        is BreakdownProgress.Stage -> local.update { it.copy(stage = p.kind.toUi(saved > 0)) }
                        is BreakdownProgress.StepSaved -> {
                            saved++
                            local.update { if (it.stage == GenerationStage.FIRST_STEP) it.copy(stage = GenerationStage.MORE_STEPS) else it }
                        }
                        is BreakdownProgress.Restarted -> Unit
                        is BreakdownProgress.Finished -> {
                            val count = tasks.getSteps(taskId).size
                            local.update {
                                it.copy(
                                    generating = false,
                                    showFallbackNotice = p.fellBack && p.tier != AiTier.NONE,
                                    generatedTemplateName = p.templateName,
                                    readyCount = count,
                                )
                            }
                            val before = previous
                            if (replacing && before != null && before.steps.isNotEmpty()) {
                                undoSnapshot = before
                                showSnackbar(TaskSnackbarKind.STEPS_REPLACED)
                            }
                        }
                        is BreakdownProgress.Stopped -> local.update {
                            it.copy(generating = false, paused = p.reason == AiFailure.NOT_FOREGROUND)
                        }
                    }
                }
            } finally {
                local.update { it.copy(generating = false) }
            }
        }
    }

    private fun StageKind.toUi(hasSteps: Boolean): GenerationStage = when (this) {
        StageKind.WAKING_UP -> GenerationStage.WAKING_HELPER
        StageKind.WRITING -> if (hasSteps) GenerationStage.MORE_STEPS else GenerationStage.FIRST_STEP
        StageKind.STILL_WRITING -> GenerationStage.STILL_WRITING
    }

    private suspend fun applyTemplateWithUndo(templateId: app.hopcrumb.core.domain.model.TemplateId) {
        commitEditing()
        val snapshot = useCases.applyTemplate(taskId, templateId) ?: return
        local.update { it.copy(drafts = emptyList(), makeSmaller = null, writingOwnSteps = false, showFallbackNotice = false) }
        if (snapshot.steps.isNotEmpty()) {
            undoSnapshot = snapshot
            showSnackbar(TaskSnackbarKind.STEPS_REPLACED)
        }
    }

    private suspend fun writeOwn() {
        commitEditing()
        val snapshot = useCases.writeOwnSteps(taskId) ?: return
        if (snapshot.steps.isNotEmpty()) {
            undoSnapshot = snapshot
            showSnackbar(TaskSnackbarKind.STEPS_REPLACED)
        }
        local.update { it.copy(drafts = emptyList(), makeSmaller = null, showFallbackNotice = false) }
        addDraft(anchor = null)
        local.update { it.copy(writingOwnSteps = true) }
    }

    // ── Step editing ──────────────────────────────────────────────────────────────────────────────

    private fun stepTextChanged(stepId: StepId, text: String) {
        val capped = text.take(StepRules.MAX_STEP_CHARS)
        val draft = local.value.drafts.firstOrNull { it.id == stepId }
        if (draft != null) {
            local.update { l -> l.copy(drafts = l.drafts.map { if (it.id == stepId) it.copy(text = capped) else it }) }
            if (draft.group == DraftGroup.NEW_STEP && capped.isNotBlank()) op { promote(stepId) }
            return
        }
        val target = promoted[stepId] ?: stepId
        local.update { if (it.editingStepId == target || it.editingStepId == stepId) it.copy(editingStepId = target, editingText = capped) else it }
        pendingStepText = target to capped
        stepTextJob?.cancel()
        stepTextJob = viewModelScope.launch {
            delay(SAVE_DEBOUNCE_MS)
            ops.withLock { savePendingStepText() }
        }
    }

    /** Draft ids that already became real steps, so late events for the draft reach the step. */
    private val promoted = mutableMapOf<StepId, StepId>()

    private suspend fun promote(draftId: StepId) {
        val draft = local.value.drafts.firstOrNull { it.id == draftId } ?: return
        if (draft.text.isBlank()) return
        val result = useCases.addStep(taskId, draft.text, afterStepId = draft.anchor?.takeIf { anchorIsReal(it) })
        when (result) {
            is AddStepResult.Added -> {
                promoted[draftId] = result.step.id
                val latest = local.value.drafts.firstOrNull { it.id == draftId }?.text ?: draft.text
                if (latest != draft.text) pendingStepText = result.step.id to latest
                local.update { l ->
                    l.copy(
                        drafts = l.drafts.filterNot { it.id == draftId }
                            .map { if (it.anchor == draftId) it.copy(anchor = result.step.id) else it },
                        editingStepId = if (l.editingStepId == draftId) result.step.id else l.editingStepId,
                        editingText = if (l.editingStepId == draftId) latest else l.editingText,
                    )
                }
                savePendingStepText()
            }
            AddStepResult.LimitReached, AddStepResult.Invalid -> Unit
        }
    }

    private fun anchorIsReal(id: StepId) = data.value?.steps?.any { it.id == id } == true

    private suspend fun savePendingStepText() {
        val (stepId, text) = pendingStepText ?: return
        pendingStepText = null
        if (text.isNotBlank()) useCases.editStep(taskId, stepId, text)
    }

    /** Ends the current edit: saves it, drops an empty new row, deletes a step whose text was cleared. */
    private suspend fun commitEditing() {
        val editing = local.value.editingStepId ?: return
        stepTextJob?.cancel()
        if (local.value.drafts.any { it.id == editing && it.group == DraftGroup.SMALLER }) {
            commitSmaller()
            return
        }
        val draft = local.value.drafts.firstOrNull { it.id == editing }
        if (draft != null) {
            if (draft.text.isBlank()) dropDraft(draft.id) else promote(draft.id)
        } else {
            val text = pendingStepText?.takeIf { it.first == editing }?.second ?: local.value.editingText
            pendingStepText = null
            if (text != null && text.isBlank()) {
                deleteReal(editing)
            } else if (text != null) {
                useCases.editStep(taskId, editing, text)
            }
        }
        local.update { it.copy(editingStepId = null, editingText = null, writingOwnSteps = false) }
    }

    private suspend fun editDone(stepId: StepId) {
        val draft = local.value.drafts.firstOrNull { it.id == stepId }
        if (draft?.group == DraftGroup.SMALLER) {
            val nextBlank = local.value.drafts.firstOrNull { it.group == DraftGroup.SMALLER && it.id != stepId && it.text.isBlank() }
            if (draft.text.isNotBlank() && nextBlank != null) {
                local.update { it.copy(editingStepId = nextBlank.id, editingText = nextBlank.text) }
            } else {
                commitSmaller()
            }
            return
        }
        commitEditing()
    }

    private fun addDraft(anchor: StepId?, text: String = "", group: DraftGroup = DraftGroup.NEW_STEP): StepId {
        val id = StepId("draft-${++nextDraft}")
        local.update {
            it.copy(drafts = it.drafts + DraftRow(id, anchor, text, group), editingStepId = id, editingText = text)
        }
        return id
    }

    private fun dropDraft(id: StepId) {
        local.update { l -> l.copy(drafts = l.drafts.filterNot { it.id == id }) }
    }

    private suspend fun splitAt(stepId: StepId, fullText: String, cursor: Int) {
        val at = cursor.coerceIn(0, fullText.length)
        val before = fullText.substring(0, at)
        val after = fullText.substring(at).trim()
        val draft = local.value.drafts.firstOrNull { it.id == stepId }
        if (draft != null) {
            local.update { l -> l.copy(drafts = l.drafts.map { if (it.id == stepId) it.copy(text = before) else it }) }
            val anchor = if (before.isBlank() || draft.group == DraftGroup.SMALLER) {
                stepId
            } else {
                promote(stepId)
                promoted[stepId] ?: stepId
            }
            val newId = addDraft(anchor = anchor, text = after, group = draft.group)
            if (draft.group == DraftGroup.NEW_STEP && after.isNotBlank()) promote(newId)
            return
        }
        stepTextJob?.cancel()
        pendingStepText = null
        useCases.editStep(taskId, stepId, fullText)
        when (val result = useCases.splitStepAtCursor(taskId, stepId, at)) {
            is AddStepResult.Added -> local.update { it.copy(editingStepId = result.step.id, editingText = result.step.text) }
            AddStepResult.Invalid -> {
                if (before.isNotBlank()) useCases.editStep(taskId, stepId, before)
                addDraft(anchor = stepId, text = after)
            }
            AddStepResult.LimitReached -> Unit
        }
    }

    private suspend fun delete(stepId: StepId) {
        if (local.value.drafts.any { it.id == stepId }) {
            dropDraft(stepId)
            if (local.value.editingStepId == stepId) local.update { it.copy(editingStepId = null, editingText = null) }
            return
        }
        if (local.value.editingStepId == stepId) {
            stepTextJob?.cancel()
            pendingStepText = null
            local.update { it.copy(editingStepId = null, editingText = null) }
        }
        deleteReal(stepId)
    }

    private suspend fun deleteReal(stepId: StepId) {
        val snapshot = useCases.deleteStep(taskId, stepId) ?: return
        undoSnapshot = snapshot
        showSnackbar(TaskSnackbarKind.STEP_DELETED)
    }

    private suspend fun toggle(stepId: StepId) {
        commitEditing()
        val before = data.value?.task?.status
        val status = useCases.toggleStepDone(taskId, stepId) ?: return
        if (status == TaskStatus.DONE && before != TaskStatus.DONE) {
            val current = settings.settings.first()
            if (current.haptics) haptics.taskDone()
            showSnackbar(TaskSnackbarKind.TASK_DONE, doneLine = if (current.celebration == CelebrationLevel.OFF) null else doneLines.nextIndex())
        } else if (status != TaskStatus.DONE && settings.settings.first().haptics) {
            haptics.stepDone()
        }
    }

    private suspend fun markDone() {
        flushNow()
        val summary = useCases.completeTask(taskId) ?: return
        val current = settings.settings.first()
        if (current.haptics) haptics.taskDone()
        val line = if (current.celebration == CelebrationLevel.OFF) null else doneLines.nextIndex()
        relay.post(UiMessage.TaskDone(taskId, summary.taskTitle, line))
        nav.send(NavAction.PopToHome)
    }

    // ── Make this smaller ─────────────────────────────────────────────────────────────────────────

    private fun makeSmaller(stepId: StepId) {
        op {
            commitEditing()
            local.update { it.copy(makeSmaller = MakeSmallerUi(listOf(stepId), writing = true, showStarterChips = false)) }
        }
        viewModelScope.launch {
            var outcome: MakeSmallerProgress? = null
            try {
                useCases.makeStepSmaller(taskId, stepId).collect { p ->
                    if (p is MakeSmallerProgress.Replaced || p is MakeSmallerProgress.Failed) outcome = p
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                outcome = MakeSmallerProgress.Failed(AiFailure.UNKNOWN)
            }
            ops.withLock {
                when (val o = outcome) {
                    is MakeSmallerProgress.Replaced -> {
                        local.update { it.copy(makeSmaller = null) }
                        undoSnapshot = o.previous
                        showSnackbar(TaskSnackbarKind.MADE_SMALLER)
                    }
                    // NONE tier or any AI failure: the manual editor, with no message (AC-F5-8).
                    else -> openManualSmallerLocked(stepId)
                }
            }
        }
    }

    private fun openManualSmaller(stepId: StepId) = op { openManualSmallerLocked(stepId) }

    private fun openManualSmallerLocked(stepId: StepId) {
        if (data.value?.steps?.none { it.id == stepId } == true) {
            local.update { it.copy(makeSmaller = null) }
            return
        }
        val first = StepId("draft-${++nextDraft}")
        val second = StepId("draft-${++nextDraft}")
        local.update {
            it.copy(
                drafts = it.drafts.filterNot { d -> d.group == DraftGroup.SMALLER } +
                    DraftRow(first, stepId, "", DraftGroup.SMALLER) + DraftRow(second, stepId, "", DraftGroup.SMALLER),
                makeSmaller = MakeSmallerUi(listOf(first, second), writing = false, showStarterChips = true),
                smallerTarget = stepId,
                editingStepId = first,
                editingText = "",
            )
        }
    }

    private suspend fun starterChip(chip: StarterChip) {
        val text = runCatching {
            getString(
                when (chip) {
                    StarterChip.GET_WHAT_I_NEED -> Res.string.task_starter_get
                    StarterChip.GO_TO_WHERE -> Res.string.task_starter_go
                    StarterChip.TWO_MINUTES -> Res.string.task_starter_two
                },
            )
        }.getOrNull() ?: return
        val l = local.value
        val smaller = l.drafts.filter { it.group == DraftGroup.SMALLER }
        val target = smaller.firstOrNull { it.id == l.editingStepId && it.text.isBlank() } ?: smaller.firstOrNull { it.text.isBlank() }
        if (target == null) {
            addDraftSmaller(text)
            return
        }
        local.update { s -> s.copy(drafts = s.drafts.map { if (it.id == target.id) it.copy(text = text) else it }) }
        val nextBlank = local.value.drafts.firstOrNull { it.group == DraftGroup.SMALLER && it.text.isBlank() }
        if (nextBlank != null) {
            local.update { it.copy(editingStepId = nextBlank.id, editingText = "") }
        } else {
            commitSmaller()
        }
    }

    private fun addDraftSmaller(text: String) {
        val target = local.value.smallerTarget ?: return
        val id = StepId("draft-${++nextDraft}")
        local.update {
            it.copy(
                drafts = it.drafts + DraftRow(id, target, text, DraftGroup.SMALLER),
                makeSmaller = it.makeSmaller?.let { ms -> ms.copy(newStepIds = ms.newStepIds + id) },
            )
        }
    }

    private suspend fun commitSmaller() {
        val l = local.value
        val target = l.smallerTarget
        val texts = l.drafts.filter { it.group == DraftGroup.SMALLER }.map { it.text }
        local.update {
            it.copy(
                drafts = it.drafts.filterNot { d -> d.group == DraftGroup.SMALLER },
                makeSmaller = null,
                smallerTarget = null,
                editingStepId = null,
                editingText = null,
            )
        }
        if (target == null) return
        val replaced = useCases.makeStepSmaller.replaceWith(taskId, target, texts) ?: return
        undoSnapshot = replaced.previous
        showSnackbar(TaskSnackbarKind.MADE_SMALLER)
    }

    // ── Other ─────────────────────────────────────────────────────────────────────────────────────

    private fun reportSteps() {
        val d = data.value ?: return
        val task = d.task ?: return
        val body = buildString {
            appendLine(task.title)
            d.steps.forEachIndexed { i, s -> appendLine("${i + 1}. ${s.text}") }
        }
        externalActions.email(AppContact.FEEDBACK_EMAIL, "Report these steps", body)
    }

    private fun showSnackbar(kind: TaskSnackbarKind, count: Int = 0, doneLine: Int? = null) {
        local.update { it.copy(snackbar = TaskSnackbar(++nextSnackbar, kind, count, doneLine)) }
    }

    /** Runs a step change after the previous one finished, so edits never interleave. */
    private fun op(block: suspend () -> Unit) {
        viewModelScope.launch { ops.withLock { block() } }
    }

    /** Saves pending title, notes and step text now (screen stopped, entry popped, before leaving). */
    fun flush() {
        if (pendingTitle == null && pendingNotes == null && pendingStepText == null) return
        titleJob?.cancel()
        notesJob?.cancel()
        stepTextJob?.cancel()
        appScope.scope.launch { flushNow() }
    }

    private suspend fun flushNow() {
        saveTitleAndNotes()
        savePendingStepText()
    }

    override fun onCleared() {
        flush()
    }

    private data class TaskData(val task: Task?, val steps: List<Step>, val session: FocusSession?)

    private enum class DraftGroup { NEW_STEP, SMALLER }

    private data class DraftRow(val id: StepId, val anchor: StepId?, val text: String, val group: DraftGroup) {
        fun toItem() = StepItem(id, text, null, StepStatus.TODO, editedByUser = true)
    }

    private data class Local(
        val generating: Boolean = false,
        val stage: GenerationStage = GenerationStage.FIRST_STEP,
        val paused: Boolean = false,
        val showFallbackNotice: Boolean = false,
        val generatedTemplateName: String? = null,
        val pendingDetail: DetailLevel? = null,
        val editingStepId: StepId? = null,
        val editingText: String? = null,
        val writingOwnSteps: Boolean = false,
        val drafts: List<DraftRow> = emptyList(),
        val makeSmaller: MakeSmallerUi? = null,
        val smallerTarget: StepId? = null,
        val readyCount: Int? = null,
        val snackbar: TaskSnackbar? = null,
        val pickerQuery: String? = null,
        val estimateFor: StepId? = null,
        val titleDraft: String? = null,
        val notesDraft: String? = null,
    )

    private companion object {
        const val SAVE_DEBOUNCE_MS = 300L
        const val MINUTE_TICK_MS = 30_000L

        /** The estimate sheet explains the factor only when it moves estimates noticeably. */
        const val SHOWN_FACTOR_DELTA = 0.15
    }
}
