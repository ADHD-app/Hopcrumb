package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.StarterRoutines
import app.hopcrumb.core.domain.model.RecurrenceRule
import app.hopcrumb.core.domain.model.ReminderKind
import app.hopcrumb.core.domain.model.ReminderStatus
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.testing.FakeDomain
import app.hopcrumb.core.testing.FakeLocalTimeCalculator
import app.hopcrumb.core.testing.Fixtures
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Recurrence rules (docs/plans/ROUTINES.md R2). Day 20405 is Thursday 2025-11-13. */
class RecurrenceRuleTest {
    private val thursday = 20405L

    @Test
    fun dayOfWeek_isMondayBased() {
        assertEquals(4, RecurrenceRule.isoDayOfWeek(thursday))
        assertEquals(1, RecurrenceRule.isoDayOfWeek(thursday + 4))
        assertEquals(7, RecurrenceRule.isoDayOfWeek(thursday + 3))
        assertEquals(thursday - 3, RecurrenceRule.mondayOf(thursday))
    }

    @Test
    fun weekdays_skipTheWeekend() {
        val rule = RecurrenceRule.weekdays(thursday)
        assertEquals(listOf(true, true, false, false, true), (0..4).map { rule.isDue(thursday + it) })
        assertEquals(thursday + 4, rule.nextDue(thursday + 2))
    }

    @Test
    fun everyTwoWeeks_countsWeeksFromTheStartWeek() {
        val rule = RecurrenceRule(days = 1 shl 0, everyWeeks = 2, startDay = thursday) // Mondays
        assertFalse(rule.isDue(thursday + 4), "next Monday is in week 1")
        assertTrue(rule.isDue(thursday + 11), "the Monday after is in week 2")
        assertEquals(thursday + 11, rule.nextDue(thursday))
    }

    @Test
    fun nothingBeforeTheStart() {
        assertFalse(RecurrenceRule.daily(thursday).isDue(thursday - 1))
    }

    @Test
    fun theLocalDate_followsTheTimeZone() {
        val at = FakeLocalTimeCalculator.at(day = 0, hour = 23)
        assertEquals(FakeLocalTimeCalculator().epochDay(at) + 1, FakeLocalTimeCalculator(offsetMinutes = 120).epochDay(at))
        assertEquals(FakeLocalTimeCalculator().epochDay(at), FakeLocalTimeCalculator(offsetMinutes = -300).epochDay(at + 3_600_000))
    }
}

/** Routines and repeats (docs/plans/ROUTINES.md, AC-V2-5-1..3). */
class RoutinesTest {
    private val d = FakeDomain()
    private val t = TaskId("t1")

    private suspend fun dailyFromTask(reminder: Int? = null) = d.run {
        db.seed(Fixtures.task(title = "Morning", touchedAt = clock.nowMs()), listOf(Fixtures.step(position = 0, text = "Water"), Fixtures.step(position = 1, text = "Teeth")))
        saveRoutine(t, RepeatChoice(RecurrenceRule.ALL, reminderMinute = reminder))!!
    }

    private fun occurrences() = d.db.tasks.value.values.filter { it.routineId != null }.sortedBy { it.occurrenceDay }

    @Test
    fun repeat_turnsTheTaskIntoTodaysOccurrence_withoutADuplicate() = runTest {
        val routine = dailyFromTask()
        assertEquals(listOf("Water", "Teeth"), routine.steps.map { it.text })
        assertTrue(d.spawnDueOccurrences().isEmpty(), "the task itself is today's occurrence")
        assertEquals(listOf(t), occurrences().map { it.id })
    }

    @Test
    fun theNextDay_getsAFreshCopy_withStepsReset() = runTest {
        dailyFromTask()
        d.toggleStepDone(t, d.db.stepsOf(t).first().id)
        d.clock.advanceDays(1)
        val created = d.spawnDueOccurrences()
        assertEquals(1, created.size)
        val steps = d.db.stepsOf(created.single())
        assertEquals(listOf("Water", "Teeth"), steps.map { it.text })
        assertTrue(steps.all { it.status == StepStatus.TODO })
        assertEquals(TaskStatus.READY, d.db.task(created.single()).status)
    }

    @Test
    fun spawning_isIdempotent_evenWhenRunTogether() = runTest {
        dailyFromTask()
        d.clock.advanceDays(1)
        val runs = List(3) { async { d.spawnDueOccurrences() } }.awaitAll()
        assertEquals(1, runs.sumOf { it.size }) // AC-V2-5-2
        assertTrue(d.spawnDueOccurrences().isEmpty())
        assertEquals(2, occurrences().size)
    }

