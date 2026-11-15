package app.hopcrumb.core.domain.model

/**
 * A repeating task (docs/plans/ROUTINES.md R1). The routine keeps its own copy of the title and steps; each due day
 * gets a fresh task (an occurrence) built from it. Editing a routine changes future occurrences only.
 */
data class Routine(
    val id: RoutineId,
    /** 1..120 characters. */
    val title: String,
    val notes: String?,
    val steps: List<RoutineStep>,
    val rule: RecurrenceRule,
    /** "Start my morning at 7:30": local minute of day, or null for no reminder (R5). */
    val reminderMinute: Int?,
    /** Routine mode: the next step starts by itself when a step's time is up. Off by default (AC-V2-5-4). */
    val autoAdvance: Boolean,
    val createdAt: EpochMs,
    val updatedAt: EpochMs,
    /** "Stop repeating": no new occurrences; past ones stay as they are. */
    val archivedAt: EpochMs?,
)

data class RoutineStep(val text: String, val estimateMin: Int?, val source: StepSource)

/**
 * Which local dates a routine is due on (R2). [days] is a bitmask Monday = bit 0 … Sunday = bit 6; [everyWeeks] ≥ 1
 * counts weeks (Monday-based) from the week of [startDay]. Pure: dates come from `LocalTimeCalculator.epochDay`, so time
 * zones and DST are the caller's local date.
 */
data class RecurrenceRule(val days: Int, val everyWeeks: Int = 1, val startDay: Long) {
    init {
        require(days in 1..ALL) { "at least one day" }
        require(everyWeeks in 1..MAX_WEEKS) { "every 1 to $MAX_WEEKS weeks" }
    }

    fun isDue(day: Long): Boolean {
        if (day < startDay) return false
        if (days and (1 shl (isoDayOfWeek(day) - 1)) == 0) return false
        if (everyWeeks == 1) return true
        return ((mondayOf(day) - mondayOf(startDay)) / 7) % everyWeeks == 0L
    }

    /** The first due day on or after [from], or null if none within one full cycle (cannot happen for a valid rule). */
    fun nextDue(from: Long): Long? = (0 until 7L * everyWeeks + 7).map { from + it }.firstOrNull(::isDue)

    val isEveryDay: Boolean get() = days == ALL && everyWeeks == 1
    val isWeekdays: Boolean get() = days == WEEKDAYS && everyWeeks == 1

    companion object {
        const val ALL = 0b1111111
        const val WEEKDAYS = 0b0011111
        const val WEEKEND = 0b1100000
        const val MAX_WEEKS = 4

        /** 1 = Monday … 7 = Sunday; 1970-01-01 was a Thursday. */
        fun isoDayOfWeek(day: Long): Int = ((day + 3).mod(7L) + 1).toInt()

        fun mondayOf(day: Long): Long = day - (isoDayOfWeek(day) - 1)

        fun daily(startDay: Long) = RecurrenceRule(ALL, 1, startDay)
        fun weekdays(startDay: Long) = RecurrenceRule(WEEKDAYS, 1, startDay)
    }
}
