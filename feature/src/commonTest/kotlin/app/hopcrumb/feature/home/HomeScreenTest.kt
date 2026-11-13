@file:Suppress("UnusedImport")

package app.hopcrumb.feature.home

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
import app.hopcrumb.core.domain.model.TaskId

@OptIn(ExperimentalTestApi::class)
class HomeScreenTest : UiTest() {

    @Test
    fun populated_showsSections_andPrimaryActionsEmit() = uiTest {
        val events = EventRecorder<HomeEvent>()
        setThemedContent { HomeScreen(HomeSamples.populated, events) }

        onNodeWithTag("home_screen").assertIsDisplayed()
        onNodeWithTag("home_unfinished_dump_row").assertIsDisplayed()
        onNodeWithTag("home_now_card").assertIsDisplayed()
        onNodeWithText("Next: Carry dishes and cups to the kitchen").assertIsDisplayed()
        onNodeWithTag("home_task_row_0").assertIsDisplayed()
        onNodeWithText("Paused at step 2", substring = true).assertIsDisplayed()

        onNodeWithTag("home_continue_button").performClick()
        onNodeWithTag("home_task_row_0").performClick()
        onNodeWithTag("home_dump_button").performClick()
        onNodeWithTag("home_mic_button").performClick()
        onNodeWithTag("home_settings_button").performClick()

        assertEquals(
            listOf<HomeEvent>(
                HomeEvent.Continue(TaskId("t1")),
                HomeEvent.OpenTask(TaskId("t2")),
                HomeEvent.BrainDump,
                HomeEvent.BrainDumpByVoice,
                HomeEvent.OpenSettings,
            ),
            events.events,
        )
    }

    @Test
    fun rows_breakDownMenuAndCollapsedSectionsEmit() = uiTest {
        val events = EventRecorder<HomeEvent>()
        setThemedContent { HomeScreen(HomeSamples.populated, events) }

        val list = onNodeWithTag("home_list")
        list.performScrollToNode(hasTestTag("home_break_down_button_2"))
        onNodeWithTag("home_break_down_button_2").performClick()
        list.performScrollToNode(hasTestTag("home_row_menu_1"))
        onNodeWithTag("home_row_menu_1").performClick()
        onNodeWithTag("home_row_done_1").performClick()
        list.performScrollToNode(hasTestTag("home_resting_header"))
        onNodeWithTag("home_resting_header").performClick()
        list.performScrollToNode(hasTestTag("home_done_header"))
        onNodeWithText("1 done today").assertIsDisplayed()
        onNodeWithTag("home_done_header").performClick()

        assertEquals(
            listOf<HomeEvent>(
                HomeEvent.BreakDown(TaskId("t4")),
                HomeEvent.MarkDone(TaskId("t3")),
                HomeEvent.ToggleResting,
                HomeEvent.ToggleDone,
            ),
            events.events,
        )
    }

    @Test
    fun expandedResting_bringBackAndLetGoEmit() = uiTest {
        val events = EventRecorder<HomeEvent>()
        setThemedContent { HomeScreen(HomeSamples.expanded, events) }

        val list = onNodeWithTag("home_list")
        list.performScrollToNode(hasTestTag("home_bring_back_button_4"))
        onNodeWithTag("home_bring_back_button_4").performClick()
        onNodeWithTag("home_let_go_button_4").performClick()

        assertEquals(listOf<HomeEvent>(HomeEvent.BringBack(TaskId("t6")), HomeEvent.LetGo(TaskId("t6"))), events.events)
    }

    @Test
    fun empty_isNotADeadEnd() = uiTest {
        val events = EventRecorder<HomeEvent>()
        setThemedContent { HomeScreen(HomeSamples.empty, events) }

        onNodeWithTag("home_empty_state").assertIsDisplayed()
        onNodeWithText("Nothing here yet.").assertIsDisplayed()
        onNodeWithTag("home_try_example_button").performClick()
        onNodeWithTag("home_dump_button").performClick()

        assertEquals(listOf<HomeEvent>(HomeEvent.TryExample, HomeEvent.BrainDump), events.events)
    }

    @Test
    fun allClear_showsLine() = uiTest {
        setThemedContent { HomeScreen(HomeSamples.allClear, onEvent = {}) }
        onNodeWithTag("home_all_clear").assertIsDisplayed()
        onNodeWithText("All clear. Nothing waiting.").assertIsDisplayed()
    }

    @Test
    fun readError_retryAndExportEmit() = uiTest {
        val events = EventRecorder<HomeEvent>()
        setThemedContent { HomeScreen(HomeSamples.error, events) }

        onNodeWithTag("home_error").assertIsDisplayed()
        onNodeWithTag("home_error_retry_button").performClick()
        onNodeWithTag("home_error_export_button").performClick()

        assertEquals(listOf<HomeEvent>(HomeEvent.Retry, HomeEvent.ExportReadable), events.events)
    }

    @Test
    fun loading_showsIndicator() = uiTest {
        setThemedContent { HomeScreen(HomeSamples.loading, onEvent = {}) }
        onNodeWithTag("home_loading").assertIsDisplayed()
    }

    @Test
    fun checkInCard_acceptAndDismissEmit() = uiTest {
        val events = EventRecorder<HomeEvent>()
        setThemedContent { HomeScreen(HomeSamples.withCheckInCard, events) }

        onNodeWithTag("home_checkin_card_action").performClick()
        onNodeWithTag("home_checkin_card_secondary_action").performClick()

        assertEquals(listOf<HomeEvent>(HomeEvent.AcceptDailyCheckIn, HomeEvent.DismissDailyCheckIn), events.events)
    }

    @Test
    fun plusCard_openAndDismissEmit() = uiTest {
        val events = EventRecorder<HomeEvent>()
        setThemedContent { HomeScreen(HomeSamples.withPlusCard, events) }

        onNodeWithTag("home_plus_card").assertIsDisplayed()
        onNodeWithTag("home_plus_open_button").performClick()
        onNodeWithTag("home_plus_dismiss_button").performClick()

        assertEquals(listOf<HomeEvent>(HomeEvent.OpenPlus, HomeEvent.DismissPlusCard), events.events)
    }

    @Test
    fun letGoSnackbar_undoEmits() = uiTest {
        val events = EventRecorder<HomeEvent>()
        setThemedContent { HomeScreen(HomeSamples.withLetGoSnackbar, events) }

        onNodeWithTag("home_snackbar").assertIsDisplayed()
        onNodeWithTag("home_snackbar_action").performClick()

        assertTrue(events.events.contains(HomeEvent.SnackbarUndo(1)))
    }

    @Test
    fun doneSnackbar_showsDoneLine() = uiTest {
        setThemedContent { HomeScreen(HomeSamples.withDoneSnackbar, onEvent = {}) }
        onNodeWithText("Dishes", substring = true).assertIsDisplayed()
        onNodeWithTag("home_snackbar").assertIsDisplayed()
    }
}
