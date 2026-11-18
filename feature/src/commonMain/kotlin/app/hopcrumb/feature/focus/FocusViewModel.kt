package app.hopcrumb.feature.focus

import app.hopcrumb.core.domain.logic.CompanionSchedule
import app.hopcrumb.core.domain.logic.EstimateAdjuster
import app.hopcrumb.core.domain.model.TimingFactors
import app.hopcrumb.core.domain.usecase.ObserveTiming
import app.hopcrumb.core.domain.port.LocalTimeCalculator
import app.hopcrumb.feature.common.finishLine
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hopcrumb.core.domain.logic.FocusSurfaceMapper
import app.hopcrumb.core.domain.logic.FocusTimerEngine
import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.model.CelebrationLevel
import app.hopcrumb.core.domain.model.FocusSession
import app.hopcrumb.core.domain.model.Settings
import app.hopcrumb.core.domain.model.Step
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.Task
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.AppForegroundState
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.DeviceStateRepository
import app.hopcrumb.core.domain.port.FocusSessionRepository
import app.hopcrumb.core.domain.port.FocusSurfaceState
import app.hopcrumb.core.domain.port.FocusTimerSurface
import app.hopcrumb.core.domain.port.NotificationPermission
import app.hopcrumb.core.domain.port.NotificationScheduler
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.usecase.AdjustTimer
import app.hopcrumb.core.domain.usecase.CompleteCurrentStep
import app.hopcrumb.core.domain.usecase.CompleteTask
import app.hopcrumb.core.domain.usecase.CompletionSummary
import app.hopcrumb.core.domain.usecase.EditStep
import app.hopcrumb.core.domain.usecase.FocusAdvance
import app.hopcrumb.core.domain.usecase.GetStuckNudge
import app.hopcrumb.core.domain.usecase.MakeSmallerProgress
import app.hopcrumb.core.domain.usecase.MakeStepSmaller
import app.hopcrumb.core.domain.usecase.PauseFocus
import app.hopcrumb.core.domain.usecase.SkipCurrentStep
import app.hopcrumb.core.domain.usecase.StartOrResumeFocus
import app.hopcrumb.core.domain.usecase.TimerAdjustment
import app.hopcrumb.feature.common.AppScope
import app.hopcrumb.feature.common.LineRotation
import app.hopcrumb.feature.common.UiMessage
import app.hopcrumb.feature.common.UiMessageRelay
import app.hopcrumb.feature.navigation.DoneMoment
import app.hopcrumb.feature.navigation.Focus
import app.hopcrumb.feature.navigation.Home
import app.hopcrumb.feature.navigation.NavAction
import app.hopcrumb.feature.navigation.NavEffects
import app.hopcrumb.platform.Haptics
import app.hopcrumb.platform.KeepScreenOn
import app.hopcrumb.platform.PermissionRequester
import app.hopcrumb.platform.SoundPlayer
import app.hopcrumb.platform.ExternalActions
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** The Focus use cases, grouped. */
class FocusUseCases(
    val startOrResumeFocus: StartOrResumeFocus,
    val completeCurrentStep: CompleteCurrentStep,
    val skipCurrentStep: SkipCurrentStep,
    val pauseFocus: PauseFocus,
    val adjustTimer: AdjustTimer,
    val getStuckNudge: GetStuckNudge,
    val editStep: EditStep,
    val makeStepSmaller: MakeStepSmaller,
    val completeTask: CompleteTask,
)

/** The platform capabilities Focus uses (plan §8.2, §8.7). */
class FocusCapabilities(
    val timerSurface: FocusTimerSurface,
    val foreground: AppForegroundState,
    val keepScreenOn: KeepScreenOn,
    val haptics: Haptics,
    val sound: SoundPlayer,
    val scheduler: NotificationScheduler,
    val permissions: PermissionRequester,
    val externalActions: ExternalActions,
)

/**
 * F1 Focus (F6). The session lives in Room ([StartOrResumeFocus] resumes it, so process death or a reboot reopens the
 * same step with the right time, AC-F6-12); the timer is derived from the stored [app.hopcrumb.core.domain.model.TimerState]
 * once a second while the screen is visible (plan §8.2 item 1). The ongoing timer surface shows while the app is in the
 * background with a running timer and is cleared on return (items 2 and 6).
 */
