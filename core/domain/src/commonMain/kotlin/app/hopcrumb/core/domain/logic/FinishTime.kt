package app.hopcrumb.core.domain.logic

import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.port.LocalTimeCalculator

/** "Done around 4:35" (docs/plans/TIME_BLINDNESS.md D7): the instant, its local minute of day, and whether it is tomorrow. */
data class FinishTime(val atMs: EpochMs, val minuteOfDay: Int, val tomorrow: Boolean)

object FinishTimeCalculator {
    /** Past this, a clock time stops meaning anything; nothing is shown (D7). */
    const val MAX_MINUTES: Int = 8 * 60
    private const val MINUTE_MS = 60_000L
    private const val ROUND_MS = 5 * MINUTE_MS

    /**
     * `now + remainingMinutes`, rounded to the nearest 5 minutes ("around"); null when the remaining time is unknown,
     * zero, or over [MAX_MINUTES].
     */
    fun of(now: EpochMs, remainingMinutes: Int?, clock: LocalTimeCalculator): FinishTime? {
        val at = atMs(now, remainingMinutes) ?: return null
        return FinishTime(at, clock.minuteOfDay(at), tomorrow = clock.startOfDay(at) > clock.startOfDay(now))
    }

    /** The rounded instant alone, for surfaces that format it themselves (the lock screen). */
    fun atMs(now: EpochMs, remainingMinutes: Int?): EpochMs? {
        if (remainingMinutes == null || remainingMinutes <= 0 || remainingMinutes > MAX_MINUTES) return null
        val raw = now + remainingMinutes * MINUTE_MS
        return ((raw + ROUND_MS / 2).floorDiv(ROUND_MS)) * ROUND_MS
    }

    /** "16:35" on a 24-hour phone, "4:35 PM" on a 12-hour one (UI is English only, AC-F14-2). */
    fun clockText(minuteOfDay: Int, is24Hour: Boolean): String {
        val h = minuteOfDay / 60
        val m = (minuteOfDay % 60).toString().padStart(2, '0')
        if (is24Hour) return "${h.toString().padStart(2, '0')}:$m"
        val h12 = if (h % 12 == 0) 12 else h % 12
        return "$h12:$m ${if (h < 12) "AM" else "PM"}"
    }
}
