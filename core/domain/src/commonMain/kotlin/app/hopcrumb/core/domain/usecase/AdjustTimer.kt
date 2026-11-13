package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.FocusTimerEngine
import app.hopcrumb.core.domain.model.FocusSession
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.FocusSessionRepository

/** Timer controls inside a running session (AC-F6-4, AC-F6-9). */
sealed interface TimerAdjustment {
    /** The "+2" / "+5" chips. */
    data class AddMinutes(val minutes: Int) : TimerAdjustment
    /** "Do 2 minutes only": 2:00 from now, running. */
    data object TwoMinutesOnly : TimerAdjustment
    /** Tapping the timer. */
    data object TogglePause : TimerAdjustment
    data object Pause : TimerAdjustment
    data object Resume : TimerAdjustment
}

/**
 * Applies a [TimerAdjustment] to the current step's stored timer through [FocusTimerEngine]. The platform layer
 * re-schedules the end alarm from the returned session's `endAt`. Null when there is no session or timer.
 */
class AdjustTimer(
    private val sessions: FocusSessionRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(taskId: TaskId, adjustment: TimerAdjustment): FocusSession? {
        val session = sessions.getActive(taskId) ?: return null
        val timer = session.timer ?: return null
        val now = clock.nowMs()
        val updated = when (adjustment) {
            is TimerAdjustment.AddMinutes -> FocusTimerEngine.addMinutes(timer, adjustment.minutes, now)
            TimerAdjustment.TwoMinutesOnly -> FocusTimerEngine.setRemaining(timer, FocusTimerEngine.TWO_MINUTES_SEC, now)
            TimerAdjustment.TogglePause -> FocusTimerEngine.toggle(timer, now)
            TimerAdjustment.Pause -> FocusTimerEngine.pause(timer, now)
            TimerAdjustment.Resume -> FocusTimerEngine.resume(timer, now)
        }
        val result = session.copy(timer = updated)
        sessions.upsert(result)
        return result
    }
}
