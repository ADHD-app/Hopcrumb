package app.hopcrumb.platform

import app.hopcrumb.core.common.Log
import app.hopcrumb.core.domain.port.ModelDownloadNotice
import app.hopcrumb.core.domain.port.ModelDownloadNotice.Phase
import app.hopcrumb.core.domain.port.ModelDownloadSurface
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.BackgroundTasks.BGContinuedProcessingTask
import platform.BackgroundTasks.BGContinuedProcessingTaskRequest
import platform.BackgroundTasks.BGContinuedProcessingTaskRequestSubmissionStrategy
import platform.BackgroundTasks.BGTaskScheduler
import platform.Foundation.NSBundle
import platform.Foundation.NSError
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

private val log = Log.tag("IosDownloadKeepAlive")

/**
 * Keeps the app running while the helper downloads, so leaving the app does not stop it (the iOS side of Android's
 * `ModelDownloadKeepAlive`).
 *
 * Uses an iOS 26 **continued processing task** (`BGContinuedProcessingTask`), Apple's mechanism for work the user
 * starts and expects to finish: the app keeps running in the background while the task lives, and the system shows its
 * progress (title, "X of Y MB", a progress bar) with a stop button. The task does no work itself: the transfer keeps
 * running in `ModelManager`'s scope; the task only keeps the process alive and reports progress.
 *
 * Held while the download is queued, transferring or verifying; ended on pause, finish, failure, cancel or delete. The
 * progress keeps moving through the SHA-256 check too ([ModelDownloadNotice.Active] carries the bytes checked), because
 * iOS ends a task whose progress stalls.
 *
 * When the system or the user stops the task while bytes are transferring, [onStopped] pauses the download (it cannot go
 * on once the app is suspended) and the app offers Resume. While the download only waits (for Wi-Fi) or is being
 * checked, nothing is paused: the task is let go and the download carries on by itself the next time the app runs (a
 * wait has no progress to report, so iOS is expected to end the task there). A request can only start while the app is
 * in the foreground: if iOS refuses it, the download still runs while the app is open, and one stopped by the app being
 * killed restarts at the next start. After a refusal or an ending, no new request is made until the phase changes.
 *
 * Every call runs on [runOnMain] (the main queue in the app), so the state needs no lock.
 */
class IosModelDownloadSurface internal constructor(
    private val host: ContinuedTaskHost,
    private val onStopped: () -> Unit,
    private val runOnMain: (() -> Unit) -> Unit,
) : ModelDownloadSurface {

    constructor(onStopped: () -> Unit) : this(BgContinuedTaskHost(), onStopped, ::onMainQueue)

    private var lastRendered: ModelDownloadNotice? = null
    private var latest: ModelDownloadNotice? = null

    /** A request was submitted and not yet ended (the task may not have launched yet). */
    private var requested = false
    private var task: ContinuedTask? = null

    /** iOS refused a request, or ended the task, in this phase: no new request until the phase changes. */
    private var blockedPhase: Phase? = null

    /** True from a successful submit until the task ends (tests, logs). */
    internal val isHolding: Boolean get() = requested

    /** The progress is the system's background-task banner, not a notification. */
    override val needsNotificationPermission: Boolean get() = false

    override fun render(notice: ModelDownloadNotice) {
        // Progress ticks can arrive many times a second; only a new phase or a new percent reaches the system.
        val last = lastRendered
        if (notice == last) return
        if (last is ModelDownloadNotice.Active && notice is ModelDownloadNotice.Active &&
            last.phase == notice.phase && progressPercent(last) == progressPercent(notice)
        ) {
            return
        }
        lastRendered = notice
        runOnMain { apply(notice) }
    }

    private fun apply(notice: ModelDownloadNotice) {
        latest = notice
        if (notice !is ModelDownloadNotice.Active || notice.phase == Phase.PAUSED) {
            blockedPhase = null
            end(success = notice == ModelDownloadNotice.Finished)
            return
        }
        if (blockedPhase != null && blockedPhase != notice.phase) blockedPhase = null
        task?.let { it.show(notice); return }
        if (requested || blockedPhase != null) return
        requested = host.submit(title(notice), subtitle(notice)) { launched -> runOnMain { onLaunched(launched) } }
        if (!requested) blockedPhase = notice.phase
    }

    private fun onLaunched(launched: ContinuedTask) {
        val notice = latest
        if (!requested || notice !is ModelDownloadNotice.Active || notice.phase == Phase.PAUSED) {
            // The download ended between the submit and the launch.
            launched.complete(success = notice == ModelDownloadNotice.Finished)
            return
        }
        task = launched
        launched.onExpired = { runOnMain { onExpired(launched) } }
        launched.show(notice)
    }

    private fun onExpired(expired: ContinuedTask) {
        if (task !== expired) return
        task = null
        requested = false
        expired.complete(success = false)
        val phase = (latest as? ModelDownloadNotice.Active)?.phase
        if (phase == Phase.DOWNLOADING) {
            log.i { "continued processing task stopped by the system or the user; pausing the download" }
            onStopped()
        } else {
            log.i { "continued processing task ended while $phase; the download carries on when the app runs" }
            blockedPhase = phase
        }
    }

    private fun end(success: Boolean) {
        val running = task
        task = null
        if (running != null) {
            running.complete(success)
        } else if (requested) {
            host.cancelPending()
        }
        requested = false
    }

    private fun ContinuedTask.show(notice: ModelDownloadNotice.Active) {
        val measurable = progressPercent(notice) != null
        update(
            title = title(notice),
            subtitle = subtitle(notice),
            completed = if (measurable) notice.downloadedBytes else 0L,
            total = if (measurable) notice.totalBytes else 0L,
        )
    }

    private fun title(notice: ModelDownloadNotice.Active): String = when (notice.phase) {
        Phase.QUEUED -> IosStrings.downloadQueued
        Phase.DOWNLOADING, Phase.PAUSED -> IosStrings.downloadDownloading
        Phase.VERIFYING -> IosStrings.downloadVerifying
    }

    private fun subtitle(notice: ModelDownloadNotice.Active): String = when (notice.phase) {
        Phase.VERIFYING -> IosStrings.downloadVerifyingBody
        else -> if (notice.totalBytes > 0) {
            IosStrings.downloadProgress(mb(notice.downloadedBytes), mb(notice.totalBytes))
        } else {
            IosStrings.downloadQueuedBody
        }
    }

    /** Like [ModelDownloadNotice.Active.percent], but the SHA-256 check counts too (bytes checked of the total). */
    private fun progressPercent(notice: ModelDownloadNotice.Active): Int? =
        if (notice.phase == Phase.VERIFYING && notice.totalBytes > 0) {
            ((notice.downloadedBytes * 100) / notice.totalBytes).toInt().coerceIn(0, 100)
        } else {
            notice.percent
        }

    private fun mb(bytes: Long): String = ((bytes + 500_000L) / 1_000_000L).toString()
}

