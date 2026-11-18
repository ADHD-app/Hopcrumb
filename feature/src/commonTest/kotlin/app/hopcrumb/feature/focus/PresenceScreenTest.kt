package app.hopcrumb.feature.focus

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import app.hopcrumb.feature.testing.EventRecorder
import app.hopcrumb.feature.testing.UiTest
import app.hopcrumb.feature.testing.setThemedContent
import app.hopcrumb.feature.testing.uiTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Compose coverage for the opt-in, local-only co-presence UI. All tests run with reduced motion on. */
@OptIn(ExperimentalTestApi::class)
class PresenceScreenTest : UiTest() {

    @Test
    fun panel_showsIntentionCrumbsAndHonestSimulatedCopy() = uiTest {
        val presence = PresenceUi("Open the doc", PresenceSalience.GENTLE, crumbCount = 3)
        setThemedContent { FocusScreen(FocusSamples.running.copy(presence = presence), onEvent = {}) }

        onNodeWithTag("focus_presence_panel").assertIsDisplayed()
        onNodeWithTag("focus_presence_crumb_0").assertIsDisplayed()
        onNodeWithTag("focus_presence_crumb_1").assertIsDisplayed()
        onNodeWithTag("focus_presence_crumb_2").assertIsDisplayed()
        onNodeWithTag("focus_presence_crumb_3").assertDoesNotExist()
        onNodeWithText("Working alongside you").assertIsDisplayed()
        onNodeWithText("Your intention: Open the doc").assertIsDisplayed()
        onNodeWithText("Simulated · on this device only").assertIsDisplayed()
    }

    @Test
    fun panel_quietHasTwoStaticCrumbsUnderReducedMotion() = uiTest {
        val presence = PresenceUi("begin", PresenceSalience.QUIET, crumbCount = 2)
        setThemedContent { FocusScreen(FocusSamples.running.copy(presence = presence), onEvent = {}) }

        onNodeWithTag("focus_presence_panel").assertIsDisplayed()
        onNodeWithTag("focus_presence_crumb_0").assertIsDisplayed()
        onNodeWithTag("focus_presence_crumb_1").assertIsDisplayed()
        onNodeWithTag("focus_presence_crumb_2").assertDoesNotExist()
        onNodeWithTag("focus_presence_checkin").assertDoesNotExist()
    }

    @Test
    fun panel_checkinIsGentleAndDismissEmits() = uiTest {
        val events = EventRecorder<FocusEvent>()
        val presence = PresenceUi("begin", PresenceSalience.GENTLE, crumbCount = 3, checkInLine = 0, checkInNumber = 1)
        setThemedContent { FocusScreen(FocusSamples.running.copy(presence = presence), events) }

        onNodeWithTag("focus_presence_checkin").assertIsDisplayed()
        onNodeWithText("Still with it? One tiny move is enough.").assertIsDisplayed()
        onNodeWithTag("focus_presence_checkin_dismiss").performClick()
        assertEquals(listOf<FocusEvent>(PresenceEvent.DismissCheckIn), events.events)
    }

    @Test
    fun sheet_salienceIntentionAndStartStopEmit() = uiTest {
        val events = EventRecorder<FocusEvent>()
        setThemedContent { PresenceSheet(PresenceSheetUiState(), events) }

        onNodeWithTag("focus_presence_sheet").assertIsDisplayed()
        onNodeWithText("No camera, no account, and nobody else can see this — just a gentle presence while you work.", substring = true).assertIsDisplayed()
        onNodeWithTag("focus_presence_salience_quiet").performClick()
        onNodeWithTag("focus_presence_salience_noticeable").performClick()
        onNodeWithTag("focus_presence_intention_field").performTextInput("my intention")
        onNodeWithTag("focus_presence_start").assertIsEnabled().performClick()

        assertEquals(
            listOf<FocusEvent>(
                PresenceEvent.SetSalience(PresenceSalience.QUIET),
                PresenceEvent.SetSalience(PresenceSalience.NOTICEABLE),
                PresenceEvent.IntentionChanged("my intention"),
                PresenceEvent.Start,
            ),
            events.events,
        )
    }

    @Test
    fun sheet_whenRunning_stopIsEnabledAndEmits() = uiTest {
        val events = EventRecorder<FocusEvent>()
        setThemedContent { PresenceSheet(PresenceSheetUiState(running = true), events) }

        onNodeWithTag("focus_presence_start").assertIsNotEnabled()
        onNodeWithTag("focus_presence_stop").assertIsEnabled().performClick()
        assertEquals(listOf<FocusEvent>(PresenceEvent.Stop), events.events)
    }

    @Test
    fun overflow_presenceButtonOpensSheet() = uiTest {
        val events = EventRecorder<FocusEvent>()
        setThemedContent { FocusScreen(FocusSamples.running, events) }

        onNodeWithTag("focus_overflow_button").performClick()
        onNodeWithTag("focus_presence_button").performClick()
        assertEquals(listOf<FocusEvent>(PresenceEvent.Open), events.events)
    }
}
