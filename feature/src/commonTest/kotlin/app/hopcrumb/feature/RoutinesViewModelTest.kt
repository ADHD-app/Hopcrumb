package app.hopcrumb.feature

import app.hopcrumb.core.domain.model.RecurrenceRule
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.usecase.RepeatChoice
import app.hopcrumb.core.testing.Fixtures
import app.hopcrumb.feature.focus.FocusEvent
import app.hopcrumb.feature.navigation.Focus
import app.hopcrumb.feature.navigation.NavAction
import app.hopcrumb.feature.navigation.TaskDetail
import app.hopcrumb.feature.routines.RepeatEvent
import app.hopcrumb.feature.routines.RoutinesEvent
import app.hopcrumb.feature.task.TaskDetailEvent
import app.hopcrumb.feature.testing.ViewModelHarness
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

/** Routines through the ViewModels (docs/plans/ROUTINES.md, AC-V2-5-1..4). */
@OptIn(ExperimentalCoroutinesApi::class)
class RoutinesViewModelTest {
    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun vmTest(block: suspend TestScope.(ViewModelHarness) -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        block(ViewModelHarness(CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler))))
    }

    private fun ViewModelHarness.seedTask(vararg minutes: Int) = domain.db.seed(
        Fixtures.task(title = "Morning", touchedAt = domain.clock.nowMs()),
        minutes.mapIndexed { i, m -> Fixtures.step(position = i, text = "Step $i", estimateMin = m) },
    )

    @Test
    fun repeatSheet_savesARoutine_andTheHeaderSaysHowItRepeats() = vmTest { h ->
        h.seedTask(2, 2)
        val task = h.taskDetail(TaskDetail("t1"))
        advanceUntilIdle()
        assertTrue(task.uiState.value.canRepeat)
        task.onEvent(TaskDetailEvent.OpenRepeat)
        advanceUntilIdle()
        assertNotNull(task.uiState.value.repeatSheet)
        task.onEvent(TaskDetailEvent.Repeat(RepeatEvent.SetDays(RecurrenceRule.WEEKDAYS)))
        task.onEvent(TaskDetailEvent.Repeat(RepeatEvent.SetReminder(true)))
        task.onEvent(TaskDetailEvent.Repeat(RepeatEvent.SetTime(7 * 60)))
        task.onEvent(TaskDetailEvent.Repeat(RepeatEvent.Save))
        advanceUntilIdle()
        assertNull(task.uiState.value.repeatSheet)
        val label = assertNotNull(task.uiState.value.repeats)
        assertEquals(RecurrenceRule.WEEKDAYS, label.days)
        assertEquals("07:00", label.clock)
        assertEquals(1, h.domain.routines.getActive().size)
    }

    @Test
    fun theDaysChips_neverLeaveNoDay() = vmTest { h ->
        h.seedTask(2)
        val task = h.taskDetail(TaskDetail("t1"))
        advanceUntilIdle()
        task.onEvent(TaskDetailEvent.OpenRepeat)
        advanceUntilIdle()
        task.onEvent(TaskDetailEvent.Repeat(RepeatEvent.SetDays(1)))
        task.onEvent(TaskDetailEvent.Repeat(RepeatEvent.ToggleDay(0)))
        advanceUntilIdle()
        assertEquals(1, task.uiState.value.repeatSheet?.days)
    }

    @Test
    fun stopRepeating_removesTheHeaderLine() = vmTest { h ->
        h.seedTask(2)
        h.domain.saveRoutine(TaskId("t1"), RepeatChoice(RecurrenceRule.ALL))
        val task = h.taskDetail(TaskDetail("t1"))
        advanceUntilIdle()
        assertNotNull(task.uiState.value.repeats)
        task.onEvent(TaskDetailEvent.OpenRepeat)
        advanceUntilIdle()
        assertEquals(true, task.uiState.value.repeatSheet?.existing)
        task.onEvent(TaskDetailEvent.Repeat(RepeatEvent.Stop))
        advanceUntilIdle()
        assertNull(task.uiState.value.repeats)
    }

    @Test
    fun home_showsTodaysRoutines_aboveReady() = vmTest { h ->
        h.seedTask(2)
        h.domain.saveRoutine(TaskId("t1"), RepeatChoice(RecurrenceRule.ALL))
        val home = h.home()
        advanceUntilIdle()
        assertEquals(listOf(TaskId("t1")), home.uiState.value.todaysRoutines.map { it.id })
        assertTrue(home.uiState.value.ready.isEmpty())
    }

    @Test
    fun routinesScreen_addsAStarter_andOpensItsOccurrence() = vmTest { h ->
        val vm = h.routines()
        advanceUntilIdle()
        assertEquals(4, vm.uiState.value.starters.size)
        vm.onEvent(RoutinesEvent.AddStarter("morning"))
        advanceUntilIdle()
        val routine = vm.uiState.value.routines.single()
        assertEquals("Morning", routine.title)
        assertEquals(3, vm.uiState.value.starters.size)
        assertTrue(vm.uiState.value.justAdded)
        vm.onEvent(RoutinesEvent.Open(routine.id))
        assertTrue(h.navigation.any { it is NavAction.Push && it.key is TaskDetail })
    }

    @Test
    fun autoAdvance_startsTheNextStepAfterTheCountdown_onlyWhenOn() = vmTest { h ->
        h.seedTask(2, 2)
        h.domain.saveRoutine(TaskId("t1"), RepeatChoice(RecurrenceRule.ALL, autoAdvance = true))
        val focus = h.focus(Focus("t1"))
        advanceUntilIdle()
        val first = focus.uiState.value.stepId
        focus.onStart()
        runCurrent()
        repeat(2 * 60 / 10 + 2) {
            h.domain.clock.advanceSeconds(10)
            advanceTimeBy(1_000)
            runCurrent()
        }
        assertNotNull(focus.uiState.value.autoAdvanceIn, "Next step in 3…")
        repeat(4) {
            h.domain.clock.advanceSeconds(1)
            advanceTimeBy(1_000)
            runCurrent()
        }
        advanceTimeBy(1_000)
        runCurrent()
        focus.onEvent(FocusEvent.DoneAcknowledged)
        runCurrent()
        focus.onStop()
        advanceUntilIdle()
        assertTrue(focus.uiState.value.stepId != first, "moved on to the next step")
    }

    @Test
    fun withoutAutoAdvance_theStepWaitsForDone() = vmTest { h ->
        h.seedTask(2, 2)
        h.domain.saveRoutine(TaskId("t1"), RepeatChoice(RecurrenceRule.ALL, autoAdvance = false))
        val focus = h.focus(Focus("t1"))
        advanceUntilIdle()
        val first = focus.uiState.value.stepId
        focus.onStart()
        runCurrent()
        repeat(3 * 60 / 10 + 2) {
            h.domain.clock.advanceSeconds(10)
            advanceTimeBy(1_000)
            runCurrent()
        }
        focus.onStop()
        assertNull(focus.uiState.value.autoAdvanceIn)
        assertEquals(first, focus.uiState.value.stepId) // AC-V2-5-4
        assertFalse(focus.uiState.value.remainingSeconds >= 0)
    }

    @Test
    fun wait_cancelsTheCountdown() = vmTest { h ->
        h.seedTask(2, 2)
        h.domain.saveRoutine(TaskId("t1"), RepeatChoice(RecurrenceRule.ALL, autoAdvance = true))
        val focus = h.focus(Focus("t1"))
        advanceUntilIdle()
        val first = focus.uiState.value.stepId
        focus.onStart()
        runCurrent()
        repeat(2 * 60 / 10 + 2) {
            h.domain.clock.advanceSeconds(10)
            advanceTimeBy(1_000)
            runCurrent()
        }
        focus.onEvent(FocusEvent.CancelAutoAdvance)
        repeat(6) {
            h.domain.clock.advanceSeconds(1)
            advanceTimeBy(1_000)
            runCurrent()
        }
        focus.onStop()
        assertNull(focus.uiState.value.autoAdvanceIn)
        assertEquals(first, focus.uiState.value.stepId)
    }
}
