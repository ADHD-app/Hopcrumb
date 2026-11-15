package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.model.FocusSessionState
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.testing.FakeDomain
import app.hopcrumb.core.testing.Fixtures
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The next-step widget and quick capture (docs/plans/WIDGETS.md, AC-V2-4-1..3). */
class QuickCaptureTest {
    private val d = FakeDomain()
    private val t = TaskId("t1")

    private fun seed(vararg statuses: StepStatus, status: TaskStatus = TaskStatus.IN_PROGRESS) = d.db.seed(
        Fixtures.task(status = status, touchedAt = d.clock.nowMs()),
        statuses.mapIndexed { i, s -> Fixtures.step(position = i, status = s, text = "Step $i") },
    )

    @Test
    fun theWidget_showsHomesNowTask_andItsNextStep() = runTest {
        seed(StepStatus.DONE, StepStatus.TODO, StepStatus.TODO, StepStatus.TODO, StepStatus.TODO, StepStatus.TODO)
        val s = assertIs<NextStepWidgetState.Step>(d.observeNextStep().first())
        assertEquals("Step 1", s.stepText)
        assertEquals(2, s.stepNumber)
        assertEquals(6, s.stepCount)
        assertTrue(s.canComplete)
        assertEquals(listOf("Step 2", "Step 3", "Step 4"), s.upcoming)
    }

    @Test
    fun withNothingOpen_theWidgetIsEmpty() = runTest {
        assertEquals(NextStepWidgetState.Empty, d.observeNextStep().first())
        seed(StepStatus.DONE, status = TaskStatus.DONE)
        assertEquals(NextStepWidgetState.Empty, d.observeNextStep().first())
    }

    @Test
    fun aReadyTask_isShownWhenNothingIsInProgress() = runTest {
        seed(StepStatus.TODO, StepStatus.TODO, status = TaskStatus.READY)
        val s = assertIs<NextStepWidgetState.Step>(d.observeNextStep().first())
        assertEquals("Step 0", s.stepText)
    }

    @Test
    fun onlySkippedLeft_offersStartButNotDone() = runTest {
        seed(StepStatus.DONE, StepStatus.SKIPPED)
        val s = assertIs<NextStepWidgetState.Step>(d.observeNextStep().first())
        assertFalse(s.canComplete)
    }

    @Test
    fun widgetDone_completesExactlyOneStep_evenOnADoubleTap() = runTest {
        seed(StepStatus.TODO, StepStatus.TODO, StepStatus.TODO)
        val step = StepId("t1-s0")
        val results = List(2) { async { d.widgetDone(t, step) } }.awaitAll()
        assertEquals(listOf(true, false), results.sortedDescending())
        assertEquals(listOf(StepStatus.DONE, StepStatus.TODO, StepStatus.TODO), d.db.stepsOf(t).sortedBy { it.position }.map { it.status })
    }

    @Test
    fun aStaleWidget_changesNothing() = runTest {
        seed(StepStatus.DONE, StepStatus.TODO)
        assertFalse(d.widgetDone(t, StepId("t1-s0")))
        assertEquals(StepStatus.TODO, d.db.stepsOf(t).first { it.position == 1 }.status)
    }

    @Test
    fun widgetDone_onTheLastStep_finishesTheTask() = runTest {
        seed(StepStatus.DONE, StepStatus.TODO)
        assertTrue(d.widgetDone(t, StepId("t1-s1")))
        assertEquals(TaskStatus.DONE, d.db.task(t).status)
    }

    @Test
    fun widgetDone_duringRunningFocus_advancesTheSession() = runTest {
        seed(StepStatus.TODO, StepStatus.TODO)
        d.startOrResumeFocus(t)
        assertTrue(d.widgetDone(t, StepId("t1-s0")))
        val session = d.sessions.getActive(t)!!
        assertEquals(FocusSessionState.RUNNING, session.state)
        assertEquals(StepId("t1-s1"), session.currentStepId)
    }

    @Test
    fun sharedText_isAddedToTheDraft_neverProcessed() = runTest {
        d.addToDumpDraft("  buy stamps  ")
        assertEquals("buy stamps", d.dumps.getDraft()!!.rawText)
        d.addToDumpDraft("call the dentist")
        assertEquals("buy stamps\ncall the dentist", d.dumps.getDraft()!!.rawText)
        d.addToDumpDraft("   ")
        assertEquals("buy stamps\ncall the dentist", d.dumps.getDraft()!!.rawText)
        assertTrue(d.db.tasks.value.isEmpty(), "nothing was turned into tasks")
    }
}
