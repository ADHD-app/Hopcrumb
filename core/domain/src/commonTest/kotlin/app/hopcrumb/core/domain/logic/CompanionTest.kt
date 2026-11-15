package app.hopcrumb.core.domain.logic

import app.hopcrumb.core.domain.model.StepStatus.TODO
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.usecase.TimerAdjustment
import app.hopcrumb.core.testing.FakeDomain
import app.hopcrumb.core.testing.Fixtures
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CompanionScheduleTest {
    private val d = FakeDomain()
    private val t = TaskId("t1")

    private suspend fun focused() = CompanionSchedule.focusedSec(d.sessions.getActive(t)!!, d.clock.nowMs())

    @Test
    fun checkIns_fallOnFocusedTime_acrossSteps() = runTest {
        d.db.seed(Fixtures.task(), (0 until 3).map { Fixtures.step(position = it, estimateMin = 10) })
        d.startOrResumeFocus(t)
        d.clock.advanceMinutes(7)
        d.completeCurrentStep(t)
        d.clock.advanceMinutes(4)
        assertEquals(11 * 60, focused())
        assertEquals(1, CompanionSchedule.dueCheckIn(focused(), 10, lastSeen = 0))
        assertNull(CompanionSchedule.dueCheckIn(focused(), 10, lastSeen = 1))
        assertEquals(2, CompanionSchedule.checkInsDue(focused(), 5))
    }

    @Test
    fun pausedTime_doesNotCount_andPlusFiveDoesNotMoveACheckIn() = runTest {
        d.db.seed(Fixtures.task(), listOf(Fixtures.step(estimateMin = 30)))
        d.startOrResumeFocus(t)
        d.clock.advanceMinutes(6)
        d.adjustTimer(t, TimerAdjustment.Pause)
        d.clock.advanceMinutes(30)
        assertEquals(6 * 60, focused())
        d.adjustTimer(t, TimerAdjustment.Resume)
        d.adjustTimer(t, TimerAdjustment.AddMinutes(5))
        d.clock.advanceMinutes(4)
        assertEquals(10 * 60, focused())
        assertEquals(1, CompanionSchedule.dueCheckIn(focused(), 10, lastSeen = 0))
    }

    @Test
    fun endForNow_thenResume_keepsTheCount() = runTest {
        d.db.seed(Fixtures.task(), listOf(Fixtures.step(estimateMin = 30)))
        d.startOrResumeFocus(t)
        d.clock.advanceMinutes(8)
        d.pauseFocus(t)
        d.clock.advanceMinutes(60)
        d.startOrResumeFocus(t)
        d.clock.advanceMinutes(3)
        assertEquals(11 * 60, focused())
    }

    @Test
    fun off_neverChecksIn() {
        assertNull(CompanionSchedule.dueCheckIn(3_600, 0, lastSeen = 0))
        assertTrue(Fixtures.steps("t1", TODO).isNotEmpty())
    }
}

class ToneRulesTest {
    @Test
    fun blockedAndClinicalWords_areCaught() {
        assertEquals(listOf("just do it"), ToneRules.violations("Come on, Just do it!"))
        assertEquals(listOf("motivat"), ToneRules.violations("Stay motivated"))
        assertEquals(listOf("it's easy"), ToneRules.violations("It’s easy"))
        assertEquals(listOf("adhd"), ToneRules.violations("Great for ADHD brains"))
        assertTrue(ToneRules.violations("I'll start mine too. Just this step, go.").isEmpty())
    }
}
