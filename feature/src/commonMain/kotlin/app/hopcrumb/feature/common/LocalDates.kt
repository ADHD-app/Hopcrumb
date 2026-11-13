package app.hopcrumb.feature.common

import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.port.LocalTimeCalculator

private const val MINUTE_MS = 60_000L
private const val DAY_MS = 86_400_000L
private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/**
 * "12 Nov" for "From your dump on {date}" (AC-F3-7), in the device's time zone through [LocalTimeCalculator]
 * (UI language is English only in v1.0, AC-F14-2).
 */
internal fun LocalTimeCalculator.shortDate(at: EpochMs): String {
    val wallMsOfDay = minuteOfDay(at) * MINUTE_MS + at.mod(MINUTE_MS)
    var offset = wallMsOfDay - at.mod(DAY_MS)
    if (offset > DAY_MS / 2) offset -= DAY_MS
    if (offset < -DAY_MS / 2) offset += DAY_MS
    val (_, month, day) = civilFromDays((at + offset).floorDiv(DAY_MS))
    return "$day ${MONTHS[month - 1]}"
}

/** Whole days between the local dates of [from] and [to] (0 = same day). */
internal fun LocalTimeCalculator.daysBetween(from: EpochMs, to: EpochMs): Int =
    ((startOfDay(to) - startOfDay(from) + DAY_MS / 2).floorDiv(DAY_MS)).toInt()

/** Howard Hinnant's days → (year, month, day) for the proleptic Gregorian calendar. */
private fun civilFromDays(days: Long): Triple<Long, Int, Int> {
    val z = days + 719_468
    val era = (if (z >= 0) z else z - 146_096) / 146_097
    val doe = z - era * 146_097
    val yoe = (doe - doe / 1_460 + doe / 36_524 - doe / 146_096) / 365
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val d = (doy - (153 * mp + 2) / 5 + 1).toInt()
    val m = (if (mp < 10) mp + 3 else mp - 9).toInt()
    val y = yoe + era * 400 + if (m <= 2) 1 else 0
    return Triple(y, m, d)
}
