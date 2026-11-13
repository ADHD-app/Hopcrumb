package app.hopcrumb.feature.braindump

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hopcrumb.core.domain.port.BrainDumpRepository
import app.hopcrumb.core.domain.usecase.DumpProgress
import app.hopcrumb.core.domain.usecase.ProcessDump
import app.hopcrumb.core.domain.usecase.SaveDumpDraft
import app.hopcrumb.feature.common.AppScope
import app.hopcrumb.feature.common.SupportSheetController
import app.hopcrumb.feature.navigation.NavAction
import app.hopcrumb.feature.navigation.NavEffects
import app.hopcrumb.feature.navigation.ReviewTasks
import app.hopcrumb.feature.navigation.TaskDetail
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * D1 Brain dump (F2). The draft is restored on open and saved 300 ms after the last change through [SaveDumpDraft]
 * (AC-F2-3), flushed when the screen stops and when the entry is popped. "Sort it out" runs [ProcessDump]: X1 first
 * when the safety check matches (AC-F2-11), then the fast path → T1 with the breakdown starting (AC-F3-1), or D2.
 */
class BrainDumpViewModel(
    private val dumps: BrainDumpRepository,
    private val saveDumpDraft: SaveDumpDraft,
    private val processDump: ProcessDump,
    private val support: SupportSheetController,
    private val appScope: AppScope,
) : ViewModel() {
    private val state = MutableStateFlow(BrainDumpUiState())
    val uiState: StateFlow<BrainDumpUiState> = state.asStateFlow()
    private val nav = NavEffects()
    val navigation: Flow<NavAction> = nav.actions

    private var saveJob: Job? = null

    /** Text changed but not saved yet (survives the cancelled [saveJob] when the ViewModel is cleared). */
    private var pendingText: String? = null
    private var sortJob: Job? = null
    private val saveLock = Mutex()

    /** Text already turned into tasks: nothing to save as a draft any more (the dump row is PROCESSED). */
    private var submittedText: String? = null

    init {
        viewModelScope.launch {
            val draft = dumps.getDraft()
            if (draft != null && state.value.text.isEmpty()) {
                state.update { it.copy(text = draft.rawText, showTryExample = false, draftSaved = true) }
            }
        }
    }

    fun onEvent(event: BrainDumpEvent) {
        when (event) {
            is BrainDumpEvent.TextChanged -> textChanged(event.text)
            is BrainDumpEvent.TryExample -> textChanged(event.exampleText)
            BrainDumpEvent.SortItOut -> submit(asOneTask = false)
            BrainDumpEvent.SaveAsOneTask -> submit(asOneTask = true)
            BrainDumpEvent.CancelSorting -> {
                sortJob?.cancel()
                state.update { it.copy(sorting = false) }
            }
            BrainDumpEvent.Back -> {
                flush()
                nav.send(NavAction.Back)
            }
            // Voice input is on the cut line (OD-15); the mic is never shown in this build.
            BrainDumpEvent.MicTapped, BrainDumpEvent.MicReasonContinue -> Unit
            BrainDumpEvent.DismissMicMessage -> state.update { it.copy(micMessage = null) }
        }
    }

    private fun textChanged(raw: String) {
        val text = raw.take(BrainDumpUiState.MAX_CHARS)
        state.update { it.copy(text = text, draftSaved = false, showTryExample = text.isEmpty()) }
        pendingText = text
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(DRAFT_DEBOUNCE_MS)
            save(text)
        }
    }

    /** The screen stopped (app in the background, another screen on top) or the entry was popped. */
    fun flush() {
        val text = pendingText ?: return
        saveJob?.cancel()
        appScope.scope.launch { save(text) }
    }

    private suspend fun save(text: String) {
        if (pendingText == text) pendingText = null
        if (text == submittedText) return
        withContext(NonCancellable) {
            saveLock.withLock { saveDumpDraft(text) }
        }
        if (state.value.text == text) state.update { it.copy(draftSaved = text.isNotBlank()) }
    }

    private fun submit(asOneTask: Boolean) {
        val text = state.value.text
        if (text.isBlank() || state.value.sorting) return
        saveJob?.cancel()
        pendingText = null
        state.update { it.copy(sorting = true) }
        sortJob = viewModelScope.launch {
            try {
                saveLock.withLock { saveDumpDraft(text) }
                processDump(text, asOneTask = asOneTask).collect { progress -> handle(progress, text) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Never an error screen: the draft is kept and the user can try again.
            } finally {
                state.update { it.copy(sorting = false) }
            }
        }
    }

    private fun handle(progress: DumpProgress, text: String) {
        when (progress) {
            DumpProgress.SafetyFlagged -> support.show()
            is DumpProgress.SingleTaskCreated -> {
                submittedText = text
                nav.send(NavAction.ReplaceTop(TaskDetail(progress.taskId.value, autoBreakdown = progress.startBreakdown)))
            }
            is DumpProgress.Proposed -> nav.send(NavAction.Push(ReviewTasks(dumpId = progress.dumpId.value)))
            is DumpProgress.NothingToSort -> {
                submittedText = text
                support.show(nothingLeftToSort = true)
                nav.send(NavAction.PopToHome)
            }
            is DumpProgress.TitleProposed, DumpProgress.Restarted -> Unit
        }
    }

    override fun onCleared() {
        flush()
    }

    private companion object {
        /** AC-F2-3: saved within 500 ms of each change. */
        const val DRAFT_DEBOUNCE_MS = 300L
    }
}
