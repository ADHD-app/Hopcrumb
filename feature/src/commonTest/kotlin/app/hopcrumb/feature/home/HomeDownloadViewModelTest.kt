package app.hopcrumb.feature.home

import app.hopcrumb.core.domain.model.LocalModelStatus
import app.hopcrumb.core.domain.model.PlatformAiStatus
import app.hopcrumb.feature.common.HelperDownloadPhase
import app.hopcrumb.feature.navigation.NavAction
import app.hopcrumb.feature.navigation.SettingsAi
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class HomeDownloadViewModelTest {
    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun homeTest(block: suspend TestScope.(ViewModelHarness) -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        block(ViewModelHarness(CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler))))
    }

    @Test
    fun followsProgress_thenCelebrates_untilDismissed() = homeTest { h ->
        h.localModels.holdDownload = true
        val vm = h.home()
        advanceUntilIdle()
        assertNull(vm.uiState.value.helperDownload)

        h.localModels.download("test-model", wifiOnly = true)
        val running = h.localModels.state.value
        h.localModels.setModel(running.copy(downloadedBytes = 400_000_000L))
        advanceUntilIdle()
        val ui = vm.uiState.value.helperDownload!!
        assertEquals(HelperDownloadPhase.DOWNLOADING, ui.phase)
        assertEquals(50, ui.percent)

        vm.onEvent(HomeEvent.PauseHelperDownload)
        advanceUntilIdle()
        assertEquals(HelperDownloadPhase.PAUSED, vm.uiState.value.helperDownload!!.phase)

        h.localModels.setModel(running.copy(status = LocalModelStatus.INSTALLED, downloadedBytes = 800_000_000L))
        advanceUntilIdle()
        assertEquals(HelperDownloadPhase.DONE, vm.uiState.value.helperDownload!!.phase)

        vm.onEvent(HomeEvent.DismissHelperDownload)
        advanceUntilIdle()
        assertNull(vm.uiState.value.helperDownload)

        vm.onEvent(HomeEvent.OpenHelperSettings)
        advanceUntilIdle()
        assertTrue(NavAction.Push(SettingsAi) in h.navigation)
    }

    @Test
    fun anInstalledHelperAtStartShowsNothing_andBuiltInAiHidesTheCard() = homeTest { h ->
        h.localModels.download("test-model", wifiOnly = true) // INSTALLED before Home opens
        val vm = h.home()
        advanceUntilIdle()
        assertNull(vm.uiState.value.helperDownload)

        h.localModels.holdDownload = true
        h.localModels.download("other", wifiOnly = true)
        advanceUntilIdle()
        assertEquals(HelperDownloadPhase.DOWNLOADING, vm.uiState.value.helperDownload!!.phase)

        h.aiStatus.modelState.value = h.aiStatus.modelState.value.copy(platform = PlatformAiStatus.AVAILABLE)
        advanceUntilIdle()
        assertNull(vm.uiState.value.helperDownload)
    }

    @Test
    fun aFailedDownloadOffersRetry() = homeTest { h ->
        h.localModels.holdDownload = true
        val vm = h.home()
        h.localModels.download("test-model", wifiOnly = true)
        advanceUntilIdle()
        h.localModels.setModel(h.localModels.state.value.copy(status = LocalModelStatus.FAILED))
        advanceUntilIdle()
        assertEquals(HelperDownloadPhase.FAILED, vm.uiState.value.helperDownload!!.phase)

        vm.onEvent(HomeEvent.RetryHelperDownload)
        advanceUntilIdle()
        assertEquals(HelperDownloadPhase.DOWNLOADING, vm.uiState.value.helperDownload!!.phase)
    }
}
