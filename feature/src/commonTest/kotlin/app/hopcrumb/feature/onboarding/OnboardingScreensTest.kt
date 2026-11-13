@file:Suppress("UnusedImport")

package app.hopcrumb.feature.onboarding

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import app.hopcrumb.feature.testing.EventRecorder
import app.hopcrumb.feature.testing.UiTest
import app.hopcrumb.feature.testing.setThemedContent
import app.hopcrumb.feature.testing.uiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class OnboardingScreensTest : UiTest() {

    @Test
    fun welcome_startSkipAndDisclaimerEmit() = uiTest {
        val events = EventRecorder<WelcomeEvent>()
        setThemedContent { WelcomeScreen(OnboardingSamples.welcome, events) }

        onNodeWithTag("welcome_screen").assertIsDisplayed()
        onNodeWithText("Turn the mess in your head into tiny steps.").assertIsDisplayed()
        onNodeWithTag("welcome_disclaimer_link").performScrollTo().performClick()
        onNodeWithTag("welcome_start_button").performClick()
        onNodeWithTag("welcome_skip_button").performClick()

        assertEquals(
            listOf<WelcomeEvent>(WelcomeEvent.OpenDisclaimer, WelcomeEvent.Start, WelcomeEvent.Skip),
            events.events,
        )
    }

    @Test
    fun welcome_disclaimerDialogCloses() = uiTest {
        val events = EventRecorder<WelcomeEvent>()
        setThemedContent { WelcomeScreen(OnboardingSamples.welcomeDisclaimer, events) }

        onNodeWithText("Not medical care").assertIsDisplayed()
        onNodeWithTag("welcome_disclaimer_close_button").performClick()

        assertEquals(listOf<WelcomeEvent>(WelcomeEvent.CloseDisclaimer), events.events)
    }

    @Test
    fun howItWorks_detecting() = uiTest {
        setThemedContent { HowItWorksScreen(OnboardingSamples.detecting, onEvent = {}) }
        onNodeWithTag("how_it_works_screen").assertIsDisplayed()
        onNodeWithTag("how_it_works_detecting").assertIsDisplayed()
    }

    @Test
    fun howItWorks_none_continueAndSkip() = uiTest {
        val events = EventRecorder<HowItWorksEvent>()
        setThemedContent { HowItWorksScreen(OnboardingSamples.none, events) }

        onNodeWithText("On this phone, steps come from templates and from you. Everything in the app works.").assertIsDisplayed()
        onNodeWithTag("how_it_works_continue_button").performClick()
        onNodeWithTag("how_it_works_skip_button").performClick()

        assertEquals(listOf<HowItWorksEvent>(HowItWorksEvent.Continue, HowItWorksEvent.Skip), events.events)
    }

    @Test
    fun howItWorks_needsSetup_twoChoices() = uiTest {
        val events = EventRecorder<HowItWorksEvent>()
        setThemedContent { HowItWorksScreen(OnboardingSamples.needsSetup, events) }

        onNodeWithTag("how_it_works_set_up_button").performClick()
        onNodeWithTag("how_it_works_not_now_button").performClick()

        assertEquals(listOf<HowItWorksEvent>(HowItWorksEvent.SetUp, HowItWorksEvent.NotNow), events.events)
    }

    @Test
    fun howItWorks_local_offerAndEqualChoices() = uiTest {
        val events = EventRecorder<HowItWorksEvent>()
        setThemedContent { HowItWorksScreen(OnboardingSamples.local, events) }

        onNodeWithTag("how_it_works_offer").performScrollTo().assertIsDisplayed()
        onNodeWithText("This is a one-way download. Nothing about you is sent.").assertIsDisplayed()
        onNodeWithTag("how_it_works_wifi_switch").performClick()
        onNodeWithTag("how_it_works_download_button").performClick()
        onNodeWithTag("how_it_works_templates_button").performClick()

        assertEquals(
            listOf<HowItWorksEvent>(
                HowItWorksEvent.WifiOnlyChanged(false),
                HowItWorksEvent.DownloadHelper,
                HowItWorksEvent.UseTemplates,
            ),
            events.events,
        )
    }

    @Test
    fun howItWorks_noSpaceNotice() = uiTest {
        setThemedContent { HowItWorksScreen(OnboardingSamples.noSpace, onEvent = {}) }
        onNodeWithTag("how_it_works_notice").performScrollTo().assertIsDisplayed()
        onNodeWithText("You need about 1836 MB free. You can do this later in Settings.").assertIsDisplayed()
    }
}
