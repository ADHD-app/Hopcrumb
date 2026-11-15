@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package app.hopcrumb.ai.provider.local

import app.hopcrumb.core.common.BackgroundDownloadEvents
import app.hopcrumb.core.common.Log
import app.hopcrumb.core.domain.model.ModelFailure
import kotlin.concurrent.Volatile
import kotlin.coroutines.resume
import kotlin.time.TimeSource
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import okio.FileSystem
import okio.Path
import platform.Foundation.HTTPShouldHandleCookies
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import platform.Foundation.NSURLErrorCallIsActive
import platform.Foundation.NSURLErrorCancelled
import platform.Foundation.NSURLErrorCannotConnectToHost
import platform.Foundation.NSURLErrorCannotFindHost
import platform.Foundation.NSURLErrorDNSLookupFailed
import platform.Foundation.NSURLErrorDataNotAllowed
import platform.Foundation.NSURLErrorDomain
import platform.Foundation.NSURLErrorInternationalRoamingOff
import platform.Foundation.NSURLErrorNetworkConnectionLost
import platform.Foundation.NSURLErrorNotConnectedToInternet
import platform.Foundation.NSURLErrorTimedOut
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.NSURLSessionDownloadDelegateProtocol
import platform.Foundation.NSURLSessionDownloadTask
import platform.Foundation.NSURLSessionDownloadTaskResumeData
import platform.Foundation.NSURLSessionTask
import platform.Foundation.NSURLSessionTaskStateCompleted
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.setValue
import platform.Foundation.writeToFile
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

private val log = Log.tag("IosBackgroundDelivery")

/**
 * Plan §6.8 channel D: the helper download on iOS through a **background `URLSession`**. The transfer is done by the
 * system (`nsurlsessiond`), so it keeps going while the app is suspended, and after iOS terminates the app; when it ends,
 * iOS relaunches the app in the background and [BackgroundDownloadEvents] hands back the AppDelegate's completion handler.
 *
 * - The finished file is moved to `<dir>/<fileName>` inside the delegate callback (iOS deletes the temporary file
 *   afterwards), so a transfer that ended while the app was not running is found by the next [fetch] and only verified.
 * - Pause = the collector is cancelled: the task is cancelled **with resume data**, saved as `<fileName>.resume`; the
 *   next fetch continues from it. A user force-quit cancels the task too; its resume data arrives with the error when the
 *   session is recreated at the next launch and is kept the same way.
 * - A fetch first looks for this file's task in the session (one started before the app was terminated) and follows
 *   it instead of starting a second one.
 * - Wi-Fi only: the request disallows cellular, expensive and constrained networks; a background session then waits by
 *   itself until an allowed network appears ([DeliveryEvent.WaitingForWifi] is shown meanwhile).
 * - Same request rules as [HttpModelDelivery]: generic user agent, no cookies, no parameters. The status code is checked
 *   before the file is kept; [ModelManager] checks size and SHA-256 afterwards as for every channel.
 *
 * Android and tests use the common [HttpModelDelivery] instead.
 */
