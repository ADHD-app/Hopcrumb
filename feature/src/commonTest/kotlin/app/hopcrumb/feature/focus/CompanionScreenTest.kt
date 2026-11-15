package app.hopcrumb.feature.focus

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.hopcrumb.feature.testing.EventRecorder
import app.hopcrumb.feature.testing.UiTest
import app.hopcrumb.feature.testing.setThemedContent
import app.hopcrumb.feature.testing.uiTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Each focus companion state on F1 (docs/plans/FOCUS_COMPANION.md §5); the harness runs with reduced motion on. */
@OptIn(ExperimentalTestApi::class)
class CompanionScreenTest : UiTest() {

    @Test
    fun startLine_showsBesideTheStep_andHides() = uiTest {
        val events = EventRecorder<FocusEvent>()
        setThemedContent { FocusScreen(FocusSamples.companionStart, events) }

        onNodeWithTag("focus_companion").assertIsDisplayed()
        onNodeWithTag("focus_companion_bird_working").assertIsDisplayed()
        onNodeWithText("I'll start mine too. Just this step, go.").assertIsDisplayed()
        onNodeWithTag("focus_step_text").assertIsDisplayed()
        onNodeWithTag("focus_companion_dismiss").performClick()
        assertEquals(listOf<FocusEvent>(CompanionEvent.DismissBubble), events.events)
    }

    @Test
    fun checkIn_offersYesSmallerAndBreak() = uiTest {
        val events = EventRecorder<FocusEvent>()
        setThemedContent { FocusScreen(FocusSamples.companionCheckIn, events) }

        onNodeWithText("Still with it? I'm on my second crumb.").assertIsDisplayed()
        onNodeWithTag("focus_companion_yes").performClick()
        onNodeWithTag("focus_companion_smaller").performClick()
        onNodeWithTag("focus_companion_break").performClick()
        assertEquals(
            listOf<FocusEvent>(CompanionEvent.CheckInYes, CompanionEvent.CheckInSmaller, CompanionEvent.CheckInBreak),
            events.events,
        )
    }

    @Test
    fun break_showsTheCountdown_andBackToIt() = uiTest {
        val events = EventRecorder<FocusEvent>()
        setThemedContent { FocusScreen(FocusSamples.companionBreak, events) }

        onNodeWithTag("focus_companion_bird_napping").assertIsDisplayed()
        onNodeWithText("Break. I'm napping too. 4:05 left.").assertIsDisplayed()
        onNodeWithTag("focus_companion_back").performClick()
        assertEquals(listOf<FocusEvent>(CompanionEvent.EndBreak), events.events)
    }

    @Test
    fun overflow_workWithMe_isCheckable() = uiTest {
        val events = EventRecorder<FocusEvent>()
        setThemedContent { FocusScreen(FocusSamples.companionQuiet, events) }
        onNodeWithTag("focus_overflow_button").performClick()
        onNodeWithTag("focus_menu_companion").assertIsOn().performClick()
        assertEquals(listOf<FocusEvent>(CompanionEvent.Toggle), events.events)
    }

    @Test
    fun companionOff_showsNoBird_andTheMenuItemIsOff() = uiTest {
        val events = EventRecorder<FocusEvent>()
        setThemedContent { FocusScreen(FocusSamples.running, events) }
        onNodeWithTag("focus_companion").assertDoesNotExist()
        onNodeWithTag("focus_overflow_button").performClick()
        onNodeWithTag("focus_menu_companion").assertIsOff()
    }
}
