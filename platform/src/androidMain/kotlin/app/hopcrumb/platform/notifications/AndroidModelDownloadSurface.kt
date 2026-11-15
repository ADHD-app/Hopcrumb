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
 */
class AndroidModelDownloadSurface(
    private val notifier: HopcrumbNotifier,
    /** Null in tests that only look at the notification. */
    private val keepAlive: ModelDownloadKeepAlive? = null,
    private val minIntervalMs: Long = 700L,
    private val elapsed: () -> Long = SystemClock::elapsedRealtime,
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
}
