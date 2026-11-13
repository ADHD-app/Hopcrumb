package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.FocusTimerEngine
import app.hopcrumb.core.domain.model.FocusEndReason
import app.hopcrumb.core.domain.model.FocusSessionState
import app.hopcrumb.core.domain.model.ReminderStatus
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepOutcome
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

class FocusUseCasesTest {
    private val d = FakeDomain()
    private val t = TaskId("t1")
    private fun s(i: Int) = StepId("t1-s$i")

    private fun seed(status: TaskStatus = TaskStatus.READY, vararg steps: app.hopcrumb.core.domain.model.StepStatus) =
        d.db.seed(Fixtures.task(status = status), Fixtures.steps("t1", *steps))

    // ── StartOrResumeFocus ──
    @Test
    fun start_opensOnFirstStepNotDone_withTimerFromEstimate_movesTaskToInProgress() = runTest {
        d.db.seed(
            Fixtures.task(status = TaskStatus.READY),
            listOf(Fixtures.step(position = 0, status = DONE), Fixtures.step(position = 1, estimateMin = 10), Fixtures.step(position = 2)),
        )
        val session = d.startOrResumeFocus(t)!!
        assertEquals(s(1), session.currentStepId)
        assertEquals(FocusSessionState.RUNNING, session.state)
        assertEquals(600, session.timer!!.plannedSec)
        assertTrue(session.timer?.running == true)
        assertEquals(TaskStatus.IN_PROGRESS, d.db.task(t).status)
        assertEquals(1, d.stats.current.focusSessions)
    }

    @Test
    fun start_withAutoStartOff_waitsWithPausedTimer() = runTest {
        seed(TaskStatus.READY, TODO)
        d.settings.update { it.copy(autoStartTimer = false) }
        assertFalse(d.startOrResumeFocus(t)!!.timer!!.running)
    }

    @Test
    fun start_isRefusedWithoutSteps_orForDoneTask() = runTest {
        seed(TaskStatus.INBOX)
        assertNull(d.startOrResumeFocus(t))
        seed(TaskStatus.DONE, DONE)
        assertNull(d.startOrResumeFocus(t))
    }

    @Test
    fun atMostOneActiveSessionPerTask_resumeReusesIt() = runTest {
        seed(TaskStatus.READY, TODO, TODO)
        val first = d.startOrResumeFocus(t)!!
        val again = d.startOrResumeFocus(t)!!
        assertEquals(first.id, again.id)
        assertEquals(1, d.sessions.activeSessions().size)
        assertEquals(1, d.stats.current.focusSessions)
    }

    @Test
    fun startingAnotherTask_endsTheOtherSession() = runTest {
        seed(TaskStatus.READY, TODO)
        d.db.seed(Fixtures.task(id = "t2"), Fixtures.steps("t2", TODO))
        val first = d.startOrResumeFocus(t)!!
        d.startOrResumeFocus(TaskId("t2"))
        assertEquals(FocusSessionState.ENDED, d.sessions.get(first.id)!!.state)
        assertEquals(FocusEndReason.USER_ENDED, d.sessions.get(first.id)!!.endReason)
        assertEquals(1, d.sessions.activeSessions().size)
    }

    @Test
    fun pauseThenResume_keepsRemainingTime_restoredFromTimestamps() = runTest {
        seed(TaskStatus.READY, TODO)
        d.startOrResumeFocus(t) // estimate 2 min → 120 s timer
        d.clock.advanceSeconds(50)
        val paused = d.pauseFocus(t)!!
        assertEquals(FocusSessionState.PAUSED, paused.session.state)
        assertEquals(70, FocusTimerEngine.remainingSec(paused.session.timer!!, d.clock.now))
        d.clock.advanceMinutes(90)                    // process death / reboot in between
        val resumed = d.startOrResumeFocus(t)!!
        assertEquals(paused.session.id, resumed.id)
        assertEquals(FocusSessionState.RUNNING, resumed.state)
        assertEquals(70, FocusTimerEngine.remainingSec(resumed.timer!!, d.clock.now))
        assertEquals(StepOutcome.LEFT, resumed.stepRuns.first().outcome)
        assertEquals(2, resumed.stepRuns.size)
    }

    @Test
    fun runningSessionRestoredAfterProcessDeath_hasCorrectRemaining() = runTest {
        seed(TaskStatus.READY, TODO)
        d.startOrResumeFocus(t)
        d.clock.advanceSeconds(30)
        val restored = d.startOrResumeFocus(t)!!
        assertEquals(90, FocusTimerEngine.remainingSec(restored.timer!!, d.clock.now))
        assertEquals(1, restored.stepRuns.size)
    }

    @Test
    fun doThisOne_switchesToTheChosenSkippedStep() = runTest {
        seed(TaskStatus.IN_PROGRESS, DONE, SKIPPED, SKIPPED)
        d.startOrResumeFocus(t)
        val session = d.startOrResumeFocus(t, stepId = s(2))!!
        assertEquals(s(2), session.currentStepId)
    }

    // ── CompleteCurrentStep ──
    @Test
    fun done_advancesToNextStep_andRecordsRun() = runTest {
        seed(TaskStatus.READY, TODO, TODO, TODO)
        d.startOrResumeFocus(t)
        d.clock.advanceSeconds(45)
        val next = assertIs<FocusAdvance.NextStep>(d.completeCurrentStep(t))
        assertEquals(s(1), next.step.id)
        assertEquals(1, next.index)
        assertEquals(3, next.count)
        assertEquals(DONE, d.db.stepsOf(t)[0].status)
        val run = next.session.stepRuns.first()
        assertEquals(StepOutcome.DONE, run.outcome)
        assertEquals(45, run.activeSec)
        assertEquals(d.clock.now, next.session.timer!!.lastStartedAt)
        assertEquals(1, d.stats.current.stepsCompleted)
    }

