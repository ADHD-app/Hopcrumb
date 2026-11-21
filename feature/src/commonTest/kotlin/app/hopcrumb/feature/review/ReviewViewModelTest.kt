package app.hopcrumb.feature.review

import app.hopcrumb.core.domain.model.InputMethod
import app.hopcrumb.core.domain.model.SplitMethod
import app.hopcrumb.core.testing.FakeDomain
import app.hopcrumb.feature.navigation.ReviewTasks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** D2 shows what "Sort it out" proposed; the rule splitter runs only when nothing was handed over. */
@OptIn(ExperimentalCoroutinesApi::class)
class ReviewViewModelTest {
    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private val dumpText = "need to call the dentist about my tooth, pay electricity bill before friday, renew passport"

    private fun reviewTest(block: suspend TestScope.(FakeDomain, String) -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val domain = FakeDomain()
        val dump = domain.dumps.saveDraft(dumpText, InputMethod.TYPED, domain.clock.nowMs())
        block(domain, dump.id.value)
    }

    private fun FakeDomain.review(key: ReviewTasks) =
        ReviewViewModel(key, dumps, tasks, processDump, saveReviewedTasks, clock)

    @Test
    fun aiTitlesFromSortItOut_areShownAndSavedWithTheirSplitMethod() = reviewTest { domain, dumpId ->
        val ai = listOf("Call dentist about tooth", "Pay electricity bill", "Renew passport")
        val vm = domain.review(ReviewTasks(dumpId = dumpId, proposed = ai, splitMethod = SplitMethod.AI_LOCAL))
        advanceUntilIdle()

        val s = vm.uiState.value
        assertEquals(ai, s.rows.map { it.title })
        assertFalse(s.nothingDetected)
        assertTrue(domain.splitter.calls.isEmpty(), "the text must not be split again")

        vm.onEvent(ReviewEvent.Save)
        advanceUntilIdle()
        assertEquals(ai.toSet(), domain.db.tasks.value.values.map { it.title }.toSet())
        assertEquals(SplitMethod.AI_LOCAL, domain.dumps.get(app.hopcrumb.core.domain.model.BrainDumpId(dumpId))?.splitMethod)
    }

    @Test
    fun noProposal_fallsBackToTheRuleSplitter() = reviewTest { domain, dumpId ->
        val vm = domain.review(ReviewTasks(dumpId = dumpId))
        advanceUntilIdle()

        assertEquals(1, domain.splitter.calls.size)
        assertTrue(vm.uiState.value.nothingDetected) // the fake splitter does not split on commas

        vm.onEvent(ReviewEvent.Save)
        advanceUntilIdle()
        assertEquals(SplitMethod.RULES, domain.dumps.get(app.hopcrumb.core.domain.model.BrainDumpId(dumpId))?.splitMethod)
    }
}
