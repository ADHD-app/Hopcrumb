package app.hopcrumb.feature

import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.usecase.CompletionSummary
import app.hopcrumb.core.testing.Fixtures
import app.hopcrumb.feature.common.UiMessage
import app.hopcrumb.feature.focus.CompanionBubble
import app.hopcrumb.feature.focus.CompanionEvent
import app.hopcrumb.feature.focus.CompanionMascot
import app.hopcrumb.feature.focus.FocusEvent
import app.hopcrumb.feature.focus.FocusViewModel
import app.hopcrumb.feature.navigation.DoneMoment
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
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The focus companion through the Focus ViewModel (docs/plans/FOCUS_COMPANION.md §5, AC-V2-3-2). */
@OptIn(ExperimentalCoroutinesApi::class)
class CompanionViewModelTest {
    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun vmTest(block: suspend TestScope.(ViewModelHarness) -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        block(ViewModelHarness(CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler))))
    }

    /** Focus on a one-step task of [minutes] with the companion on and check-ins every [every] minutes. */
    private suspend fun TestScope.open(h: ViewModelHarness, minutes: Int = 30, every: Int = 5, sounds: Boolean = false): FocusViewModel {
        h.domain.settings.update { it.copy(companionDefault = true, checkInMinutes = every, companionSounds = sounds) }
        h.domain.db.seed(Fixtures.task(), listOf(Fixtures.step(position = 0, estimateMin = minutes)))
        val focus = h.focus(Focus("t1"))
        advanceUntilIdle()
        focus.onStart()
        runCurrent()
        return focus
    }

    /** Lets [seconds] of wall-clock time pass (never advanceUntilIdle while the ticker runs: it loops forever) in 10 s ticks, plus one tick for uiState to catch up. */
    private fun TestScope.pass(h: ViewModelHarness, seconds: Int) {
        repeat(seconds / 10 + 1) { i ->
            if (i < seconds / 10) h.domain.clock.advanceSeconds(10)
            advanceTimeBy(1_000)
            runCurrent()
        }
    }

    private fun FocusViewModel.bubble() = uiState.value.companion?.bubble

    @Test
    fun workWithMeOff_showsNoCompanion() = vmTest { h ->
        h.domain.db.seed(Fixtures.task(), listOf(Fixtures.step(position = 0, estimateMin = 10)))
        val focus = h.focus(Focus("t1"))
        advanceUntilIdle()
        assertNull(focus.uiState.value.companion)
    }

    @Test
    fun startLine_onOpen_thenFades() = vmTest { h ->
        val focus = open(h)
        assertIs<CompanionBubble.Start>(focus.bubble())
        assertEquals(CompanionMascot.WORKING, focus.uiState.value.companion?.mascot)
        pass(h, 10)
        assertNull(focus.bubble())
        focus.onStop()
    }

    @Test
    fun checkIn_atTheInterval_ofFocusedTime_notBefore() = vmTest { h ->
        val focus = open(h, every = 5)
        pass(h, 4 * 60 + 50)
        assertNull(focus.bubble())
        pass(h, 20)
        val c = assertIs<CompanionBubble.CheckIn>(focus.bubble())
        assertEquals(1, c.number)
        focus.onStop()
    }

    @Test
    fun pausedTime_doesNotBringACheckInCloser() = vmTest { h ->
        val focus = open(h, every = 5)
        pass(h, 3 * 60)
        focus.onEvent(FocusEvent.TogglePause)
        runCurrent()
        pass(h, 10 * 60)
        assertNull(focus.bubble())
        assertEquals(CompanionMascot.RESTING, focus.uiState.value.companion?.mascot)
        focus.onEvent(FocusEvent.TogglePause)
        runCurrent()
        pass(h, 2 * 60 + 10)
        assertIs<CompanionBubble.CheckIn>(focus.bubble())
        focus.onStop()
    }

    @Test
    fun aDueCheckIn_waitsWhileEditing_orWithTheStuckSheet() = vmTest { h ->
        val focus = open(h, every = 5)
        focus.onEvent(FocusEvent.EditStep)
        pass(h, 5 * 60 + 10)
        assertNull(focus.bubble(), "never while the keyboard is open (AC-V2-3-2)")
        focus.onEvent(FocusEvent.EditDismiss)
        pass(h, 0)
        assertIs<CompanionBubble.CheckIn>(focus.bubble())

        focus.onEvent(FocusEvent.OpenStuck)
        pass(h, 0)
        assertNull(focus.bubble())
        focus.onStop()
    }

    @Test
    fun yes_hidesItUntilTheNextInterval_withADifferentLine() = vmTest { h ->
        val focus = open(h, every = 5)
        pass(h, 5 * 60 + 10)
        val first = assertIs<CompanionBubble.CheckIn>(focus.bubble())
        focus.onEvent(CompanionEvent.CheckInYes)
        pass(h, 0)
        assertNull(focus.bubble())
        pass(h, 5 * 60)
        val second = assertIs<CompanionBubble.CheckIn>(focus.bubble())
        assertEquals(2, second.number)
        assertNotEquals(first.line, second.line, "the rotation never repeats twice in a row")
        focus.onStop()
    }

    @Test
    fun break_pausesTheTimer_napsAndResumesAfterFiveMinutes() = vmTest { h ->
        val focus = open(h, every = 5)
        pass(h, 5 * 60 + 10)
        focus.onEvent(CompanionEvent.CheckInBreak)
        runCurrent()
        pass(h, 0)
        assertFalse(focus.uiState.value.running)
        assertIs<CompanionBubble.Break>(focus.bubble())
        assertEquals(CompanionMascot.NAPPING, focus.uiState.value.companion?.mascot)
        val remainingAtBreak = focus.uiState.value.remainingSeconds

        pass(h, 5 * 60 + 10)
        runCurrent()
        pass(h, 0)
        assertTrue(focus.uiState.value.running, "the step timer runs again after the break")
        assertNull(focus.bubble())
        assertTrue(focus.uiState.value.remainingSeconds >= remainingAtBreak - 15, "the break did not use step time")
        focus.onStop()
    }

    @Test
    fun backToIt_endsTheBreakEarly() = vmTest { h ->
        val focus = open(h, every = 5)
        pass(h, 5 * 60 + 10)
        focus.onEvent(CompanionEvent.CheckInBreak)
        runCurrent()
        pass(h, 60)
        focus.onEvent(CompanionEvent.EndBreak)
        runCurrent()
        pass(h, 0)
        assertTrue(focus.uiState.value.running)
        assertNull(focus.bubble())
        focus.onStop()
    }

    @Test
    fun companionSounds_chimeOncePerCheckIn_onlyWhenOn() = vmTest { h ->
        val focus = open(h, every = 5, sounds = true)
        pass(h, 5 * 60 + 60)
        assertEquals(1, h.caps.calls.count { it == "sound:checkIn" })
        focus.onStop()
    }

    @Test
    fun noChime_whenCompanionSoundsIsOff() = vmTest { h ->
        val focus = open(h, every = 5, sounds = false)
        pass(h, 5 * 60 + 60)
        assertEquals(0, h.caps.calls.count { it == "sound:checkIn" })
        focus.onStop()
    }

    @Test
    fun checkInsOff_neverShowsOne() = vmTest { h ->
        val focus = open(h, every = 0)
        pass(h, 20 * 60)
        assertNull(focus.bubble())
        focus.onStop()
    }

    @Test
    fun toggle_switchesTheRememberedSetting_andGreets() = vmTest { h ->
        h.domain.db.seed(Fixtures.task(), listOf(Fixtures.step(position = 0, estimateMin = 10)))
        val focus = h.focus(Focus("t1"))
        advanceUntilIdle()
        focus.onEvent(CompanionEvent.Toggle)
        advanceUntilIdle()
        assertTrue(h.domain.settings.current.companionDefault)
        assertIs<CompanionBubble.Start>(focus.bubble())
        focus.onEvent(CompanionEvent.Toggle)
        advanceUntilIdle()
        assertNull(focus.uiState.value.companion)
    }

    @Test
    fun endForNow_saysGoodbyeOnTaskDetail_evenWithNoStepDone() = vmTest { h ->
        val focus = open(h)
        focus.onStop()
        focus.onEvent(FocusEvent.EndForNow)
        advanceUntilIdle()
        val m = h.relay.take { it is UiMessage.StepsDone }
        val bye = assertIs<UiMessage.StepsDone>(m)
        assertEquals(0, bye.count)
        assertTrue(bye.companionLine != null)
    }

    @Test
    fun doneMoment_saysWeDidItTogether_whenTheCompanionWasOn() = vmTest { h ->
        h.domain.settings.update { it.copy(companionDefault = true) }
        h.domain.db.seed(Fixtures.task(status = TaskStatus.DONE), listOf(Fixtures.step(position = 0, status = StepStatus.DONE)))
        h.relay.putCompletion(CompletionSummary(TaskId("t1"), "Pay rent", 1, focusedSec = 25 * 60))
        val done = h.doneMoment(DoneMoment("t1"))
        advanceUntilIdle()
        assertTrue(done.uiState.value.companion)
        assertEquals(25, done.uiState.value.minutesTaken)
    }
}