/** Seam over `BGTaskScheduler`, so [IosModelDownloadSurface] can be tested without the system. */
internal interface ContinuedTaskHost {
    /** Submits a request that must start now. False when iOS refuses it. [onLaunch] runs when the system starts it. */
    fun submit(title: String, subtitle: String, onLaunch: (ContinuedTask) -> Unit): Boolean

    /** Withdraws a submitted request that has not launched yet. */
    fun cancelPending()
}

/** A launched continued processing task. */
internal interface ContinuedTask {
    /** Set once; called when the system or the user stops the task. */
    var onExpired: (() -> Unit)?

    /** [total] 0 shows an indeterminate progress. */
    fun update(title: String, subtitle: String, completed: Long, total: Long)

    fun complete(success: Boolean)
}

private fun onMainQueue(block: () -> Unit) = dispatch_async(dispatch_get_main_queue(), block)

/**
 * The real host. The identifier is `<bundle id>.download.helper`; Info.plist lists `$(PRODUCT_BUNDLE_IDENTIFIER).download.*`
 * under `BGTaskSchedulerPermittedIdentifiers`. Continued processing handlers may be registered after launch; this one is
 * registered once, at the first download, and only when Info.plist permits the identifier (registering an identifier
 * that is not listed, or registering twice, raises an Objective-C exception that would crash the app).
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class BgContinuedTaskHost(
    private val bundle: NSBundle = NSBundle.mainBundle,
) : ContinuedTaskHost {
    private val identifier = "${bundle.bundleIdentifier ?: "app.hopcrumb"}.download.helper"
    private var registered = false

    /** Set from submit until the launch handler runs. */
    private var pendingLaunch: ((ContinuedTask) -> Unit)? = null

    override fun submit(title: String, subtitle: String, onLaunch: (ContinuedTask) -> Unit): Boolean {
        if (!ensureRegistered()) return false
        pendingLaunch = onLaunch
        val request = BGContinuedProcessingTaskRequest(identifier = identifier, title = title, subtitle = subtitle)
        // Start now or not at all: a download the user just started should not begin "later".
        request.strategy = BGContinuedProcessingTaskRequestSubmissionStrategy.BGContinuedProcessingTaskRequestSubmissionStrategyFail
        val ok = memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            val submitted = BGTaskScheduler.sharedScheduler.submitTaskRequest(request, error.ptr)
            if (!submitted) log.w { "continued processing request refused: ${error.value?.code} ${error.value?.localizedDescription}" }
            submitted
        }
        if (!ok) pendingLaunch = null
        return ok
    }

    override fun cancelPending() {
        pendingLaunch = null
        BGTaskScheduler.sharedScheduler.cancelTaskRequestWithIdentifier(identifier)
    }

    private fun ensureRegistered(): Boolean {
        if (registered) return true
        if (!permitted()) {
            log.w { "$identifier is not in BGTaskSchedulerPermittedIdentifiers; the download only runs while the app is open" }
            return false
        }
        registered = BGTaskScheduler.sharedScheduler.registerForTaskWithIdentifier(identifier, usingQueue = dispatch_get_main_queue()) { task ->
            val continued = task as? BGContinuedProcessingTask ?: return@registerForTaskWithIdentifier
            val handle = SystemContinuedTask(continued)
            val launch = pendingLaunch
            pendingLaunch = null
            if (launch != null) launch(handle) else handle.complete(success = false)
        }
        return registered
    }

    private fun permitted(): Boolean {
        val listed = bundle.objectForInfoDictionaryKey("BGTaskSchedulerPermittedIdentifiers") as? List<*> ?: return false
        return listed.filterIsInstance<String>().any { allowed ->
            allowed == identifier || (allowed.endsWith(".*") && identifier.startsWith(allowed.dropLast(1)))
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
private class SystemContinuedTask(private val task: BGContinuedProcessingTask) : ContinuedTask {
    private var done = false

    override var onExpired: (() -> Unit)? = null
        set(value) {
            field = value
            task.expirationHandler = { value?.invoke() }
        }

    override fun update(title: String, subtitle: String, completed: Long, total: Long) {
        if (done) return
        task.updateTitle(title, subtitle)
        task.progress.totalUnitCount = total
        task.progress.completedUnitCount = completed.coerceIn(0L, total.coerceAtLeast(0L))
    }

    override fun complete(success: Boolean) {
        if (done) return
        done = true
        task.expirationHandler = null
        task.setTaskCompletedWithSuccess(success)
    }
}