    @Test
    fun doneOnLastStep_completesTask_endsSession_cancelsReminder() = runTest {
        seed(TaskStatus.READY, TODO, TODO)
        d.db.reminders.value = mapOf(Fixtures.reminder().id to Fixtures.reminder())
        d.startOrResumeFocus(t)
        d.clock.advanceSeconds(60)
        d.completeCurrentStep(t)
        d.clock.advanceSeconds(90)
        val completed = assertIs<FocusAdvance.TaskCompleted>(d.completeCurrentStep(t))
        assertEquals(2, completed.summary.stepsDone)
        assertEquals(150, completed.summary.focusedSec)
        assertEquals(TaskStatus.DONE, d.db.task(t).status)
        assertTrue(d.sessions.activeSessions().isEmpty())
        val ended = d.db.sessions.value.values.single()
        assertEquals(FocusEndReason.TASK_COMPLETED, ended.endReason)
        assertEquals(ReminderStatus.CANCELLED, d.db.reminders.value.values.single().status)
        assertEquals(1, d.stats.current.tasksCompleted)
    }

    @Test
    fun doneWithOnlySkippedLeft_showsSkippedList() = runTest {
        seed(TaskStatus.IN_PROGRESS, SKIPPED, TODO)
        d.startOrResumeFocus(t) // opens on the TODO step (s1)
        val left = assertIs<FocusAdvance.OnlySkippedLeft>(d.completeCurrentStep(t))
        assertEquals(listOf(s(0)), left.skipped.map { it.id })
        assertNull(left.session.currentStepId)
        assertEquals(TaskStatus.IN_PROGRESS, d.db.task(t).status)
    }

    @Test
    fun noSession_isReported() = runTest {
        seed(TaskStatus.READY, TODO)
        assertEquals(FocusAdvance.NoSession, d.completeCurrentStep(t))
        assertEquals(FocusAdvance.NoSession, d.skipCurrentStep(t))
        assertNull(d.pauseFocus(t))
    }

    // ── SkipCurrentStep ──
    @Test
    fun skip_marksSkipped_movesToEnd_andAdvances() = runTest {
        seed(TaskStatus.READY, TODO, TODO, TODO)
        d.startOrResumeFocus(t)
        val next = assertIs<FocusAdvance.NextStep>(d.skipCurrentStep(t))
        assertEquals(s(1), next.step.id)
        val steps = d.db.stepsOf(t)
        assertEquals(listOf(s(1), s(2), s(0)), steps.map { it.id })
        assertEquals(listOf(0, 1, 2), steps.map { it.position })
        assertEquals(SKIPPED, steps.last().status)
        assertEquals(StepOutcome.SKIPPED, next.session.stepRuns.first().outcome)
    }

    @Test
    fun skipLastTodo_leavesOnlySkipped_finishWithoutThemCompletesTask() = runTest {
        seed(TaskStatus.IN_PROGRESS, DONE, TODO)
        d.startOrResumeFocus(t)
        assertIs<FocusAdvance.OnlySkippedLeft>(d.skipCurrentStep(t))
        val summary = d.completeTask(t)!!
        assertEquals(1, summary.stepsDone)
        assertEquals(TaskStatus.DONE, d.db.task(t).status)
        assertEquals(SKIPPED, d.db.stepsOf(t).last().status)
    }

    // ── PauseFocus ──
    @Test
    fun pause_reportsStepsDoneInSession() = runTest {
        seed(TaskStatus.READY, TODO, TODO, TODO)
        d.startOrResumeFocus(t)
        d.completeCurrentStep(t)
        d.completeCurrentStep(t)
        assertEquals(2, d.pauseFocus(t)!!.stepsDoneInSession)
        assertEquals(1, d.sessions.activeSessions().size)
    }

    // ── AdjustTimer ──
    @Test
    fun adjustTimer_plusTwoPlusFive_twoMinutesOnly_togglePause() = runTest {
        seed(TaskStatus.READY, TODO)
        d.startOrResumeFocus(t) // 120 s
        d.clock.advanceSeconds(20)
        var timer = d.adjustTimer(t, TimerAdjustment.AddMinutes(2))!!.timer!!
        assertEquals(220, FocusTimerEngine.remainingSec(timer, d.clock.now))
        timer = d.adjustTimer(t, TimerAdjustment.AddMinutes(5))!!.timer!!
        assertEquals(520, FocusTimerEngine.remainingSec(timer, d.clock.now))
        timer = d.adjustTimer(t, TimerAdjustment.TwoMinutesOnly)!!.timer!!
        assertEquals(120, FocusTimerEngine.remainingSec(timer, d.clock.now))
        timer = d.adjustTimer(t, TimerAdjustment.TogglePause)!!.timer!!
        assertFalse(timer.running)
        d.clock.advanceSeconds(100)
        assertEquals(120, FocusTimerEngine.remainingSec(timer, d.clock.now))
        timer = d.adjustTimer(t, TimerAdjustment.Resume)!!.timer!!
        assertNotNull(FocusTimerEngine.endAt(timer))
        assertEquals(d.clock.now + 120_000, FocusTimerEngine.endAt(timer))
    }

    @Test
    fun adjustTimer_withoutSession_isNull() = runTest {
        assertNull(d.adjustTimer(t, TimerAdjustment.Pause))
    }
}
