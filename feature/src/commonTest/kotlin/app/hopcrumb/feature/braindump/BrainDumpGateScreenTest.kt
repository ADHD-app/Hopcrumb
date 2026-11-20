package app.hopcrumb.feature.braindump

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.hopcrumb.core.domain.model.TemplateId
import app.hopcrumb.feature.common.HelperDownloadPhase
import app.hopcrumb.feature.common.HelperDownloadUi
import app.hopcrumb.feature.testing.EventRecorder
import app.hopcrumb.feature.testing.UiTest
import app.hopcrumb.feature.testing.setThemedContent
import app.hopcrumb.feature.testing.uiTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class BrainDumpGateScreenTest : UiTest() {

    private val gated = BrainDumpUiState(
        text = "A draft that stays hidden",
        gate = DumpGateUiState(
            download = HelperDownloadUi(HelperDownloadPhase.DOWNLOADING, downloadedBytes = 300_000_000L, totalBytes = 800_000_000L),
            templates = listOf(
                DumpGateTemplate(TemplateId("laundry"), "Laundry", 2),
                DumpGateTemplate(TemplateId("dishes"), "Dishes", 1),
            ),
        ),
    )

    @Test
    fun gated_showsProgressAndTemplates_andNothingAcceptsText() = uiTest {
        val events = EventRecorder<BrainDumpEvent>()
        setThemedContent { BrainDumpScreen(gated, events) }

        onNodeWithTag("dump_gate").assertIsDisplayed()
        onNodeWithText("Your helper is still downloading").assertIsDisplayed()
        onNodeWithTag("dump_gate_progress").assertIsDisplayed()
        onNodeWithText("2 steps").assertExists()
        onNodeWithText("1 step").assertExists()
        // No field, no dictation, no sort actions.
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetText)).assertCountEquals(0)
        onAllNodes(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.TestTag, "dump_text_field")).assertCountEquals(0)
        onAllNodes(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.TestTag, "voice_dump_button")).assertCountEquals(0)
        onAllNodes(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.TestTag, "dump_continue_button")).assertCountEquals(0)

        onNodeWithTag("dump_gate_template_1").performScrollTo().performClick()
        onNodeWithTag("dump_gate_home_button").performClick()
        assertEquals(
            listOf(BrainDumpEvent.StartFromTemplate(TemplateId("dishes")), BrainDumpEvent.Back),
            events.events,
        )
    }

    @Test
    fun notGated_showsTheFieldAsBefore() = uiTest {
        setThemedContent { BrainDumpScreen(BrainDumpUiState(), EventRecorder()) }
        onNodeWithTag("dump_text_field").assertIsDisplayed()
        onAllNodes(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.TestTag, "dump_gate")).assertCountEquals(0)
    }
}
