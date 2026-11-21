package app.hopcrumb.ai.provider.local

import app.hopcrumb.core.domain.model.LocalModel
import app.hopcrumb.core.domain.model.LocalModelStatus
import app.hopcrumb.core.domain.port.AiStatusRepository
import app.hopcrumb.core.domain.port.ModelDownloadNotice
import app.hopcrumb.core.domain.port.ModelDownloadNotice.Phase
import app.hopcrumb.core.domain.port.ModelDownloadSurface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Process-lifetime bridge from [ModelManager.state] to the system download surface (Android notification) and to
 * tier resolution: when a download finishes the active tier re-resolves at once, so the next breakdown uses LOCAL.
 */
class ModelDownloadObserver(
    private val manager: ModelManager,
    private val surface: ModelDownloadSurface?,
    private val aiStatus: () -> AiStatusRepository?,
    private val scope: CoroutineScope,
    /**
     * True when the store shows the transfer itself (Play AI packs: the Play Store's "Additional file for Hopcrumb"
     * notification). The app then shows no transfer progress of its own, only checking, ready and failed.
     */
    private val storeShowsProgress: Boolean = false,
) {
    private var job: Job? = null

    fun start() {
        if (job != null) return
        job = scope.launch {
            // Restores the persisted state first and restarts a download the last process lost mid-transfer (killed,
            // rebooted, force-stopped); one the user paused stays paused and shows Resume.
            runCatchingNonCancel { manager.resumeInterrupted() }
            var previous: LocalModelStatus? = null
            combine(manager.state, manager.verifiedBytes, ::Pair).collect { (model, verified) ->
                val notice = downloadNotice(previous, model, verified, storeShowsProgress)
                runCatchingNonCancel { surface?.render(notice) }
                if (notice == ModelDownloadNotice.Finished) runCatchingNonCancel { aiStatus()?.refresh() }
                previous = model.status
            }
        }
    }
}

/**
 * Maps one model state to what the download surface shows. [previous] is the status seen just before in this process
 * (null for the first value): an INSTALLED or FAILED state restored at app start shows nothing, so a stale "ready" or
 * "stopped" notification never reappears after a restart. With [storeShowsProgress] the queued, downloading and paused
 * states show nothing, because the store's own notification already shows that transfer (no duplicate).
 */
fun downloadNotice(
    previous: LocalModelStatus?,
    model: LocalModel,
    verifiedBytes: Long = 0L,
    storeShowsProgress: Boolean = false,
): ModelDownloadNotice {
    val total = model.sizeBytes ?: 0L
    fun active(phase: Phase, bytes: Long = model.downloadedBytes) =
        ModelDownloadNotice.Active(phase, bytes.coerceIn(0L, total.coerceAtLeast(0L)), total)
    val wasActive = previous in TRANSFER_STATES
    if (storeShowsProgress && model.status in STORE_SHOWN_STATES) return ModelDownloadNotice.Hidden
    return when (model.status) {
        LocalModelStatus.QUEUED -> active(Phase.QUEUED)
        LocalModelStatus.DOWNLOADING -> active(Phase.DOWNLOADING)
        // A pause restored at app start (no transfer survives process death) still shows, with Resume.
        LocalModelStatus.PAUSED -> active(Phase.PAUSED)
        // The bytes checked so far ([ModelManager.verifiedBytes]), not the bytes downloaded.
        LocalModelStatus.VERIFYING -> active(Phase.VERIFYING, verifiedBytes)
        LocalModelStatus.INSTALLED -> if (wasActive) ModelDownloadNotice.Finished else ModelDownloadNotice.Hidden
        LocalModelStatus.FAILED -> if (wasActive) ModelDownloadNotice.Failed(model.failure) else ModelDownloadNotice.Hidden
        LocalModelStatus.NOT_INSTALLED, LocalModelStatus.NOT_ELIGIBLE -> ModelDownloadNotice.Hidden
    }
}

private val TRANSFER_STATES = setOf(
    LocalModelStatus.QUEUED, LocalModelStatus.DOWNLOADING, LocalModelStatus.PAUSED, LocalModelStatus.VERIFYING,
)

/** Shown by the store's own notification when [ModelDownloadObserver.storeShowsProgress]. */
private val STORE_SHOWN_STATES = setOf(LocalModelStatus.QUEUED, LocalModelStatus.DOWNLOADING, LocalModelStatus.PAUSED)
