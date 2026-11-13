@file:Suppress("UnusedImport")

package app.hopcrumb.feature.done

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
class DoneMomentScreenTest : UiTest() {

    @Test
    fun full_showsLineTitleFacts_andButtonsEmit() = uiTest {
        val events = EventRecorder<DoneMomentEvent>()
        setThemedContent { DoneMomentScreen(DoneMomentSamples.full, events) }

        onNodeWithTag("done_screen").assertIsDisplayed()
        onNodeWithText("Done. You did the thing.").assertIsDisplayed()
        onNodeWithTag("done_task_title").assertIsDisplayed()
        onNodeWithText("6 steps · 23 minutes").assertIsDisplayed()

        onNodeWithTag("done_home_button").performClick()
        onNodeWithTag("done_whats_next_button").performClick()

        assertEquals(listOf<DoneMomentEvent>(DoneMomentEvent.BackToList, DoneMomentEvent.WhatsNext), events.events)
    }

    @Test
    fun subtle_underAMinute() = uiTest {
        setThemedContent { DoneMomentScreen(DoneMomentSamples.subtle, onEvent = {}) }
        onNodeWithTag("done_facts").assertIsDisplayed()
        onNodeWithText("under a minute", substring = true).assertIsDisplayed()
    }
}