class IosBackgroundModelDelivery(
    private val urlFor: (ModelManifestEntry) -> String?,
    private val dir: Path,
    private val fileSystem: FileSystem,
    private val network: NetworkStatus,
    identifier: String,
    /** Events of a transfer that ended while the app was not running arrive just after the session is recreated. */
    private val settleMs: Long = 1_500L,
) : ModelDelivery {

    private val started = TimeSource.Monotonic.markNow()

    @Volatile private var inbox: Channel<SessionEvent>? = null

    /** False after [cancel]: a late resume-data callback of the cancelled task must not bring the bytes back. */
    @Volatile private var keepResumeData = true

    private val delegate = DownloadSessionDelegate(
        place = ::placeFinishedFile,
        keepResume = ::saveResumeData,
        emit = { event -> inbox?.trySend(event) },
    )

    private val session: NSURLSession = NSURLSession.sessionWithConfiguration(
        configuration = NSURLSessionConfiguration.backgroundSessionConfigurationWithIdentifier(identifier).apply {
            sessionSendsLaunchEvents = true
            setDiscretionary(false) // the user asked for it now; never "when convenient"
        },
        delegate = delegate,
        delegateQueue = NSOperationQueue().apply { maxConcurrentOperationCount = 1 },
    )

    override fun fetch(entry: ModelManifestEntry, wifiOnly: Boolean): Flow<DeliveryEvent> = channelFlow {
        val target = dir / entry.fileName
        if (sizeOf(target) == entry.sizeBytes) {
            send(DeliveryEvent.Delivered(target.toString()))
            return@channelFlow
        }
        val url = urlFor(entry)
        if (url == null) {
            send(DeliveryEvent.Failed(ModelFailure.UNKNOWN))
            return@channelFlow
        }
        fileSystem.createDirectories(dir)
        keepResumeData = true
        val events = Channel<SessionEvent>(Channel.UNLIMITED)
        inbox = events
        var task: NSURLSessionDownloadTask? = null
        try {
            task = activeTask(entry.fileName)
            if (task == null) {
                val wait = settleMs - started.elapsedNow().inWholeMilliseconds
                if (wait > 0) delay(wait)
                if (sizeOf(target) == entry.sizeBytes) {
                    send(DeliveryEvent.Delivered(target.toString()))
                    return@channelFlow
                }
                task = activeTask(entry.fileName)
            }
            var fromResumeData = false
            if (task == null) {
                val resume = readResumeData(entry)
                fromResumeData = resume != null
                task = newTask(entry, url, wifiOnly, resume)
            }
            if (wifiOnly && !network.isUnmetered()) send(DeliveryEvent.WaitingForWifi)
            task.resume()
            for (event in events) {
                if (event.name != entry.fileName) continue
                when (event) {
                    is SessionEvent.Written -> send(DeliveryEvent.Progress(event.total.coerceAtMost(entry.sizeBytes), entry.sizeBytes))
                    is SessionEvent.Finished -> {
                        deleteResumeData(entry)
                        send(if (event.kept) DeliveryEvent.Delivered(target.toString()) else DeliveryEvent.Failed(ModelFailure.UNKNOWN))
                        return@channelFlow
                    }
                    is SessionEvent.Failed -> {
                        val network = event.domain == NSURLErrorDomain && event.code in NETWORK_ERRORS
                        if (fromResumeData && !network && event.code != NSURLErrorCancelled) {
                            // Stale resume data (the file changed on the server, or iOS no longer accepts it): start over once.
                            log.i { "resume data refused (${event.code}); downloading from the start" }
                            deleteResumeData(entry)
                            fromResumeData = false
                            task = newTask(entry, url, wifiOnly, resume = null).also { it.resume() }
                            continue
                        }
                        log.w { "download failed: ${event.domain} ${event.code}" }
                        send(DeliveryEvent.Failed(if (network || event.code == NSURLErrorCancelled) ModelFailure.NO_NETWORK else ModelFailure.UNKNOWN))
                        return@channelFlow
                    }
                }
            }
        } catch (e: CancellationException) {
            // Pause, cancel or delete: stop the system transfer but keep what arrived (cancel() drops it afterwards).
            task?.takeIf { it.state != NSURLSessionTaskStateCompleted }?.let { running ->
                running.cancelByProducingResumeData { data -> data?.let { saveResumeData(entry.fileName, it) } }
            }
            throw e
        } finally {
            if (inbox === events) inbox = null
        }
    }

    override suspend fun pause() = Unit
    override suspend fun resume() = Unit

    override suspend fun cancel() {
        keepResumeData = false
        (activeTasks()).forEach { it.cancel() }
        resumeFiles().forEach { fileSystem.delete(it, mustExist = false) }
    }

    override suspend fun remove(entry: ModelManifestEntry) {
        fileSystem.delete(dir / entry.fileName, mustExist = false)
        deleteResumeData(entry)
    }

    override suspend fun locate(entry: ModelManifestEntry): String? =
        (dir / entry.fileName).takeIf { sizeOf(it) != null }?.toString()

    // ── internals ──────────────────────────────────────────────────────────────────────────────────────────────────

    private fun newTask(entry: ModelManifestEntry, url: String, wifiOnly: Boolean, resume: NSData?): NSURLSessionDownloadTask {
        val task = if (resume != null) {
            session.downloadTaskWithResumeData(resume)
        } else {
            val request = NSMutableURLRequest.requestWithURL(NSURL.URLWithString(url)!!).apply {
                setValue(HttpModelDelivery.USER_AGENT, forHTTPHeaderField = "User-Agent")
                HTTPShouldHandleCookies = false
                setAllowsCellularAccess(!wifiOnly)
                setAllowsExpensiveNetworkAccess(!wifiOnly)
                setAllowsConstrainedNetworkAccess(!wifiOnly)
            }
            session.downloadTaskWithRequest(request)
        }
        task.taskDescription = entry.fileName
        return task
    }

    private suspend fun activeTask(name: String): NSURLSessionDownloadTask? = activeTasks().firstOrNull { it.taskDescription == name }

    private suspend fun activeTasks(): List<NSURLSessionDownloadTask> = suspendCancellableCoroutine { cont ->
        session.getAllTasksWithCompletionHandler { tasks ->
            val downloads = tasks.orEmpty().filterIsInstance<NSURLSessionDownloadTask>()
                .filter { it.state != NSURLSessionTaskStateCompleted }
            cont.resume(downloads)
        }
    }

    /** On the delegate queue, before iOS deletes [location]. True when the file is now at `<dir>/<name>`. */
    private fun placeFinishedFile(name: String, location: NSURL, status: Long): Boolean {
        if (status != 200L && status != 206L) {
            log.w { "server answered $status; nothing kept" }
            return false
        }
        val target = (dir / name).toString()
        val files = NSFileManager.defaultManager
        runCatching { fileSystem.createDirectories(dir) }
        files.removeItemAtPath(target, error = null)
        val moved = files.moveItemAtURL(location, toURL = NSURL.fileURLWithPath(target), error = null)
        if (!moved) log.w { "could not move the downloaded file into place" }
        return moved
    }

    private fun saveResumeData(name: String, data: NSData) {
        if (!keepResumeData) return
        runCatching { fileSystem.createDirectories(dir) }
        data.writeToFile((dir / "$name.resume").toString(), atomically = true)
    }

    private fun readResumeData(entry: ModelManifestEntry): NSData? =
        NSData.dataWithContentsOfFile(resumeOf(entry).toString())

    private fun deleteResumeData(entry: ModelManifestEntry) {
        runCatching { fileSystem.delete(resumeOf(entry), mustExist = false) }
    }

    private fun resumeOf(entry: ModelManifestEntry): Path = dir / "${entry.fileName}.resume"

    private fun resumeFiles(): List<Path> =
        runCatching { fileSystem.list(dir).filter { it.name.endsWith(".resume") } }.getOrDefault(emptyList())

    private fun sizeOf(path: Path): Long? = runCatching { fileSystem.metadataOrNull(path)?.size }.getOrNull()

    private companion object {
        val NETWORK_ERRORS = setOf(
            NSURLErrorNotConnectedToInternet, NSURLErrorNetworkConnectionLost, NSURLErrorTimedOut,
            NSURLErrorCannotConnectToHost, NSURLErrorCannotFindHost, NSURLErrorDNSLookupFailed,
            NSURLErrorInternationalRoamingOff, NSURLErrorDataNotAllowed, NSURLErrorCallIsActive,
            -997L, // NSURLErrorBackgroundSessionWasDisconnected
        )
    }
}

