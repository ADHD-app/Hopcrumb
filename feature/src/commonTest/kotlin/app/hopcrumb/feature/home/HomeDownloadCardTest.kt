package app.hopcrumb.feature.home

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.hopcrumb.feature.testing.EventRecorder
import app.hopcrumb.feature.testing.UiTest
import app.hopcrumb.feature.testing.setThemedContent
import app.hopcrumb.feature.testing.uiTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class HomeDownloadCardTest : UiTest() {

    @Test
    fun downloading_showsAboveTheEmptyState_withProgress_andPauseEmits() = uiTest {
        val events = EventRecorder<HomeEvent>()
        setThemedContent { HomeScreen(HomeSamples.downloading, events) }

        onNodeWithTag("home_download_card").assertIsDisplayed()
        onNodeWithText("Downloading your helper").assertIsDisplayed()
        onNodeWithText("312 of 740 MB", substring = true).assertIsDisplayed()
        onNodeWithTag("home_download_progress", useUnmergedTree = true).assertIsDisplayed()
        onNodeWithTag("home_empty_state").assertIsDisplayed()

        onNodeWithTag("home_download_pause_button").performClick()
        onNodeWithTag("home_download_card").performClick()
        assertEquals(listOf<HomeEvent>(HomeEvent.PauseHelperDownload, HomeEvent.OpenHelperSettings), events.events)
    }

    @Test
    fun paused_resumeEmits() = uiTest {
        val events = EventRecorder<HomeEvent>()
        setThemedContent { HomeScreen(HomeSamples.downloadPaused, events) }
        onNodeWithText("Download paused").assertIsDisplayed()
        onNodeWithTag("home_download_resume_button").performClick()
        assertEquals(listOf<HomeEvent>(HomeEvent.ResumeHelperDownload), events.events)
    }

    @Test
    fun done_andFailed_canBeDismissedOrRetried() = uiTest {
        val events = EventRecorder<HomeEvent>()
        setThemedContent { HomeScreen(HomeSamples.downloadDone, events) }
        onNodeWithText("Your helper is ready").assertIsDisplayed()
        onNodeWithTag("home_download_dismiss_button").performClick()
        assertEquals(listOf<HomeEvent>(HomeEvent.DismissHelperDownload), events.events)
    }

    @Test
    fun failed_retryEmits() = uiTest {
        val events = EventRecorder<HomeEvent>()
        setThemedContent { HomeScreen(HomeSamples.downloadFailed, events) }
        onNodeWithText("The download stopped").assertIsDisplayed()
        onNodeWithTag("home_download_retry_button").performClick()
        onNodeWithTag("home_download_dismiss_button").performClick()
        assertEquals(listOf<HomeEvent>(HomeEvent.RetryHelperDownload, HomeEvent.DismissHelperDownload), events.events)
    }
}
