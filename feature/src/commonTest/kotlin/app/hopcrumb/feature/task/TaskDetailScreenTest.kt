package app.hopcrumb.feature.task

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TemplateId
import app.hopcrumb.feature.testing.EventRecorder
import app.hopcrumb.feature.testing.UiTest
import app.hopcrumb.feature.testing.setThemedContent
import app.hopcrumb.feature.testing.uiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class TaskDetailScreenTest : UiTest() {

    @Test
    fun noStepsNone_showsSuggestion_andUseTemplateEmits() = uiTest {
        val events = EventRecorder<TaskDetailEvent>()
        setThemedContent { TaskDetailScreen(TaskDetailSamples.noStepsNone, events) }

        onNodeWithTag("task_screen").assertIsDisplayed()
        onNodeWithTag("task_template_suggestion").assertIsDisplayed()
        onNodeWithText("Steps from a template: Tidy a room").assertIsDisplayed()
        onNodeWithText("No steps yet").assertIsDisplayed()
        onNodeWithTag("task_use_template_button").performClick()
        onNodeWithTag("task_write_own_button").performClick()
        onNodeWithTag("task_pick_template_button").performClick()

        assertEquals(
            listOf<TaskDetailEvent>(TaskDetailEvent.UseSuggestedTemplate, TaskDetailEvent.WriteOwnSteps, TaskDetailEvent.OpenTemplatePicker),
            events.events,
        )
    }

    @Test
    fun noStepsAi_showsBreakDownAndDetailControl() = uiTest {
        val events = EventRecorder<TaskDetailEvent>()
        setThemedContent { TaskDetailScreen(TaskDetailSamples.noStepsAi, events) }

        onNodeWithTag("task_detail_tinier").performClick()
        onNodeWithTag("task_break_down_button").performClick()

        assertEquals(
            listOf<TaskDetailEvent>(TaskDetailEvent.DetailLevelSelected(app.hopcrumb.core.domain.model.DetailLevel.TINIER), TaskDetailEvent.BreakItDown),
            events.events,
        )
    }

    @Test
    fun generating_withoutSteps_disablesStart_andCancelEmits() = uiTest {
        val events = EventRecorder<TaskDetailEvent>()
        setThemedContent { TaskDetailScreen(TaskDetailSamples.generatingFirst, events) }

        onNodeWithText("Writing your first step…").assertIsDisplayed()
        onNodeWithTag("task_start_button").assertIsNotEnabled()
        onNodeWithTag("task_cancel_button").performClick()

        assertEquals(listOf<TaskDetailEvent>(TaskDetailEvent.CancelGeneration), events.events)
    }

    @Test
    fun generating_withStepOne_enablesStartStepOne() = uiTest {
        val events = EventRecorder<TaskDetailEvent>()
        setThemedContent { TaskDetailScreen(TaskDetailSamples.generatingStillWriting, events) }

        onNodeWithText("Still writing. You can start step 1 now.").assertIsDisplayed()
        onNodeWithTag("task_step_row_0").assertIsDisplayed()
        onNodeWithText("Start step 1").assertIsDisplayed()
        onNodeWithTag("task_start_button").assertIsEnabled().performClick()

        assertEquals(listOf<TaskDetailEvent>(TaskDetailEvent.Start), events.events)
    }

    @Test
    fun paused_finishWritingEmits() = uiTest {
        val events = EventRecorder<TaskDetailEvent>()
        setThemedContent { TaskDetailScreen(TaskDetailSamples.paused, events) }

        onNodeWithText("Paused.").assertIsDisplayed()
        onNodeWithTag("task_finish_writing_button").performClick()

        assertEquals(listOf<TaskDetailEvent>(TaskDetailEvent.FinishWritingSteps), events.events)
    }

    @Test
    fun editing_lateEchoOfOwnTyping_doesNotDropKeys() = uiTest {
        val original = "Carry dishes and cups to the kitchen"
        var state by mutableStateOf(TaskDetailSamples.editing)
        val events = EventRecorder<TaskDetailEvent>()
        setThemedContent { TaskDetailScreen(state, events) }
        val field = onNodeWithTag("task_step_edit_field_2")

        field.performTextInput("a")
        field.performTextInput("b")
        assertEquals(
            listOf(original + "a", original + "ab"),
            events.events.filterIsInstance<TaskDetailEvent.StepTextChanged>().map { it.text },
        )
        // The state catches up one keystroke late: the field must keep "ab" (found by the e2e suite on iOS).
        state = state.withStepText("s2", original + "a")
        waitForIdle()
        assertEquals(original + "ab", field.editableText())

        // A real change from outside (undo) still replaces the text.
        state = state.withStepText("s2", "Wash the cups")
        waitForIdle()
        assertEquals("Wash the cups", field.editableText())
    }

    @Test
    fun hasSteps_withoutAnyEstimate_showsNoTotal() = uiTest {
        val noEstimates = TaskDetailSamples.hasStepsTemplate.let { s ->
            s.copy(steps = s.steps.map { it.copy(estimateMin = null, status = StepStatus.TODO) })
        }
        setThemedContent { TaskDetailScreen(noEstimates, EventRecorder()) }

        onNodeWithTag("task_step_row_0").assertIsDisplayed()
        onNodeWithTag("task_total_time").assertDoesNotExist()
    }

    @Test
    fun hasSteps_showsRowsTotalSource_andStartAndToggleEmit() = uiTest {
        val events = EventRecorder<TaskDetailEvent>()
        setThemedContent { TaskDetailScreen(TaskDetailSamples.hasStepsTemplate, events) }

        onNodeWithTag("task_step_row_1").assertIsDisplayed()
        // Step 0 is done, step 4 has no estimate: 5+3+4+10+2 = 24 minutes, partial.
        onNodeWithTag("task_total_time").assertIsDisplayed()
        onNodeWithText("About 24 min+").assertIsDisplayed()
        onNodeWithText("Continue").assertIsDisplayed()

        onNodeWithTag("task_step_row_1_check").performClick()
        onNodeWithTag("task_step_row_1_time").performClick()
        onNodeWithTag("task_start_button").performClick()
        // The scrollable list sits inside the `task_screen` root (behind the brand backdrop).
        val list = onNode(hasScrollAction() and hasAnyAncestor(hasTestTag("task_screen")))
        list.performScrollToNode(hasTestTag("task_source_label"))
        onNodeWithTag("task_source_label").assertIsDisplayed()

        assertEquals(
            listOf<TaskDetailEvent>(
                TaskDetailEvent.ToggleStepDone(StepId("s1")),
                TaskDetailEvent.OpenEstimatePicker(StepId("s1")),
                TaskDetailEvent.Start,
            ),
            events.events,
        )
    }

    @Test
    fun hasSteps_rowTapEditsAndMenuDeletes() = uiTest {
        val events = EventRecorder<TaskDetailEvent>()
        setThemedContent { TaskDetailScreen(TaskDetailSamples.hasStepsTemplate, events) }

        // Tap the step text (left part of the row); the time pill now sits near the row's centre.
        onNodeWithTag("task_step_row_2").performTouchInput { click(Offset(width * 0.25f, centerY)) }
        onNodeWithTag("task_step_menu_2").performClick()
        onNodeWithTag("task_step_menu_2_delete").performClick()

        assertEquals(
            listOf<TaskDetailEvent>(TaskDetailEvent.EditStep(StepId("s2")), TaskDetailEvent.DeleteStep(StepId("s2"))),
            events.events,
        )
    }

    @Test
    fun editing_typingEmitsText_andEnterSplits() = uiTest {
        val events = EventRecorder<TaskDetailEvent>()
        setThemedContent { TaskDetailScreen(TaskDetailSamples.writeOwn, events) }

        onNodeWithTag("task_step_edit_field_0").performTextInput("Open the window")
        onNodeWithTag("task_step_edit_field_0").performTextInput("\n")

        assertTrue(events.events.contains(TaskDetailEvent.StepTextChanged(StepId("own0"), "Open the window")))
        assertTrue(events.events.any { it is TaskDetailEvent.SplitStepAt && it.stepId == StepId("own0") })
    }

    @Test
    fun fallback_showsCalmNotice() = uiTest {
        setThemedContent { TaskDetailScreen(TaskDetailSamples.hasStepsFallback, onEvent = {}) }

        onNodeWithTag("task_fallback_notice").assertIsDisplayed()
        onNodeWithText("Here's a starting template instead. Change anything you like.").assertIsDisplayed()
    }

    @Test
    fun allDone_offersMarkTaskDone() = uiTest {
        val events = EventRecorder<TaskDetailEvent>()
        setThemedContent { TaskDetailScreen(TaskDetailSamples.allDone, events) }

        onNodeWithTag("task_mark_done_button").performClick()

        assertEquals(listOf<TaskDetailEvent>(TaskDetailEvent.MarkTaskDone), events.events)
    }

    @Test
    fun makeSmallerNone_starterChipEmits() = uiTest {
        val events = EventRecorder<TaskDetailEvent>()
        setThemedContent { TaskDetailScreen(TaskDetailSamples.makeSmallerNone, events) }

        onNodeWithTag("task_screen").performScrollToNode(hasTestTag("task_make_smaller_chip_2"))
        onNodeWithTag("task_make_smaller_chip_2").performClick()

        assertEquals(listOf<TaskDetailEvent>(TaskDetailEvent.StarterChipTapped(StarterChip.TWO_MINUTES)), events.events)
    }

    @Test
    fun overflow_reportShownOnlyForAiLists() = uiTest {
        val events = EventRecorder<TaskDetailEvent>()
        setThemedContent { TaskDetailScreen(TaskDetailSamples.hasStepsAi, events) }

        onNodeWithTag("task_overflow_button").performClick()
        onNodeWithTag("task_menu_report").performClick()

        assertEquals(listOf<TaskDetailEvent>(TaskDetailEvent.ReportSteps), events.events)
    }

    @Test
    fun templatePicker_rowAndLockedPackEmit() = uiTest {
        val events = EventRecorder<TemplatePickerEvent>()
        setThemedContent { TemplatePickerSheetContent(TaskDetailSamples.templatePicker, events) }

        onNodeWithTag("template_picker_sheet").assertIsDisplayed()
        onNodeWithTag("template_row_laundry").performClick()
        onNodeWithTag("template_pack_home_reset").performClick()
        onNodeWithTag("template_picker_sheet_close_button").performClick()

        assertEquals(
            listOf<TemplatePickerEvent>(
                TemplatePickerEvent.TemplateChosen(TemplateId("laundry")),
                TemplatePickerEvent.LockedPackTapped("home_reset"),
                TemplatePickerEvent.Dismiss,
            ),
            events.events,
        )
    }

    @Test
    fun templatePicker_noResultsLine() = uiTest {
        setThemedContent { TemplatePickerSheetContent(TaskDetailSamples.templatePickerNoResults, onEvent = {}) }

        onNodeWithTag("template_no_results").assertIsDisplayed()
    }

    @Test
    fun estimatePicker_presetAndCustomEmit() = uiTest {
        val events = EventRecorder<EstimatePickerEvent>()
        setThemedContent { EstimatePickerSheetContent(TaskDetailSamples.estimatePicker, events) }

        onNodeWithTag("estimate_option_15").performClick()
        onNodeWithTag("estimate_custom_field").performTextInput("40")
        onNodeWithTag("estimate_custom_set_button").performClick()

        assertEquals(
            listOf<EstimatePickerEvent>(
                EstimatePickerEvent.MinutesChosen(StepId("s1"), 15),
                EstimatePickerEvent.MinutesChosen(StepId("s1"), 40),
            ),
            events.events,
        )
    }
}

