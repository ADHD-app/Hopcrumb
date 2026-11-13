package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.StepStatus.DONE
import app.hopcrumb.core.domain.model.StepStatus.SKIPPED
import app.hopcrumb.core.domain.model.StepStatus.TODO
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.testing.FakeDomain
import app.hopcrumb.core.testing.Fixtures
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StepEditingTest {
    private val d = FakeDomain()
    private val t = TaskId("t1")
    private fun s(i: Int) = StepId("t1-s$i")

    private fun seed(status: TaskStatus, vararg steps: StepStatus) =
        d.db.seed(Fixtures.task(status = status), Fixtures.steps("t1", *steps))

    private fun texts() = d.db.stepsOf(t).map { it.text }
    private fun positions() = d.db.stepsOf(t).map { it.position }

    // ── WriteOwnSteps ──
    @Test
    fun writeOwnSteps_clearsList_inProgressTaskBackToInbox() = runTest {
        seed(TaskStatus.IN_PROGRESS, DONE, TODO)
        val snapshot = d.writeOwnSteps(t)!!
        assertTrue(d.db.stepsOf(t).isEmpty())
        assertEquals(TaskStatus.INBOX, d.db.task(t).status)
        assertEquals(2, snapshot.steps.size)
        assertEquals(TaskStatus.IN_PROGRESS, snapshot.taskStatus)
    }

    @Test
    fun writeOwnSteps_withTexts_writesManualSteps_cappedAt30() = runTest {
        seed(TaskStatus.INBOX)
        d.writeOwnSteps(t, List(35) { "step $it" } + "  ")
        val steps = d.db.stepsOf(t)
        assertEquals(30, steps.size)
        assertTrue(steps.all { it.source == StepSource.MANUAL && it.status == TODO })
        assertEquals((0 until 30).toList(), positions())
        assertEquals(TaskStatus.READY, d.db.task(t).status)
    }

    // ── EditStep ──
    @Test
    fun editStep_trimsCaps_andMarksEdited() = runTest {
        seed(TaskStatus.READY, TODO)
        assertTrue(d.editStep(t, s(0), "  Open the laptop " + "x".repeat(200)))
        val step = d.db.stepsOf(t).single()
        assertEquals(140, step.text.length)
        assertTrue(step.editedByUser)
    }

    @Test
    fun editStep_blankIsRejected() = runTest {
        seed(TaskStatus.READY, TODO)
        assertFalse(d.editStep(t, s(0), "   "))
        assertEquals("Step 0", d.db.stepsOf(t).single().text)
    }

    // ── AddStep ──
    @Test
    fun addStep_atEnd_movesInboxToReady() = runTest {
        seed(TaskStatus.INBOX)
        val added = assertIs<AddStepResult.Added>(d.addStep(t, "Open the form", estimateMin = 500))
        assertEquals(0, added.step.position)
        assertEquals(180, added.step.estimateMin)
        assertEquals(StepSource.MANUAL, added.step.source)
        assertEquals(TaskStatus.READY, d.db.task(t).status)
    }

    @Test
    fun addStep_belowAnchor_keepsPositionsDense() = runTest {
        seed(TaskStatus.READY, TODO, TODO, TODO)
        d.addStep(t, "new", afterStepId = s(0))
        assertEquals(listOf("Step 0", "new", "Step 1", "Step 2"), texts())
        assertEquals(listOf(0, 1, 2, 3), positions())
    }

    @Test
    fun addStep_limit30() = runTest {
        d.db.seed(Fixtures.task(), (0 until 30).map { Fixtures.step(position = it) })
        assertEquals(AddStepResult.LimitReached, d.addStep(t, "one more"))
        assertEquals(AddStepResult.Invalid, d.addStep(TaskId("missing"), "x"))
    }

    // ── DeleteStep + Undo ──
    @Test
    fun deleteStep_rewritesPositions_andUndoRestores() = runTest {
        seed(TaskStatus.READY, TODO, TODO, TODO)
        val snapshot = d.deleteStep(t, s(1))!!
        assertEquals(listOf("Step 0", "Step 2"), texts())
        assertEquals(listOf(0, 1), positions())
        assertTrue(d.undoStepChange(snapshot))
        assertEquals(listOf("Step 0", "Step 1", "Step 2"), texts())
    }

    @Test
    fun deleteLastStep_movesReadyToInbox_undoRestoresStatus() = runTest {
        seed(TaskStatus.IN_PROGRESS, DONE)
        val snapshot = d.deleteStep(t, s(0))!!
        assertEquals(TaskStatus.INBOX, d.db.task(t).status)
        d.undoStepChange(snapshot)
        assertEquals(TaskStatus.IN_PROGRESS, d.db.task(t).status)
        assertEquals(DONE, d.db.stepsOf(t).single().status)
    }

    @Test
    fun undo_isIgnoredForArchivedTask() = runTest {
        seed(TaskStatus.READY, TODO, TODO)
        val snapshot = d.deleteStep(t, s(0))!!
        d.letGoTask(t)
        assertFalse(d.undoStepChange(snapshot))
    }

    // ── ReorderStep ──
    @Test
    fun reorder_dragAndMoveUpDown() = runTest {
        seed(TaskStatus.READY, TODO, TODO, TODO)
        assertTrue(d.reorderStep(t, s(2), 0))
        assertEquals(listOf("Step 2", "Step 0", "Step 1"), texts())
        assertTrue(d.reorderStep.moveDown(t, s(2)))
        assertEquals(listOf("Step 0", "Step 2", "Step 1"), texts())
        assertTrue(d.reorderStep.moveUp(t, s(1)))
        assertEquals(listOf("Step 0", "Step 1", "Step 2"), texts())
        assertFalse(d.reorderStep.moveUp(t, s(0)))
        assertEquals(listOf(0, 1, 2), positions())
    }

    // ── MergeWithNext ──
    @Test
    fun merge_joinsWithAnd_andAddsMinutes() = runTest {
        d.db.seed(
            Fixtures.task(),
            listOf(Fixtures.step(position = 0, text = "Open the form", estimateMin = 1), Fixtures.step(position = 1, text = "read it", estimateMin = 3), Fixtures.step(position = 2)),
        )
        assertNotNull(d.mergeWithNext(t, s(0)))
        val steps = d.db.stepsOf(t)
        assertEquals("Open the form and read it", steps[0].text)
        assertEquals(4, steps[0].estimateMin)
        assertTrue(steps[0].editedByUser)
        assertEquals(listOf(0, 1), positions())
    }

    @Test
    fun merge_unknownEstimates_andLastStepHasNoNext() = runTest {
        d.db.seed(
            Fixtures.task(),
            listOf(Fixtures.step(position = 0, estimateMin = null), Fixtures.step(position = 1, estimateMin = 5, status = DONE)),
        )
        assertNull(d.mergeWithNext(t, s(1)))
        d.mergeWithNext(t, s(0))
        val merged = d.db.stepsOf(t).single()
        assertEquals(5, merged.estimateMin)
        assertEquals(TODO, merged.status)
    }

    // ── SplitStepAtCursor ──
    @Test
    fun splitAtCursor_textAfterCursorBecomesNextStep() = runTest {
        d.db.seed(Fixtures.task(), listOf(Fixtures.step(position = 0, text = "Open the form fill the name", estimateMin = 5), Fixtures.step(position = 1)))
        val added = assertIs<AddStepResult.Added>(d.splitStepAtCursor(t, s(0), cursor = 13))
        assertEquals("fill the name", added.step.text)
        assertEquals(listOf("Open the form", "fill the name", "Step 1"), texts())
        assertEquals(5, d.db.stepsOf(t)[0].estimateMin)
        assertNull(d.db.stepsOf(t)[1].estimateMin)
        assertEquals(listOf(0, 1, 2), positions())
    }

    @Test
    fun splitAtCursor_atEnd_changesNothing() = runTest {
        seed(TaskStatus.READY, TODO)
        assertEquals(AddStepResult.Invalid, d.splitStepAtCursor(t, s(0), cursor = 99))
        assertEquals(listOf("Step 0"), texts())
    }

    // ── SetEstimate ──
    @Test
    fun setEstimate_clampsAndClears() = runTest {
        seed(TaskStatus.READY, TODO)
        d.setEstimate(t, s(0), 0)
        assertEquals(1, d.db.stepsOf(t).single().estimateMin)
        d.setEstimate(t, s(0), 25)
        assertEquals(25, d.db.stepsOf(t).single().estimateMin)
        d.setEstimate(t, s(0), null)
        assertNull(d.db.stepsOf(t).single().estimateMin)
    }

    // ── ToggleStepDone ──
    @Test
    fun toggle_firstStepDone_movesReadyToInProgress() = runTest {
        d.clock.now = 1_000
        seed(TaskStatus.READY, TODO, TODO)
        assertEquals(TaskStatus.IN_PROGRESS, d.toggleStepDone(t, s(0)))
        assertEquals(DONE, d.db.stepsOf(t)[0].status)
        assertEquals(1_000L, d.db.stepsOf(t)[0].completedAt)
        assertEquals(1_000L, d.db.task(t).lastTouchedAt)
        assertEquals(1, d.stats.current.stepsCompleted)
    }

    @Test
    fun toggle_skippedToDone_completesTask_cancelsReminder_endsSession() = runTest {
        seed(TaskStatus.IN_PROGRESS, DONE, SKIPPED)
        d.db.reminders.value = mapOf(Fixtures.reminder().id to Fixtures.reminder())
        d.sessions.upsert(Fixtures.session(currentStepId = "t1-s1"))
        assertEquals(TaskStatus.DONE, d.toggleStepDone(t, s(1)))
        assertNotNull(d.db.task(t).completedAt)
        assertEquals(app.hopcrumb.core.domain.model.ReminderStatus.CANCELLED, d.db.reminders.value.values.single().status)
        assertTrue(d.sessions.activeSessions().isEmpty())
        assertEquals(1, d.stats.current.tasksCompleted)
    }

    @Test
    fun toggle_untickOnDoneTask_reopensAsInProgress() = runTest {
        seed(TaskStatus.DONE, DONE, DONE)
        assertEquals(TaskStatus.IN_PROGRESS, d.toggleStepDone(t, s(1)))
        assertEquals(TODO, d.db.stepsOf(t)[1].status)
        assertNull(d.db.task(t).completedAt)
    }

    @Test
    fun toggle_untickOnlyDoneStep_movesBackToReady() = runTest {
        seed(TaskStatus.IN_PROGRESS, DONE, TODO)
        assertEquals(TaskStatus.READY, d.toggleStepDone(t, s(0)))
    }
}
