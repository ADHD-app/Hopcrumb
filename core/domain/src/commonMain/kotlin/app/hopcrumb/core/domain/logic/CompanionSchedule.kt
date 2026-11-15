package app.hopcrumb.core.domain.logic

import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.model.FocusSession

/**
 * When the focus companion checks in (docs/plans/FOCUS_COMPANION.md C1). Nothing is stored: check-ins fall on each
 * multiple of the interval of **focused time in the session**, the time the step timers actually ran. Paused time
 * does not count, +2 / +5 do not move a check-in, and the count survives process death because it comes from the
 * same wall-clock data as the timer.
 */
object CompanionSchedule {
    val INTERVALS: List<Int> = listOf(5, 10, 15)

    /**
     * Seconds the timers ran in [session]: closed runs plus the live timer of the open run. `closeCurrentRun` already
     * splits a resumed step's time across its runs, so the open run counts only its own part.
     */
    fun focusedSec(session: FocusSession, now: EpochMs): Int {
        val closed = session.stepRuns.filter { it.endedAt != null }.sumOf { it.activeSec }
        val currentId = session.currentStepId ?: return closed
        val timer = session.timer ?: return closed
        val earlierOfCurrent = session.stepRuns.filter { it.stepId == currentId && it.endedAt != null }.sumOf { it.activeSec }
        val open = (FocusTimerEngine.elapsedSec(timer, now) - earlierOfCurrent).coerceAtLeast(0)
        return closed + open
    }

    /** How many check-ins are due by [focusedSec] at [intervalMin] minutes (0 when off). */
    fun checkInsDue(focusedSec: Int, intervalMin: Int): Int =
        if (intervalMin <= 0) 0 else focusedSec / (intervalMin * 60)

    /** The check-in to show now, by number (1-based), or null when none is due beyond [lastSeen]. */
    fun dueCheckIn(focusedSec: Int, intervalMin: Int, lastSeen: Int): Int? =
        checkInsDue(focusedSec, intervalMin).takeIf { it > lastSeen }
}
