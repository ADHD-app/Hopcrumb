package app.hopcrumb.feature.done

import app.hopcrumb.core.domain.usecase.ObserveTiming
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hopcrumb.core.domain.model.CelebrationLevel
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.usecase.ObserveHome
import app.hopcrumb.feature.common.DoneLineRotation
import app.hopcrumb.feature.common.UiMessageRelay
import app.hopcrumb.feature.navigation.BrainDump
import app.hopcrumb.feature.navigation.DoneMoment
import app.hopcrumb.feature.navigation.NavAction
import app.hopcrumb.feature.navigation.NavEffects
import app.hopcrumb.feature.navigation.TaskDetail
import app.hopcrumb.platform.Haptics
import app.hopcrumb.platform.SoundPlayer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * C1 Done moment (F7): one rotated line, the title and facts without judgement (AC-F7-1). The facts come from the
 * session that just ended (relay) and fall back to what Room still knows after process death.
 */
class DoneMomentViewModel(
    private val key: DoneMoment,
    private val tasks: TaskRepository,
    private val settings: SettingsRepository,
    private val observeHome: ObserveHome,
    private val relay: UiMessageRelay,
    doneLines: DoneLineRotation,
    private val sound: SoundPlayer,
    private val haptics: Haptics,
    private val timing: ObserveTiming? = null,
) : ViewModel() {
    private val taskId = TaskId(key.taskId)
    private val state = MutableStateFlow(DoneMomentUiState(taskId, taskTitle = "", lineIndex = doneLines.nextIndex(), stepsDone = 0, minutesTaken = 0, loaded = false))
    val uiState: StateFlow<DoneMomentUiState> = state.asStateFlow()
    private val nav = NavEffects()
    val navigation: Flow<NavAction> = nav.actions

    init {
        viewModelScope.launch {
            val s = settings.settings.first()
            val summary = relay.completion(taskId)
            val task = tasks.getTask(taskId)
            val steps = tasks.getSteps(taskId)
            val stepsDone = summary?.stepsDone ?: steps.count { it.status == StepStatus.DONE }
            val minutesTaken = (summary?.focusedSec ?: 0) / 60
            val guess = steps.filter { it.status == StepStatus.DONE }.mapNotNull { it.estimateMin }.sum()
            val learned = timing?.current()?.isEmpty == false
            state.value = state.value.copy(
                taskTitle = summary?.taskTitle ?: task?.title.orEmpty(),
                stepsDone = stepsDone,
                minutesTaken = minutesTaken,
                guessMinutes = guess.takeIf { learned && it > 0 && minutesTaken * 4 >= it * 5 },
                celebration = s.celebration,
                companion = s.companionDefault,
                loaded = true,
            )
            if (s.celebration != CelebrationLevel.OFF && s.celebrationSound) sound.playCelebration()
            if (s.haptics) haptics.taskDone()
        }
    }

    fun onEvent(event: DoneMomentEvent) {
        when (event) {
            DoneMomentEvent.BackToList -> nav.send(NavAction.PopToHome)
            DoneMomentEvent.WhatsNext -> viewModelScope.launch {
                // The task the user would continue on Home; with nothing open, a fresh dump.
                val home = observeHome().first()
                val next = home.now ?: home.ready.firstOrNull() ?: home.toBreakDown.firstOrNull()
                nav.send(NavAction.PopToHome)
                nav.send(NavAction.Push(if (next != null) TaskDetail(next.task.id.value) else BrainDump))
            }
        }
    }
}
