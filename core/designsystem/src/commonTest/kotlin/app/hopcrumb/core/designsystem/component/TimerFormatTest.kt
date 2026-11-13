package app.hopcrumb.core.designsystem.component

import kotlin.test.Test
import kotlin.test.assertEquals

class TimerFormatTest {
    @Test
    fun digits_countDownThenUpWithPlus() {
        assertEquals("03:04", timerDigits(184))
        assertEquals("00:00", timerDigits(0))
        assertEquals("+01:15", timerDigits(-75))
        assertEquals("75:00", formatMmSs(75 * 60))
    }

    @Test
    fun milestones_onlyAtStartHalfOneMinuteAndZero() {
        assertEquals(TimerMilestone.START, timerMilestone(600, 600))
        assertEquals(TimerMilestone.NONE, timerMilestone(600, 400))
        assertEquals(TimerMilestone.HALF, timerMilestone(600, 300))
        assertEquals(TimerMilestone.ONE_MINUTE, timerMilestone(600, 60))
        assertEquals(TimerMilestone.ZERO, timerMilestone(600, 0))
        assertEquals(TimerMilestone.ZERO, timerMilestone(600, -30))
    }

    @Test
    fun ringSweep_emptiesThenGrowsAgainEachOvertimeLap() {
        assertEquals(1f, ringSweepFraction(1.4f))
        assertEquals(0.5f, ringSweepFraction(0.5f))
        assertEquals(0f, ringSweepFraction(0f))
        assertEquals(0.25f, ringSweepFraction(-0.25f))
        assertEquals(0.25f, ringSweepFraction(-1.25f))
    }
}
