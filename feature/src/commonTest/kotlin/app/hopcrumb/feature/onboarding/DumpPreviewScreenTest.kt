package app.hopcrumb.feature.onboarding

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.hopcrumb.feature.testing.EventRecorder
import app.hopcrumb.feature.testing.UiTest
import app.hopcrumb.feature.testing.setThemedContent
import app.hopcrumb.feature.testing.uiTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class DumpPreviewScreenTest : UiTest() {

    @Test
    fun theExample_cannotBeTyped_andBrainDumpGoesOn() = uiTest {
        val events = EventRecorder<DumpPreviewEvent>()
        setThemedContent { DumpPreviewScreen(events) }

        onNodeWithTag("dump_preview_field").assertIsDisplayed()
        onNodeWithText("Clean my room, reply to Sam about Saturday, book the dentist. Laundry. Pay the phone bill").assertIsDisplayed()
        onNodeWithTag("dump_preview_template").assertIsDisplayed()
        // Nothing on this screen accepts text.
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetText)).assertCountEquals(0)

        onNodeWithTag("dump_preview_continue_button").performClick()
        onNodeWithTag("dump_preview_skip_button").performClick()
        assertEquals(listOf<DumpPreviewEvent>(DumpPreviewEvent.Continue, DumpPreviewEvent.Skip), events.events)
    }

    @Test
    fun howItWorks_highlightsTheHelperOffer_andKeepsSkipAndUseTemplates() = uiTest {
        val events = EventRecorder<HowItWorksEvent>()
        val state = HowItWorksUiState(
            variant = HowItWorksVariant.LOCAL_ELIGIBLE,
            offer = HelperOffer(sizeMb = 740, freeSpaceNeededMb = 1_810),
            highlightHelper = true,
        )
        setThemedContent { HowItWorksScreen(state, events) }
        onNodeWithTag("how_it_works_offer_highlight").assertIsDisplayed()
        onNodeWithText("Download your helper").assertIsDisplayed()
        onNodeWithTag("how_it_works_skip_button").performClick()
        onNodeWithTag("how_it_works_templates_button").performClick()
        onNodeWithTag("how_it_works_download_button").performClick()
        assertEquals(
            listOf<HowItWorksEvent>(HowItWorksEvent.Skip, HowItWorksEvent.UseTemplates, HowItWorksEvent.DownloadHelper),
            events.events,
        )
    }
}
