@file:Suppress("UnusedImport")

package app.hopcrumb.feature.review

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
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
class ReviewTasksScreenTest : UiTest() {

    @Test
    fun populated_rowsSaveAndAddEmit() = uiTest {
        val events = EventRecorder<ReviewEvent>()
        setThemedContent { ReviewTasksScreen(ReviewSamples.populated, events) }

        onNodeWithTag("review_screen").assertIsDisplayed()
        onNodeWithTag("review_task_row_0").assertIsDisplayed()
        onNodeWithTag("review_task_row_2").assertIsDisplayed()
        onNodeWithText("Save 3 tasks").assertIsDisplayed()

        onNodeWithTag("review_task_row_1").performTextInput("!")
        onNodeWithTag("review_list").performScrollToNode(hasTestTag("review_add_button"))
        onNodeWithTag("review_add_button").performClick()
        onNodeWithTag("review_save_button").performClick()

        assertTrue(events.events.first() is ReviewEvent.TitleChanged)
        assertEquals(listOf<ReviewEvent>(ReviewEvent.AddTask, ReviewEvent.Save), events.events.drop(1))
    }

    @Test
    fun rowMenu_mergeSplitDeleteEmit() = uiTest {
        val events = EventRecorder<ReviewEvent>()
        setThemedContent { ReviewTasksScreen(ReviewSamples.populated, events) }

        onNodeWithTag("review_task_menu_0").performClick()
        onNodeWithTag("review_task_merge_0").performClick()
        onNodeWithTag("review_task_menu_1").performClick()
        onNodeWithTag("review_task_split_1").performClick()
        onNodeWithTag("review_task_menu_2").performClick()
        onNodeWithTag("review_task_delete_2").performClick()

        assertEquals(ReviewEvent.MergeWithNext(1), events.events[0])
        assertTrue(events.events[1] is ReviewEvent.Split && (events.events[1] as ReviewEvent.Split).key == 2L)
        assertEquals(ReviewEvent.Delete(3), events.events[2])
    }

    @Test
    fun empty_saveDisabledWithNothingToSave() = uiTest {
        setThemedContent { ReviewTasksScreen(ReviewSamples.empty, onEvent = {}) }
        onNodeWithText("Nothing to save").assertIsDisplayed()
        onNodeWithTag("review_save_button").assertIsNotEnabled()
    }

    @Test
    fun streaming_showsSortingAndCancel() = uiTest {
        val events = EventRecorder<ReviewEvent>()
        setThemedContent { ReviewTasksScreen(ReviewSamples.streaming, events) }

        onNodeWithTag("review_sorting").assertIsDisplayed()
        onNodeWithTag("review_cancel_button").performClick()

        assertEquals(listOf<ReviewEvent>(ReviewEvent.CancelStreaming), events.events)
    }

    @Test
    fun nothingDetected_showsCalmLine() = uiTest {
        setThemedContent { ReviewTasksScreen(ReviewSamples.nothingDetected, onEvent = {}) }
        onNodeWithTag("review_nothing_detected").assertIsDisplayed()
    }

    @Test
    fun undo_barEmitsUndo() = uiTest {
        val events = EventRecorder<ReviewEvent>()
        setThemedContent { ReviewTasksScreen(ReviewSamples.withUndo, events) }

        onNodeWithTag("review_snackbar_action").performClick()

        assertTrue(events.events.contains(ReviewEvent.Undo(7)))
    }

    @Test
    fun undo_barSitsAboveTheSaveButton() = uiTest {
        setThemedContent { ReviewTasksScreen(ReviewSamples.withUndo, EventRecorder()) }

        // The snackbar must never cover the primary action of the bottom bar (found by the e2e suite).
        val snackbar = onNodeWithTag("review_snackbar").getUnclippedBoundsInRoot()
        val save = onNodeWithTag("review_save_button").getUnclippedBoundsInRoot()
        assertTrue(snackbar.bottom <= save.top, "snackbar bottom ${snackbar.bottom} overlaps save top ${save.top}")
    }
}
