package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.FocusSurfaceMapper
import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TimingFactors
import app.hopcrumb.core.testing.FakeDomain
import app.hopcrumb.core.testing.Fixtures
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Real Focus runs feed the factor, and the factor plans the next timers (docs/plans/TIME_BLINDNESS.md D1, D6). */
class ObserveTimingTest {
    private val d = FakeDomain()

    /** One task of [n] 10-minute template steps, each done in Focus after [minutesEach] minutes. */
    private suspend fun finishSteps(id: String, n: Int, minutesEach: Long) {
        d.db.seed(
            Fixtures.task(id = id),
            (0 until n).map { Fixtures.step(taskId = id, position = it, estimateMin = 10, source = StepSource.TEMPLATE) },
        )
        d.startOrResumeFocus(TaskId(id))
        repeat(n) {
            d.clock.advanceMinutes(minutesEach)
            d.completeCurrentStep(TaskId(id))
        }
    }

    @Test
    fun eightFocusedSteps_giveAFactor_andTheNextTimerUsesIt() = runTest {
        finishSteps("a", 7, 15)
        assertTrue(d.observeTiming.current().isEmpty) // AC-V2-2-1: under 8 samples, nothing learned

        finishSteps("b", 1, 15)
        assertEquals(1.5, d.observeTiming.current().factorFor(StepSource.TEMPLATE)!!, 1e-9)

        d.db.seed(Fixtures.task(id = "c"), listOf(Fixtures.step(taskId = "c", estimateMin = 10, source = StepSource.TEMPLATE)))
        val session = assertNotNull(d.startOrResumeFocus(TaskId("c")))
        assertEquals(15 * 60, session.timer!!.plannedSec)
    }

    @Test
    fun stepsResumedAfterEndForNow_countTheirWholeTime() = runTest {
        d.db.seed(
            Fixtures.task(id = "a"),
            (0 until 8).map { Fixtures.step(taskId = "a", position = it, estimateMin = 10, source = StepSource.TEMPLATE) },
        )
        val t = TaskId("a")
        d.startOrResumeFocus(t)
        d.clock.advanceMinutes(8)
        d.pauseFocus(t) // End for now after 8 min
        d.startOrResumeFocus(t)
        d.clock.advanceMinutes(12)
        d.completeCurrentStep(t) // 20 min in two runs
        repeat(7) {
            d.clock.advanceMinutes(20)
            d.completeCurrentStep(t)
        }
        assertEquals(2.0, d.observeTiming.current().overall!!, 1e-9)
    }

    @Test
    fun useMyRealTimesOff_givesNoFactorAtOnce_andResetForgets() = runTest {
        finishSteps("a", 8, 15)
        d.settings.update { it.copy(useRealTimes = false) }
        assertEquals(TimingFactors.NONE, d.observeTiming().first())

        d.settings.update { it.copy(useRealTimes = true) }
        assertTrue(!d.observeTiming.current().isEmpty)
        d.clock.advanceSeconds(1)
        d.resetTiming()
        assertTrue(d.observeTiming.current().isEmpty)
    }

    @Test
    fun skippedSteps_andStepsWithoutAGuess_areNotSamples() = runTest {
        d.db.seed(
            Fixtures.task(id = "a"),
            (0 until 10).map { Fixtures.step(taskId = "a", position = it, estimateMin = if (it < 5) null else 10) },
        )
        val t = TaskId("a")
        d.startOrResumeFocus(t)
        repeat(5) { d.clock.advanceMinutes(10); d.completeCurrentStep(t) } // no estimate
        repeat(5) { d.clock.advanceMinutes(10); d.skipCurrentStep(t) }
        assertTrue(d.observeTiming.current().isEmpty)
    }

    @Test
    fun theLockScreen_getsADoneAroundTime_whileRunning() = runTest {
        d.db.seed(Fixtures.task(), listOf(Fixtures.step(position = 0, estimateMin = 10), Fixtures.step(position = 1, estimateMin = 20)))
        val t = TaskId("t1")
        d.startOrResumeFocus(t)
        val now = d.clock.nowMs()
        fun map(settings: app.hopcrumb.core.domain.model.Settings) =
            FocusSurfaceMapper.from(d.db.task(t), d.db.stepsOf(t), d.db.sessions.value.values.single(), settings, now)

        val running = map(app.hopcrumb.core.domain.model.Settings())!!
        val expected = ((now + 30 * 60_000L + 150_000L) / 300_000L) * 300_000L
        assertEquals(expected, running.finishAtMs)
        assertNull(map(app.hopcrumb.core.domain.model.Settings(lockScreenShowsStep = false))!!.finishAtMs)

        d.adjustTimer(t, TimerAdjustment.Pause)
        assertNull(FocusSurfaceMapper.from(d.db.task(t), d.db.stepsOf(t), d.sessions.getActive(t), app.hopcrumb.core.domain.model.Settings(), now)!!.finishAtMs)
        assertEquals(StepStatus.TODO, d.db.stepsOf(t).first().status)
    }
}
