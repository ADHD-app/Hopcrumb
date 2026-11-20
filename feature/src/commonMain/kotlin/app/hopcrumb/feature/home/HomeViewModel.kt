package app.hopcrumb.feature.home

import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.LocalTimeCalculator
import app.hopcrumb.feature.common.FinishLine
import app.hopcrumb.feature.common.finishLine
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hopcrumb.core.domain.model.BrainWeatherCheckIn
import app.hopcrumb.core.domain.model.CelebrationLevel
import app.hopcrumb.core.domain.model.LocalModelStatus
import app.hopcrumb.core.domain.model.PlatformAiStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.port.AiStatusRepository
import app.hopcrumb.core.domain.port.LocalModelController
import app.hopcrumb.core.domain.port.RationaleInput
import app.hopcrumb.core.domain.port.WhatNowRationale
import app.hopcrumb.core.domain.port.LocalModelOffer
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.port.StatsRepository
import app.hopcrumb.core.domain.usecase.BringBackTask
import app.hopcrumb.core.domain.usecase.CompleteTask
import app.hopcrumb.core.domain.usecase.HomeModel
import app.hopcrumb.core.domain.usecase.LetGoTask
import app.hopcrumb.core.domain.usecase.ObserveHome
import app.hopcrumb.core.domain.usecase.PlanDailyCheckIn
import app.hopcrumb.core.domain.usecase.ReopenTask
import app.hopcrumb.feature.common.DoneLineRotation
import app.hopcrumb.feature.common.HelperDownloadPhase
import app.hopcrumb.feature.common.HelperDownloadUi
import app.hopcrumb.feature.common.UiMessage
import app.hopcrumb.feature.common.UiMessageRelay
import app.hopcrumb.feature.navigation.BrainDump
import app.hopcrumb.feature.navigation.Focus
import app.hopcrumb.feature.navigation.NavAction
import app.hopcrumb.feature.navigation.NavEffects
import app.hopcrumb.feature.common.toActiveDownloadUi
import app.hopcrumb.feature.navigation.SettingsAi
import app.hopcrumb.feature.navigation.SettingsData
import app.hopcrumb.feature.navigation.SettingsHome
import app.hopcrumb.feature.navigation.TaskDetail
import app.hopcrumb.platform.Haptics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import app.hopcrumb.core.domain.usecase.HomeTaskItem as DomainTaskItem

/**
 * H1 Home (F8): [ObserveHome] mapped to [HomeUiState]; row actions with Undo (AC-F8-4, AC-F7-6); the daily
 * check-in offer after the first completed task (AC-F9-6). The reminder sheet is hosted by the Home entry for
 * [reminderTaskId].
 */
