package app.hopcrumb.core.domain.logic

import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.model.TimerState

/**
 * Pure state machine over [TimerState] (plan §5.1, §8.2). The timer is data, not a running process: every value is
 * derived from the stored timestamps and wall-clock `now`, so a session survives process death and reboot (AC-F6-12).
 *
 * - `remainingSec = plannedSec - accumulatedSec - (if running: (now - lastStartedAt) / 1000)`; negative = overtime.
 * - `endAt = lastStartedAt + (plannedSec - accumulatedSec) * 1000`, defined only while running.
 *
 * All functions are total: a `now` earlier than `lastStartedAt` (clock moved back) counts as zero elapsed time.
 */
object FocusTimerEngine {
    const val DEFAULT_STEP_MINUTES: Int = 5
    const val MIN_STEP_MINUTES: Int = 2
    const val MAX_STEP_MINUTES: Int = 60
    const val TWO_MINUTES_SEC: Int = 120

    /** AC-F6-3: the step's estimate clamped to 2..60 minutes; 5 minutes with no estimate. */
    fun plannedSecFor(estimateMin: Int?): Int =
        (estimateMin?.coerceIn(MIN_STEP_MINUTES, MAX_STEP_MINUTES) ?: DEFAULT_STEP_MINUTES) * 60

    /** A fresh timer for a step. With [autoStart] false (setting "Start timer automatically" off) it waits paused. */
    fun start(plannedSec: Int, now: EpochMs, autoStart: Boolean = true): TimerState = TimerState(
        plannedSec = plannedSec.coerceAtLeast(0),
        running = autoStart,
        lastStartedAt = if (autoStart) now else null,
        accumulatedSec = 0,
    )

    /** Seconds the timer has run in total. */
    fun elapsedSec(state: TimerState, now: EpochMs): Int = state.accumulatedSec + runningSec(state, now)

    /** Remaining seconds; negative = overtime (shown counting up, AC-F6-6). */
    fun remainingSec(state: TimerState, now: EpochMs): Int = state.plannedSec - elapsedSec(state, now)

    fun isOvertime(state: TimerState, now: EpochMs): Boolean = remainingSec(state, now) < 0

    /** The wall-clock end of the planned time, for alarms and notifications. Null while paused. */
    fun endAt(state: TimerState): EpochMs? {
        val startedAt = state.lastStartedAt ?: return null
        if (!state.running) return null
        return startedAt + (state.plannedSec - state.accumulatedSec).toLong() * 1000L
    }

    fun pause(state: TimerState, now: EpochMs): TimerState {
        if (!state.running) return state
        return state.copy(running = false, lastStartedAt = null, accumulatedSec = elapsedSec(state, now))
    }

    fun resume(state: TimerState, now: EpochMs): TimerState {
        if (state.running) return state
        return state.copy(running = true, lastStartedAt = now)
    }

    /** Tapping the timer (AC-F6-4). */
    fun toggle(state: TimerState, now: EpochMs): TimerState = if (state.running) pause(state, now) else resume(state, now)

    /**
     * "+2" / "+5" (AC-F6-4). Before zero the minutes are added to the planned time. In overtime the timer restarts
     * from the added minutes ("+2" means two more minutes from now), so the chip never leaves the timer below zero.
     */
    fun addMinutes(state: TimerState, minutes: Int, now: EpochMs): TimerState {
        require(minutes > 0) { "minutes must be positive" }
        val remaining = remainingSec(state, now)
        return if (remaining >= 0) {
            state.copy(plannedSec = state.plannedSec + minutes * 60)
        } else {
            setRemaining(state, minutes * 60, now)
        }
    }

    /** Sets the remaining time to [remainingSec] from now ("Do 2 minutes only", AC-F6-9) and keeps it running. */
    fun setRemaining(state: TimerState, remainingSec: Int, now: EpochMs): TimerState {
        val running = resume(state, now)
        return running.copy(plannedSec = elapsedSec(running, now) + remainingSec.coerceAtLeast(0))
    }

    /**
     * Normalises a stored timer after process death, reboot or a clock change (AC-F6-12). The remaining time is already
     * correct from the timestamps; this only repairs a `lastStartedAt` in the future (clock moved back) and an
     * inconsistent `running` flag.
     */
    fun restore(state: TimerState, now: EpochMs): TimerState = when {
        state.running && state.lastStartedAt == null -> state.copy(lastStartedAt = now)
        !state.running && state.lastStartedAt != null -> state.copy(lastStartedAt = null)
        state.running && state.lastStartedAt!! > now -> state.copy(lastStartedAt = now)
        else -> state
    }

    /** Everything a timer surface needs at [now]. */
    fun snapshot(state: TimerState, now: EpochMs): TimerSnapshot {
        val remaining = remainingSec(state, now)
        val fraction = if (state.plannedSec <= 0) 0f else (remaining.coerceAtLeast(0).toFloat() / state.plannedSec)
        return TimerSnapshot(
            remainingSec = remaining,
            elapsedSec = elapsedSec(state, now),
            running = state.running,
            overtime = remaining < 0,
            endAtMs = endAt(state),
            fractionLeft = fraction.coerceIn(0f, 1f),
        )
    }

    private fun runningSec(state: TimerState, now: EpochMs): Int {
        val startedAt = state.lastStartedAt
        if (!state.running || startedAt == null) return 0
        return ((now - startedAt).coerceAtLeast(0L) / 1000L).toInt()
    }
}

/** Derived view of a [TimerState] at one instant. [fractionLeft] drives the ring (1 = full, 0 = empty). */
data class TimerSnapshot(
    val remainingSec: Int,
    val elapsedSec: Int,
    val running: Boolean,
    val overtime: Boolean,
    val endAtMs: EpochMs?,
    val fractionLeft: Float,
)
