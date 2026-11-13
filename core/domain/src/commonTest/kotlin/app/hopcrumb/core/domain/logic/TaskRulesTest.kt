package app.hopcrumb.core.domain.logic

import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.StepStatus.DONE
import app.hopcrumb.core.domain.model.StepStatus.SKIPPED
import app.hopcrumb.core.domain.model.StepStatus.TODO
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.testing.Fixtures
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TaskRulesTest {
    private fun steps(vararg s: app.hopcrumb.core.domain.model.StepStatus) = Fixtures.steps("t1", *s)

    @Test
    fun inboxToReady_whenStepsAdded() {
        assertEquals(TaskStatus.READY, TaskRules.afterStepsEdited(TaskStatus.INBOX, steps(TODO)))
        assertEquals(TaskStatus.INBOX, TaskRules.afterStepsEdited(TaskStatus.INBOX, emptyList()))
    }

    @Test
    fun readyOrInProgressToInbox_whenAllStepsDeleted() {
        assertEquals(TaskStatus.INBOX, TaskRules.afterStepsEdited(TaskStatus.READY, emptyList()))
        assertEquals(TaskStatus.INBOX, TaskRules.afterStepsEdited(TaskStatus.IN_PROGRESS, emptyList()))
        assertEquals(TaskStatus.DONE, TaskRules.afterStepsEdited(TaskStatus.DONE, emptyList()))
        assertEquals(TaskStatus.ARCHIVED, TaskRules.afterStepsEdited(TaskStatus.ARCHIVED, emptyList()))
    }

    @Test
    fun stepDone_movesToInProgress_allDoneMovesToDone() {
        assertEquals(TaskStatus.IN_PROGRESS, TaskRules.afterStepToggled(TaskStatus.READY, steps(DONE, TODO)))
        assertEquals(TaskStatus.IN_PROGRESS, TaskRules.afterStepToggled(TaskStatus.INBOX, steps(DONE, TODO)))
        assertEquals(TaskStatus.DONE, TaskRules.afterStepToggled(TaskStatus.IN_PROGRESS, steps(DONE, DONE)))
    }

    @Test
    fun skippedStepsBlockAutomaticDone() {
        assertEquals(TaskStatus.IN_PROGRESS, TaskRules.afterStepToggled(TaskStatus.IN_PROGRESS, steps(DONE, SKIPPED)))
    }

    @Test
    fun untick_reopensDoneTask() {
        assertEquals(TaskStatus.IN_PROGRESS, TaskRules.afterStepToggled(TaskStatus.DONE, steps(DONE, TODO)))
        assertEquals(TaskStatus.READY, TaskRules.afterStepToggled(TaskStatus.DONE, steps(TODO, TODO)))
        assertEquals(TaskStatus.READY, TaskRules.afterStepToggled(TaskStatus.IN_PROGRESS, steps(TODO, TODO)))
    }

    @Test
    fun archivedIsNeverChangedByStepToggles() {
        assertEquals(TaskStatus.ARCHIVED, TaskRules.afterStepToggled(TaskStatus.ARCHIVED, steps(DONE, DONE)))
    }

    @Test
    fun sessionStart_movesInboxAndReadyToInProgress() {
        assertEquals(TaskStatus.IN_PROGRESS, TaskRules.afterSessionStarted(TaskStatus.READY))
        assertEquals(TaskStatus.IN_PROGRESS, TaskRules.afterSessionStarted(TaskStatus.INBOX))
        assertEquals(TaskStatus.DONE, TaskRules.afterSessionStarted(TaskStatus.DONE))
    }

    @Test
    fun reopen_inProgressIfAnyNotDone_elseReady_noStepsInbox() {
        assertEquals(TaskStatus.IN_PROGRESS, TaskRules.reopenedStatus(steps(DONE, SKIPPED)))
        assertEquals(TaskStatus.READY, TaskRules.reopenedStatus(steps(DONE, DONE)))
        assertEquals(TaskStatus.INBOX, TaskRules.reopenedStatus(emptyList()))
    }

    @Test
    fun resting_isDerived_openAndUntouchedMoreThan7Days() {
        val week = TaskRules.RESTING_AFTER_MS
        val task = Fixtures.task(status = TaskStatus.READY, touchedAt = 0)
        assertFalse(TaskRules.isResting(task, week))
        assertTrue(TaskRules.isResting(task, week + 1))
        assertFalse(TaskRules.isResting(task.copy(status = TaskStatus.DONE), week * 3))
        assertFalse(TaskRules.isResting(task.copy(status = TaskStatus.ARCHIVED), week * 3))
    }

    @Test
    fun withStatus_setsAndClearsCompletedAt() {
        with(TaskRules) {
            val task = Fixtures.task(status = TaskStatus.IN_PROGRESS)
            val done = task.withStatus(TaskStatus.DONE, 50)
            assertEquals(50L, done.completedAt)
            assertEquals(50L, done.lastTouchedAt)
            assertNull(done.withStatus(TaskStatus.IN_PROGRESS, 60).completedAt)
        }
    }

    @Test
    fun cleanTitle_trimsCollapsesAndCaps() {
        assertEquals("call mom", TaskRules.cleanTitle("  call \n mom "))
        assertEquals(120, TaskRules.cleanTitle("x".repeat(300)).length)
    }

    @Test
    fun skipToEnd_marksSkipped_andKeepsPositionsDense() {
        val list = steps(TODO, TODO, TODO)
        val result = StepRules.skipToEnd(list, list[0])
        assertEquals(listOf("t1-s1", "t1-s2", "t1-s0"), result.map { it.id.value })
        assertEquals(listOf(0, 1, 2), result.map { it.position })
        assertEquals(SKIPPED, result.last().status)
    }

    @Test
    fun move_clampsAndRewritesPositions() {
        val list = steps(TODO, TODO, TODO)
        val moved = StepRules.move(list, list[2], 0)
        assertEquals(listOf("t1-s2", "t1-s0", "t1-s1"), moved.map { it.id.value })
        assertEquals(listOf(0, 1, 2), moved.map { it.position })
        assertEquals(listOf("t1-s1", "t1-s2", "t1-s0"), StepRules.move(list, list[0], 99).map { it.id.value })
    }

    @Test
    fun firstNotDone_prefersTodoThenSkipped() {
        assertEquals("t1-s1", StepRules.firstNotDone(steps(DONE, TODO, SKIPPED))?.id?.value)
        assertEquals("t1-s0", StepRules.firstNotDone(steps(SKIPPED, DONE))?.id?.value)
        assertNull(StepRules.firstNotDone(steps(DONE, DONE)))
    }

    @Test
    fun cleanText_andEstimateClamp() {
        assertNull(StepRules.cleanText("   "))
        assertEquals(140, StepRules.cleanText("y".repeat(200))!!.length)
        assertEquals(1, StepRules.clampEstimate(0))
        assertEquals(180, StepRules.clampEstimate(999))
        assertNull(StepRules.clampEstimate(null))
    }

    @Test
    fun remainingMinutes_countsOpenSteps_andUnknownEstimates() {
        val list = listOf(
            Fixtures.step(position = 0, status = DONE, estimateMin = 10),
            Fixtures.step(position = 1, estimateMin = 5),
            Fixtures.step(position = 2, estimateMin = null),
        )
        assertEquals(RemainingTime(5, hasUnknown = true), StepRules.remainingMinutes(list))
        assertEquals(RemainingTime(15, hasUnknown = true), StepRules.totalMinutes(list))
    }

    @Test
    fun sourceLabel_isManualOnceEveryStepIsTheUsers() {
        val ai = Fixtures.step(position = 0, source = StepSource.AI_LOCAL)
        val mine = Fixtures.step(position = 1, source = StepSource.MANUAL)
        assertEquals(StepSource.AI_LOCAL, StepRules.sourceLabel(listOf(ai, mine)))
        assertEquals(StepSource.MANUAL, StepRules.sourceLabel(listOf(ai.copy(editedByUser = true), mine)))
        assertNull(StepRules.sourceLabel(emptyList()))
    }
}
