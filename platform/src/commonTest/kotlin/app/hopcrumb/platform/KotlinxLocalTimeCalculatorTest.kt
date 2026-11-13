package app.hopcrumb.platform

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals

class KotlinxLocalTimeCalculatorTest {
    private val berlin = TimeZone.of("Europe/Berlin")
    private val calc = KotlinxLocalTimeCalculator { berlin }

    private fun at(text: String) = LocalDateTime.parse(text).toInstant(berlin).toEpochMilliseconds()

    @Test
    fun minuteOfDayUsesTheZone() {
        assertEquals(9 * 60 + 30, calc.minuteOfDay(at("2026-11-13T09:30")))
        assertEquals(0, calc.minuteOfDay(at("2026-11-13T00:00")))
    }

    @Test
    fun atMinuteOfDayWithDayOffset() {
        val now = at("2026-11-13T22:15")
        assertEquals(at("2026-11-14T09:00"), calc.atMinuteOfDay(now, 9 * 60, dayOffset = 1))
        assertEquals(at("2026-11-13T18:00"), calc.atMinuteOfDay(now, 18 * 60))
        assertEquals(at("2026-11-13T00:00"), calc.startOfDay(now))
    }

    @Test
    fun dstGapReturnsFirstValidInstantAfterTheGap() {
        // 2026-03-29: clocks jump from 02:00 to 03:00 in Berlin; 02:30 does not exist.
        val day = at("2026-03-29T12:00")
        assertEquals(at("2026-03-29T03:00"), calc.atMinuteOfDay(day, 2 * 60 + 30))
        assertEquals(at("2026-03-29T03:00"), calc.atMinuteOfDay(day, 2 * 60))
    }

    @Test
    fun dayOffsetAcrossDstKeepsWallClockTime() {
        val beforeSwitch = at("2026-03-28T09:00")
        val next = calc.atMinuteOfDay(beforeSwitch, 9 * 60, dayOffset = 1)
        assertEquals(at("2026-03-29T09:00"), next)
        assertEquals(23L * 60 * 60 * 1000, next - beforeSwitch)
    }

    @Test
    fun outOfRangeMinuteIsClamped() {
        val day = at("2026-11-13T12:00")
        assertEquals(at("2026-11-13T23:59"), calc.atMinuteOfDay(day, 5000))
    }
}