/** Room sound in Focus (docs/plans/FOCUS_COMPANION.md C7, AC-V2-3-3: foreground only). */
@OptIn(ExperimentalCoroutinesApi::class)
class RoomSoundViewModelTest {
    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun vmTest(block: suspend TestScope.(ViewModelHarness) -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        block(ViewModelHarness(CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler))))
    }

    @Test
    fun aChosenSound_playsOnlyWhileFocusIsOnScreen() = vmTest { h ->
        h.domain.settings.update { it.copy(ambientSound = app.hopcrumb.core.domain.model.AmbientSound.RAIN, ambientVolume = 40) }
        h.domain.db.seed(Fixtures.task(), listOf(Fixtures.step(position = 0, estimateMin = 10)))
        val focus = h.focus(Focus("t1"))
        advanceUntilIdle()
        assertTrue(h.caps.calls.none { it.startsWith("ambient:play") }, "not before the screen is visible")
        focus.onStart()
        runCurrent()
        assertTrue("ambient:play:RAIN:40" in h.caps.calls)
        focus.onStop()
        runCurrent()
        assertEquals("ambient:stop", h.caps.calls.last { it.startsWith("ambient") })
    }

    @Test
    fun thePicker_switchesAndRemembersTheSound() = vmTest { h ->
        h.domain.db.seed(Fixtures.task(), listOf(Fixtures.step(position = 0, estimateMin = 10)))
        val focus = h.focus(Focus("t1"))
        advanceUntilIdle()
        focus.onStart()
        runCurrent()
        focus.onEvent(app.hopcrumb.feature.focus.RoomSoundEvent.Open)
        focus.onEvent(app.hopcrumb.feature.focus.RoomSoundEvent.Select(app.hopcrumb.core.domain.model.AmbientSound.CAFE))
        runCurrent()
        runCurrent()
        assertTrue(focus.uiState.value.roomSoundOpen)
        assertEquals(app.hopcrumb.core.domain.model.AmbientSound.CAFE, h.domain.settings.current.ambientSound)
        assertTrue(h.caps.calls.any { it.startsWith("ambient:play:CAFE") })
        focus.onEvent(app.hopcrumb.feature.focus.RoomSoundEvent.Select(null))
        runCurrent()
        runCurrent()
        assertEquals("ambient:stop", h.caps.calls.last { it.startsWith("ambient") })
        focus.onStop()
    }
}
