package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.FocusSurfaceMapper
import app.hopcrumb.core.domain.model.FocusSessionState
import app.hopcrumb.core.domain.model.Settings
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepStatus.DONE
import app.hopcrumb.core.domain.model.StepStatus.TODO
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.testing.FakeDomain
import app.hopcrumb.core.testing.FakeFocusTimerSurface
import app.hopcrumb.core.testing.Fixtures
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FocusSurfaceMapperTest {
    private val d = FakeDomain()
    private val t = TaskId("t1")

    private suspend fun map(settings: Settings = Settings()) = FocusSurfaceMapper.from(
        d.tasks.getTask(t), d.tasks.getSteps(t), d.sessions.getActive(t), settings, d.clock.nowMs(),
    )

    @Test
    fun running_carriesStepTrackAndCountdown() = runTest {
        d.db.seed(Fixtures.task(title = "Clean my room"), Fixtures.steps("t1", DONE, TODO, TODO))
        d.startOrResumeFocus(t)
        d.clock.advanceSeconds(30)

        val s = assertNotNull(map())
        assertEquals("Step 1", s.stepText)
        assertEquals("Clean my room", s.taskTitle)
        assertEquals("t1-s1", s.stepId)
        assertEquals(1, s.stepIndex)
        assertEquals(3, s.stepCount)
        assertEquals(1, s.stepsDone)
        assertFalse(s.paused)
        assertEquals(120, s.plannedSec)
        assertEquals(90, s.remainingSec)
        assertEquals(s.endAtMs!! - 120_000, s.startedAtMs)
        assertTrue(s.showStepText)
    }

    @Test
    fun pausedTimer_isAPausedSurface_butAPausedSessionIsNothing() = runTest {
        d.db.seed(Fixtures.task(), Fixtures.steps("t1", TODO, TODO))
        d.startOrResumeFocus(t)
        d.adjustTimer(t, TimerAdjustment.Pause)
        val paused = assertNotNull(map())
        assertTrue(paused.paused)
        assertNull(paused.endAtMs)
        assertNull(paused.startedAtMs)
        assertEquals(120, paused.remainingSec)

        d.pauseFocus(t) // "End for now"
        assertNull(map())
    }

    @Test
    fun overtime_keepsANegativeRemaining() = runTest {
        d.db.seed(Fixtures.task(), Fixtures.steps("t1", TODO))
        d.startOrResumeFocus(t)
        d.clock.advanceSeconds(150)
        assertEquals(-30, map()!!.remainingSec)
    }

    @Test
    fun settingOff_isCarriedSoPlatformsHideTheText() = runTest {
        d.db.seed(Fixtures.task(), Fixtures.steps("t1", TODO))
        d.startOrResumeFocus(t)
        assertFalse(map(Settings(lockScreenShowsStep = false))!!.showStepText)
    }

    @Test
    fun noSession_orNoTask_mapsToNull() = runTest {
        assertNull(map())
        d.db.seed(Fixtures.task(), Fixtures.steps("t1", TODO))
        assertNull(map())
    }
}

class FocusRemoteControlTest {
    private val d = FakeDomain()
    private val t = TaskId("t1")
    private fun s(i: Int) = StepId("t1-s$i")

    private suspend fun started(vararg statuses: app.hopcrumb.core.domain.model.StepStatus) {
        d.db.seed(Fixtures.task(), Fixtures.steps("t1", *statuses))
        d.startOrResumeFocus(t)
    }

    private val lastUpdate get() = (d.timerSurface.events.last() as FakeFocusTimerSurface.Event.Update).state

    @Test
    fun done_advancesAndRestartsTheTimer_thenRedrawsTheSurface() = runTest {
        started(TODO, TODO, TODO)
        d.clock.advanceSeconds(40)

        assertEquals(FocusRemoteResult.Applied, d.focusRemoteControl(t, s(0), FocusRemoteAction.DONE))

        val session = d.sessions.getActive(t)!!
        assertEquals(s(1), session.currentStepId)
        assertTrue(session.timer!!.running)
        assertEquals("t1-s1", lastUpdate.stepId)
        assertEquals(1, lastUpdate.stepsDone)
        assertEquals(120, lastUpdate.remainingSec)
    }