internal sealed interface SessionEvent {
    val name: String

    data class Written(override val name: String, val total: Long) : SessionEvent
    data class Finished(override val name: String, val kept: Boolean) : SessionEvent
    data class Failed(override val name: String, val domain: String?, val code: Long) : SessionEvent
}

/** The session delegate. Runs on the session's serial delegate queue. */
private class DownloadSessionDelegate(
    private val place: (name: String, location: NSURL, status: Long) -> Boolean,
    private val keepResume: (name: String, data: NSData) -> Unit,
    private val emit: (SessionEvent) -> Unit,
) : NSObject(), NSURLSessionDownloadDelegateProtocol {

    override fun URLSession(session: NSURLSession, downloadTask: NSURLSessionDownloadTask, didFinishDownloadingToURL: NSURL) {
        val name = downloadTask.taskDescription ?: return
        val status = (downloadTask.response as? NSHTTPURLResponse)?.statusCode ?: 0L
        emit(SessionEvent.Finished(name, kept = place(name, didFinishDownloadingToURL, status)))
    }

    override fun URLSession(
        session: NSURLSession,
        downloadTask: NSURLSessionDownloadTask,
        didWriteData: Long,
        totalBytesWritten: Long,
        totalBytesExpectedToWrite: Long,
    ) {
        val name = downloadTask.taskDescription ?: return
        emit(SessionEvent.Written(name, totalBytesWritten))
    }

    override fun URLSession(
        session: NSURLSession,
        downloadTask: NSURLSessionDownloadTask,
        didResumeAtOffset: Long,
        expectedTotalBytes: Long,
    ) {
        val name = downloadTask.taskDescription ?: return
        emit(SessionEvent.Written(name, didResumeAtOffset))
    }

    override fun URLSession(session: NSURLSession, task: NSURLSessionTask, didCompleteWithError: NSError?) {
        val error = didCompleteWithError ?: return // success: didFinishDownloadingToURL already reported it
        val name = task.taskDescription ?: return
        (error.userInfo[NSURLSessionDownloadTaskResumeData] as? NSData)?.let { keepResume(name, it) }
        emit(SessionEvent.Failed(name, error.domain, error.code))
    }

    override fun URLSessionDidFinishEventsForBackgroundURLSession(session: NSURLSession) {
        dispatch_async(dispatch_get_main_queue()) { BackgroundDownloadEvents.eventsDelivered() }
    }
}
