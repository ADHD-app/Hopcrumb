package app.hopcrumb.platform

import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.port.LocalTimeCalculator
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.offsetAt
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * [LocalTimeCalculator] with kotlinx-datetime (plan §8.1). [zone] is read on every call so a time-zone change is
 * picked up without restarting the app (the platform module passes the device's current zone).
 */
class KotlinxLocalTimeCalculator(
    private val is24Hour: () -> Boolean = { true },
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) : LocalTimeCalculator {

    /** The phone's 12/24-hour setting, read on every call (docs/plans/TIME_BLINDNESS.md D7). */
    override fun is24HourClock(): Boolean = is24Hour()

    override fun minuteOfDay(at: EpochMs): Int {
        val local = Instant.fromEpochMilliseconds(at).toLocalDateTime(zone())
        return local.hour * 60 + local.minute
    }

    override fun atMinuteOfDay(at: EpochMs, minuteOfDay: Int, dayOffset: Int): EpochMs {
        val tz = zone()
        val minute = minuteOfDay.coerceIn(0, MINUTES_PER_DAY - 1)
        val date = Instant.fromEpochMilliseconds(at).toLocalDateTime(tz).date.plus(DatePeriod(days = dayOffset))
        val wanted = LocalDateTime(date, LocalTime(minute / 60, minute % 60))
        val resolved = wanted.toInstant(tz)
        if (resolved.toLocalDateTime(tz) == wanted) return resolved.toEpochMilliseconds()
        // DST gap: kotlinx-datetime shifts forward by the gap length; the contract wants the first valid instant after it.
        return firstInstantWithOffsetOf(tz, low = wanted.toInstant(tz.offsetAt(resolved)), high = resolved)
    }

    /** Smallest instant in (low, high] whose offset equals the offset at [high] (the end of the gap), to the second. */
    private fun firstInstantWithOffsetOf(tz: TimeZone, low: Instant, high: Instant): EpochMs {
        val after = tz.offsetAt(high)
        var lo = low.epochSeconds
        var hi = high.epochSeconds
        while (hi - lo > 1) {
            val mid = lo + (hi - lo) / 2
            if (tz.offsetAt(Instant.fromEpochSeconds(mid)) == after) hi = mid else lo = mid
        }
        return hi * 1000
    }

    private companion object {
        const val MINUTES_PER_DAY = 24 * 60
    }
}