    @Test
    fun doneOnTheLastStep_completesTheTask_andClearsTheSurface() = runTest {
        started(DONE, TODO)
        assertEquals(FocusRemoteResult.TaskCompleted, d.focusRemoteControl(t, s(1), FocusRemoteAction.DONE))
        assertEquals(TaskStatus.DONE, d.db.task(t).status)
        assertNull(d.sessions.getActive(t))
        assertEquals(FakeFocusTimerSurface.Event.Clear, d.timerSurface.events.last())
    }

    @Test
    fun plusFive_movesTheEndByFiveMinutes() = runTest {
        started(TODO)
        val before = d.sessions.getActive(t)!!.timer!!
        d.focusRemoteControl(t, s(0), FocusRemoteAction.PLUS_FIVE)
        val after = d.sessions.getActive(t)!!.timer!!
        assertEquals(before.plannedSec + 300, after.plannedSec)
        assertEquals(lastUpdate.endAtMs, d.clock.nowMs() + (before.plannedSec + 300) * 1000L)
    }

    @Test
    fun pauseThenResume_keepsTheRemainingTime_andTheSessionRunning() = runTest {
        started(TODO)
        d.clock.advanceSeconds(20)
        d.focusRemoteControl(t, s(0), FocusRemoteAction.PAUSE)
        assertTrue(lastUpdate.paused)
        assertEquals(100, lastUpdate.remainingSec)
        assertEquals(FocusSessionState.RUNNING, d.sessions.getActive(t)!!.state)

        d.clock.advanceMinutes(10) // time on the lock screen while paused does not count
        d.focusRemoteControl(t, s(0), FocusRemoteAction.RESUME)
        assertFalse(lastUpdate.paused)
        assertEquals(100, lastUpdate.remainingSec)
    }

    @Test
    fun aStaleStepId_isIgnored_andTheSurfaceRedrawnFromTheDatabase() = runTest {
        started(TODO, TODO)
        d.focusRemoteControl(t, s(0), FocusRemoteAction.DONE)

        assertEquals(FocusRemoteResult.Ignored, d.focusRemoteControl(t, s(0), FocusRemoteAction.DONE))
        assertEquals(s(1), d.sessions.getActive(t)!!.currentStepId)
        assertEquals(TODO, d.tasks.getSteps(t).single { it.id == s(1) }.status)
        assertEquals("t1-s1", lastUpdate.stepId)
    }

    @Test
    fun aDoubleDone_completesOnlyOneStep() = runTest {
        started(TODO, TODO, TODO)
        val results = listOf(
            async { d.focusRemoteControl(t, s(0), FocusRemoteAction.DONE) },
            async { d.focusRemoteControl(t, s(0), FocusRemoteAction.DONE) },
        ).awaitAll()
        assertEquals(setOf(FocusRemoteResult.Applied, FocusRemoteResult.Ignored), results.toSet())
        assertEquals(1, d.tasks.getSteps(t).count { it.status == DONE })
    }

    @Test
    fun noRunningSession_isIgnored_andClearsAStaleSurface() = runTest {
        assertEquals(FocusRemoteResult.Ignored, d.focusRemoteControl(t, null, FocusRemoteAction.PLUS_FIVE))
        assertEquals(FakeFocusTimerSurface.Event.Clear, d.timerSurface.events.last())

        started(TODO)
        d.pauseFocus(t) // "End for now" in the app
        assertEquals(FocusRemoteResult.Ignored, d.focusRemoteControl(t, s(0), FocusRemoteAction.RESUME))
        assertFalse(d.sessions.getActive(t)!!.timer!!.running)
    }
}
