package app.hopcrumb.core.domain.usecase

import app.cash.turbine.test
import app.hopcrumb.core.domain.ai.AiEvent
import app.hopcrumb.core.domain.ai.StageKind
import app.hopcrumb.core.domain.model.AiAction
import app.hopcrumb.core.domain.model.AiFailure
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.DetailLevel
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepOutcome
import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.StepStatus.DONE
import app.hopcrumb.core.domain.model.StepStatus.TODO
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.testing.FakeDomain
import app.hopcrumb.core.testing.FakeStepWriter.Companion.completed
import app.hopcrumb.core.testing.FakeStepWriter.Companion.steps
import app.hopcrumb.core.testing.Fixtures
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AiStepUseCasesTest {
    private val d = FakeDomain()
    private val t = TaskId("t1")
    private fun texts() = d.db.stepsOf(t).map { it.text }

    // ── BreakDownTask ──
    @Test
    fun breakdown_savesStepsOneByOne_inboxToReady_recordsTier() = runTest {
        d.db.seed(Fixtures.task(status = TaskStatus.INBOX, title = "Clean the kitchen", notes = "after dinner"))
        d.stepWriter.delayMs = 100 // virtual time: the next step is still being written when step 1 is checked
        d.stepWriter.script(
            AiAction.BREAKDOWN,
            AiEvent.Stage(StageKind.WRITING), *steps("Clear the counter", "Fill the sink"), completed(AiTier.PLATFORM),
        )
        d.breakDownTask(t).test {
            assertIs<BreakdownProgress.Started>(awaitItem())
            assertEquals(BreakdownProgress.Stage(StageKind.WRITING), awaitItem())
            val first = assertIs<BreakdownProgress.StepSaved>(awaitItem())
            assertEquals(0, first.step.position)
            // Step 1 is persisted before the rest arrive, so "Start step 1" can be enabled.
            assertEquals(TaskStatus.READY, d.db.task(t).status)
            assertEquals(listOf("Clear the counter"), texts())
            assertIs<BreakdownProgress.StepSaved>(awaitItem())
            assertEquals(BreakdownProgress.Finished(AiTier.PLATFORM, false, null), awaitItem())
            awaitComplete()
        }
        assertEquals(listOf("Clear the counter", "Fill the sink"), texts())
        val request = d.stepWriter.requests.single()
        assertEquals("Clean the kitchen", request.taskTitle)
        assertEquals("after dinner", request.taskNotes)
        assertEquals(DetailLevel.REGULAR, request.detail)
        assertEquals(1, d.stats.current.breakdownsByTier[AiTier.PLATFORM])
    }

    @Test
    fun breakdown_templateFallback_isFlagged_andCounted() = runTest {
        d.db.seed(Fixtures.task(status = TaskStatus.INBOX))
        d.stepWriter.script(AiAction.BREAKDOWN, *steps("a", "b", source = StepSource.TEMPLATE), completed(AiTier.NONE, true, "Pay a bill"))
        val last = d.breakDownTask(t).toList().last()
        assertEquals(BreakdownProgress.Finished(AiTier.NONE, true, "Pay a bill"), last)
        assertTrue(d.db.stepsOf(t).all { it.source == StepSource.TEMPLATE })
        assertEquals(1, d.stats.current.fallbacksToTemplate)
    }

    @Test
    fun breakdown_tryAgain_replacesTodoSteps_keepsDone_andReturnsSnapshot() = runTest {
        d.db.seed(Fixtures.task(status = TaskStatus.IN_PROGRESS), Fixtures.steps("t1", DONE, TODO, TODO))
        d.stepWriter.script(AiAction.BREAKDOWN, *steps("new A", "new B"), completed())
        val started = d.breakDownTask(t, detail = DetailLevel.TINIER).toList().first() as BreakdownProgress.Started
        assertEquals(3, started.previous.steps.size)
        assertEquals(listOf("Step 0", "new A", "new B"), texts())
        assertEquals(listOf(0, 1, 2), d.db.stepsOf(t).map { it.position })
        assertEquals(DetailLevel.TINIER, d.db.task(t).detailLevel)
        assertEquals(DetailLevel.TINIER, d.stepWriter.requests.single().detail)
        // Undo within 10 s restores the previous list.
        d.undoStepChange(started.previous)
        assertEquals(listOf("Step 0", "Step 1", "Step 2"), texts())
    }

    @Test
    fun breakdown_restarted_removesFailedAttemptsSteps() = runTest {
        d.db.seed(Fixtures.task(status = TaskStatus.INBOX))
        d.stepWriter.script(
            AiAction.BREAKDOWN,
            *steps("bad 1", "bad 2"), AiEvent.Restarted(keepFirst = false), *steps("good 1", "good 2"), completed(AiTier.LOCAL),
        )
        val events = d.breakDownTask(t).toList()
        assertTrue(BreakdownProgress.Restarted(false) in events)
        assertEquals(listOf("good 1", "good 2"), texts())
    }

    @Test
    fun breakdown_restartedAfterStep1Started_keepsIt_andDiscardsNextFirst() = runTest {
        d.db.seed(Fixtures.task(status = TaskStatus.INBOX))
        d.stepWriter.script(
            AiAction.BREAKDOWN,
            *steps("Step one", "bad 2"), AiEvent.Restarted(keepFirst = true), *steps("dup one", "good 2"), completed(),
        )
        val events = d.breakDownTask(t).toList()
        assertTrue(BreakdownProgress.Restarted(true) in events)
        assertEquals(listOf("Step one", "good 2"), texts())
    }

    @Test
    fun breakdown_finishWritingSteps_keepsFirstStep_andDiscardsWritersFirst() = runTest {
        d.db.seed(Fixtures.task(status = TaskStatus.IN_PROGRESS), Fixtures.steps("t1", TODO, TODO))
        d.stepWriter.script(AiAction.BREAKDOWN, *steps("again step 0", "next", "last"), completed())
        d.breakDownTask(t, keepFirstStep = true).toList()
        assertEquals(listOf("Step 0", "next", "last"), texts())
        assertTrue(d.stepWriter.requests.single().keepFirstStep)
    }

    @Test
    fun breakdown_stoppedNotForeground_keepsStepsSoFar() = runTest {
        d.db.seed(Fixtures.task(status = TaskStatus.INBOX))
        d.stepWriter.script(AiAction.BREAKDOWN, *steps("one"), AiEvent.Failed(AiFailure.NOT_FOREGROUND))
        assertEquals(BreakdownProgress.Stopped(AiFailure.NOT_FOREGROUND), d.breakDownTask(t).toList().last())
        assertEquals(listOf("one"), texts())
    }

    @Test
    fun breakdown_cancelByCollector_keepsStepsSoFar() = runTest {
        d.db.seed(Fixtures.task(status = TaskStatus.INBOX))
        d.stepWriter.delayMs = 100
        d.stepWriter.script(AiAction.BREAKDOWN, *steps("one", "two", "three"), completed())
        d.breakDownTask(t).take(2).toList() // Started + first step, then the user cancels
        assertEquals(listOf("one"), texts())
    }

    @Test
    fun breakdown_capsAt30Steps() = runTest {
        d.db.seed(Fixtures.task(status = TaskStatus.INBOX))
        d.stepWriter.script(AiAction.BREAKDOWN, *steps(*Array(35) { "s$it" }), completed())
        d.breakDownTask(t).toList()
        assertEquals(30, d.db.stepsOf(t).size)
    }

    // ── MakeStepSmaller ──
    @Test
    fun makeSmaller_replacesStepWithSmallerOnes_parentLinked_undoable() = runTest {
        d.db.seed(Fixtures.task(), Fixtures.steps("t1", TODO, TODO, TODO))
        d.stepWriter.script(AiAction.MAKE_SMALLER, *steps("tiny a", "tiny b", source = StepSource.AI_LOCAL), completed(AiTier.LOCAL))
        val events = d.makeStepSmaller(t, StepId("t1-s1")).toList()
        assertEquals(MakeSmallerProgress.Proposed("tiny a", 2), events[0])
        val replaced = assertIs<MakeSmallerProgress.Replaced>(events.last())
        assertEquals(listOf("Step 0", "tiny a", "tiny b", "Step 2"), texts())
        assertEquals(listOf(0, 1, 2, 3), d.db.stepsOf(t).map { it.position })
        assertTrue(replaced.newSteps.all { it.parentStepId == StepId("t1-s1") && it.source == StepSource.AI_LOCAL })
        val request = d.stepWriter.requests.single()
        assertEquals("Step 1", request.stepText)
        assertEquals("Step 0", request.prevStepText)
        assertEquals("Step 2", request.nextStepText)
        assertEquals(1, d.stats.current.makeSmallerUses)
        d.undoStepChange(replaced.previous)
        assertEquals(listOf("Step 0", "Step 1", "Step 2"), texts())
    }

    @Test
    fun makeSmaller_failure_changesNothing_andAsksForManualEditor() = runTest {
        d.db.seed(Fixtures.task(), Fixtures.steps("t1", TODO))
        d.stepWriter.script(AiAction.MAKE_SMALLER, AiEvent.Failed(AiFailure.UNAVAILABLE))
        assertEquals(MakeSmallerProgress.Failed(AiFailure.UNAVAILABLE), d.makeStepSmaller(t, StepId("t1-s0")).toList().single())
        assertEquals(listOf("Step 0"), texts())
    }

    @Test
    fun makeSmaller_manualEditor_replacesWithManualRows() = runTest {
        d.db.seed(Fixtures.task(), Fixtures.steps("t1", TODO, TODO))
        val replaced = d.makeStepSmaller.replaceWith(t, StepId("t1-s0"), listOf("Get what I need for this", " ", "Do only 2 minutes of this"))!!
        assertEquals(listOf("Get what I need for this", "Do only 2 minutes of this", "Step 1"), texts())
        assertTrue(replaced.newSteps.all { it.source == StepSource.MANUAL })
        assertNull(d.makeStepSmaller.replaceWith(t, StepId("t1-s1"), listOf("  ")))
    }

    @Test
    fun makeSmaller_onCurrentFocusStep_movesFocusToFirstNewStep() = runTest {
        d.db.seed(Fixtures.task(), Fixtures.steps("t1", TODO, TODO))
        val session = d.startOrResumeFocus(t)!!
        d.makeStepSmaller.replaceWith(t, StepId("t1-s0"), listOf("smaller a", "smaller b"))
        val updated = d.sessions.get(session.id)!!
        val first = d.db.stepsOf(t).first()
        assertEquals(first.id, updated.currentStepId)
        assertEquals(StepOutcome.MADE_SMALLER, updated.stepRuns.first().outcome)
    }

    // ── GetStuckNudge ──
    @Test
    fun stuckNudge_returnsFirstNudge_forCurrentStep() = runTest {
        d.db.seed(Fixtures.task(), Fixtures.steps("t1", DONE, TODO, TODO))
        d.startOrResumeFocus(t)
        d.stepWriter.script(AiAction.STUCK_NUDGE, AiEvent.NudgeReady("Stand up. That's the whole first move."), completed())
        assertEquals("Stand up. That's the whole first move.", d.getStuckNudge(t))
        assertEquals("Step 1", d.stepWriter.requests.last().stepText)
        assertEquals("Step 0", d.stepWriter.requests.last().prevStepText)
        assertEquals(1, d.stats.current.stuckUses)
    }

    @Test
    fun stuckNudge_withoutSession_isNull() = runTest {
        d.db.seed(Fixtures.task(), Fixtures.steps("t1", TODO))
        assertNull(d.getStuckNudge(t))
    }

}
