@file:Suppress("UnusedImport")

package app.hopcrumb.feature.braindump

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.hopcrumb.feature.testing.EventRecorder
import app.hopcrumb.feature.testing.UiTest
import app.hopcrumb.feature.testing.setThemedContent
import app.hopcrumb.feature.testing.uiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The stateless screen contract for dictation, plus a guard that the pre-existing dump tags/e2e flows still work. */
@OptIn(ExperimentalTestApi::class)
class BrainDumpVoiceScreenTest : UiTest() {

    @Test
    fun idle_showsDictateButtonAndKeepsExistingDumpField() = uiTest {
        val events = EventRecorder<BrainDumpEvent>()
        setThemedContent { BrainDumpScreen(BrainDumpSamples.voiceReady, events) }

        onNodeWithTag("dump_screen").assertIsDisplayed()
        onNodeWithTag("dump_text_field").assertIsDisplayed()
        onNodeWithTag("voice_dump_status").performScrollTo().assertIsDisplayed()
        onNodeWithTag("voice_dump_button").performScrollTo().assertIsDisplayed().performClick()

        assertEquals(listOf<BrainDumpEvent>(BrainDumpEvent.StartVoice), events.events)
    }

    @Test
    fun recording_showsStatusAndTranscript_andStopEmits() = uiTest {
        val events = EventRecorder<BrainDumpEvent>()
        setThemedContent { BrainDumpScreen(BrainDumpSamples.voiceRecording, events) }

        onNodeWithTag("voice_dump_status").performScrollTo().assertIsDisplayed()
        onNodeWithText("Listening", substring = true).assertIsDisplayed()
        onNodeWithTag("voice_dump_transcript").performScrollTo().assertIsDisplayed()
        onNodeWithText("Call the dentist").assertIsDisplayed()
        onNodeWithTag("voice_dump_stop_button").performScrollTo().assertIsDisplayed().performClick()

        assertEquals(listOf<BrainDumpEvent>(BrainDumpEvent.StopVoice), events.events)
    }

    @Test
    fun recording_cancelEmitsCancelVoice() = uiTest {
        val events = EventRecorder<BrainDumpEvent>()
        setThemedContent { BrainDumpScreen(BrainDumpSamples.voiceRecording, events) }

        onNodeWithTag("voice_dump_cancel_button").performScrollTo().assertIsDisplayed().performClick()

        assertEquals(listOf<BrainDumpEvent>(BrainDumpEvent.CancelVoice), events.events)
    }

    @Test
    fun error_showsNotice_andDismissEmits() = uiTest {
        val events = EventRecorder<BrainDumpEvent>()
        setThemedContent { BrainDumpScreen(BrainDumpSamples.voicePermissionDenied, events) }

        onNodeWithTag("voice_dump_error").performScrollTo().assertIsDisplayed()
        onNodeWithText("Microphone access is off. You can keep typing.").assertIsDisplayed()
        onNodeWithTag("voice_dump_error_secondary_action").performScrollTo().performClick()

        assertEquals(listOf<BrainDumpEvent>(BrainDumpEvent.DismissMicMessage), events.events)
    }

    @Test
    fun dictatedText_showsInsideTheExistingDumpField() = uiTest {
        val state = BrainDumpSamples.voiceReady.copy(text = "Call mum", showTryExample = false)
        setThemedContent { BrainDumpScreen(state, onEvent = {}) }

        onNodeWithTag("dump_text_field").assertIsDisplayed()
        onNodeWithText("Call mum").assertIsDisplayed()
        onNodeWithTag("voice_dump_transcript").assertDoesNotExist()
    }

    @Test
    fun whenUnavailable_dictateStillExistsAndLegacyFlowIntact() = uiTest {
        val events = EventRecorder<BrainDumpEvent>()
        setThemedContent { BrainDumpScreen(BrainDumpSamples.empty, events) }

        // Graceful degradation: the button is always visible; the ViewModel shows a notice instead of recording.
        onNodeWithTag("voice_dump_button").performScrollTo().assertIsDisplayed()
        onNodeWithTag("dump_text_field").assertIsDisplayed()
        onNodeWithTag("dump_try_example_chip").performScrollTo().performClick()
        assertEquals(1, events.events.size)
        assertTrue(events.events.single() is BrainDumpEvent.TryExample)
    }
}