    @Test
    fun daysAway_leaveNoBacklog_onlyToday() = runTest {
        dailyFromTask()
        d.clock.advanceDays(5)
        d.spawnDueOccurrences()
        assertEquals(2, occurrences().size, "today and the original, nothing for the 4 days between")
    }

    @Test
    fun home_showsTodaysRoutines_andLetsYesterdaysRest() = runTest {
        dailyFromTask()
        var home = d.observeHome().first()
        assertEquals(listOf(t), home.todaysRoutines.map { it.task.id })
        assertTrue(home.ready.none { it.task.id == t })

        d.clock.advanceDays(1)
        val today = d.spawnDueOccurrences().single()
        home = d.observeHome().first()
        assertEquals(listOf(today), home.todaysRoutines.map { it.task.id })
        assertTrue(home.resting.any { it.task.id == t }, "not done yesterday: it rests, no missed count") // AC-V2-5-3
    }

    @Test
    fun aDoneRoutine_countsAsDoneToday() = runTest {
        dailyFromTask()
        d.db.stepsOf(t).forEach { d.toggleStepDone(t, it.id) }
        val home = d.observeHome().first()
        assertTrue(home.todaysRoutines.isEmpty())
        assertEquals(1, home.routinesDoneToday)
    }

    @Test
    fun weekdaysOnly_notDueOnSaturday() = runTest {
        d.db.seed(Fixtures.task(), listOf(Fixtures.step()))
        d.saveRoutine(t, RepeatChoice(RecurrenceRule.WEEKDAYS))
        d.clock.advanceDays(2) // Saturday
        assertTrue(d.spawnDueOccurrences().isEmpty())
        d.clock.advanceDays(2) // Monday
        assertEquals(1, d.spawnDueOccurrences().size)
    }

    @Test
    fun editing_changesFutureOccurrencesOnly() = runTest {
        dailyFromTask()
        d.addStep(t, "Stretch")
        d.saveRoutine(t, RepeatChoice(RecurrenceRule.ALL))
        d.clock.advanceDays(1)
        val next = d.spawnDueOccurrences().single()
        assertEquals(listOf("Water", "Teeth", "Stretch"), d.db.stepsOf(next).map { it.text })
    }

    @Test
    fun stopRepeating_makesNoMoreAndKeepsWhatExists() = runTest {
        val routine = dailyFromTask(reminder = 7 * 60 + 30)
        d.stopRoutine(routine.id)
        d.clock.advanceDays(1)
        assertTrue(d.spawnDueOccurrences().isEmpty())
        assertNotNull(d.db.tasks.value[t])
        assertEquals(ReminderStatus.CANCELLED, d.reminders.get(RoutineReminders.idFor(routine.id))?.status)
    }

    @Test
    fun theReminder_isPlannedForTheNextDueTime() = runTest {
        // Clock: Thursday 02:13 UTC. 07:30 today is still ahead.
        val routine = dailyFromTask(reminder = 7 * 60 + 30)
        val r = assertNotNull(d.reminders.get(RoutineReminders.idFor(routine.id)))
        assertEquals(ReminderKind.ROUTINE, r.kind)
        assertEquals(d.localTime.atMinuteOfDay(d.clock.nowMs(), 7 * 60 + 30), r.fireAt)
        assertEquals("Morning", d.scheduler.pending[r.id]?.title)

        // Today's occurrence done: tomorrow instead.
        d.db.stepsOf(t).forEach { d.toggleStepDone(t, it.id) }
        d.planRoutineReminders()
        assertEquals(d.localTime.atMinuteOfDay(d.clock.nowMs(), 7 * 60 + 30, 1), d.reminders.get(r.id)?.fireAt)
    }

    @Test
    fun noReminderTime_noReminder() = runTest {
        val routine = dailyFromTask(reminder = null)
        assertNull(d.reminders.get(RoutineReminders.idFor(routine.id)))
    }

    @Test
    fun aStarterRoutine_isAddedWithTodaysOccurrence() = runTest {
        val morning = StarterRoutines.all.first { it.id == "morning" }
        val id = d.addStarterRoutine(morning)
        val occ = occurrences().single()
        assertEquals(id, occ.routineId)
        assertEquals("Morning", occ.title)
        assertEquals(morning.steps.size, d.db.stepsOf(occ.id).size)
    }
}
