package app.hopcrumb.feature.braindump

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.LocalModel
import app.hopcrumb.core.domain.model.Template
import app.hopcrumb.core.domain.model.TemplateId
import app.hopcrumb.core.domain.model.TemplateOrigin
import app.hopcrumb.core.domain.port.AiStatusRepository
import app.hopcrumb.core.domain.port.BrainDumpRepository
import app.hopcrumb.core.domain.port.LocalModelController
import app.hopcrumb.core.domain.port.PurchaseRepository
import app.hopcrumb.core.domain.port.TemplateRepository
import app.hopcrumb.core.domain.usecase.DumpProgress
import app.hopcrumb.core.domain.usecase.ProcessDump
import app.hopcrumb.core.domain.usecase.SaveDumpDraft
import app.hopcrumb.core.domain.usecase.StartFromTemplate
import app.hopcrumb.feature.common.AppScope
import app.hopcrumb.feature.common.HelperDownloadUi
import app.hopcrumb.feature.common.toActiveDownloadUi
import app.hopcrumb.feature.common.SupportSheetController
import app.hopcrumb.feature.navigation.NavAction
import app.hopcrumb.feature.navigation.NavEffects
import app.hopcrumb.feature.navigation.ReviewTasks
import app.hopcrumb.feature.navigation.TaskDetail
import app.hopcrumb.platform.SpeechResult
import app.hopcrumb.platform.SpeechToText
import app.hopcrumb.platform.UnavailableSpeechToText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * D1 Brain dump (F2). The draft is restored on open and saved 300 ms after the last change through [SaveDumpDraft]
 * (AC-F2-3), flushed when the screen stops and when the entry is popped. "Sort it out" runs [ProcessDump]: X1 first
 * when the safety check matches (AC-F2-11), then the fast path → T1 with the breakdown starting (AC-F3-1), or D2.
 *
 * While no AI tier is active and the helper is still downloading ([aiStatus] + [localModels]), D1 is gated: no typing,
 * a progress card and "Start from a template" rows ([StartFromTemplate] → T1). The gate lifts by itself when the
 * download ends (tier LOCAL) or is cancelled / fails. Without [aiStatus] or [localModels] D1 is never gated.
 */
