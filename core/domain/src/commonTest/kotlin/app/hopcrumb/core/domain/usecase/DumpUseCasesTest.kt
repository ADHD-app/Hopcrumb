package app.hopcrumb.core.domain.usecase

import app.cash.turbine.test
import app.hopcrumb.core.domain.ai.AiEvent
import app.hopcrumb.core.domain.model.AiAction
import app.hopcrumb.core.domain.model.AiFailure
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.BrainDumpStatus
import app.hopcrumb.core.domain.model.DetailLevel
import app.hopcrumb.core.domain.model.SplitMethod
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.testing.FakeDomain
import app.hopcrumb.core.testing.FakeStepWriter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DumpUseCasesTest {
    private val d = FakeDomain()

    @Test
    fun saveDraft_keepsOneDraftRow_andCapsAt5000() = runTest {
        d.saveDumpDraft("first")
        val second = d.saveDumpDraft("x".repeat(6_000))!!
        assertEquals(5_000, second.rawText.length)
        assertEquals(1, d.db.dumps.value.size)
        assertEquals(BrainDumpStatus.DRAFT, d.dumps.getDraft()?.status)
    }

    @Test
    fun saveDraft_blankDiscardsDraft() = runTest {
        d.saveDumpDraft("something")
        assertNull(d.saveDumpDraft("   "))
        assertNull(d.dumps.getDraft())
    }

    @Test
    fun fastPath_createsOneInboxTask_noSplitStep() = runTest {
        d.settings.update { it.copy(defaultDetail = DetailLevel.TINIER) }
        val events = d.processDump("call mom about Sunday").toList()
        val created = assertIs<DumpProgress.SingleTaskCreated>(events.single())
        assertTrue(created.startBreakdown)
        val task = d.db.task(created.taskId)
        assertEquals("call mom about Sunday", task.title)
        assertEquals(TaskStatus.INBOX, task.status)
        assertEquals(created.dumpId, task.brainDumpId)
        assertEquals(DetailLevel.TINIER, task.detailLevel)
        val dump = d.dumps.get(created.dumpId)!!
        assertEquals(BrainDumpStatus.PROCESSED, dump.status)
        assertEquals(SplitMethod.SINGLE, dump.splitMethod)
        assertEquals("call mom about Sunday", dump.rawText)
        assertTrue(d.stepWriter.requests.isEmpty())
        assertTrue(d.splitter.calls.isEmpty())
        assertEquals(1, d.stats.current.tasksCreated)
    }

    @Test
    fun saveAsOneTask_skipsSplit_andDoesNotStartBreakdown() = runTest {
        val created = d.processDump("laundry\ndishes\ncall mom", asOneTask = true).toList().single()
        assertIs<DumpProgress.SingleTaskCreated>(created)
        assertEquals(false, created.startBreakdown)
        assertEquals("laundry dishes call mom", d.db.task(created.taskId).title)
    }

    @Test
    fun split_streamsAiTitles_andLeavesDumpDraftUntilSaved() = runTest {
        d.stepWriter.script(
            AiAction.SPLIT_DUMP,
            AiEvent.TaskTitleReady("Call mom"), AiEvent.TaskTitleReady("Do laundry"), AiEvent.TaskTitleReady("Call mom"),
            FakeStepWriter.completed(AiTier.LOCAL),
        )
        d.processDump("call mom\nlaundry").test {
            assertEquals(DumpProgress.TitleProposed("Call mom"), awaitItem())
            assertEquals(DumpProgress.TitleProposed("Do laundry"), awaitItem())
            val proposed = assertIs<DumpProgress.Proposed>(awaitItem())
            assertEquals(listOf("Call mom", "Do laundry"), proposed.titles)
            assertEquals(SplitMethod.AI_LOCAL, proposed.splitMethod)
            assertEquals(false, proposed.nothingDetected)
            awaitComplete()
        }
        assertEquals(BrainDumpStatus.DRAFT, d.dumps.getDraft()?.status)
        assertEquals("call mom\nlaundry", d.stepWriter.requests.single().dumpText)
    }

    @Test
    fun split_fallsBackToRuleSplitter_whenWriterFailsOrYieldsNothing() = runTest {
        d.stepWriter.script(AiAction.SPLIT_DUMP, AiEvent.Failed(AiFailure.NOT_FOREGROUND))
        val proposed = d.processDump("laundry; dishes").toList().last()
        assertIs<DumpProgress.Proposed>(proposed)
        assertEquals(listOf("laundry", "dishes"), proposed.titles)
        assertEquals(SplitMethod.RULES, proposed.splitMethod)
    }

    @Test
    fun split_fellBackCompletion_isRecordedAsRules() = runTest {
        d.stepWriter.script(
            AiAction.SPLIT_DUMP, AiEvent.TaskTitleReady("laundry"), AiEvent.TaskTitleReady("dishes"),
            FakeStepWriter.completed(AiTier.PLATFORM, fellBack = true),
        )
        val proposed = d.processDump("laundry; dishes").toList().last() as DumpProgress.Proposed
        assertEquals(SplitMethod.RULES, proposed.splitMethod)
    }

    @Test
    fun split_nothingDetected_offersTextAsOneTask() = runTest {
        val long = "This is one long thought that goes on and on about the garage, the shelves, the boxes " +
            "and what to keep, without any clear separate tasks in it"
        val proposed = d.processDump(long).toList().last() as DumpProgress.Proposed
        assertTrue(proposed.nothingDetected)
        assertEquals(1, proposed.titles.size)
        assertTrue(proposed.titles.single().length <= 120)
    }

    @Test
    fun safety_runsFirst_flagsOnce_andOnlySafeTextReachesSplitter() = runTest {
        d.stepWriter.script(AiAction.SPLIT_DUMP, FakeStepWriter.completed(AiTier.NONE))
        val events = d.processDump("I want to die.\nlaundry\ndishes").toList()
        assertEquals(DumpProgress.SafetyFlagged, events.first())
        assertEquals(1, events.count { it == DumpProgress.SafetyFlagged })
        val proposed = events.last() as DumpProgress.Proposed
        assertEquals(listOf("laundry", "dishes"), proposed.titles)
        assertTrue(d.splitter.calls.none { "die" in it })
        assertTrue(d.stepWriter.requests.none { it.dumpText.orEmpty().contains("die") })
        // The dump itself is saved unchanged.
        assertEquals("I want to die.\nlaundry\ndishes", d.dumps.get(proposed.dumpId)?.rawText)
    }

    @Test
    fun safety_nothingLeft_savesDumpAndCreatesNoTask() = runTest {
        val events = d.processDump("I want to die.").toList()
        assertEquals(DumpProgress.SafetyFlagged, events[0])
        val nothing = assertIs<DumpProgress.NothingToSort>(events[1])
        assertEquals(BrainDumpStatus.PROCESSED, d.dumps.get(nothing.dumpId)?.status)
        assertTrue(d.db.tasks.value.isEmpty())
    }

    @Test
    fun ruleSplit_appliesSafetyThenSplitter() {
        assertEquals(listOf("laundry", "dishes"), d.processDump.ruleSplit("laundry\ndishes"))
        assertEquals(listOf("laundry"), d.processDump.ruleSplit("I want to die.\nlaundry"))
    }

    @Test
    fun saveReviewedTasks_insertsInboxTasksLinkedToDump_inReviewOrder() = runTest {
        val dump = d.dumps.saveDraft("call mom\nlaundry", app.hopcrumb.core.domain.model.InputMethod.TYPED, 0)
        val ids = d.saveReviewedTasks(dump.id, listOf(" Call mom ", "", "Laundry"), SplitMethod.RULES)
        assertEquals(2, ids.size)
        val tasks = d.tasks.observeTasks().first()
        assertEquals(listOf("Call mom", "Laundry"), tasks.map { it.title })
        assertTrue(tasks.all { it.status == TaskStatus.INBOX && it.brainDumpId == dump.id })
        val saved = d.dumps.get(dump.id)!!
        assertEquals(BrainDumpStatus.PROCESSED, saved.status)
        assertEquals(SplitMethod.RULES, saved.splitMethod)
        assertEquals(2, d.stats.current.tasksCreated)
    }

    @Test
    fun saveReviewedTasks_nothingToSave() = runTest {
        assertTrue(d.saveReviewedTasks(null, listOf(" ", ""), SplitMethod.RULES).isEmpty())
        assertTrue(d.db.tasks.value.isEmpty())
    }
}
