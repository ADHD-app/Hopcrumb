package app.hopcrumb.core.domain.logic

import app.hopcrumb.core.domain.model.TimerState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FocusTimerEngineTest {
    private val t0 = 1_000_000L
    private fun sec(s: Int) = t0 + s * 1000L

    @Test
    fun plannedSec_clampsEstimateTo2To60Minutes_default5() {
        assertEquals(5 * 60, FocusTimerEngine.plannedSecFor(null))
        assertEquals(2 * 60, FocusTimerEngine.plannedSecFor(1))
        assertEquals(10 * 60, FocusTimerEngine.plannedSecFor(10))
        assertEquals(60 * 60, FocusTimerEngine.plannedSecFor(180))
    }

    @Test
    fun start_running_countsDownFromPlanned() {
        val s = FocusTimerEngine.start(300, t0)
        assertTrue(s.running)
        assertEquals(300, FocusTimerEngine.remainingSec(s, t0))
        assertEquals(240, FocusTimerEngine.remainingSec(s, sec(60)))
        assertEquals(t0 + 300_000, FocusTimerEngine.endAt(s))
    }

    @Test
    fun start_withoutAutoStart_waitsPaused() {
        val s = FocusTimerEngine.start(300, t0, autoStart = false)
        assertFalse(s.running)
        assertNull(s.lastStartedAt)
        assertEquals(300, FocusTimerEngine.remainingSec(s, sec(500)))
        assertNull(FocusTimerEngine.endAt(s))
    }

    @Test
    fun pause_freezesRemaining_andClearsEndAt() {
        val paused = FocusTimerEngine.pause(FocusTimerEngine.start(300, t0), sec(100))
        assertFalse(paused.running)
        assertEquals(100, paused.accumulatedSec)
        assertEquals(200, FocusTimerEngine.remainingSec(paused, sec(1_000)))
        assertNull(FocusTimerEngine.endAt(paused))
    }

    @Test
    fun resume_continuesFromAccumulated_andRecomputesEndAt() {
        val paused = FocusTimerEngine.pause(FocusTimerEngine.start(300, t0), sec(100))
        val resumed = FocusTimerEngine.resume(paused, sec(1_000))
        assertEquals(200, FocusTimerEngine.remainingSec(resumed, sec(1_000)))
        assertEquals(150, FocusTimerEngine.remainingSec(resumed, sec(1_050)))
        assertEquals(sec(1_000) + 200_000, FocusTimerEngine.endAt(resumed))
    }

    @Test
    fun pauseAndResume_areIdempotent() {
        val running = FocusTimerEngine.start(300, t0)
        assertEquals(running, FocusTimerEngine.resume(running, sec(10)))
        val paused = FocusTimerEngine.pause(running, sec(10))
        assertEquals(paused, FocusTimerEngine.pause(paused, sec(20)))
    }

    @Test
    fun toggle_switchesBetweenPausedAndRunning() {
        val running = FocusTimerEngine.start(300, t0)
        val paused = FocusTimerEngine.toggle(running, sec(30))
        assertFalse(paused.running)
        assertTrue(FocusTimerEngine.toggle(paused, sec(40)).running)
    }

    @Test
    fun overtime_isNegativeRemaining_andNeverStops() {
        val s = FocusTimerEngine.start(120, t0)
        assertEquals(0, FocusTimerEngine.remainingSec(s, sec(120)))
        assertFalse(FocusTimerEngine.isOvertime(s, sec(120)))
        assertEquals(-30, FocusTimerEngine.remainingSec(s, sec(150)))
        assertTrue(FocusTimerEngine.isOvertime(s, sec(150)))
        val snap = FocusTimerEngine.snapshot(s, sec(150))
        assertTrue(snap.overtime)
        assertTrue(snap.running)
        assertEquals(0f, snap.fractionLeft)
        assertEquals(150, snap.elapsedSec)
    }

    @Test
    fun addMinutes_beforeZero_extendsPlanned() {
        val s = FocusTimerEngine.addMinutes(FocusTimerEngine.start(300, t0), 2, sec(60))
        assertEquals(420, s.plannedSec)
        assertEquals(360, FocusTimerEngine.remainingSec(s, sec(60)))
        val five = FocusTimerEngine.addMinutes(s, 5, sec(60))
        assertEquals(660, FocusTimerEngine.remainingSec(five, sec(60)))
    }

    @Test
    fun addMinutes_inOvertime_givesThatManyMinutesFromNow() {
        val s = FocusTimerEngine.start(120, t0)
        val extended = FocusTimerEngine.addMinutes(s, 2, sec(200))
        assertEquals(120, FocusTimerEngine.remainingSec(extended, sec(200)))
        assertEquals(sec(200) + 120_000, FocusTimerEngine.endAt(extended))
    }

    @Test
    fun addMinutes_whilePaused_staysPaused() {
        val paused = FocusTimerEngine.pause(FocusTimerEngine.start(300, t0), sec(100))
        val extended = FocusTimerEngine.addMinutes(paused, 5, sec(500))
        assertFalse(extended.running)
        assertEquals(500, FocusTimerEngine.remainingSec(extended, sec(9_999)))
    }

    @Test
    fun twoMinutesOnly_setsTwoMinutesFromNow_andRuns() {
        val paused = FocusTimerEngine.pause(FocusTimerEngine.start(1_500, t0), sec(100))
        val s = FocusTimerEngine.setRemaining(paused, FocusTimerEngine.TWO_MINUTES_SEC, sec(300))
        assertTrue(s.running)
        assertEquals(120, FocusTimerEngine.remainingSec(s, sec(300)))
        assertEquals(0, FocusTimerEngine.remainingSec(s, sec(420)))
    }

    @Test
    fun restoreFromStoredTimestamps_afterProcessDeath_givesCorrectRemaining() {
        // Stored while running; the app dies and comes back 7 minutes later.
        val stored = TimerState(plannedSec = 600, running = true, lastStartedAt = t0, accumulatedSec = 60)
        val restored = FocusTimerEngine.restore(stored, sec(420))
        assertEquals(stored, restored)
        assertEquals(600 - 60 - 420, FocusTimerEngine.remainingSec(restored, sec(420)))
        assertEquals(t0 + 540_000, FocusTimerEngine.endAt(restored))
    }

    @Test
    fun restore_repairsClockMovedBack_andInconsistentFlags() {
        val future = TimerState(plannedSec = 600, running = true, lastStartedAt = sec(1_000), accumulatedSec = 30)
        val fixed = FocusTimerEngine.restore(future, sec(10))
        assertEquals(sec(10), fixed.lastStartedAt)
        assertEquals(570, FocusTimerEngine.remainingSec(fixed, sec(10)))

        val runningWithoutStart = TimerState(600, running = true, lastStartedAt = null, accumulatedSec = 0)
        assertEquals(sec(5), FocusTimerEngine.restore(runningWithoutStart, sec(5)).lastStartedAt)

        val pausedWithStart = TimerState(600, running = false, lastStartedAt = t0, accumulatedSec = 10)
        assertNull(FocusTimerEngine.restore(pausedWithStart, sec(5)).lastStartedAt)
    }

    @Test
    fun clockBeforeLastStart_countsAsZeroElapsed() {
        val s = FocusTimerEngine.start(300, sec(100))
        assertEquals(300, FocusTimerEngine.remainingSec(s, sec(50)))
    }

    @Test
    fun snapshot_fractionLeft() {
        val s = FocusTimerEngine.start(200, t0)
        assertEquals(0.5f, FocusTimerEngine.snapshot(s, sec(100)).fractionLeft)
        assertEquals(1f, FocusTimerEngine.snapshot(s, t0).fractionLeft)
    }
}
