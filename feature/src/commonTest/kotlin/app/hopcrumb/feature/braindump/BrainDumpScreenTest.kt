@file:Suppress("UnusedImport")

package app.hopcrumb.feature.braindump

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class BrainDumpScreenTest : UiTest() {

    @Test
    fun empty_disablesSubmit_typingAndExampleEmit() = uiTest {
        val events = EventRecorder<BrainDumpEvent>()
        setThemedContent { BrainDumpScreen(BrainDumpSamples.empty, events) }

        onNodeWithTag("dump_screen").assertIsDisplayed()
        onNodeWithText("Your brain dump").assertIsDisplayed()
        onNodeWithTag("dump_continue_button").assertIsNotEnabled()
        onNodeWithTag("dump_save_one_button").assertIsNotEnabled()

        onNodeWithTag("dump_text_field").performTextInput("Call mum")
        onNodeWithTag("dump_try_example_chip").performClick()

        assertEquals(BrainDumpEvent.TextChanged("Call mum"), events.events.first())
        assertTrue(events.events.last() is BrainDumpEvent.TryExample)
    }

    @Test
    fun typing_showsDraftSaved_andSubmitEmits() = uiTest {
        val events = EventRecorder<BrainDumpEvent>()
        setThemedContent { BrainDumpScreen(BrainDumpSamples.typing, events) }

        onNodeWithTag("dump_draft_indicator").assertIsDisplayed()
        onNodeWithTag("dump_continue_button").assertIsEnabled().performClick()
        onNodeWithTag("dump_save_one_button").performClick()
        onNodeWithTag("dump_back_button").performClick()

        assertEquals(
            listOf<BrainDumpEvent>(BrainDumpEvent.SortItOut, BrainDumpEvent.SaveAsOneTask, BrainDumpEvent.Back),
            events.events,
        )
    }

    @Test
    fun nearLimit_showsCounter_atLimitShowsMessage() = uiTest {
        var state by mutableStateOf(BrainDumpSamples.nearLimit)
        setThemedContent { BrainDumpScreen(state, onEvent = {}) }

        onNodeWithTag("dump_counter").performScrollTo().assertIsDisplayed()
        onNodeWithText("4620 / 5000", substring = true).assertExists()
        state = BrainDumpSamples.atLimit
        onNodeWithTag("dump_limit_message").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun listening_micStopEmits() = uiTest {
        val events = EventRecorder<BrainDumpEvent>()
        setThemedContent { BrainDumpScreen(BrainDumpSamples.listening, events) }

        onNodeWithTag("dump_listening").assertIsDisplayed()
        onNodeWithTag("dump_mic_button").performClick()

        assertEquals(listOf<BrainDumpEvent>(BrainDumpEvent.MicTapped), events.events)
    }

    @Test
    fun sorting_showsCancel() = uiTest {
        val events = EventRecorder<BrainDumpEvent>()
        setThemedContent { BrainDumpScreen(BrainDumpSamples.sorting, events) }

        onNodeWithTag("dump_sorting").assertIsDisplayed()
        onNodeWithTag("dump_cancel_button").performClick()

        assertEquals(listOf<BrainDumpEvent>(BrainDumpEvent.CancelSorting), events.events)
    }

    @Test
    fun speechError_keepsTextMessage() = uiTest {
        setThemedContent { BrainDumpScreen(BrainDumpSamples.speechError, onEvent = {}) }
        onNodeWithText("Didn't catch that. What you have so far is safe.").assertIsDisplayed()
    }
}
