package app.hopcrumb.feature

import app.hopcrumb.core.domain.model.FocusEndReason
import app.hopcrumb.core.domain.model.FocusSession
import app.hopcrumb.core.domain.model.FocusSessionId
import app.hopcrumb.core.domain.model.FocusSessionState
import app.hopcrumb.core.domain.model.StepOutcome
import app.hopcrumb.core.domain.model.StepRun
import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.testing.Fixtures
import app.hopcrumb.feature.done.DoneMomentUiState
import app.hopcrumb.feature.navigation.DoneMoment
import app.hopcrumb.feature.navigation.Focus
import app.hopcrumb.feature.navigation.TaskDetail
import app.hopcrumb.feature.task.EstimatePickerEvent
import app.hopcrumb.feature.task.TaskDetailEvent
import app.hopcrumb.feature.testing.ViewModelHarness
import app.hopcrumb.feature.done.DoneMomentViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Time-blindness aids through the ViewModels (docs/plans/TIME_BLINDNESS.md §5, AC-V2-2-1..5). */
@OptIn(ExperimentalCoroutinesApi::class)
class TimeBlindnessViewModelTest {
    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun vmTest(block: suspend TestScope.(ViewModelHarness) -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        block(ViewModelHarness(CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler))))
    }

    /** Eight finished 10-minute template steps that each took [minutesEach]: a learned factor of minutesEach / 10. */
    private suspend fun ViewModelHarness.learn(minutesEach: Int = 15) {
        val steps = (0 until 8).map {
            Fixtures.step(taskId = "past", position = it, status = StepStatus.DONE, estimateMin = 10, source = StepSource.TEMPLATE)
        }
        domain.db.seed(Fixtures.task(id = "past", status = TaskStatus.DONE), steps)
        val runs = steps.mapIndexed { i, s -> StepRun(s.id, 1_000L * i, 1_000L * i + 1, 600, minutesEach * 60, StepOutcome.DONE) }
        domain.sessions.upsert(
            FocusSession(
                FocusSessionId("past-session"), TaskId("past"), FocusSessionState.ENDED, 0L, 10_000L,
                FocusEndReason.TASK_COMPLETED, null, null, runs,
            ),
        )
    }

    private fun ViewModelHarness.seedTask(vararg estimates: Int?) = domain.db.seed(
        Fixtures.task(),
        estimates.mapIndexed { i, e -> Fixtures.step(position = i, estimateMin = e, source = StepSource.TEMPLATE) },
    )

    @Test
    fun underEightSamples_noMarker_andTheTimerUsesTheGuess() = vmTest { h ->
        h.seedTask(10, 10)
        val task = h.taskDetail(TaskDetail("t1"))
        advanceUntilIdle()
        val s = task.uiState.value
        assertTrue(s.steps.none { it.learned })
        assertEquals(listOf(10, 10), s.steps.map { it.shownMin })
        assertEquals(20, s.totalMinutes)
    }

    @Test
    fun aLearnedFactor_showsOnTheChips_inTheTotal_andInTheFocusTimer() = vmTest { h ->
        h.learn(minutesEach = 15)
        h.seedTask(10, 10)
        val task = h.taskDetail(TaskDetail("t1"))
        advanceUntilIdle()
        val s = task.uiState.value
        assertEquals(listOf(15, 15), s.steps.map { it.shownMin }) // AC-V2-2-2
        assertEquals(listOf(10, 10), s.steps.map { it.estimateMin }, "the guess is kept and still edited")
        assertTrue(s.steps.all { it.learned })
        assertEquals(30, s.totalMinutes)
        assertNotNull(s.finish)

        task.onEvent(TaskDetailEvent.OpenEstimatePicker(s.steps[0].id))
        advanceUntilIdle()
        assertEquals(1.5, task.uiState.value.estimatePicker?.factor)
        task.onEvent(TaskDetailEvent.EstimatePicker(EstimatePickerEvent.Dismiss))

        val focus = h.focus(Focus("t1"))
        advanceUntilIdle()
        assertEquals(15 * 60, focus.uiState.value.totalSeconds)
        assertNotNull(focus.uiState.value.finish)
    }

    @Test
    fun useMyRealTimesOff_restoresThePlainEstimatesAtOnce() = vmTest { h ->
        h.learn()
        h.seedTask(10)
        val task = h.taskDetail(TaskDetail("t1"))
        advanceUntilIdle()
        assertEquals(15, task.uiState.value.steps.single().shownMin)

        h.domain.settings.update { it.copy(useRealTimes = false) } // AC-V2-2-5
        advanceUntilIdle()
        assertEquals(10, task.uiState.value.steps.single().shownMin)
        assertFalse(task.uiState.value.steps.single().learned)
    }

    @Test
    fun theFinishTime_followsThePhoneClockFormat() = vmTest { h ->
        h.seedTask(25)
        val task = h.taskDetail(TaskDetail("t1"))
        advanceUntilIdle()
        // FakeClock starts 02:13:20 UTC; +25 min = 02:38 → rounded to 02:40.
        assertEquals("02:40", task.uiState.value.finish?.clock)
        assertEquals(false, task.uiState.value.finish?.tomorrow)
    }

    @Test
    fun withoutAnyEstimate_thereIsNoFinishTime() = vmTest { h ->
        h.seedTask(null, null)
        val task = h.taskDetail(TaskDetail("t1"))
        advanceUntilIdle()
        assertNull(task.uiState.value.finish)
    }

    @Test
    fun home_nowCardHasAFinishTime_andRowsATimeBar() = vmTest { h ->
        h.domain.db.seed(
            Fixtures.task(status = TaskStatus.IN_PROGRESS, touchedAt = h.domain.clock.nowMs()),
            listOf(
                Fixtures.step(position = 0, status = StepStatus.DONE, estimateMin = 10),
                Fixtures.step(position = 1, estimateMin = 30),
            ),
        )
        val home = h.home()
        advanceUntilIdle()
        val now = assertNotNull(home.uiState.value.now)
        assertNotNull(now.finish)
        assertEquals(0.25f, now.task.doneFraction)
    }

    @Test
    fun timeCues_buzzOnceAtHalfwayAndAtTwoMinutesLeft_onlyWhenOn() = vmTest { h ->
        h.domain.settings.update { it.copy(timeCues = true) }
        h.seedTask(10)
        val focus = h.focus(Focus("t1"))
        advanceUntilIdle()
        focus.onStart()
        runCurrent()
        repeat(10 * 60 / 30 + 2) { // uiState trails the tick by one recomposition
            h.domain.clock.advanceSeconds(30)
            advanceTimeBy(1_000)
            runCurrent()
        }
        focus.onStop()
        // One tick at 5:00 left, one at 2:00 left, one at zero (the timer-end haptic of v1).
        assertEquals(3, h.caps.calls.count { it == "haptic:tick" })
    }

    @Test
    fun timeCuesOff_onlyTheTimerEndBuzzes() = vmTest { h ->
        h.seedTask(10)
        val focus = h.focus(Focus("t1"))
        advanceUntilIdle()
        focus.onStart()
        runCurrent()
        repeat(10 * 60 / 30 + 2) { // uiState trails the tick by one recomposition
            h.domain.clock.advanceSeconds(30)
            advanceTimeBy(1_000)
            runCurrent()
        }
        focus.onStop()
        assertEquals(1, h.caps.calls.count { it == "haptic:tick" })
    }

    @Test
    fun doneMoment_saysTheGuess_onlyWhenLearnedAndClearlyLonger() = vmTest { h ->
        h.learn()
        h.domain.db.seed(
            Fixtures.task(status = TaskStatus.DONE),
            listOf(Fixtures.step(position = 0, status = StepStatus.DONE, estimateMin = 10)),
        )
        h.relay.putCompletion(app.hopcrumb.core.domain.usecase.CompletionSummary(TaskId("t1"), "Pay rent", 1, focusedSec = 20 * 60))
        val longer = h.doneMoment(DoneMoment("t1"))
        advanceUntilIdle()
        assertEquals(10, longer.uiState.value.guessMinutes)

        h.relay.putCompletion(app.hopcrumb.core.domain.usecase.CompletionSummary(TaskId("t1"), "Pay rent", 1, focusedSec = 11 * 60))
        val close = h.doneMoment(DoneMoment("t1"))
        advanceUntilIdle()
        assertNull(close.uiState.value.guessMinutes)
    }
}
