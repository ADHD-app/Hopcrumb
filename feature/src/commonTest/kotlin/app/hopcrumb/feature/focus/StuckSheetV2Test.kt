package app.hopcrumb.feature.focus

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

/** Compose coverage for the First Tiny Step starter and a regression of the original F2 sheet. */
@OptIn(ExperimentalTestApi::class)
class StuckSheetV2Test : UiTest() {

    @Test
    fun tinyStepAndStarter_showNewTags_andOriginalChoicesStillEmit() = uiTest {
        val events = EventRecorder<StuckSheetEvent>()
        val state = StuckSheetUiState(
            nudgeText = "Open the wardrobe door.",
            tinyStepText = "Touch the first thing you need.",
            starterSeconds = 20,
        )
        setThemedContent { StuckSheetContent(state, events) }

        onNodeWithTag("stuck_sheet").assertIsDisplayed()
        onNodeWithTag("stuck_nudge_text").assertIsDisplayed()
        onNodeWithText("Open the wardrobe door.").assertIsDisplayed()
        onNodeWithTag("stuck_tiny_step_text").assertIsDisplayed()
        onNodeWithText("First tiny step: Touch the first thing you need.").assertIsDisplayed()
        onNodeWithTag("stuck_tiny_step_again").performClick()
        onNodeWithTag("stuck_starter_seconds_10").performClick()
        onNodeWithTag("stuck_starter_button").performClick()
        // Original three choices unchanged.
        onNodeWithTag("stuck_make_smaller_button").performClick()
        onNodeWithTag("stuck_two_minutes_button").performClick()
        onNodeWithTag("stuck_skip_button").performClick()

        assertEquals(
            listOf<StuckSheetEvent>(
                StuckSheetEvent.RequestTinyStep,
                StuckSheetEvent.SelectStarterSeconds(10),
                StuckSheetEvent.StartStarter,
                StuckSheetEvent.MakeSmaller,
                StuckSheetEvent.TwoMinutesOnly,
                StuckSheetEvent.SkipForNow,
            ),
            events.events,
        )
    }

    @Test
    fun starterCountdown_showsSecondsLeft() = uiTest {
        setThemedContent { StuckSheetContent(StuckSheetUiState(starterSecondsLeft = 7), onEvent = {}) }
        onNodeWithTag("stuck_starter_timer").assertIsDisplayed()
        onNodeWithText("7 s left").assertIsDisplayed()
    }

    @Test
    fun starterDone_showsGentleNudgeNotAHarshRing() = uiTest {
        val events = EventRecorder<StuckSheetEvent>()
        setThemedContent { StuckSheetContent(StuckSheetUiState(starterDone = true), events) }

        onNodeWithTag("stuck_starter_timer").assertIsDisplayed()
        onNodeWithText("Ready for the next tiny step?").assertIsDisplayed()
        onNodeWithText("That was enough to begin. Stop here, or take one more small move.").assertIsDisplayed()
        onNodeWithTag("stuck_starter_dismiss").performClick()
        assertEquals(listOf<StuckSheetEvent>(StuckSheetEvent.DismissStarterNudge), events.events)
    }

    @Test
    fun deterministicFallback_showsCannedFirstStep() = uiTest {
        setThemedContent {
            StuckSheetContent(StuckSheetUiState(cannedNudgeIndex = 0, tinyStepCannedIndex = 0), onEvent = {})
        }
        onNodeWithText("First tiny step: Stand up. That's the whole first move.").assertIsDisplayed()
    }
}