class BrainDumpViewModel(
    private val dumps: BrainDumpRepository,
    private val saveDumpDraft: SaveDumpDraft,
    private val processDump: ProcessDump,
    private val support: SupportSheetController,
    private val appScope: AppScope,
    /**
     * On-device dictation. Defaults to the unavailable stub so existing five-argument call sites (Koin, tests,
     * previews) keep working; Koin should bind the real platform implementation. See integration notes.
     */
    private val voiceInput: SpeechToText = UnavailableSpeechToText(),
    private val aiStatus: AiStatusRepository? = null,
    private val localModels: LocalModelController? = null,
    private val templates: TemplateRepository? = null,
    private val purchases: PurchaseRepository? = null,
    private val startFromTemplate: StartFromTemplate? = null,
) : ViewModel() {
    // The gate is known from the first frame, so the field never flashes while a download runs.
    private val state = MutableStateFlow(
        BrainDumpUiState(gate = gateDownload(aiStatus?.activeTier?.value, localModels?.state?.value)?.let { DumpGateUiState(it) }),
    )
    val uiState: StateFlow<BrainDumpUiState> = state.asStateFlow()
    private val nav = NavEffects()
    val navigation: Flow<NavAction> = nav.actions

    private var saveJob: Job? = null

    /** Text changed but not saved yet (survives the cancelled [saveJob] when the ViewModel is cleared). */
    private var pendingText: String? = null
    private var sortJob: Job? = null
    private var templateJob: Job? = null
    private var gateTemplates: List<DumpGateTemplate> = emptyList()
    private var voiceJob: Job? = null
    private val saveLock = Mutex()

    /** Text already turned into tasks: nothing to save as a draft any more (the dump row is PROCESSED). */
    private var submittedText: String? = null

    init {
        viewModelScope.launch {
            voiceInput.isAvailable.collect { available ->
                state.update { it.copy(voiceAvailable = available) }
                if (!available && state.value.isRecording) cancelVoice()
            }
        }
        observeGate()
        viewModelScope.launch {
            val draft = dumps.getDraft()
            if (draft != null && state.value.text.isEmpty()) {
                state.update { it.copy(text = draft.rawText, showTryExample = false, draftSaved = true) }
            }
        }
    }

    private fun observeGate() {
        val ai = aiStatus ?: return
        val models = localModels ?: return
        viewModelScope.launch {
            combine(ai.activeTier, models.state) { tier, model -> gateDownload(tier, model) }.collect { download ->
                if (download != null && state.value.isRecording) cancelVoice()
                state.update { s ->
                    s.copy(
                        gate = download?.let {
                            s.gate?.copy(download = it) ?: DumpGateUiState(it, gateTemplates)
                        },
                    )
                }
            }
        }
        val templateRepo = templates ?: return
        viewModelScope.launch {
            combine(templateRepo.observeAll(), purchases?.entitlement ?: flowOf(null)) { list, entitlement ->
                startableTemplates(list, plus = entitlement?.plus == true)
            }.collect { list ->
                gateTemplates = list
                state.update { s -> s.copy(gate = s.gate?.copy(templates = list)) }
            }
        }
    }

    private val gated: Boolean get() = state.value.gate != null

    fun onEvent(event: BrainDumpEvent) {
        // Gated: nothing can be typed, dictated or sorted until the helper is ready (or the download stops).
        if (gated) {
            when (event) {
                is BrainDumpEvent.TextChanged, is BrainDumpEvent.TryExample, BrainDumpEvent.SortItOut,
                BrainDumpEvent.SaveAsOneTask, BrainDumpEvent.StartVoice, BrainDumpEvent.MicTapped,
                BrainDumpEvent.MicReasonContinue -> return
                else -> Unit
            }
        }
        when (event) {
            is BrainDumpEvent.StartFromTemplate -> startTemplate(event.templateId)
            is BrainDumpEvent.TextChanged -> textChanged(event.text)
            is BrainDumpEvent.TryExample -> textChanged(event.exampleText)
            BrainDumpEvent.SortItOut -> submit(asOneTask = false)
            BrainDumpEvent.SaveAsOneTask -> submit(asOneTask = true)
            BrainDumpEvent.CancelSorting -> {
                sortJob?.cancel()
                state.update { it.copy(sorting = false) }
            }
            BrainDumpEvent.Back -> {
                cancelVoice()
                flush()
                nav.send(NavAction.Back)
            }
            // The legacy top-bar mic affordance stays inert; the labelled "Dictate" button is the live one.
            BrainDumpEvent.MicTapped, BrainDumpEvent.MicReasonContinue -> Unit
            BrainDumpEvent.DismissMicMessage -> state.update { it.copy(micMessage = null, voiceError = null) }
            BrainDumpEvent.StartVoice -> startVoice()
            BrainDumpEvent.StopVoice -> stopVoice()
            BrainDumpEvent.CancelVoice -> cancelVoice()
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

    // --- On-device dictation -------------------------------------------------------------------

    private fun startVoice() {
        if (state.value.isRecording || voiceJob?.isActive == true) return
        if (!voiceInput.isAvailable.value) {
            state.update { it.copy(voiceError = VoiceDumpError.UNAVAILABLE) }
            return
        }
        voiceJob?.cancel()
        voiceJob = viewModelScope.launch {
            state.update { it.copy(isRecording = true, voiceTranscript = "", voiceError = null) }
            val result = try {
                voiceInput.listen { partial -> state.update { it.copy(voiceTranscript = partial) } }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                SpeechResult.Error("Dictation failed")
            }
            state.update { it.copy(isRecording = false, voiceTranscript = "") }
            when (result) {
                is SpeechResult.Text -> {
                    val final = result.text.trim()
                    if (final.isEmpty()) {
                        state.update { it.copy(voiceError = VoiceDumpError.EMPTY) }
                    } else {
                        appendTranscript(final)
                    }
                }
                SpeechResult.PermissionDenied -> state.update { it.copy(voiceError = VoiceDumpError.PERMISSION_DENIED) }
                SpeechResult.Unavailable -> state.update { it.copy(voiceError = VoiceDumpError.UNAVAILABLE) }
                is SpeechResult.Error -> state.update { it.copy(voiceError = VoiceDumpError.FAILED) }
            }
        }
    }

    private fun stopVoice() {
        if (!state.value.isRecording) return
        state.update { it.copy(isRecording = false) }
        // The platform implementation turns stopListening/endAudio into a final transcript.
        runCatching { voiceInput.stop() }
    }

    private fun cancelVoice() {
        if (!state.value.isRecording && voiceJob?.isActive != true) return
        voiceJob?.cancel()
        runCatching { voiceInput.stop() }
        state.update { it.copy(isRecording = false, voiceTranscript = "", voiceError = null) }
    }

    /** Feeds dictation through the same path as typing, so autosave and the existing splitter are unchanged. */
    private fun appendTranscript(transcript: String) {
        val current = state.value.text
        val merged = when {
            current.isBlank() -> transcript
            current.last().isWhitespace() -> current + transcript
            else -> "$current $transcript"
        }
        textChanged(merged)
    }

    private fun startTemplate(id: TemplateId) {
        val useCase = startFromTemplate ?: return
        val gate = state.value.gate ?: return
        if (gate.starting || templateJob?.isActive == true) return
        state.update { s -> s.copy(gate = s.gate?.copy(starting = true)) }
        templateJob = viewModelScope.launch {
            try {
                val taskId = useCase(id)
                if (taskId != null) nav.send(NavAction.ReplaceTop(TaskDetail(taskId.value)))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Calm: the rows stay and the user can tap again.
            } finally {
                state.update { s -> s.copy(gate = s.gate?.copy(starting = false)) }
            }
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
            // The proposal travels with the key: Review must show the AI titles, not split the text again.
            is DumpProgress.Proposed -> nav.send(
                NavAction.Push(
                    ReviewTasks(dumpId = progress.dumpId.value, proposed = progress.titles, splitMethod = progress.splitMethod),
                ),
            )
            is DumpProgress.NothingToSort -> {
                submittedText = text
                support.show(nothingLeftToSort = true)
                nav.send(NavAction.PopToHome)
            }
            is DumpProgress.TitleProposed, DumpProgress.Restarted -> Unit
        }
    }

    override fun onCleared() {
        voiceJob?.cancel()
        runCatching { voiceInput.stop() }
        flush()
    }

    private companion object {
        /** AC-F2-3: saved within 500 ms of each change. */
        const val DRAFT_DEBOUNCE_MS = 300L

        /** The download progress to gate on: only with no AI tier and a queued, running, paused or verifying download. */
        fun gateDownload(tier: AiTier?, model: LocalModel?): HelperDownloadUi? =
            if (tier == AiTier.NONE && model != null) model.toActiveDownloadUi() else null

        /** Free built-ins, then Plus built-ins (only with Plus), then the user's own; names and step counts. */
        fun startableTemplates(list: List<Template>, plus: Boolean): List<DumpGateTemplate> {
            val builtIn = list.filter { it.origin == TemplateOrigin.BUILT_IN_FREE || (plus && it.origin == TemplateOrigin.BUILT_IN_PLUS) }
            val own = list.filter { it.origin == TemplateOrigin.USER }
            return (builtIn + own).map { DumpGateTemplate(it.id, it.name, it.steps.size) }
        }
    }
}
