package app.hopcrumb.platform.notifications

import android.app.Notification
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import app.hopcrumb.core.common.Log
import app.hopcrumb.core.domain.port.LocalModelController
import app.hopcrumb.core.domain.port.ModelDownloadNotice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent

private val log = Log.tag("DownloadKeepAlive")

/**
 * Keeps the app process alive while the helper downloads, so leaving the app does not stop it (Android 14+), and brings
 * the download back after the phone restarts or the system kills the app.
 *
 * Uses a **user-initiated data transfer job** (`JobInfo.Builder.setUserInitiated`), Google's mechanism for large
 * transfers the user starts: the system keeps the process at foreground priority while the job runs, shows the job in
 * Task Manager, and needs no foreground service (D-23: no foreground service in v1.0) and no Play declaration. The
 * job does no work itself: the transfer keeps running in `ModelManager`'s scope; the job only holds the process, and its
 * notification is the download notification ([NotificationIntents.ID_MODEL_DOWNLOAD]).
 *
 * - [hold] while the download is queued, transferring or verifying; [release] on pause, finish, failure or cancel.
 * - The job is **persisted**: after a reboot JobScheduler runs it again; if the process dies mid-download the system
 *   reschedules it. Either way it starts in a fresh process, where [onJobStarted] adopts it and asks
 *   [LocalModelController.resumeInterrupted] to restart the transfer (or lets the job go when there is nothing to do).
 * - Stopped by the system (network lost, quota): rescheduled. Stopped by the user in Task Manager: the download pauses.
 * - Force-stop cancels every job by design (Android lets nothing run until the user opens the app); the download then
 *   restarts by itself at the next app start ([LocalModelController.resumeInterrupted] from the model observer).
 *
 * Below Android 14 [hold] and [release] are no-ops; an interrupted download restarts at the next app start.
 */