class FocusViewModel(
    private val key: Focus,
    private val tasks: TaskRepository,
    private val sessions: FocusSessionRepository,
    private val settings: SettingsRepository,
    private val deviceState: DeviceStateRepository,
    private val clock: Clock,
    private val useCases: FocusUseCases,
    private val caps: FocusCapabilities,
    private val relay: UiMessageRelay,
    private val appScope: AppScope,
    private val localTime: LocalTimeCalculator,
    timing: ObserveTiming,
    /** Routine mode (docs/plans/ROUTINES.md R10); null: never auto-advance. */
    routines: app.hopcrumb.core.domain.port.RoutineRepository? = null,
    /** Room sound (C7); null: no room sound in this build or test. */
    private val ambient: app.hopcrumb.platform.AmbientSoundPlayer? = null,
) : ViewModel() {
    /** Focus is on screen: room sound plays only then (foreground only, C7). */
    private val visibleNow = MutableStateFlow(false)
    private val taskId = TaskId(key.taskId)
    private val nav = NavEffects()
    val navigation: Flow<NavAction> = nav.actions

    private val now = MutableStateFlow(clock.nowMs())
    private val local = MutableStateFlow(Local())
    private val settingsState: StateFlow<Settings> = settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())
    private val factors: StateFlow<TimingFactors> = timing().stateIn(viewModelScope, SharingStarted.Eagerly, TimingFactors.NONE)

    /** Auto-advance is on for this task's routine (AC-V2-5-4: off unless the user turned it on). */
    private val autoAdvance: StateFlow<Boolean> = if (routines == null) {
        MutableStateFlow(false)
    } else {
        combine(tasks.observeTask(taskId), routines.observeActive()) { task, active ->
            active.firstOrNull { it.id == task?.routineId }?.autoAdvance == true
        }.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    }

    private val data = combine(
        tasks.observeTask(taskId),
        tasks.observeSteps(taskId),
        sessions.observeActive(taskId),
    ) { task, steps, session -> Triple(task, StepRules.sorted(steps), session) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val uiState: StateFlow<FocusUiState> = combine(data, local, now, settingsState, factors) { d, l, t, s, f -> build(d, l, t, s, f) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyState())

    private val ops = Mutex()
    private var ticker: Job? = null
    private var visible = false
    private var lastRemaining: Int? = null
    private var pendingAdvance: FocusAdvance? = null
    private var leaving = false
    private var surfaceStarted = false
    private val startLines = LineRotation(CompanionLines.START)
    private val checkInLines = LineRotation(CompanionLines.CHECK_IN)
    private val endLines = LineRotation(CompanionLines.END_FOR_NOW)
    private var chimedCheckIn = 0

    init {
        viewModelScope.launch {
            ops.withLock {
                val session = useCases.startOrResumeFocus(taskId)
                if (session == null) {
                    // Finished from the lock screen while the app was away: the Done moment is deferred, never skipped.
                    if (tasks.getTask(taskId)?.status == TaskStatus.DONE) finishedElsewhere() else nav.send(NavAction.Back)
                } else {
                    val companion = settings.settings.first().companionDefault
                    local.update {
                        it.copy(
                            started = true,
                            checkInsSeen = checkInsSoFar(session),
                            checkInLine = checkInLines.next(),
                            startLine = if (companion) startLines.next() else null,
                            startShownAt = clock.nowMs(),
                        )
                    }
                    offerPermissionCard()
                }
            }
        }
        viewModelScope.launch {
            caps.foreground.isForeground.collect { foreground ->
                if (foreground) {
                    caps.timerSurface.hide()
                    ops.withLock { checkFinishedElsewhere() }
                } else {
                    showSurface()
                }
            }
        }
        viewModelScope.launch {
            // In front, every timer change goes to the surface's start(): iOS keeps the Live Activity in step (it can
            // only be started from the foreground); Android draws nothing until the app leaves.
            combine(data, settingsState, local.map { it.started }.distinctUntilChanged()) { d, s, started ->
                if (started) surfaceState(d, s) else null
            }
                .distinctUntilChanged()
                .collect { state ->
                    if (!caps.foreground.isForeground.value || leaving || !local.value.started) return@collect
                    if (state != null && !state.paused) {
                        caps.timerSurface.start(state)
                        surfaceStarted = true
                    } else if (surfaceStarted) {
                        caps.timerSurface.clear()
                        surfaceStarted = false
                    }
                }
        }
        viewModelScope.launch {
            data.map { it?.third?.timer?.running == true }.distinctUntilChanged().collect { updateKeepScreenOn() }
        }
        ambient?.let { player ->
            viewModelScope.launch {
                combine(visibleNow, settingsState) { visible, s -> if (visible) s.ambientSound to s.ambientVolume else null }
                    .distinctUntilChanged()
                    .collect { pick ->
                        val sound = pick?.first
                        if (sound == null) player.stop() else player.play(sound, pick.second / 100f)
                    }
            }
        }
    }

    private fun emptyState() = FocusUiState(
        taskId = taskId, taskTitle = "", stepId = null, stepText = "", stepNumber = 0, stepCount = 0,
        totalSeconds = 0, remainingSeconds = 0, running = false, loading = true,
    )

    private fun build(d: Triple<Task?, List<Step>, FocusSession?>?, l: Local, t: Long, s: Settings, f: TimingFactors): FocusUiState {
        val (task, steps, session) = d ?: return emptyState()
        if (task == null || !l.started) return emptyState()
        val current = steps.firstOrNull { it.id == session?.currentStepId }
        val skipped = if (current == null && session != null && steps.none { it.status == StepStatus.TODO }) {
            steps.filter { it.status == StepStatus.SKIPPED }.map { SkippedStepItem(it.id, it.text, it.estimateMin) }
        } else {
            emptyList()
        }
        val timer = session?.timer
        val snapshot = timer?.let { FocusTimerEngine.snapshot(it, t) }
        return FocusUiState(
            taskId = taskId,
            taskTitle = task.title,
            stepId = current?.id,
            stepText = current?.text.orEmpty(),
            stepNumber = current?.let { steps.indexOf(it) + 1 } ?: 0,
            stepCount = steps.size,
            totalSeconds = timer?.plannedSec ?: 0,
            remainingSeconds = snapshot?.remainingSec ?: 0,
            running = snapshot?.running ?: false,
            showDigits = s.showTimerDigits,
            twoMinuteMode = l.twoMinuteStepId != null && l.twoMinuteStepId == current?.id,
            acknowledging = l.acknowledging,
            celebration = s.celebration,
            skippedLeft = skipped,
            permissionCard = l.permissionCard,
            editingText = l.editingText,
            stuckSheet = l.stuck?.copy(starterSecondsLeft = l.starterEndsAt?.let { ((it - t + 999) / 1000).toInt().coerceIn(0, 30) }),
            loading = session == null && skipped.isEmpty(),
            finish = if (current == null || snapshot == null) {
                null
            } else {
                localTime.finishLine(t, EstimateAdjuster.remainingMinutes(steps, f, current.id, snapshot.remainingSec))
            },
            companion = if (s.companionDefault && current != null) companion(session, l, t, s, snapshot?.running == true) else null,
            autoAdvanceIn = l.autoAdvanceAt?.let { ((it - t + 999) / 1000).toInt().coerceIn(1, AUTO_ADVANCE_SEC) },
            roomSound = s.ambientSound,
            roomVolume = s.ambientVolume,
            roomSoundOpen = l.roomSoundOpen,
            presence = presence(session, l, t, s, current != null),
            presenceSheet = if (l.presenceSheetOpen) {
                PresenceSheetUiState(l.presenceIntention, l.presenceSalience, l.presenceRunning)
            } else {
                null
            },
        )
    }

    /**
     * Ambient co-presence is a purely local, simulated presence. Nothing is observed: crumbs are decorative, and the
     * "check-in" is a self-reflective line computed from focused time, not a message from anybody. Quiet shows no
     * check-in; Gentle uses the companion interval; Noticeable checks in roughly twice as often. All still silence-free.
     */
    private fun presence(session: FocusSession?, l: Local, t: Long, s: Settings, hasStep: Boolean): PresenceUi? {
        if (!l.presenceRunning || !hasStep || session == null) return null
        val intervalMin = when (l.presenceSalience) {
            PresenceSalience.QUIET -> 0
            PresenceSalience.GENTLE -> s.checkInMinutes.coerceAtLeast(5)
            PresenceSalience.NOTICEABLE -> (s.checkInMinutes / 2).coerceAtLeast(3)
        }
        val due = CompanionSchedule.dueCheckIn(CompanionSchedule.focusedSec(session, t), intervalMin, l.presenceCheckInsSeen)
        return PresenceUi(
            intention = l.presenceIntention,
            salience = l.presenceSalience,
            crumbCount = when (l.presenceSalience) {
                PresenceSalience.QUIET -> 2
                PresenceSalience.GENTLE -> 3
                PresenceSalience.NOTICEABLE -> 4
            },
            checkInLine = due?.let { (it - 1) % PresenceLines.CHECK_IN },
            checkInNumber = due ?: 0,
        )
    }

    /**
     * The bird's bubble and pose (docs/plans/FOCUS_COMPANION.md C1–C3). Check-ins come from focused time, so a paused
     * timer never brings one closer; a due one waits while the user types, the stuck sheet is open or Done is playing.
     */
    private fun companion(session: FocusSession?, l: Local, t: Long, s: Settings, running: Boolean): CompanionUi {
        val breakLeft = l.breakEndsAt?.let { ((it - t + 999) / 1000).toInt().coerceAtLeast(0) }
        val due = session?.let { CompanionSchedule.dueCheckIn(CompanionSchedule.focusedSec(it, t), s.checkInMinutes, l.checkInsSeen) }
        val blocked = l.editingText != null || l.stuck != null || l.acknowledging
        val bubble = when {
            breakLeft != null -> CompanionBubble.Break(breakLeft)
            due != null && !blocked -> CompanionBubble.CheckIn(due, l.checkInLine)
            l.startLine != null && t - l.startShownAt < START_LINE_MS -> CompanionBubble.Start(l.startLine)
            else -> null
        }
        val mascot = when {
            breakLeft != null -> CompanionMascot.NAPPING
            running -> CompanionMascot.WORKING
            else -> CompanionMascot.RESTING
        }
        return CompanionUi(bubble, mascot)
    }

    private fun checkInsSoFar(session: FocusSession): Int =
        CompanionSchedule.checkInsDue(CompanionSchedule.focusedSec(session, clock.nowMs()), settingsState.value.checkInMinutes)

    // ── Lifecycle from the entry ──────────────────────────────────────────────────────────────────

    /** The Focus screen is visible: tick once a second and keep the screen on (AC-F6-13). */
    fun onStart() {
        visible = true
        visibleNow.value = true
        ticker?.cancel()
        ticker = viewModelScope.launch {
            while (true) {
                tick()
                delay(TICK_MS)
            }
        }
        updateKeepScreenOn()
    }

    fun onStop() {
        visible = false
        visibleNow.value = false
        ambient?.stop()
        ticker?.cancel()
        caps.keepScreenOn.set(false)
    }

    private fun tick() {
        now.value = clock.nowMs()
        val remaining = uiState.value.remainingSeconds
        val previous = lastRemaining
        lastRemaining = remaining
        if (uiState.value.running && previous != null && previous >= 0 && remaining < 0) timerEnded()
        local.value.autoAdvanceAt?.let { at -> if (clock.nowMs() >= at) autoAdvanceNow() }
        if (uiState.value.running && previous != null) timeCues(previous, remaining, uiState.value.totalSeconds)
        companionTick()
        starterTick()
    }

    /** The tiny-step starter ends with a gentle prompt; it deliberately never calls the timer-end sound or haptics. */
    private fun starterTick() {
        val endsAt = local.value.starterEndsAt ?: return
        if (clock.nowMs() < endsAt) return
        local.update { l ->
            if (l.stuck == null) {
                l.copy(starterEndsAt = null)
            } else {
                l.copy(starterEndsAt = null, stuck = l.stuck.copy(starterDone = true))
            }
        }
    }

    /** The check-in chime ("Companion sounds") once per check-in, and the end of the break. */
    private fun companionTick() {
        val c = uiState.value.companion ?: return
        when (val bubble = c.bubble) {
            is CompanionBubble.CheckIn -> if (bubble.number > chimedCheckIn) {
                chimedCheckIn = bubble.number
                if (settingsState.value.companionSounds) caps.sound.playCheckIn()
            }
            is CompanionBubble.Break -> if (bubble.remainingSec <= 0 || uiState.value.running) endBreak()
            else -> Unit
        }
    }

    /**
     * Halfway and "2 minutes left" (docs/plans/TIME_BLINDNESS.md D9): one soft haptic each when the remaining time
     * crosses the mark, only with "Time cues" and Vibration on, and only on steps long enough for the cue to mean
     * something. Foreground only; the lock-screen countdown covers the background.
     */
    private fun timeCues(previous: Int, remaining: Int, total: Int) {
        val s = settingsState.value
        if (!s.timeCues || !s.haptics) return
        val half = total / 2
        val halfway = total >= HALFWAY_MIN_SEC && previous > half && remaining <= half
        val twoLeft = total >= TWO_LEFT_MIN_SEC && previous > TWO_LEFT_SEC && remaining <= TWO_LEFT_SEC
        if (halfway || twoLeft) caps.haptics.tick()
    }

    /** AC-F6-6: one soft chime and one short vibration, following Settings; then it counts up. */
    private fun timerEnded() {
        val s = settingsState.value
        if (s.timerSound) caps.sound.playTimerEnd()
        if (s.haptics) caps.haptics.tick()
        // Routine mode with auto-advance: "Next step in 3…", then Done, unless the user taps Wait or changes the timer.
        if (autoAdvance.value && !local.value.acknowledging) {
            local.update { it.copy(autoAdvanceAt = clock.nowMs() + AUTO_ADVANCE_SEC * 1000L) }
        }
    }

    private fun autoAdvanceNow() {
        local.update { it.copy(autoAdvanceAt = null) }
        if (uiState.value.stepId != null && local.value.editingText == null && local.value.stuck == null) onEvent(FocusEvent.Done)
    }

    private fun updateKeepScreenOn() {
        val running = data.value?.third?.timer?.running == true
        caps.keepScreenOn.set(visible && running && settingsState.value.keepScreenOnInFocus)
    }

    /** The surface state with the time fields as of the last timer change (not every tick), or null. */
    private fun surfaceState(d: Triple<Task?, List<Step>, FocusSession?>?, s: Settings): FocusSurfaceState? {
        val (task, steps, session) = d ?: return null
        return FocusSurfaceMapper.from(task, steps, session, s, clock.nowMs(), factors.value)?.copy(remainingSec = 0)
    }

    /** Background with a running timer: the ongoing notification / Live Activity takes over (plan §8.2 item 2). */
    private fun showSurface() {
        val (task, steps, session) = data.value ?: return
        val state = FocusSurfaceMapper.from(task, steps, session, settingsState.value, clock.nowMs(), factors.value) ?: return
        if (state.paused) return
        caps.timerSurface.show(state)
    }

    /** Back in front after a lock-screen Done finished the task: route to the Done moment. */
    private suspend fun checkFinishedElsewhere() {
        if (leaving || pendingAdvance != null || local.value.acknowledging || !local.value.started) return
        if (tasks.getTask(taskId)?.status != TaskStatus.DONE || sessions.getActive(taskId) != null) return
        finishedElsewhere()
    }

    private suspend fun finishedElsewhere() {
        leaving = true
        caps.timerSurface.clear()
        val s = settings.settings.first()
        if (s.celebration == CelebrationLevel.OFF) {
            relay.post(UiMessage.TaskDone(taskId, tasks.getTask(taskId)?.title.orEmpty(), null))
            nav.send(NavAction.PopToHome)
        } else {
            nav.send(NavAction.ResetTo(listOf(Home, DoneMoment(taskId.value))))
        }
    }

    // ── Events ────────────────────────────────────────────────────────────────────────────────────

    fun onEvent(event: FocusEvent) {
        // Any other choice on the step cancels a pending auto-advance (R10).
        if (event !is FocusEvent.Done && event !is FocusEvent.DoneAcknowledged && local.value.autoAdvanceAt != null) {
            local.update { it.copy(autoAdvanceAt = null) }
        }
        when (event) {
            FocusEvent.Done -> op {
                if (local.value.acknowledging) return@op
                local.update { it.copy(acknowledging = true) }
                if (settingsState.value.haptics) caps.haptics.stepDone()
                pendingAdvance = useCases.completeCurrentStep(taskId)
            }
            FocusEvent.DoneAcknowledged -> op {
                val advance = pendingAdvance
                pendingAdvance = null
                local.update { it.copy(acknowledging = false) }
                if (advance != null) applyAdvance(advance)
            }
            FocusEvent.TogglePause -> adjust(TimerAdjustment.TogglePause)
            is FocusEvent.AddMinutes -> adjust(TimerAdjustment.AddMinutes(event.minutes))
            FocusEvent.OpenStuck -> openStuck()
            FocusEvent.Skip, StuckSheetEvent.SkipForNow -> op {
                local.update { it.copy(stuck = null, starterEndsAt = null) }
                applyAdvance(useCases.skipCurrentStep(taskId))
            }
            FocusEvent.EditStep -> local.update { it.copy(editingText = uiState.value.stepText) }
            is FocusEvent.EditTextChanged -> local.update { it.copy(editingText = event.text.take(StepRules.MAX_STEP_CHARS)) }
            FocusEvent.EditSave -> op {
                val text = local.value.editingText
                val stepId = uiState.value.stepId
                local.update { it.copy(editingText = null) }
                if (text != null && stepId != null) useCases.editStep(taskId, stepId, text)
            }
            FocusEvent.EditDismiss -> local.update { it.copy(editingText = null) }
            FocusEvent.SeeAllSteps, FocusEvent.EndForNow -> op { endForNow() }
            is FocusEvent.DoSkippedStep -> op { useCases.startOrResumeFocus(taskId, event.stepId) }
            FocusEvent.FinishWithoutSkipped -> op {
                val summary = useCases.completeTask(taskId) ?: return@op
                finishTask(summary)
            }
            is CompanionEvent -> onCompanion(event)
            is PresenceEvent -> onPresence(event)
            RoomSoundEvent.Open -> local.update { it.copy(roomSoundOpen = true) }
            RoomSoundEvent.Close -> local.update { it.copy(roomSoundOpen = false) }
            is RoomSoundEvent.Select -> op { settings.update { it.copy(ambientSound = event.sound) } }
            is RoomSoundEvent.Volume -> op { settings.update { it.copy(ambientVolume = event.percent.coerceIn(0, 100)) } }
            FocusEvent.CancelAutoAdvance -> Unit
            is FocusEvent.PermissionAllow -> op { permissionAllow(event.card) }
            is FocusEvent.PermissionDismiss -> op { permissionDismiss(event.card) }
            StuckSheetEvent.TwoMinutesOnly -> {
                local.update { it.copy(stuck = null, starterEndsAt = null, twoMinuteStepId = uiState.value.stepId) }
                adjust(TimerAdjustment.TwoMinutesOnly)
            }
            StuckSheetEvent.MakeSmaller -> makeSmaller()
            StuckSheetEvent.Dismiss -> local.update { it.copy(stuck = null, starterEndsAt = null) }
            StuckSheetEvent.RequestTinyStep -> requestTinyStep()
            is StuckSheetEvent.SelectStarterSeconds -> local.update { l ->
                l.copy(stuck = l.stuck?.copy(starterSeconds = event.seconds.coerceIn(STARTER_MIN_SEC, STARTER_MAX_SEC)))
            }
            StuckSheetEvent.StartStarter -> local.update { l ->
                l.copy(
                    starterEndsAt = clock.nowMs() + (l.stuck?.starterSeconds ?: DEFAULT_STARTER_SEC) * 1000L,
                    stuck = l.stuck?.copy(starterDone = false),
                )
            }
            StuckSheetEvent.DismissStarterNudge -> local.update { l -> l.copy(stuck = l.stuck?.copy(starterDone = false)) }
        }
    }

    private fun onPresence(event: PresenceEvent) {
        when (event) {
            PresenceEvent.Open -> local.update { it.copy(presenceSheetOpen = true) }
            PresenceEvent.Close -> local.update { it.copy(presenceSheetOpen = false) }
            is PresenceEvent.IntentionChanged -> local.update {
                it.copy(presenceIntention = event.text.take(PresenceMaxIntentionChars))
            }
            is PresenceEvent.SetSalience -> local.update { it.copy(presenceSalience = event.salience) }
            PresenceEvent.Start -> local.update {
                it.copy(presenceRunning = true, presenceSheetOpen = false, presenceCheckInsSeen = 0)
            }
            PresenceEvent.Stop -> local.update {
                it.copy(presenceRunning = false, presenceSheetOpen = false, presenceCheckInsSeen = 0)
            }
            PresenceEvent.DismissCheckIn -> local.update { l ->
                l.copy(presenceCheckInsSeen = maxOf(l.presenceCheckInsSeen, uiState.value.presence?.checkInNumber ?: 0))
            }
        }
    }

    private fun onCompanion(event: CompanionEvent) {
        when (event) {
            CompanionEvent.Toggle -> op {
                val on = !settingsState.value.companionDefault
                if (!on && local.value.breakEndsAt != null) endBreak()
                settings.update { it.copy(companionDefault = on) }
                val session = sessions.getActive(taskId)
                local.update {
                    it.copy(
                        startLine = if (on) startLines.next() else null,
                        startShownAt = clock.nowMs(),
                        checkInsSeen = session?.let(::checkInsSoFar) ?: it.checkInsSeen,
                    )
                }
            }
            CompanionEvent.CheckInYes -> answerCheckIn()
            CompanionEvent.CheckInSmaller -> {
                answerCheckIn()
                makeSmaller()
            }
            CompanionEvent.CheckInBreak -> {
                answerCheckIn()
                local.update { it.copy(breakEndsAt = clock.nowMs() + BREAK_MS) }
                if (uiState.value.running) adjust(TimerAdjustment.Pause)
            }
            CompanionEvent.EndBreak -> endBreak()
            CompanionEvent.DismissBubble -> local.update { it.copy(startLine = null) }
        }
    }

    /** Marks every check-in due so far as seen; the next one falls on the next multiple of the interval. */
    private fun answerCheckIn() {
        val bubble = uiState.value.companion?.bubble as? CompanionBubble.CheckIn ?: return
        local.update { it.copy(checkInsSeen = maxOf(it.checkInsSeen, bubble.number), checkInLine = checkInLines.next(), startLine = null) }
    }

    /** The break is over (ran out or "Back to it"): the step timer runs again unless the user already resumed it. */
    private fun endBreak() {
        if (local.value.breakEndsAt == null) return
        local.update { it.copy(breakEndsAt = null) }
        if (!uiState.value.running) adjust(TimerAdjustment.Resume)
    }

    private fun adjust(adjustment: TimerAdjustment) = op {
        useCases.adjustTimer(taskId, adjustment)
        now.value = clock.nowMs()
        lastRemaining = null
    }

    private suspend fun applyAdvance(advance: FocusAdvance) {
        lastRemaining = null
        when (advance) {
            is FocusAdvance.NextStep, is FocusAdvance.OnlySkippedLeft -> now.value = clock.nowMs()
            is FocusAdvance.TaskCompleted -> finishTask(advance.summary)
            FocusAdvance.NoSession -> {
                leaving = true
                nav.send(NavAction.PopToHome)
            }
        }
    }

    private suspend fun finishTask(summary: CompletionSummary) {
        leaving = true
        caps.timerSurface.clear()
        relay.putCompletion(summary)
        val s = settings.settings.first()
        if (s.celebration == CelebrationLevel.OFF) {
            // AC-F7-2: no Done moment; Home shows "Done: {task}".
            relay.post(UiMessage.TaskDone(taskId, summary.taskTitle, null))
            nav.send(NavAction.PopToHome)
        } else {
            nav.send(NavAction.ResetTo(listOf(Home, DoneMoment(taskId.value))))
        }
    }

    private suspend fun endForNow() {
        leaving = true
        val result = useCases.pauseFocus(taskId)
        caps.timerSurface.clear()
        postStepsDone(result?.stepsDoneInSession ?: 0)
        nav.send(NavAction.Back)
    }

    private fun openStuck() {
        local.update { it.copy(stuck = StuckSheetUiState(nudgeLoading = true, tinyStepLoading = true), starterEndsAt = null) }
        viewModelScope.launch {
            val nudge = withTimeoutOrNull(NUDGE_TIMEOUT_MS) { runCatching { useCases.getStuckNudge(taskId) }.getOrNull() }
            local.update { l ->
                if (l.stuck == null) {
                    l
                } else {
                    l.copy(
                        stuck = l.stuck.copy(
                            nudgeText = nudge,
                            cannedNudgeIndex = l.cannedIndex,
                            nudgeLoading = false,
                            // The nudge is already one tiny physical action; reuse it rather than asking the model twice.
                            tinyStepText = nudge,
                            tinyStepCannedIndex = if (nudge == null) l.cannedIndex else null,
                            tinyStepLoading = false,
                        ),
                        cannedIndex = if (nudge == null) l.cannedIndex + 1 else l.cannedIndex,
                    )
                }
            }
        }
    }

    /** Regenerates only the first-tiny-step line; the deterministic canned nudge is the no-AI fallback. */
    private fun requestTinyStep() {
        val index = local.value.cannedIndex
        local.update { l -> l.copy(stuck = l.stuck?.copy(tinyStepLoading = true, tinyStepText = null, tinyStepCannedIndex = null)) }
        viewModelScope.launch {
            val nudge = withTimeoutOrNull(NUDGE_TIMEOUT_MS) { runCatching { useCases.getStuckNudge(taskId) }.getOrNull() }
            local.update { l ->
                if (l.stuck == null) {
                    l
                } else {
                    l.copy(
                        stuck = l.stuck.copy(
                            tinyStepText = nudge,
                            tinyStepCannedIndex = if (nudge == null) index else null,
                            tinyStepLoading = false,
                        ),
                        cannedIndex = if (nudge == null) l.cannedIndex + 1 else l.cannedIndex,
                    )
                }
            }
        }
    }

    /**
     * "Make it smaller" from F2: AI tiers replace the step in place (Focus moves to the first new step); on NONE (or
     * any failure) the session pauses and T1 opens the manual editor for this step (AC-F5-8).
     */
    private fun makeSmaller() {
        val stepId = uiState.value.stepId ?: return
        local.update { it.copy(stuck = null, starterEndsAt = null) }
        op {
            var replaced = false
            runCatching {
                useCases.makeStepSmaller(taskId, stepId).collect { if (it is MakeSmallerProgress.Replaced) replaced = true }
            }
            if (!replaced) {
                leaving = true
                useCases.pauseFocus(taskId)
                relay.post(UiMessage.MakeSmaller(taskId, stepId))
                nav.send(NavAction.Back)
            }
        }
    }

    // ── Permission cards (plan §8.2 item 7) ───────────────────────────────────────────────────────

    private suspend fun offerPermissionCard() {
        val device = deviceState.state.first()
        val permission = caps.scheduler.permission.value
        val card = when {
            permission == NotificationPermission.NOT_ASKED && !device.notificationsAsked -> FocusPermissionCard.SHOW_TIMER_OUTSIDE
            permission == NotificationPermission.GRANTED && !caps.scheduler.canScheduleExact.value && !device.exactAlarmCardDismissed ->
                FocusPermissionCard.EXACT_ALARM
            else -> null
        }
        local.update { it.copy(permissionCard = card) }
    }

    private suspend fun permissionAllow(card: FocusPermissionCard) {
        when (card) {
            FocusPermissionCard.SHOW_TIMER_OUTSIDE -> {
                deviceState.update { it.copy(notificationsAsked = true) }
                local.update { it.copy(permissionCard = null) }
                val granted = runCatching { caps.permissions.requestNotifications() }.getOrDefault(false)
                if (granted && !caps.scheduler.canScheduleExact.value && !deviceState.state.first().exactAlarmCardDismissed) {
                    local.update { it.copy(permissionCard = FocusPermissionCard.EXACT_ALARM) }
                }
            }
            FocusPermissionCard.EXACT_ALARM -> {
                deviceState.update { it.copy(exactAlarmCardDismissed = true) }
                local.update { it.copy(permissionCard = null) }
                caps.externalActions.openExactAlarmSettings()
            }
        }
    }

    private suspend fun permissionDismiss(card: FocusPermissionCard) {
        when (card) {
            FocusPermissionCard.SHOW_TIMER_OUTSIDE -> deviceState.update { it.copy(notificationsAsked = true) }
            FocusPermissionCard.EXACT_ALARM -> deviceState.update { it.copy(exactAlarmCardDismissed = true) }
        }
        local.update { it.copy(permissionCard = null) }
    }

    private fun op(block: suspend () -> Unit) {
        viewModelScope.launch { ops.withLock { block() } }
    }

    /**
     * The entry was popped without "End for now" (system Back): pause the session like AC-F6-10. Runs after the
     * ViewModel scope is gone, so it uses the app scope.
     */
    override fun onCleared() {
        caps.keepScreenOn.set(false)
        ambient?.stop()
        if (leaving) return
        appScope.scope.launch {
            val result = useCases.pauseFocus(taskId)
            caps.timerSurface.clear()
            postStepsDone(result?.stepsDoneInSession ?: 0)
        }
    }

    /** T1's snackbar after leaving Focus: the step count (AC-F6-10), and the bird's goodbye when it was working along. */
    private fun postStepsDone(count: Int) {
        val companion = settingsState.value.companionDefault
        if (count >= 1 || companion) relay.post(UiMessage.StepsDone(taskId, count, if (companion) endLines.next() else null))
    }

    private data class Local(
        val started: Boolean = false,
        /** Ambient co-presence is opt-in per Focus session and never persisted or sent anywhere. */
        val presenceSheetOpen: Boolean = false,
        val presenceIntention: String = "",
        val presenceSalience: PresenceSalience = PresenceSalience.GENTLE,
        val presenceRunning: Boolean = false,
        val presenceCheckInsSeen: Int = 0,
        /** Wall-clock end of the optional tiny-step starter; null when no starter runs. */
        val starterEndsAt: Long? = null,
        val acknowledging: Boolean = false,
        val editingText: String? = null,
        val stuck: StuckSheetUiState? = null,
        val cannedIndex: Int = 0,
        val twoMinuteStepId: app.hopcrumb.core.domain.model.StepId? = null,
        val permissionCard: FocusPermissionCard? = null,
        /** Check-ins already shown and answered (or due before Focus opened, so none shows at once). */
        val checkInsSeen: Int = 0,
        val checkInLine: Int = 0,
        val startLine: Int? = null,
        val startShownAt: Long = 0,
        /** Wall-clock end of the companion break (C3); null when no break runs. */
        val breakEndsAt: Long? = null,
        /** Routine mode: when the next step starts by itself (R10); null when not counting down. */
        val autoAdvanceAt: Long? = null,
        val roomSoundOpen: Boolean = false,
    )

    private companion object {
        const val TICK_MS = 1_000L
        const val HALFWAY_MIN_SEC = 6 * 60
        const val TWO_LEFT_MIN_SEC = 4 * 60
        const val TWO_LEFT_SEC = 2 * 60
        const val START_LINE_MS = 8_000L
        const val BREAK_MS = 5 * 60_000L
        const val AUTO_ADVANCE_SEC = 3

        /** AC-F6-9: a canned line after 3 s. */
        const val NUDGE_TIMEOUT_MS = 3_000L
        const val PresenceMaxIntentionChars = 80
        const val STARTER_MIN_SEC = 10
        const val STARTER_MAX_SEC = 30
        const val DEFAULT_STARTER_SEC = 20
    }
}
