package app.hopcrumb.feature

import app.hopcrumb.core.domain.model.DeviceState
import app.hopcrumb.core.domain.model.LocalModelStatus
import app.hopcrumb.core.domain.model.ModelState
import app.hopcrumb.core.domain.model.PlatformAiStatus
import app.hopcrumb.feature.home.HomeEvent
import app.hopcrumb.feature.navigation.DumpPreview
import app.hopcrumb.feature.navigation.HowItWorks
import app.hopcrumb.feature.navigation.NavAction
import app.hopcrumb.feature.onboarding.DumpPreviewEvent
import app.hopcrumb.feature.onboarding.HowItWorksVariant
import app.hopcrumb.feature.onboarding.WelcomeEvent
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

/** First run on a phone without built-in AI (O1 → O1b preview → O2 with the helper highlighted), and cancel from Home. */
@OptIn(ExperimentalCoroutinesApi::class)
class FirstRunNoAiTest {
    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun vmTest(block: suspend TestScope.(ViewModelHarness) -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        block(ViewModelHarness(CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler))))
    }

    private fun ViewModelHarness.platform(status: PlatformAiStatus) {
        aiStatus.modelState.value = ModelState(status, null, DeviceState.DEFAULT_LOCAL_MODEL)
    }

    @Test
    fun noBuiltInAi_startOpensTheBrainDumpPreview() = vmTest { h ->
        h.platform(PlatformAiStatus.UNSUPPORTED)
        val welcome = h.welcome()
        advanceUntilIdle()
        welcome.onEvent(WelcomeEvent.Start)
        advanceUntilIdle()
        assertEquals(NavAction.Push(DumpPreview), h.navigation.last())
    }

    @Test
    fun withBuiltInAi_startOpensHowItWorksAsBefore() = vmTest { h ->
        h.platform(PlatformAiStatus.AVAILABLE)
        val welcome = h.welcome()
        advanceUntilIdle()
        welcome.onEvent(WelcomeEvent.Start)
        advanceUntilIdle()
        assertEquals(NavAction.Push(HowItWorks()), h.navigation.last())
    }

    @Test
    fun stillUnknown_goesByWhetherTheHelperIsOffered() = vmTest { h ->
        h.platform(PlatformAiStatus.UNKNOWN)
        val welcome = h.welcome()
        advanceUntilIdle()
        welcome.onEvent(WelcomeEvent.Start)
        advanceUntilIdle()
        assertEquals(NavAction.Push(DumpPreview), h.navigation.last())
    }

    @Test
    fun fromSettings_neverShowsThePreview() = vmTest { h ->
        h.platform(PlatformAiStatus.UNSUPPORTED)
        h.domain.settings.update { it.copy(onboardingCompleted = true) }
        val welcome = h.welcome()
        advanceUntilIdle()
        welcome.onEvent(WelcomeEvent.Start)
        advanceUntilIdle()
        assertEquals(NavAction.Push(HowItWorks(fromSettings = true)), h.navigation.last())
    }

    @Test
    fun thePreview_leadsToHowItWorksWithTheHelperHighlighted_orSkips() = vmTest { h ->
        val preview = h.dumpPreview()
        preview.onEvent(DumpPreviewEvent.Continue)
        advanceUntilIdle()
        assertEquals(NavAction.Push(HowItWorks(highlightHelper = true)), h.navigation.last())

        preview.onEvent(DumpPreviewEvent.Skip)
        advanceUntilIdle()
        assertTrue(h.domain.settings.current.onboardingCompleted)
        assertTrue(h.navigation.last() is NavAction.ResetTo)
    }

    @Test
    fun howItWorks_fromThePreview_highlightsTheOffer_andKeepsBothButtons() = vmTest { h ->
        h.platform(PlatformAiStatus.UNSUPPORTED)
        val o2 = h.howItWorks(HowItWorks(highlightHelper = true))
        advanceUntilIdle()
        assertTrue(o2.uiState.value.highlightHelper)
        assertEquals(HowItWorksVariant.LOCAL_ELIGIBLE, o2.uiState.value.variant)
        assertTrue(o2.uiState.value.offer != null)
    }

    @Test
    fun cancelOnTheHomeCard_cancelsTheDownloadEverywhere() = vmTest { h ->
        h.platform(PlatformAiStatus.UNSUPPORTED)
        h.localModels.holdDownload = true
        h.localModels.download("test-model", wifiOnly = true)
        val home = h.home()
        val o2 = h.howItWorks(HowItWorks(fromSettings = true))
        advanceUntilIdle()
        assertTrue(home.uiState.value.helperDownload != null)
        assertTrue(o2.uiState.value.download != null)

        home.onEvent(HomeEvent.CancelHelperDownload)
        advanceUntilIdle()
        assertEquals(LocalModelStatus.NOT_INSTALLED, h.localModels.state.value.status)
        assertNull(home.uiState.value.helperDownload, "the Home card is gone")
        assertNull(o2.uiState.value.download, "onboarding shows the offer again")
    }
}
