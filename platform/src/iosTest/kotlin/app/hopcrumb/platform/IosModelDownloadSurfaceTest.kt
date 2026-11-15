package app.hopcrumb.platform

import app.hopcrumb.core.domain.model.ModelFailure
import app.hopcrumb.core.domain.port.ModelDownloadNotice
import app.hopcrumb.core.domain.port.ModelDownloadNotice.Phase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IosModelDownloadSurfaceTest {
    private class FakeTask : ContinuedTask {
        override var onExpired: (() -> Unit)? = null
        val updates = mutableListOf<Triple<String, Long, Long>>()
        var completed: Boolean? = null

        override fun update(title: String, subtitle: String, completed: Long, total: Long) {
            updates += Triple(title, completed, total)
        }

        override fun complete(success: Boolean) {
            completed = success
        }
    }

    private class FakeHost(var accept: Boolean = true) : ContinuedTaskHost {
        var submits = 0
        var cancels = 0
        var onLaunch: ((ContinuedTask) -> Unit)? = null

        override fun submit(title: String, subtitle: String, onLaunch: (ContinuedTask) -> Unit): Boolean {
            submits++
            if (accept) this.onLaunch = onLaunch
            return accept
        }

        override fun cancelPending() {
            cancels++
            onLaunch = null
        }

        fun launch(): FakeTask = FakeTask().also { task -> onLaunch!!.invoke(task) }
    }

    private val host = FakeHost()
    private var stops = 0
    private val surface = IosModelDownloadSurface(host, onStopped = { stops++ }, runOnMain = { it() })

    private fun active(phase: Phase, done: Long = 0, total: Long = 1_000_000_000) = ModelDownloadNotice.Active(phase, done, total)

    @Test
    fun startingDownloadSubmitsOnceAndReportsProgress() {
        surface.render(active(Phase.QUEUED))
        surface.render(active(Phase.DOWNLOADING, 10_000_000))
        assertEquals(1, host.submits)
        assertTrue(surface.isHolding)

        val task = host.launch()
        surface.render(active(Phase.DOWNLOADING, 500_000_000))
        assertEquals(1, host.submits)
        assertEquals(Triple(IosStrings.downloadDownloading, 500_000_000L, 1_000_000_000L), task.updates.last())
    }

    @Test
    fun sameWholePercentIsNotReportedAgain() {
        surface.render(active(Phase.DOWNLOADING, 100_000_000))
        val task = host.launch()
        val before = task.updates.size
        surface.render(active(Phase.DOWNLOADING, 100_500_000)) // still 10 %
        assertEquals(before, task.updates.size)
        surface.render(active(Phase.DOWNLOADING, 110_000_000))
        assertEquals(before + 1, task.updates.size)
    }

    @Test
    fun finishCompletesTaskWithSuccess() {
        surface.render(active(Phase.DOWNLOADING, 1))
        val task = host.launch()
        surface.render(active(Phase.VERIFYING, 1_000_000_000))
        surface.render(ModelDownloadNotice.Finished)
        assertEquals(true, task.completed)
        assertFalse(surface.isHolding)
    }

    @Test
    fun pauseAndFailureEndTaskWithoutSuccess() {
        surface.render(active(Phase.DOWNLOADING, 1))
        val first = host.launch()
        surface.render(active(Phase.PAUSED, 1))
        assertEquals(false, first.completed)

        surface.render(active(Phase.QUEUED, 1))
        assertEquals(2, host.submits)
        val second = host.launch()
        surface.render(ModelDownloadNotice.Failed(ModelFailure.NO_NETWORK))
        assertEquals(false, second.completed)
        assertEquals(0, stops)
    }

    @Test
    fun endingBeforeLaunchWithdrawsRequestAndLateLaunchCompletesAtOnce() {
        surface.render(active(Phase.DOWNLOADING, 1))
        val launch = host.onLaunch!!
        surface.render(ModelDownloadNotice.Hidden) // cancelled
        assertEquals(1, host.cancels)

        val late = FakeTask()
        launch(late)
        assertEquals(false, late.completed)
        assertTrue(late.updates.isEmpty())
    }

    @Test
    fun checksumCheckKeepsProgressMoving() {
        surface.render(active(Phase.DOWNLOADING, 990_000_000))
        val task = host.launch()
        surface.render(active(Phase.VERIFYING, 0))
        surface.render(active(Phase.VERIFYING, 400_000_000))
        surface.render(active(Phase.VERIFYING, 400_100_000)) // same percent: not sent
        assertEquals(
            listOf(Triple(IosStrings.downloadVerifying, 0L, 1_000_000_000L), Triple(IosStrings.downloadVerifying, 400_000_000L, 1_000_000_000L)),
            task.updates.takeLast(2),
        )
    }

    @Test
    fun endedWhileWaitingForWifiDoesNotPauseAndWaitsForNextPhase() {
        surface.render(active(Phase.DOWNLOADING, 100_000_000))
        val task = host.launch()
        surface.render(active(Phase.QUEUED, 100_000_000)) // Wi-Fi lost
        task.onExpired!!.invoke()
        assertEquals(0, stops)
        assertEquals(false, task.completed)
        assertFalse(surface.isHolding)

        surface.render(active(Phase.QUEUED, 100_000_000, total = 1_000_000_001)) // another QUEUED tick
        assertEquals(1, host.submits)
        surface.render(active(Phase.DOWNLOADING, 120_000_000)) // Wi-Fi back
        assertEquals(2, host.submits)
    }

    @Test
    fun endedWhileCheckingDoesNotPause() {
        surface.render(active(Phase.DOWNLOADING, 1))
        val task = host.launch()
        surface.render(active(Phase.VERIFYING, 10_000_000))
        task.onExpired!!.invoke()
        assertEquals(0, stops)
    }

    @Test
    fun asksForNoNotificationPermission() {
        assertFalse(surface.needsNotificationPermission)
    }

    @Test
    fun systemOrUserStopPausesDownloadAndReleasesTask() {
        surface.render(active(Phase.DOWNLOADING, 1))
        val task = host.launch()
        task.onExpired!!.invoke()
        assertEquals(1, stops)
        assertEquals(false, task.completed)
        assertFalse(surface.isHolding)
    }

    @Test
    fun refusedRequestIsRetriedWhenPhaseChanges() {
        host.accept = false
        surface.render(active(Phase.QUEUED))
        host.accept = true
        surface.render(active(Phase.DOWNLOADING, 10_000_000))
        assertEquals(2, host.submits)
        assertTrue(surface.isHolding)
    }

    @Test
    fun refusedRequestIsNotRetriedOnEveryTickButAfterNextRun() {
        host.accept = false
        surface.render(active(Phase.DOWNLOADING, 10_000_000))
        surface.render(active(Phase.DOWNLOADING, 20_000_000))
        assertEquals(1, host.submits)
        assertFalse(surface.isHolding)

        host.accept = true
        surface.render(active(Phase.PAUSED, 20_000_000))
        surface.render(active(Phase.QUEUED, 20_000_000))
        assertEquals(2, host.submits)
        assertTrue(surface.isHolding)
    }

    @Test
    fun queuedWithUnknownSizeShowsIndeterminateProgress() {
        surface.render(active(Phase.QUEUED, 0, 0))
        val task = host.launch()
        assertEquals(Triple(IosStrings.downloadQueued, 0L, 0L), task.updates.single())
        assertNull(task.completed)
    }
}
