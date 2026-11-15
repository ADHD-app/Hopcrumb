package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.FocusSurfaceMapper
import app.hopcrumb.core.domain.model.FocusSessionState
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.FocusSessionRepository
import app.hopcrumb.core.domain.port.FocusTimerSurface
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.port.TaskRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The buttons on the lock-screen timer (docs/plans/FOCUS_LOCK_SCREEN.md §4.1). */
enum class FocusRemoteAction { DONE, PLUS_FIVE, PAUSE, RESUME }

sealed interface FocusRemoteResult {
    /** Applied; the surface shows the new state. */
    data object Applied : FocusRemoteResult

    /** The last step was done: the task is complete and the surface is gone. The Done moment shows on next open. */
    data object TaskCompleted : FocusRemoteResult

    /** A stale or double tap (no running session, or a different current step): nothing changed. */
    data object Ignored : FocusRemoteResult
}

/**
 * Applies a lock-screen action to the running session through the same use cases the Focus screen uses, then pushes
 * the new state to the surface (or clears it). Pause and Resume pause only the timer, like tapping the timer in Focus;
 * the session stays RUNNING. **(Deviation** from the plan's PauseFocus/StartOrResumeFocus, which would end the step
 * run as "End for now" does.)
 *
 * The tap carries the step it was drawn for: if the session has moved on, the tap is ignored and the surface redrawn
 * from the database. One process-wide lock serialises taps, so a double Done completes one step.
 */
class FocusRemoteControl(
    private val tasks: TaskRepository,
    private val sessions: FocusSessionRepository,
    private val settings: SettingsRepository,
    private val completeCurrentStep: CompleteCurrentStep,
    private val adjustTimer: AdjustTimer,
    private val surface: FocusTimerSurface,
    private val clock: Clock,
    private val timing: ObserveTiming,
) {
    suspend operator fun invoke(taskId: TaskId, stepId: StepId?, action: FocusRemoteAction): FocusRemoteResult = lock.withLock {
        val session = sessions.getActive(taskId)
        if (session == null || session.state != FocusSessionState.RUNNING) {
            surface.clear()
            return@withLock FocusRemoteResult.Ignored
        }
        if (stepId != null && session.currentStepId != stepId) {
            push(taskId)
            return@withLock FocusRemoteResult.Ignored
        }
        when (action) {
            FocusRemoteAction.DONE -> when (completeCurrentStep(taskId)) {
                is FocusAdvance.TaskCompleted -> {
                    surface.clear()
                    return@withLock FocusRemoteResult.TaskCompleted
                }
                FocusAdvance.NoSession -> {
                    surface.clear()
                    return@withLock FocusRemoteResult.Ignored
                }
                is FocusAdvance.NextStep, is FocusAdvance.OnlySkippedLeft -> Unit
            }
            FocusRemoteAction.PLUS_FIVE -> adjustTimer(taskId, TimerAdjustment.AddMinutes(PLUS_MINUTES))
            FocusRemoteAction.PAUSE -> adjustTimer(taskId, TimerAdjustment.Pause)
            FocusRemoteAction.RESUME -> adjustTimer(taskId, TimerAdjustment.Resume)
        }
        push(taskId)
        FocusRemoteResult.Applied
    }

    /** Redraws the surface from the stored session; clears it when there is nothing left to show. */
    private suspend fun push(taskId: TaskId) {
        val state = FocusSurfaceMapper.from(
            task = tasks.getTask(taskId),
            steps = tasks.getSteps(taskId),
            session = sessions.getActive(taskId),
            settings = settings.settings.first(),
            now = clock.nowMs(),
            factors = timing.current(),
        )
        if (state == null) surface.clear() else surface.update(state)
    }

    companion object {
        const val PLUS_MINUTES: Int = 5
        private val lock = Mutex()
    }
}
