package app.hopcrumb.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hopcrumb.core.domain.model.CelebrationLevel
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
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
import app.hopcrumb.feature.common.UiMessage
import app.hopcrumb.feature.common.UiMessageRelay
import app.hopcrumb.feature.navigation.BrainDump
import app.hopcrumb.feature.navigation.Focus
import app.hopcrumb.feature.navigation.NavAction
import app.hopcrumb.feature.navigation.NavEffects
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
) : ViewModel() {
    private val state = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = state.asStateFlow()

    private val reminderFor = MutableStateFlow<TaskId?>(null)

    /** Non-null shows R1 for that task. */
    val reminderTaskId: StateFlow<TaskId?> = reminderFor.asStateFlow()

    private val nav = NavEffects()
    val navigation: Flow<NavAction> = nav.actions

    private var observeJob: Job? = null
    private var nextSnackbarId = 0L

    init {
        observe()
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
                    state.update { it.apply(model) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                loadingLine.cancel()
                state.update { it.copy(showLoading = false, loadError = true) }
            }
        }
    }

    fun onEvent(event: HomeEvent) {
        when (event) {
            HomeEvent.BrainDump, HomeEvent.BrainDumpByVoice, HomeEvent.OpenUnfinishedDump, HomeEvent.TryExample ->
                nav.send(NavAction.Push(BrainDump))
            HomeEvent.OpenSettings -> nav.send(NavAction.Push(SettingsHome))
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
            is HomeEvent.SnackbarUndo -> undo(event.snackbarId)
            is HomeEvent.SnackbarDismissed -> state.update {
                if (it.snackbar?.id == event.snackbarId) it.copy(snackbar = null) else it
            }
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
    }
}

/** Maps the domain [HomeModel] onto the screen state, keeping UI-only fields. */
internal fun HomeUiState.apply(model: HomeModel): HomeUiState = copy(
    showLoading = false,
    loadError = false,
    hasUnfinishedDump = model.unfinishedDump != null,
    now = model.now?.let { HomeNowItem(it.toUi(showPaused = false), it.nextStep?.text) },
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
)
