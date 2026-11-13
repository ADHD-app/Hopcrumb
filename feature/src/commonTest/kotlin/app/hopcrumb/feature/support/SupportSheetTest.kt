@file:Suppress("UnusedImport")

package app.hopcrumb.feature.support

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
class SupportSheetTest : UiTest() {

    @Test
    fun us_callTextContinueEmit() = uiTest {
        val events = EventRecorder<SupportEvent>()
        setThemedContent { SupportSheetContent(SupportSamples.us, events) }

        onNodeWithTag("support_sheet").assertIsDisplayed()
        onNodeWithTag("support_title").assertIsDisplayed()
        onNodeWithTag("support_call_button").performClick()
        onNodeWithTag("support_text_button").performClick()
        onNodeWithTag("support_continue_button").performScrollTo().performClick()
        onNodeWithTag("support_sheet_close_button").performClick()

        assertEquals(
            listOf<SupportEvent>(
                SupportEvent.Call("988"),
                SupportEvent.Text("988"),
                SupportEvent.Continue,
                SupportEvent.Dismiss,
            ),
            events.events,
        )
    }

    @Test
    fun uk_callsSamaritans() = uiTest {
        val events = EventRecorder<SupportEvent>()
        setThemedContent { SupportSheetContent(SupportSamples.uk, events) }
        onNodeWithTag("support_call_button").performClick()
        assertEquals(listOf<SupportEvent>(SupportEvent.Call("116123")), events.events)
    }

    @Test
    fun au_callsLifeline() = uiTest {
        val events = EventRecorder<SupportEvent>()
        setThemedContent { SupportSheetContent(SupportSamples.au, events) }
        onNodeWithTag("support_call_button").performClick()
        assertEquals(listOf<SupportEvent>(SupportEvent.Call("131114")), events.events)
    }

    @Test
    fun other_opensFindAHelpline() = uiTest {
        val events = EventRecorder<SupportEvent>()
        setThemedContent { SupportSheetContent(SupportSamples.other, events) }
        onNodeWithTag("support_helpline_button").performClick()
        assertEquals(listOf<SupportEvent>(SupportEvent.OpenUrl("https://findahelpline.com")), events.events)
    }
}
