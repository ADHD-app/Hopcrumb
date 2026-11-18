package app.hopcrumb.feature.focus

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.hopcrumb.feature.testing.EventRecorder
import app.hopcrumb.feature.testing.UiTest
import app.hopcrumb.feature.testing.setThemedContent
import app.hopcrumb.feature.testing.uiTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Regression guard: the shipped Focus controls keep every original tag and event after the V2 additions. */
@OptIn(ExperimentalTestApi::class)
class FocusV2RegressionTest : UiTest() {

    @Test
    fun originalFocusControls_keepTagsAndEvents() = uiTest {
        val events = EventRecorder<FocusEvent>()
        setThemedContent { FocusScreen(FocusSamples.running, events) }

        onNodeWithTag("focus_screen").assertIsDisplayed()
        onNodeWithTag("focus_step_text").assertIsDisplayed()
        onNodeWithTag("focus_timer").assertIsDisplayed()
        onNodeWithTag("focus_pause_button").performScrollTo().performClick()
        onNodeWithTag("focus_add_2_button").performScrollTo().performClick()
        onNodeWithTag("focus_add_5_button").performScrollTo().performClick()
        onNodeWithTag("focus_stuck_button").performClick()
        onNodeWithTag("focus_done_button").performClick()
        onNodeWithTag("focus_back_button").performClick()

        assertEquals(
            listOf<FocusEvent>(
                FocusEvent.TogglePause,
                FocusEvent.AddMinutes(2),
                FocusEvent.AddMinutes(5),
                FocusEvent.OpenStuck,
                FocusEvent.Done,
                FocusEvent.EndForNow,
            ),
            events.events,
        )
    }

    @Test
    fun originalOverflow_keepTagsAndEvents() = uiTest {
        val events = EventRecorder<FocusEvent>()
        setThemedContent { FocusScreen(FocusSamples.running, events) }

        onNodeWithTag("focus_overflow_button").performClick()
        onNodeWithTag("focus_menu_companion").assertIsDisplayed()
        onNodeWithTag("focus_skip_button").performClick()
        onNodeWithTag("focus_overflow_button").performClick()
        onNodeWithTag("focus_menu_edit").performClick()
        onNodeWithTag("focus_overflow_button").performClick()
        onNodeWithTag("focus_menu_all_steps").performClick()
        onNodeWithTag("focus_overflow_button").performClick()
        onNodeWithTag("focus_menu_end").performClick()

        assertEquals(
            listOf<FocusEvent>(FocusEvent.Skip, FocusEvent.EditStep, FocusEvent.SeeAllSteps, FocusEvent.EndForNow),
            events.events,
        )
    }
}