@OptIn(ExperimentalTestApi::class)
class TimeBlindnessScreenTest : UiTest() {
    @Test
    fun learnedChips_showTheMarker_andTheFinishLineShows() = uiTest {
        val learned = TaskDetailSamples.hasStepsTemplate.let { s ->
            s.copy(
                steps = s.steps.mapIndexed { i, step -> if (i == 0) step.copy(estimateMin = 10, learnedMin = 15) else step },
                finish = app.hopcrumb.feature.common.FinishLine("4:35 PM", tomorrow = false),
            )
        }
        setThemedContent { TaskDetailScreen(learned, EventRecorder()) }

        onNodeWithTag("task_step_row_0_time").assertTextContains("about 15 min")
        onNodeWithTag("task_step_row_0_time").assertContentDescriptionContains("Your guess was 10", substring = true)
        onAllNodesWithText("≈ you").assertCountEquals(1)
        onNodeWithTag("task_finish_time").assertTextEquals("Done around 4:35 PM")
    }

    @Test
    fun estimatePicker_explainsALearnedFactor() = uiTest {
        setThemedContent { EstimatePickerSheetContent(TaskDetailSamples.estimatePicker.copy(factor = 1.5), EventRecorder()) }
        onNodeWithTag("estimate_learned_explain")
            .assertTextEquals("Steps like this usually take you about 1.5× the first guess. Change it any time.")
    }
}

private fun TaskDetailUiState.withStepText(id: String, text: String) =
    copy(steps = steps.map { if (it.id == StepId(id)) it.copy(text = text) else it })

private fun SemanticsNodeInteraction.editableText(): String =
    fetchSemanticsNode().config[SemanticsProperties.EditableText].text
