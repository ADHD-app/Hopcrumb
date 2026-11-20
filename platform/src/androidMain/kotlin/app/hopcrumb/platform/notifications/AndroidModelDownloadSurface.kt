package app.hopcrumb.platform.notifications

import android.os.SystemClock
import app.hopcrumb.core.domain.port.ModelDownloadNotice
import app.hopcrumb.core.domain.port.ModelDownloadSurface

/**
 * Posts the helper download notification. Progress ticks can arrive many times a second; Android drops updates past
 * about five per second per app, so a running download re-posts only when the percent moves and at most every
 * [minIntervalMs]. Phase changes (paused, verifying, ready, stopped) always post at once. The first [Hidden] of a
 * process cancels any download notification an earlier process left behind. While a download is queued, transferring or
 * verifying, [keepAlive] holds the process (Android 14+), so it keeps going after the user leaves the app.
 *
 * A cancel (an active download becomes [Hidden], from Settings, Home, onboarding or the notification itself) must not
 * leave the notification behind. While the keep-alive job runs, the notification belongs to the job: Android ignores
 * `cancel()` for it, and `jobFinished` ends the job a moment later with the notification detached, so a plain cancel
 * left "Downloading … [Pause] [Cancel]" in the shade. So the surface first turns it into "Helper download cancelled"
 * with no buttons and a short timeout (an update is allowed while the job owns it), then releases the job, cancels,
 * and cancels again once the job has ended ([later]).
 */
class AndroidModelDownloadSurface(
    private val notifier: HopcrumbNotifier,
    /** Null in tests that only look at the notification. */
    private val keepAlive: ModelDownloadKeepAlive? = null,
    private val minIntervalMs: Long = 700L,
    private val elapsed: () -> Long = SystemClock::elapsedRealtime,
    /** Runs a block after a delay (main looper by default); used to cancel again after the job has really ended. */
    private val later: (Long, () -> Unit) -> Unit = { delayMs, block ->
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(block, delayMs)
    },
) : ModelDownloadSurface {
    private var posted: ModelDownloadNotice? = null
    private var postedAt = 0L

    @Synchronized
    override fun render(notice: ModelDownloadNotice) {
        val last = posted
        if (notice == last) return
        val now = elapsed()
        if (last is ModelDownloadNotice.Active && notice is ModelDownloadNotice.Active && last.phase == notice.phase) {
            if (notice.percent == last.percent || now - postedAt < minIntervalMs) return
        }
        posted = notice
        postedAt = now
        if (notice == ModelDownloadNotice.Hidden && last is ModelDownloadNotice.Active) return cancelled()
        val notification = notifier.buildModelDownload(notice)
        val transferring = notice is ModelDownloadNotice.Active && notice.phase != ModelDownloadNotice.Phase.PAUSED
        if (transferring && notification != null) {
            keepAlive?.hold(notification, notice.totalBytes - notice.downloadedBytes)
            keepAlive?.progress(notice.downloadedBytes, notice.totalBytes)
        } else {
            keepAlive?.release() // before posting, so the final line replaces the job's notification
        }
        notifier.postModelDownload(notification)
    }

    /** The active download was cancelled: see the class comment. Must hold the lock. */
    private fun cancelled() {
        notifier.postModelDownload(notifier.buildModelDownloadCancelled())
        keepAlive?.release()
        notifier.cancelModelDownload()
        RECANCEL_DELAYS_MS.forEach { delay -> later(delay) { recancel() } }
    }

    @Synchronized
    private fun recancel() {
        if (posted == ModelDownloadNotice.Hidden) notifier.cancelModelDownload()
    }

    private companion object {
        /** `jobFinished` is asynchronous; the job usually ends within a second. */
        val RECANCEL_DELAYS_MS = listOf(800L, 3_000L)
    }
}
