package app.hopcrumb.core.domain.logic

import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.model.Reminder
import app.hopcrumb.core.domain.model.ReminderStatus
import app.hopcrumb.core.domain.model.Settings
import app.hopcrumb.core.domain.port.LocalTimeCalculator

/** The four choices of the "Remind me" sheet (AC-F9-1). */
sealed interface ReminderChoice {
    data object InOneHour : ReminderChoice
    /** 18:00. */
    data object ThisEvening : ReminderChoice
    /** 09:00 tomorrow. */
    data object TomorrowMorning : ReminderChoice
    /** "Pick a time…": honoured as chosen, even inside quiet hours (AC-F9-8). */
    data class At(val fireAt: EpochMs) : ReminderChoice
}

/**
 * Pure reminder maths (plan §8.1, 05 F9 and the reminder state machine of 05 §4.2): fire times for presets and
 * snoozes, quiet hours, the snooze limit, the daily check-in and its auto-off. Local time goes through
 * [LocalTimeCalculator].
 */
class ReminderPlanner(private val localTime: LocalTimeCalculator) {

    /** Fire time of a sheet choice. Presets never land in quiet hours; a hand-picked time is honoured. */
    fun fireAtFor(choice: ReminderChoice, now: EpochMs, settings: Settings): EpochMs = when (choice) {
        ReminderChoice.InOneHour -> moveOutOfQuietHours(now + HOUR_MS, settings)
        ReminderChoice.ThisEvening -> moveOutOfQuietHours(nextOccurrence(now, EVENING_MINUTE), settings)
        ReminderChoice.TomorrowMorning -> moveOutOfQuietHours(localTime.atMinuteOfDay(now, MORNING_MINUTE, 1), settings)
        is ReminderChoice.At -> choice.fireAt
    }

    /** "Later": one hour from now, moved out of quiet hours (AC-F9-2, AC-F9-8). */
    fun snoozeFireAt(now: EpochMs, settings: Settings): EpochMs = moveOutOfQuietHours(now + HOUR_MS, settings)

    /** `FIRED → SNOOZED` is allowed while `snoozeCount < 3`. */
    fun canSnooze(reminder: Reminder): Boolean =
        reminder.status == ReminderStatus.FIRED && reminder.snoozeCount < MAX_SNOOZES

    /**
     * "Later" on a fired reminder: `SNOOZED` with `snoozeCount + 1` and a new fire time while `snoozeCount < 3`,
     * otherwise `ENDED` quietly (AC-F9-3). Any other status is returned unchanged.
     */
    fun later(reminder: Reminder, now: EpochMs, settings: Settings): Reminder = when {
        reminder.status != ReminderStatus.FIRED -> reminder
        canSnooze(reminder) -> reminder.copy(
            status = ReminderStatus.SNOOZED,
            snoozeCount = reminder.snoozeCount + 1,
            fireAt = snoozeFireAt(now, settings),
        )
        else -> reminder.copy(status = ReminderStatus.ENDED)
    }

    /** Quiet hours wrap midnight when start > end (default 21:00–08:00). start == end means no quiet hours. */
    fun isInQuietHours(at: EpochMs, settings: Settings): Boolean {
        val start = settings.quietStartMinuteOfDay
        val end = settings.quietEndMinuteOfDay
        if (start == end) return false
        val minute = localTime.minuteOfDay(at)
        return if (start < end) minute in start until end else minute >= start || minute < end
    }

    /** [at] itself when outside quiet hours, else the end of the quiet period that contains it. */
    fun moveOutOfQuietHours(at: EpochMs, settings: Settings): EpochMs =
        if (!isInQuietHours(at, settings)) at else nextOccurrence(at, settings.quietEndMinuteOfDay)

    /** Next daily check-in strictly after [now], at the user's chosen time (honoured even in quiet hours). */
    fun nextDailyCheckIn(now: EpochMs, settings: Settings): EpochMs =
        nextOccurrence(now, settings.dailyCheckInMinuteOfDay)

    /** AC-F9-7: ignored [CHECK_IN_AUTO_OFF_DAYS] days in a row turns the check-in off. */
    fun shouldAutoPauseCheckIn(settings: Settings): Boolean =
        settings.dailyCheckInEnabled && settings.dailyCheckInIgnoredDays >= CHECK_IN_AUTO_OFF_DAYS

    /** A check-in that fired counts as ignored until the user acts on it; acting resets the count. */
    fun ignoredDaysAfterFire(settings: Settings): Int = settings.dailyCheckInIgnoredDays + 1

    /**
     * App-open reconciliation (plan §8.1, iOS cannot run code for an ignored notification): a `SCHEDULED` or
     * `SNOOZED` reminder whose time has passed by more than [graceMs] fired while the app was away and is now `ENDED`;
     * a `FIRED` one that was never acted on ends too. Never marks anything missed. Returns null when unchanged.
     */
    fun reconcile(reminder: Reminder, now: EpochMs, graceMs: Long = DELIVERY_WINDOW_MS): Reminder? = when (reminder.status) {
        ReminderStatus.SCHEDULED, ReminderStatus.SNOOZED ->
            if (reminder.fireAt + graceMs < now) reminder.copy(status = ReminderStatus.ENDED) else null
        else -> null
    }

    /** iOS keeps at most 64 pending notifications: schedule the soonest [limit] open reminders. */
    fun soonest(reminders: List<Reminder>, limit: Int = IOS_PENDING_LIMIT): List<Reminder> =
        reminders.asSequence()
            .filter { it.status == ReminderStatus.SCHEDULED || it.status == ReminderStatus.SNOOZED }
            .sortedBy { it.fireAt }
            .take(limit)
            .toList()

    private fun nextOccurrence(after: EpochMs, minuteOfDay: Int): EpochMs {
        val today = localTime.atMinuteOfDay(after, minuteOfDay, 0)
        return if (today > after) today else localTime.atMinuteOfDay(after, minuteOfDay, 1)
    }

    companion object {
        const val HOUR_MS: Long = 60L * 60L * 1000L
        const val MAX_SNOOZES: Int = 3
        const val CHECK_IN_AUTO_OFF_DAYS: Int = 5
        const val EVENING_MINUTE: Int = 18 * 60
        const val MORNING_MINUTE: Int = 9 * 60
        const val IOS_PENDING_LIMIT: Int = 40

        /** AC-F9-4: delivered within 10 minutes of the chosen time. */
        const val DELIVERY_WINDOW_MS: Long = 10L * 60L * 1000L
    }
}