class HomeViewModel(
    private val observeHome: ObserveHome,
    private val completeTask: CompleteTask,
    private val reopenTask: ReopenTask,
    private val letGoTask: LetGoTask,
    private val bringBackTask: BringBackTask,
    private val planDailyCheckIn: PlanDailyCheckIn,
    private val settings: SettingsRepository,
    private val stats: StatsRepository,
    private val relay: UiMessageRelay,
    private val doneLines: DoneLineRotation,
    private val haptics: Haptics,
    private val aiStatus: AiStatusRepository? = null,
    /** Null when the LOCAL tier is not in this build: no download card then. */
    private val localModels: LocalModelController? = null,
    /** "Done around …" on the Now card (docs/plans/TIME_BLINDNESS.md); null leaves it out. */
    private val localTime: LocalTimeCalculator? = null,
    private val clock: Clock? = null,
    /** Today's routine occurrences, made when Home shows (the date may have changed while away). */
    private val spawnDueOccurrences: app.hopcrumb.core.domain.usecase.SpawnDueOccurrences? = null,
    /** OPTIONAL on-device phrasing of the "why" line. Absent by default: the shortlist never waits on it. */
    private val rationale: WhatNowRationale? = null,
) : ViewModel() {
    private var lastModel: HomeModel? = null
    private var tickJob: Job? = null

    /**
     * Brain Weather lives in memory only for this iteration (sensitive, opt-in, explicitly deletable). Mirrored into
     * [HomeUiState.brainWeather]; the StateFlow is the single source of truth so sheet drafts and saved data agree.
     */
    private val brain = MutableStateFlow(BrainWeatherUi())

    private var currentRationale: String? = null
    private var rationaleKey: Pair<TaskId?, String>? = null

    private fun finishOf(minutes: Int?): FinishLine? {
        val lt = localTime ?: return null
        val c = clock ?: return null
        return lt.finishLine(c.nowMs(), minutes)
    }

    /** Home is visible: keep "done around …" on the clock (AC-V2-2-3). */
    fun onStart() {
        spawnDueOccurrences?.let { spawn -> viewModelScope.launch { runCatching { spawn() } } }
        tickJob?.cancel()
        tickJob = viewModelScope.launch {
            while (true) {
                delay(MINUTE_TICK_MS)
                lastModel?.let(::applyModel)
            }
        }
    }

    fun onStop() {
        tickJob?.cancel()
    }

    private val state = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = state.asStateFlow()

    private val reminderFor = MutableStateFlow<TaskId?>(null)

    /** Non-null shows R1 for that task. */
    val reminderTaskId: StateFlow<TaskId?> = reminderFor.asStateFlow()

    private val nav = NavEffects()
    val navigation: Flow<NavAction> = nav.actions

    private var observeJob: Job? = null
    private var nextSnackbarId = 0L

    /** The last download status seen; a DONE / FAILED card shows only right after a transfer seen here. */
    private var lastDownloadStatus: LocalModelStatus? = null
    private var downloadOutcomeDismissed = false

    init {
        state.update { it.copy(brainWeather = brain.value) }
        observe()
        observeHelperDownload()
        viewModelScope.launch {
            combine(settings.settings, stats.observe()) { s, st ->
                st.tasksCompleted >= 1 && !s.dailyCheckInOfferShown && !s.dailyCheckInEnabled
            }.collect { offer ->
                state.update { it.copy(card = if (offer) HomeCard.DailyCheckInOffer else null) }
            }
        }
        viewModelScope.launch {
            relay.messages.collect {
                while (true) {
                    when (val m = relay.take { it is UiMessage.TaskDone || it is UiMessage.LetGo }) {
                        is UiMessage.TaskDone -> showSnackbar { HomeSnackbar.TaskDone(it, m.taskId, m.taskTitle, m.lineIndex) }
                        is UiMessage.LetGo -> showSnackbar { HomeSnackbar.LetGo(it, m.taskId) }
                        else -> break
                    }
                }
            }
        }
    }

    private fun observe() {
        observeJob?.cancel()
        state.update { it.copy(loadError = false) }
        var loaded = false
        observeJob = viewModelScope.launch {
            val loadingLine = launch {
                delay(LOADING_DELAY_MS)
                if (!loaded) state.update { it.copy(showLoading = true) }
            }
            try {
                observeHome().collect { model ->
                    loaded = true
                    loadingLine.cancel()
                    lastModel = model
                    applyModel(model)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                loadingLine.cancel()
                state.update { it.copy(showLoading = false, loadError = true) }
            }
        }
    }

    /** Maps a fresh domain model and recomputes the shortlist against the current (local) weather. */
    private fun applyModel(model: HomeModel) {
        state.update { it.apply(model, ::finishOf) }
        recomputeWhatNow()
    }

    /** Single writer for the in-memory check-in: mirrors to UI state and refreshes ambition. */
    private fun updateBrain(transform: (BrainWeatherUi) -> BrainWeatherUi) {
        brain.update(transform)
        state.update { it.copy(brainWeather = brain.value) }
        recomputeWhatNow()
    }

    /**
     * Deterministic first. A check-in only lowers ambition on LOW energy; nothing is ever scored or punished. The
     * optional AI line is filled asynchronously and never gates this computation.
     */
    private fun recomputeWhatNow(forceRationale: Boolean = false) {
        val model = lastModel ?: return
        val current = brain.value
        val checkIn = current.checkIn.takeIf { current.optedIn }
        val now = clock?.nowMs() ?: 0L
        val base = WhatNowRecommender.recommend(WhatNowRecommender.candidatesFrom(model), checkIn, now)
        val key = (base.ideal.firstOrNull()?.id ?: base.baseline?.id) to (checkIn?.energy?.name ?: "NONE")
        if (forceRationale) {
            rationaleKey = null
            currentRationale = null
        }
        val withRationale = if (rationaleKey == key && currentRationale != null) base.copy(rationale = currentRationale) else base
        state.update { it.copy(whatNow = withRationale) }
        maybePhraseRationale(base, key, checkIn)
    }

    /** Fires the optional on-device phrasing off the UI path; a missing or slow model just leaves the fixed line. */
    private fun maybePhraseRationale(rec: WhatNowRecommendation, key: Pair<TaskId?, String>, checkIn: BrainWeatherCheckIn?) {
        val provider = rationale ?: return
        val task = rec.ideal.firstOrNull() ?: rec.baseline ?: return
        if (rationaleKey == key) return
        rationaleKey = key
        currentRationale = null
        viewModelScope.launch {
            val input = RationaleInput(task.title, rec.reason.name, checkIn?.energy?.name ?: "NONE")
            val line = runCatching { provider.phrase(input) }.getOrNull()?.takeIf { it.isNotBlank() } ?: return@launch
            currentRationale = line
            state.update { ui ->
                val shown = ui.whatNow ?: return@update ui
                val shownKey = (shown.ideal.firstOrNull()?.id ?: shown.baseline?.id) to (checkIn?.energy?.name ?: "NONE")
                if (shownKey == key) ui.copy(whatNow = shown.copy(rationale = line)) else ui
            }
        }
    }

    fun onEvent(event: HomeEvent) {
        when (event) {
            HomeEvent.BrainDump, HomeEvent.BrainDumpByVoice, HomeEvent.OpenUnfinishedDump, HomeEvent.TryExample ->
                nav.send(NavAction.Push(BrainDump))
            HomeEvent.OpenSettings -> nav.send(NavAction.Push(SettingsHome))
            HomeEvent.OpenRoutines -> nav.send(NavAction.Push(app.hopcrumb.feature.navigation.Routines))
            is HomeEvent.OpenTask -> nav.send(NavAction.Push(TaskDetail(event.taskId.value)))
            is HomeEvent.Continue -> {
                // F1 sits on T1 so Back / "End for now" lands on the task (plan §7.3).
                nav.send(NavAction.Push(TaskDetail(event.taskId.value)))
                nav.send(NavAction.Push(Focus(event.taskId.value)))
            }
            is HomeEvent.BreakDown -> nav.send(NavAction.Push(TaskDetail(event.taskId.value, autoBreakdown = true)))
            is HomeEvent.MarkDone -> markDone(event.taskId)
            is HomeEvent.RemindMe -> reminderFor.value = event.taskId
            is HomeEvent.LetGo -> viewModelScope.launch {
                if (letGoTask(event.taskId)) showSnackbar { HomeSnackbar.LetGo(it, event.taskId) }
            }
            is HomeEvent.BringBack -> viewModelScope.launch { bringBackTask(event.taskId) }
            HomeEvent.ToggleResting -> state.update { it.copy(restingExpanded = !it.restingExpanded) }
            HomeEvent.ToggleDone -> state.update { it.copy(doneExpanded = !it.doneExpanded) }
            HomeEvent.Retry -> observe()
            HomeEvent.ExportReadable -> nav.send(NavAction.Push(SettingsData))
            HomeEvent.AcceptDailyCheckIn -> viewModelScope.launch {
                settings.update { it.copy(dailyCheckInOfferShown = true) }
                planDailyCheckIn.setEnabled(true)
            }
            HomeEvent.DismissDailyCheckIn -> viewModelScope.launch {
                settings.update { it.copy(dailyCheckInOfferShown = true) }
            }
            // Plus (P1) is not in this build (plan Day-1 scope).
            HomeEvent.OpenPlus, HomeEvent.DismissPlusCard -> state.update { it.copy(card = null) }
            HomeEvent.OpenHelperSettings -> nav.send(NavAction.Push(SettingsAi))
            HomeEvent.PauseHelperDownload, HomeEvent.ResumeHelperDownload, HomeEvent.RetryHelperDownload, HomeEvent.CancelHelperDownload,
            HomeEvent.DismissHelperDownload -> onHelperDownloadEvent(event)
            is HomeEvent.SnackbarUndo -> undo(event.snackbarId)
            is HomeEvent.SnackbarDismissed -> state.update {
                if (it.snackbar?.id == event.snackbarId) it.copy(snackbar = null) else it
            }
            HomeEvent.RefreshWhatNow -> recomputeWhatNow(forceRationale = true)
            HomeEvent.OpenBrainWeather -> updateBrain {
                it.copy(
                    sheetOpen = true,
                    draftEnergy = it.checkIn?.energy,
                    draftMood = it.checkIn?.mood,
                    draftPauseDay = it.checkIn?.pauseDay ?: false,
                )
            }
            HomeEvent.DismissBrainWeather -> updateBrain { it.copy(sheetOpen = false) }
            is HomeEvent.SetBrainWeatherEnergy -> updateBrain { it.copy(draftEnergy = event.energy) }
            is HomeEvent.SetBrainWeatherMood -> updateBrain { it.copy(draftMood = event.mood) }
            is HomeEvent.SetBrainWeatherOptIn -> updateBrain { it.copy(optedIn = event.enabled) }
            HomeEvent.SaveBrainWeather -> {
                val draft = brain.value
                if (draft.draftComplete) {
                    updateBrain {
                        it.copy(
                            optedIn = true,
                            checkIn = BrainWeatherCheckIn(it.draftEnergy!!, it.draftMood!!, it.draftPauseDay),
                            sheetOpen = false,
                        )
                    }
                }
            }
            HomeEvent.ClearBrainWeather -> updateBrain {
                it.copy(checkIn = null, draftEnergy = null, draftMood = null, draftPauseDay = false, sheetOpen = false)
            }
            is HomeEvent.SetPauseDay -> updateBrain {
                it.copy(draftPauseDay = event.enabled, checkIn = it.checkIn?.copy(pauseDay = event.enabled))
            }
            is HomeEvent.OpenRecommended -> nav.send(NavAction.Push(TaskDetail(event.taskId.value)))
        }
    }

    /**
     * The download card follows the live model state. Shown only where built-in AI is not available (the helper is
     * the on-device option there); a phone that has built-in AI never sees it.
     */
    private fun observeHelperDownload() {
        val controller = localModels ?: return
        val platform = aiStatus?.modelState?.map { it.platform }?.distinctUntilChanged()
        viewModelScope.launch {
            val source = if (platform == null) controller.state.map { it to PlatformAiStatus.UNSUPPORTED } else combine(controller.state, platform) { m, p -> m to p }
            source.collect { (model, platformStatus) ->
                val previous = lastDownloadStatus
                lastDownloadStatus = model.status
                val wasTransferring = previous in TRANSFER_STATES
                if (model.status in TRANSFER_STATES) downloadOutcomeDismissed = false
                val ui: HelperDownloadUi? = when {
                    platformStatus == PlatformAiStatus.AVAILABLE -> null
                    else -> model.toActiveDownloadUi() ?: when (model.status) {
                        LocalModelStatus.INSTALLED -> HelperDownloadUi(HelperDownloadPhase.DONE, model.sizeBytes ?: 0L, model.sizeBytes ?: 0L)
                            .takeIf { (wasTransferring || state.value.helperDownload?.phase == HelperDownloadPhase.DONE) && !downloadOutcomeDismissed }
                        LocalModelStatus.FAILED -> HelperDownloadUi(HelperDownloadPhase.FAILED, model.downloadedBytes, model.sizeBytes ?: 0L, model.failure)
                            .takeIf { (wasTransferring || state.value.helperDownload?.phase == HelperDownloadPhase.FAILED) && !downloadOutcomeDismissed }
                        else -> null
                    }
                }
                state.update { it.copy(helperDownload = ui) }
            }
        }
    }

    private fun onHelperDownloadEvent(event: HomeEvent) {
        val controller = localModels ?: return
        when (event) {
            HomeEvent.PauseHelperDownload -> viewModelScope.launch { runCatching { controller.pause() } }
            HomeEvent.ResumeHelperDownload -> viewModelScope.launch { runCatching { controller.resume() } }
            HomeEvent.CancelHelperDownload -> viewModelScope.launch { runCatching { controller.cancel() } }
            HomeEvent.RetryHelperDownload -> viewModelScope.launch {
                val offer = controller.offer() as? LocalModelOffer.Offer ?: return@launch
                runCatching { controller.download(offer.modelId, settings.settings.first().modelWifiOnly) }
            }
            HomeEvent.DismissHelperDownload -> {
                downloadOutcomeDismissed = true
                state.update { it.copy(helperDownload = it.helperDownload?.takeIf { d -> d.inProgress }) }
            }
            else -> Unit
        }
    }

    fun dismissReminder() {
        reminderFor.value = null
    }

    private fun markDone(taskId: TaskId) = viewModelScope.launch {
        val summary = completeTask(taskId) ?: return@launch
        val current = settings.settings.first()
        if (current.haptics) haptics.taskDone()
        val line = if (current.celebration == CelebrationLevel.OFF) null else doneLines.nextIndex()
        showSnackbar { HomeSnackbar.TaskDone(it, taskId, summary.taskTitle, line) }
    }

    private fun undo(snackbarId: Long) {
        val snackbar = state.value.snackbar?.takeIf { it.id == snackbarId } ?: return
        state.update { it.copy(snackbar = null) }
        viewModelScope.launch {
            when (snackbar) {
                is HomeSnackbar.LetGo -> bringBackTask(snackbar.taskId)
                is HomeSnackbar.TaskDone -> reopenTask(snackbar.taskId)
            }
        }
    }

    private fun showSnackbar(build: (Long) -> HomeSnackbar) {
        val snackbar = build(++nextSnackbarId)
        state.update { it.copy(snackbar = snackbar) }
    }

    private companion object {
        /** AC-F8 states: the loading indicator only after 300 ms. */
        const val LOADING_DELAY_MS = 300L

        val TRANSFER_STATES = setOf(
            LocalModelStatus.QUEUED, LocalModelStatus.DOWNLOADING, LocalModelStatus.PAUSED, LocalModelStatus.VERIFYING,
        )
    }
}

/** Maps the domain [HomeModel] onto the screen state, keeping UI-only fields. */
internal fun HomeUiState.apply(model: HomeModel, finishOf: (Int?) -> FinishLine? = { null }): HomeUiState = copy(
    showLoading = false,
    loadError = false,
    hasUnfinishedDump = model.unfinishedDump != null,
    now = model.now?.let { HomeNowItem(it.toUi(showPaused = false), it.nextStep?.text, finishOf(it.finishMinutes)) },
    todaysRoutines = model.todaysRoutines.map { it.toUi(showPaused = true) },
    routinesDoneToday = model.routinesDoneToday,
    ready = model.ready.map { it.toUi(showPaused = true) },
    toBreakDown = model.toBreakDown.map { it.toUi(showPaused = false) },
    resting = model.resting.map { it.toUi(showPaused = false) },
    done = model.done.map { it.toUi(showPaused = false) },
    doneTodayCount = model.doneToday,
)

internal fun DomainTaskItem.toUi(showPaused: Boolean): HomeTaskItem = HomeTaskItem(
    id = task.id,
    title = task.title,
    stepsDone = doneCount,
    stepsTotal = stepCount,
    minutesLeft = if (stepCount == 0 || doneCount == stepCount || remaining.minutes == 0) null else remaining.minutes,
    hasReminder = hasReminder,
    pausedAtStep = if (showPaused && task.status == TaskStatus.IN_PROGRESS) nextStepNumber else null,
    doneFraction = if (stepCount == 0 || doneCount == stepCount || task.status == TaskStatus.DONE) null else doneFraction,
)

private const val MINUTE_TICK_MS = 30_000L
