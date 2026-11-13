@file:Suppress("UnusedImport")

package app.hopcrumb.feature.focus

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
import app.hopcrumb.feature.testing.textFieldDialogsSupported
import app.hopcrumb.feature.testing.uiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import app.hopcrumb.core.domain.model.StepId

@OptIn(ExperimentalTestApi::class)
class FocusScreenTest : UiTest() {

    @Test
    fun running_showsOneStep_andControlsEmit() = uiTest {
        val events = EventRecorder<FocusEvent>()
        setThemedContent { FocusScreen(FocusSamples.running, events) }

        onNodeWithTag("focus_screen").assertIsDisplayed()
        onNodeWithTag("focus_step_text").assertIsDisplayed()
        onNodeWithText("Put all visible trash in the bag").assertIsDisplayed()
        onNodeWithText("Step 2 of 7").assertIsDisplayed()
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
    fun overflow_skipEditAllStepsEnd() = uiTest {
        val events = EventRecorder<FocusEvent>()
        setThemedContent { FocusScreen(FocusSamples.running, events) }

        onNodeWithTag("focus_overflow_button").performClick()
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

    @Test
    fun overtime_countsUpWithPlusAndCalmLine() = uiTest {
        setThemedContent { FocusScreen(FocusSamples.overtime, onEvent = {}) }
        onNodeWithTag("focus_overtime_text").performScrollTo().assertIsDisplayed()
        onNodeWithText("Time's up. No rush. Keep going or wrap up.").assertIsDisplayed()
    }

    @Test
    fun twoMinutesOver_showsTwoMinuteLine() = uiTest {
        setThemedContent { FocusScreen(FocusSamples.twoMinutesOver, onEvent = {}) }
        onNodeWithText("That's 2 minutes. Stop here or keep going. Both are fine.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun paused_showsResume_andPermissionCard() = uiTest {
        val events = EventRecorder<FocusEvent>()
        setThemedContent { FocusScreen(FocusSamples.paused, events) }

        onNodeWithText("Resume").performScrollTo().assertIsDisplayed()
        onNodeWithTag("focus_permission_card").performScrollTo().assertIsDisplayed()
        onNodeWithTag("focus_permission_card_action").performScrollTo().performClick()

        assertEquals(listOf<FocusEvent>(FocusEvent.PermissionAllow(FocusPermissionCard.SHOW_TIMER_OUTSIDE)), events.events)
    }

    @Test
    fun onlySkipped_listWithDoThisAndFinish() = uiTest {
        val events = EventRecorder<FocusEvent>()
        setThemedContent { FocusScreen(FocusSamples.onlySkipped, events) }

        onNodeWithTag("focus_skipped_row_1").assertIsDisplayed()
        onNodeWithTag("focus_do_this_button_0").performClick()
        onNodeWithTag("focus_finish_without_button").performClick()

        assertEquals(listOf<FocusEvent>(FocusEvent.DoSkippedStep(StepId("s5")), FocusEvent.FinishWithoutSkipped), events.events)
    }

    @Test
    fun editDialog_saveEmits() {
        if (!textFieldDialogsSupported) return
        editDialogBody()
    }

    private fun editDialogBody() = uiTest {
        val events = EventRecorder<FocusEvent>()
        setThemedContent { FocusScreen(FocusSamples.editing, events) }

        onNodeWithTag("focus_edit_field").assertIsDisplayed()
        onNodeWithText("The timer keeps running.").assertIsDisplayed()
        onNodeWithTag("focus_edit_save_button").performClick()
        onNodeWithTag("focus_edit_cancel_button").performClick()

        assertEquals(listOf<FocusEvent>(FocusEvent.EditSave, FocusEvent.EditDismiss), events.events)
    }

    @Test
    fun stuckSheet_threeChoicesEmit() = uiTest {
        val events = EventRecorder<StuckSheetEvent>()
        setThemedContent { StuckSheetContent(StuckSheetUiState(cannedNudgeIndex = 0), events) }

        onNodeWithTag("stuck_sheet").assertIsDisplayed()
        onNodeWithText("Stand up. That's the whole first move.").assertIsDisplayed()
        onNodeWithTag("stuck_make_smaller_button").performClick()
        onNodeWithTag("stuck_two_minutes_button").performClick()
        onNodeWithTag("stuck_skip_button").performClick()

        assertEquals(
            listOf<StuckSheetEvent>(StuckSheetEvent.MakeSmaller, StuckSheetEvent.TwoMinutesOnly, StuckSheetEvent.SkipForNow),
            events.events,
        )
    }

    @Test
    fun stuckSheet_aiNudgeWins() = uiTest {
        setThemedContent { StuckSheetContent(StuckSheetUiState(nudgeText = "Open the wardrobe door."), onEvent = {}) }
        onNodeWithText("Open the wardrobe door.").assertIsDisplayed()
    }
}
