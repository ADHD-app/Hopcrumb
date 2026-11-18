package app.hopcrumb.feature.home

import app.hopcrumb.core.domain.model.EnergyLevel
import app.hopcrumb.core.domain.model.MoodLevel
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.testing.Fixtures
import app.hopcrumb.core.testing.FakeDomain
import app.hopcrumb.feature.testing.ViewModelHarness
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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

@OptIn(ExperimentalCoroutinesApi::class)
class BrainWeatherViewModelTest {
    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun homeTest(block: suspend TestScope.(ViewModelHarness) -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        block(ViewModelHarness(CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler))))
    }

    /** Seeds a few open tasks so the shortlist has candidates. */
    private suspend fun ViewModelHarness.seedTasks(domain: FakeDomain) {
        val now = domain.clock.now
        domain.tasks.insertTasks(
            listOf(
                Fixtures.task(id = "a", title = "Reply to Sam", status = TaskStatus.READY, touchedAt = now),
                Fixtures.task(id = "b", title = "Pay the bill", status = TaskStatus.IN_PROGRESS, touchedAt = now - 60_000L),
                Fixtures.task(id = "c", title = "Tidy up", status = TaskStatus.READY, touchedAt = now - 120_000L),
            ),
        )
        domain.tasks.replaceSteps(TaskId("a"), Fixtures.steps("a", StepStatus.TODO))
        domain.tasks.replaceSteps(TaskId("b"), Fixtures.steps("b", StepStatus.TODO))
    }

    @Test
    fun populatedHome_hasDeterministicFullWhatNow() = homeTest { h ->
        h.seedTasks(h.domain)
        val vm = h.home()
        advanceUntilIdle()
        val rec = vm.uiState.value.whatNow!!
        assertEquals(WhatNowAmbition.FULL, rec.ambition)
        assertFalse(rec.ideal.isEmpty())
        assertNotNull(rec.baseline)
        assertEquals(WhatNowReason.NEXT_STEP_READY, rec.reason)
    }

    @Test
    fun lowEnergyCheckIn_switchesToBaselineOnly() = homeTest { h ->
        h.seedTasks(h.domain)
        val vm = h.home()
        advanceUntilIdle()
        assertEquals(WhatNowAmbition.FULL, vm.uiState.value.whatNow!!.ambition)

        vm.onEvent(HomeEvent.SetBrainWeatherOptIn(true))
        vm.onEvent(HomeEvent.OpenBrainWeather)
        vm.onEvent(HomeEvent.SetBrainWeatherEnergy(EnergyLevel.LOW))
        vm.onEvent(HomeEvent.SetBrainWeatherMood(MoodLevel.HAZY))
        vm.onEvent(HomeEvent.SaveBrainWeather)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertNotNull(state.brainWeather.checkIn)
        assertEquals(EnergyLevel.LOW, state.brainWeather.checkIn!!.energy)
        assertEquals(false, state.brainWeather.sheetOpen)
        assertEquals(WhatNowAmbition.BASELINE_ONLY, state.whatNow!!.ambition)
        kotlin.test.assertTrue(state.whatNow!!.ideal.isEmpty())
        assertNotNull(state.whatNow!!.baseline)
        assertEquals(WhatNowReason.LOW_ENERGY_BASELINE, state.whatNow!!.reason)
    }

    @Test
    fun highEnergyCheckIn_showsIdealFirst() = homeTest { h ->
        h.seedTasks(h.domain)
        val vm = h.home()
        advanceUntilIdle()

        vm.onEvent(HomeEvent.SetBrainWeatherOptIn(true))
        vm.onEvent(HomeEvent.OpenBrainWeather)
        vm.onEvent(HomeEvent.SetBrainWeatherEnergy(EnergyLevel.HIGH))
        vm.onEvent(HomeEvent.SetBrainWeatherMood(MoodLevel.BRIGHT))
        vm.onEvent(HomeEvent.SaveBrainWeather)
        advanceUntilIdle()

        assertEquals(WhatNowAmbition.FULL, vm.uiState.value.whatNow!!.ambition)
        assertFalse(vm.uiState.value.whatNow!!.ideal.isEmpty())
    }

    @Test
    fun optInOff_hidesCheckInAndKeepsDefaultAmbition() = homeTest { h ->
        h.seedTasks(h.domain)
        val vm = h.home()
        advanceUntilIdle()

        // Drafting while opted out stores nothing and cannot lower ambition.
        vm.onEvent(HomeEvent.SetBrainWeatherEnergy(EnergyLevel.LOW))
        vm.onEvent(HomeEvent.SetBrainWeatherMood(MoodLevel.HAZY))
        advanceUntilIdle()
        assertNull(vm.uiState.value.brainWeather.checkIn)
        assertEquals(WhatNowAmbition.FULL, vm.uiState.value.whatNow!!.ambition)

        // Explicit opt-in is required before a save sticks.
        vm.onEvent(HomeEvent.SetBrainWeatherOptIn(true))
        vm.onEvent(HomeEvent.SaveBrainWeather)
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.brainWeather.checkIn)
        assertEquals(WhatNowAmbition.BASELINE_ONLY, vm.uiState.value.whatNow!!.ambition)
    }

    @Test
    fun optInCanBeTurnedOffAgain_checkInIgnored() = homeTest { h ->
        h.seedTasks(h.domain)
        val vm = h.home()
        advanceUntilIdle()
        vm.onEvent(HomeEvent.SetBrainWeatherOptIn(true))
        vm.onEvent(HomeEvent.OpenBrainWeather)
        vm.onEvent(HomeEvent.SetBrainWeatherEnergy(EnergyLevel.LOW))
        vm.onEvent(HomeEvent.SetBrainWeatherMood(MoodLevel.HAZY))
        vm.onEvent(HomeEvent.SaveBrainWeather)
        advanceUntilIdle()
        assertEquals(WhatNowAmbition.BASELINE_ONLY, vm.uiState.value.whatNow!!.ambition)

        vm.onEvent(HomeEvent.SetBrainWeatherOptIn(false))
        advanceUntilIdle()
        assertEquals(WhatNowAmbition.FULL, vm.uiState.value.whatNow!!.ambition)
    }

    @Test
    fun clear_forgetsCheckInAndResets() = homeTest { h ->
        h.seedTasks(h.domain)
        val vm = h.home()
        advanceUntilIdle()
        vm.onEvent(HomeEvent.SetBrainWeatherOptIn(true))
        vm.onEvent(HomeEvent.OpenBrainWeather)
        vm.onEvent(HomeEvent.SetBrainWeatherEnergy(EnergyLevel.LOW))
        vm.onEvent(HomeEvent.SetBrainWeatherMood(MoodLevel.HAZY))
        vm.onEvent(HomeEvent.SetPauseDay(true))
        vm.onEvent(HomeEvent.SaveBrainWeather)
        advanceUntilIdle()
        assertEquals(true, vm.uiState.value.brainWeather.checkIn!!.pauseDay)

        vm.onEvent(HomeEvent.ClearBrainWeather)
        advanceUntilIdle()
        val state = vm.uiState.value
        assertNull(state.brainWeather.checkIn)
        assertNull(state.brainWeather.draftEnergy)
        assertNull(state.brainWeather.draftMood)
        assertFalse(state.brainWeather.draftPauseDay)
        assertEquals(WhatNowAmbition.FULL, state.whatNow!!.ambition)
    }

    @Test
    fun refreshAndOpenRecommended_areSafe() = homeTest { h ->
        h.seedTasks(h.domain)
        val vm = h.home()
        advanceUntilIdle()
        vm.onEvent(HomeEvent.RefreshWhatNow)
        vm.onEvent(HomeEvent.OpenRecommended(vm.uiState.value.whatNow!!.baseline!!.id))
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.whatNow)
    }
}
