package app.hopcrumb.feature.focus

import app.hopcrumb.core.domain.ai.AiEvent
import app.hopcrumb.core.domain.model.AiAction
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.testing.Fixtures
import app.hopcrumb.feature.navigation.Focus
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
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** ViewModel coverage for the research-driven V2 focus additions. */
@OptIn(ExperimentalCoroutinesApi::class)
class FocusV2ViewModelTest {
    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun loopTest(block: suspend TestScope.(ViewModelHarness) -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        block(ViewModelHarness(CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler))))
    }

    private suspend fun TestScope.focusWithTask(h: ViewModelHarness): FocusViewModel {
        h.domain.db.seed(
            Fixtures.task(id = "t1", title = "Write essay", status = TaskStatus.READY),
            listOf(Fixtures.step(id = "s1", taskId = "t1", position = 0, text = "Open the doc", estimateMin = 10)),
        )
        val vm = h.focus(Focus("t1"))
        advanceUntilIdle()
        return vm
    }

    @Test
    fun presence_optIn_intention_salience_and_panel() = loopTest { h ->
        val vm = focusWithTask(h)
        assertNull(vm.uiState.value.presence)
        assertNull(vm.uiState.value.presenceSheet)

        vm.onEvent(PresenceEvent.Open)
        advanceUntilIdle()
        val sheet = vm.uiState.value.presenceSheet
        assertNotNull(sheet)
        assertFalse(sheet.running)
        assertEquals(PresenceSalience.GENTLE, sheet.salience)

        vm.onEvent(PresenceEvent.IntentionChanged("Open the doc and write one sentence"))
        vm.onEvent(PresenceEvent.SetSalience(PresenceSalience.NOTICEABLE))
        advanceUntilIdle()
        assertEquals("Open the doc and write one sentence", vm.uiState.value.presenceSheet?.intention)
        assertEquals(PresenceSalience.NOTICEABLE, vm.uiState.value.presenceSheet?.salience)

        vm.onEvent(PresenceEvent.Start)
        advanceUntilIdle()
        val presence = vm.uiState.value.presence
        assertNotNull(presence)
        assertEquals("Open the doc and write one sentence", presence.intention)
        assertEquals(PresenceSalience.NOTICEABLE, presence.salience)
        assertEquals(4, presence.crumbCount)
        assertNull(vm.uiState.value.presenceSheet, "Starting closes the setup sheet")
    }

    @Test
    fun presence_stop_hides_panel_and_can_reopen_sheet() = loopTest { h ->
        val vm = focusWithTask(h)
        vm.onEvent(PresenceEvent.Open)
        vm.onEvent(PresenceEvent.IntentionChanged("just begin"))
        vm.onEvent(PresenceEvent.SetSalience(PresenceSalience.QUIET))
        vm.onEvent(PresenceEvent.Start)
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.presence!!.crumbCount)

        vm.onEvent(PresenceEvent.Open)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.presenceSheet?.running == true)
        vm.onEvent(PresenceEvent.Stop)
        advanceUntilIdle()
        assertNull(vm.uiState.value.presence)
        assertNull(vm.uiState.value.presenceSheet)
    }

    @Test
    fun presence_intention_is_bounded() = loopTest { h ->
        val vm = focusWithTask(h)
        vm.onEvent(PresenceEvent.Open)
        vm.onEvent(PresenceEvent.IntentionChanged("x".repeat(500)))
        advanceUntilIdle()
        assertEquals(80, vm.uiState.value.presenceSheet!!.intention.length)
    }

    @Test
    fun presence_quiet_never_shows_a_checkin() = loopTest { h ->
        val vm = focusWithTask(h)
        vm.onEvent(PresenceEvent.SetSalience(PresenceSalience.QUIET))
        vm.onEvent(PresenceEvent.Start)
        advanceUntilIdle()
        h.domain.clock.advanceMinutes(45)
        vm.onStart()
        advanceTimeBy(1_100L)
        vm.onStop()
        advanceUntilIdle()
        assertEquals(null, vm.uiState.value.presence?.checkInLine, "Quiet has no check-ins at any time")
    }

    @Test
    fun presence_gentle_checkin_shows_and_dismiss_clears_it() = loopTest { h ->
        val vm = focusWithTask(h)
        vm.onEvent(PresenceEvent.SetSalience(PresenceSalience.GENTLE))
        vm.onEvent(PresenceEvent.Start)
        advanceUntilIdle()
        // Default checkInMinutes is 10; well past one interval of focused time.
        h.domain.clock.advanceMinutes(11)
        vm.onStart()
        advanceTimeBy(1_100L)
        vm.onStop()
        advanceUntilIdle()
        val withCheckIn = vm.uiState.value.presence
        assertNotNull(withCheckIn)
        assertNotNull(withCheckIn.checkInLine, "A gentle check-in should appear after the interval")
        assertTrue(withCheckIn.checkInLine in 0 until 4)

        vm.onEvent(PresenceEvent.DismissCheckIn)
        advanceUntilIdle()
        assertNull(vm.uiState.value.presence?.checkInLine)
    }

    @Test
    fun stuck_tiny_step_uses_ai_when_available() = loopTest { h ->
        h.domain.stepWriter.script(AiAction.STUCK_NUDGE, AiEvent.NudgeReady("Open the wardrobe door."))
        val vm = focusWithTask(h)
        vm.onEvent(FocusEvent.OpenStuck)
        advanceUntilIdle()
        val sheet = vm.uiState.value.stuckSheet
        assertNotNull(sheet)
        assertFalse(sheet.tinyStepLoading)
        assertEquals("Open the wardrobe door.", sheet.tinyStepText)
        assertNull(sheet.tinyStepCannedIndex)
    }

    @Test
    fun stuck_tiny_step_falls_back_to_deterministic_canned_line() = loopTest { h ->
        val vm = focusWithTask(h)
        vm.onEvent(FocusEvent.OpenStuck)
        advanceUntilIdle()
        val sheet = vm.uiState.value.stuckSheet
        assertNotNull(sheet)
        assertFalse(sheet.tinyStepLoading)
        assertNull(sheet.tinyStepText, "No AI script: no fabricated model text")
        assertNotNull(sheet.tinyStepCannedIndex, "Deterministic local fallback must be present")
        assertTrue(sheet.tinyStepCannedIndex!! >= 0)
    }

    @Test
    fun stuck_selected_starter_seconds_are_clamped_to_10_30() = loopTest { h ->
        val vm = focusWithTask(h)
        vm.onEvent(FocusEvent.OpenStuck)
        advanceUntilIdle()
        assertEquals(20, vm.uiState.value.stuckSheet!!.starterSeconds)

        vm.onEvent(StuckSheetEvent.SelectStarterSeconds(10))
        vm.onEvent(StuckSheetEvent.SelectStarterSeconds(99))
        advanceUntilIdle()
        assertEquals(30, vm.uiState.value.stuckSheet!!.starterSeconds)
        vm.onEvent(StuckSheetEvent.SelectStarterSeconds(1))
        advanceUntilIdle()
        assertEquals(10, vm.uiState.value.stuckSheet!!.starterSeconds)
    }

    @Test
    fun stuck_starter_counts_down_then_nudges_gently_without_a_harsh_ring() = loopTest { h ->
        val vm = focusWithTask(h)
        vm.onEvent(FocusEvent.OpenStuck)
        advanceUntilIdle()
        vm.onEvent(StuckSheetEvent.SelectStarterSeconds(10))
        vm.onEvent(StuckSheetEvent.StartStarter)
        advanceUntilIdle()
        assertEquals(10, vm.uiState.value.stuckSheet!!.starterSecondsLeft!!)
        assertFalse(vm.uiState.value.stuckSheet!!.starterDone)
        assertFalse("sound:timerEnd" in h.caps.calls)

        h.domain.clock.advanceSeconds(10)
        vm.onStart()
        advanceTimeBy(1_100L)
        vm.onStop()
        advanceUntilIdle()
        val ended = vm.uiState.value.stuckSheet
        assertNotNull(ended)
        assertTrue(ended.starterDone)
        assertNull(ended.starterSecondsLeft)
        assertFalse("sound:timerEnd" in h.caps.calls, "Starter must never play the harsh timer-end sound")

        vm.onEvent(StuckSheetEvent.DismissStarterNudge)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.stuckSheet?.starterDone == true)
    }

    @Test
    fun stuck_dismiss_clears_starter_and_existing_choices_still_work() = loopTest { h ->
        val vm = focusWithTask(h)
        vm.onEvent(FocusEvent.OpenStuck)
        vm.onEvent(StuckSheetEvent.StartStarter)
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.stuckSheet?.starterSecondsLeft)

        vm.onEvent(StuckSheetEvent.Dismiss)
        advanceUntilIdle()
        assertNull(vm.uiState.value.stuckSheet)
        // Existing behaviour: "I'm stuck" still opens a sheet and its original three choices still emit.
        vm.onEvent(FocusEvent.OpenStuck)
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.stuckSheet)
        vm.onEvent(StuckSheetEvent.MakeSmaller)
        advanceUntilIdle()
        assertNull(vm.uiState.value.stuckSheet)
    }
}
