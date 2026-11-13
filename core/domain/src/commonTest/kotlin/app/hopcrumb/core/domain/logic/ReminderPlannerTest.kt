package app.hopcrumb.core.domain.logic

import app.hopcrumb.core.domain.model.ReminderStatus
import app.hopcrumb.core.domain.model.Settings
import app.hopcrumb.core.testing.FakeLocalTimeCalculator
import app.hopcrumb.core.testing.FakeLocalTimeCalculator.Companion.at
import app.hopcrumb.core.testing.Fixtures
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReminderPlannerTest {
    private val planner = ReminderPlanner(FakeLocalTimeCalculator())
    private val settings = Settings() // quiet hours 21:00–08:00

    @Test
    fun quietHours_wrapMidnight() {
        assertTrue(planner.isInQuietHours(at(hour = 21), settings))
        assertTrue(planner.isInQuietHours(at(hour = 23, minute = 59), settings))
        assertTrue(planner.isInQuietHours(at(hour = 3), settings))
        assertTrue(planner.isInQuietHours(at(hour = 7, minute = 59), settings))
        assertFalse(planner.isInQuietHours(at(hour = 8), settings))
        assertFalse(planner.isInQuietHours(at(hour = 20, minute = 59), settings))
    }

    @Test
    fun quietHours_sameDayRange_andDisabledWhenStartEqualsEnd() {
        val daytime = settings.copy(quietStartMinuteOfDay = 13 * 60, quietEndMinuteOfDay = 14 * 60)
        assertTrue(planner.isInQuietHours(at(hour = 13, minute = 30), daytime))
        assertFalse(planner.isInQuietHours(at(hour = 14), daytime))
        val none = settings.copy(quietStartMinuteOfDay = 0, quietEndMinuteOfDay = 0)
        assertFalse(planner.isInQuietHours(at(hour = 3), none))
    }

    @Test
    fun moveOutOfQuietHours_eveningGoesToNextMorning_nightGoesToSameMorning() {
        assertEquals(at(day = 1, hour = 8), planner.moveOutOfQuietHours(at(hour = 22), settings))
        assertEquals(at(hour = 8), planner.moveOutOfQuietHours(at(hour = 2), settings))
        assertEquals(at(hour = 12), planner.moveOutOfQuietHours(at(hour = 12), settings))
    }

    @Test
    fun inOneHour_isMovedOutOfQuietHours() {
        assertEquals(at(hour = 15), planner.fireAtFor(ReminderChoice.InOneHour, at(hour = 14), settings))
        assertEquals(at(day = 1, hour = 8), planner.fireAtFor(ReminderChoice.InOneHour, at(hour = 20, minute = 30), settings))
    }

    @Test
    fun thisEvening_is18_todayOrTomorrowWhenPassed() {
        assertEquals(at(hour = 18), planner.fireAtFor(ReminderChoice.ThisEvening, at(hour = 10), settings))
        assertEquals(at(day = 1, hour = 18), planner.fireAtFor(ReminderChoice.ThisEvening, at(hour = 19), settings))
    }

    @Test
    fun thisEvening_insideCustomQuietHours_isMovedToTheirEnd() {
        val early = settings.copy(quietStartMinuteOfDay = 17 * 60, quietEndMinuteOfDay = 7 * 60)
        assertEquals(at(day = 1, hour = 7), planner.fireAtFor(ReminderChoice.ThisEvening, at(hour = 10), early))
    }

    @Test
    fun tomorrowMorning_is9Tomorrow() {
        assertEquals(at(day = 1, hour = 9), planner.fireAtFor(ReminderChoice.TomorrowMorning, at(hour = 23), settings))
        val lateQuiet = settings.copy(quietEndMinuteOfDay = 10 * 60)
        assertEquals(at(day = 1, hour = 10), planner.fireAtFor(ReminderChoice.TomorrowMorning, at(hour = 12), lateQuiet))
    }

    @Test
    fun pickedTime_isHonouredEvenInQuietHours() {
        val picked = at(hour = 23, minute = 15)
        assertEquals(picked, planner.fireAtFor(ReminderChoice.At(picked), at(hour = 12), settings))
    }

    @Test
    fun later_snoozesOneHour_whileCountBelow3() {
        val fired = Fixtures.reminder(status = ReminderStatus.FIRED, snoozeCount = 0)
        val snoozed = planner.later(fired, at(hour = 10), settings)
        assertEquals(ReminderStatus.SNOOZED, snoozed.status)
        assertEquals(1, snoozed.snoozeCount)
        assertEquals(at(hour = 11), snoozed.fireAt)

        val third = planner.later(fired.copy(snoozeCount = 2), at(hour = 10), settings)
        assertEquals(ReminderStatus.SNOOZED, third.status)
        assertEquals(3, third.snoozeCount)
    }

    @Test
    fun later_atCount3_endsQuietly() {
        val fired = Fixtures.reminder(status = ReminderStatus.FIRED, snoozeCount = 3)
        assertFalse(planner.canSnooze(fired))
        val ended = planner.later(fired, at(hour = 10), settings)
        assertEquals(ReminderStatus.ENDED, ended.status)
        assertEquals(3, ended.snoozeCount)
    }

    @Test
    fun later_snoozeNeverLandsInQuietHours() {
        val fired = Fixtures.reminder(status = ReminderStatus.FIRED)
        assertEquals(at(day = 1, hour = 8), planner.later(fired, at(hour = 20, minute = 30), settings).fireAt)
    }

    @Test
    fun later_onNonFiredReminder_isNoOp() {
        val scheduled = Fixtures.reminder(status = ReminderStatus.SCHEDULED)
        assertEquals(scheduled, planner.later(scheduled, at(hour = 10), settings))
    }

    @Test
    fun dailyCheckIn_nextOccurrence_honoursChosenTime() {
        val s = settings.copy(dailyCheckInMinuteOfDay = 9 * 60)
        assertEquals(at(hour = 9), planner.nextDailyCheckIn(at(hour = 7), s))
        assertEquals(at(day = 1, hour = 9), planner.nextDailyCheckIn(at(hour = 9), s))
        val inQuiet = settings.copy(dailyCheckInMinuteOfDay = 22 * 60)
        assertEquals(at(hour = 22), planner.nextDailyCheckIn(at(hour = 12), inQuiet))
    }

    @Test
    fun dailyCheckIn_autoOffAfter5IgnoredDays() {
        val on = settings.copy(dailyCheckInEnabled = true)
        assertFalse(planner.shouldAutoPauseCheckIn(on.copy(dailyCheckInIgnoredDays = 4)))
        assertTrue(planner.shouldAutoPauseCheckIn(on.copy(dailyCheckInIgnoredDays = 5)))
        assertFalse(planner.shouldAutoPauseCheckIn(on.copy(dailyCheckInEnabled = false, dailyCheckInIgnoredDays = 9)))
        assertEquals(5, planner.ignoredDaysAfterFire(on.copy(dailyCheckInIgnoredDays = 4)))
    }

    @Test
    fun reconcile_endsPastScheduledReminders_neverMarksMissed() {
        val past = Fixtures.reminder(fireAt = at(hour = 8))
        assertEquals(ReminderStatus.ENDED, planner.reconcile(past, at(hour = 12))?.status)
        assertNull(planner.reconcile(past, at(hour = 8, minute = 5)))
        assertNull(planner.reconcile(past.copy(status = ReminderStatus.ACTED), at(hour = 12)))
    }

    @Test
    fun soonest_keepsOpenRemindersSortedAndCapped() {
        val list = (0 until 50).map { Fixtures.reminder(id = "r$it", fireAt = 1_000L - it) } +
            Fixtures.reminder(id = "done", status = ReminderStatus.ENDED, fireAt = 0)
        val soonest = planner.soonest(list)
        assertEquals(40, soonest.size)
        assertEquals(951L, soonest.first().fireAt)
        assertTrue(soonest.none { it.status == ReminderStatus.ENDED })
    }
}