class ModelDownloadKeepAlive(
    context: Context,
    private val notifier: HopcrumbNotifier,
    private val controller: () -> LocalModelController?,
    private val scope: CoroutineScope,
    /** App visibility; a refused schedule (app not visible) is retried when the app comes to the front. */
    foreground: StateFlow<Boolean>? = null,
    private val sdkInt: Int = Build.VERSION.SDK_INT,
) {
    private val context = context.applicationContext
    private var latest: Notification? = null

    /** A download is transferring and should be kept alive (between [hold] and [release]). */
    private var wanted = false
    private var remaining = 0L
    private var requested = false
    private var running: Pair<JobService, JobParameters>? = null

    init {
        if (supported && foreground != null) {
            scope.launch { foreground.collect { visible -> if (visible) retry() } }
        }
    }

    val supported: Boolean get() = sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    /** True from a successful schedule (or an adopted job) until [release] or a final stop (tests, logs). */
    @get:Synchronized
    val isHolding: Boolean get() = requested

    @Synchronized
    fun hold(notification: Notification, remainingBytes: Long) {
        latest = notification
        wanted = true
        remaining = remainingBytes
        retry()
    }

    /** Schedules (or adopts) the job if a download wants it and none is held; a refusal is retried on the next call. */
    @Synchronized
    private fun retry() {
        if (!supported || !wanted || requested) return
        // A job already scheduled (persisted from before a reboot, or rescheduled after process death) is adopted:
        // scheduling the same id again would stop it.
        requested = scheduler()?.getPendingJob(JOB_ID) != null || schedule(remaining)
    }

    /**
     * Reports transfer progress to the running job (`updateTransferredNetworkBytes`), which is how a user-initiated job
     * shows it is making progress so the system keeps extending its run window.
     */
    @Synchronized
    fun progress(downloadedBytes: Long, totalBytes: Long) {
        if (!supported) return
        val (service, params) = running ?: return
        runCatching {
            service.updateEstimatedNetworkBytes(params, totalBytes.coerceAtLeast(0L), 0L)
            service.updateTransferredNetworkBytes(params, downloadedBytes.coerceAtLeast(0L), 0L)
        }
    }

    @Synchronized
    fun release() {
        if (!supported) return
        val job = running
        running = null
        if (job != null) {
            // DETACH: the notification stays; the caller posts "ready" / "stopped" / "paused" over it.
            job.first.jobFinished(job.second, false)
        } else if (requested || scheduler()?.getPendingJob(JOB_ID) != null) {
            runCatching { scheduler()?.cancel(JOB_ID) }
        }
        requested = false
        wanted = false
    }

    /** [ModelDownloadJobService.onStartJob]. */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    @Synchronized
    internal fun onJobStarted(service: JobService, params: JobParameters): Boolean {
        val restarted = !requested
        val notification = latest
            ?: notifier.buildModelDownload(ModelDownloadNotice.Active(ModelDownloadNotice.Phase.QUEUED, 0L, 0L))
            ?: return false
        service.setNotification(params, NotificationIntents.ID_MODEL_DOWNLOAD, notification, JobService.JOB_END_NOTIFICATION_POLICY_DETACH)
        running = service to params
        requested = true
        wanted = true
        if (restarted) {
            // Started by the system in a fresh process (after a reboot or after the process died): restart the transfer
            // that was lost, or let the job go if the download meanwhile finished, was paused or cancelled.
            scope.launch {
                val active = runCatching { controller()?.resumeInterrupted() }.getOrNull() == true
                if (!active) release()
            }
        }
        return true
    }

    /**
     * [ModelDownloadJobService.onStopJob]: the system or the user (Task Manager → Stop) ended the job. Returns whether
     * the system should run it again.
     */
    @Synchronized
    internal fun onJobStopped(params: JobParameters): Boolean {
        val wasHolding = requested
        if (running?.second == params) running = null
        requested = false
        return when (params.stopReason) {
            JobParameters.STOP_REASON_USER -> {
                wanted = false
                scope.launch { runCatching { controller()?.pause() } }
                false
            }
            JobParameters.STOP_REASON_CANCELLED_BY_APP -> false
            // Network lost, quota, device state: run again when possible; the transfer itself waits in-process.
            else -> wasHolding
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun schedule(remainingBytes: Long): Boolean {
        val scheduler = scheduler() ?: return false
        fun info(persisted: Boolean) = JobInfo.Builder(JOB_ID, ComponentName(context, ModelDownloadJobService::class.java))
            .setUserInitiated(true)
            // A network constraint is required for this job type. Wi-Fi-only waiting is handled by the delivery itself.
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setEstimatedNetworkBytes(remainingBytes.coerceAtLeast(0L), 0L)
            // Survives a reboot (needs RECEIVE_BOOT_COMPLETED, already declared for reminders).
            .setPersisted(persisted)
            .build()
        return try {
            val result = runCatching { scheduler.schedule(info(persisted = true)) }
                .recoverCatching { e ->
                    if (e !is IllegalArgumentException) throw e
                    log.w(e) { "persisted user-initiated job refused; scheduling it unpersisted" }
                    scheduler.schedule(info(persisted = false))
                }
                .getOrThrow()
            result == JobScheduler.RESULT_SUCCESS
        } catch (e: RuntimeException) {
            // Not allowed right now (the app is not visible and has no exemption): the download still runs while the
            // process lives, and restarts at the next app start if the process dies.
            log.w(e) { "user-initiated job refused" }
            false
        }
    }

    private fun scheduler(): JobScheduler? = context.getSystemService(JobScheduler::class.java)

    companion object {
        const val JOB_ID = 4101
    }
}

/**
 * Not exported (`BIND_JOB_SERVICE`). The user-initiated job that keeps the process alive during a helper download;
 * see [ModelDownloadKeepAlive].
 */
class ModelDownloadJobService : JobService(), KoinComponent {
    override fun onStartJob(params: JobParameters): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        val keepAlive = getKoin().getOrNull<ModelDownloadKeepAlive>() ?: return false
        return keepAlive.onJobStarted(this, params)
    }

    override fun onStopJob(params: JobParameters): Boolean =
        getKoin().getOrNull<ModelDownloadKeepAlive>()?.onJobStopped(params) ?: false

    /** The transfer itself handles network changes (Wi-Fi only waits in the delivery); nothing to do here. */
    override fun onNetworkChanged(params: JobParameters) = Unit
}
