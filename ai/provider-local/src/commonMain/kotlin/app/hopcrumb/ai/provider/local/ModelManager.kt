package app.hopcrumb.ai.provider.local

import app.hopcrumb.ai.core.LocalEligibility
import app.hopcrumb.ai.core.LocalModelSource
import app.hopcrumb.ai.core.LocalTierGate
import app.hopcrumb.core.domain.model.DeviceState
import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.model.LocalModel
import app.hopcrumb.core.domain.model.LocalModelStatus
import app.hopcrumb.core.domain.model.ModelFailure
import app.hopcrumb.core.domain.port.DeviceInfo
import app.hopcrumb.core.domain.port.DeviceStateRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.FileSystem
import okio.HashingSink
import okio.Path.Companion.toPath
import okio.blackholeSink
import okio.buffer
import okio.use

/** Plan §6.2 / §6.8. [state] is also the `:ai:core` [LocalModelSource] (Settings model card, tier resolution). */
interface ModelManager : LocalModelSource {
    override val state: StateFlow<LocalModel>

    /** NotEligible(reason) | Eligible(recommended, smallerOption?) — the RAM gate of plan §6.3.2. */
    fun eligibility(): LocalEligibility

    suspend fun startDownload(modelId: String, wifiOnly: Boolean)
    suspend fun pause()
    suspend fun resume()
    suspend fun cancel()

    /** Frees the space at once; the tier re-resolves. The caller unloads the engine first. */
    suspend fun delete()

    /** Non-null only for an INSTALLED, verified file whose byte length still matches (re-checked at each call). */
    suspend fun installedModelPath(): String?

    /** The manifest entry of the installed model, or null. */
    fun installedEntry(): ModelManifestEntry?

    /**
     * App start: file still there? state consistent? manifest version changed? Idempotent. Later calls only look for a
     * model the store installed by itself while the state is NOT_INSTALLED ([ModelDelivery.storeManaged]).
     */
    suspend fun reconcile()

    /**
     * Reconciles, then restarts a download that the process lost while it was queued, transferring or verifying
     * (process death, reboot, force-stop); a download the user paused stays paused. Idempotent: later calls only
     * report. Returns true when a download is queued, running or verifying afterwards.
     */
    suspend fun resumeInterrupted(): Boolean

    suspend fun recordTokensPerSecond(value: Float)

    /**
     * Bytes of the downloaded file checked so far while the state is VERIFYING; 0 otherwise. Not persisted. Lets the
     * download surface keep moving during a long SHA-256 check (iOS ends a background task whose progress stalls).
     */
    val verifiedBytes: StateFlow<Long> get() = NO_VERIFY_PROGRESS
}

private val NO_VERIFY_PROGRESS: StateFlow<Long> = MutableStateFlow(0L).asStateFlow()

/** Runs the one-off speed check after INSTALLED (implemented by [LocalLlmProvider]). */
fun interface ModelSpeedProbe {
    suspend fun measure(modelPath: String): Float?
}

/**
 * Common [ModelManager] (plan §6.8):
 * ```
 * NOT_INSTALLED ─Download─► QUEUED ─► DOWNLOADING ◄─Resume─ PAUSED
 * DOWNLOADING ─Pause / network lost─► PAUSED
 * DOWNLOADING ─Delivered(path)─► VERIFYING ─size and SHA-256 ok─► INSTALLED ─Delete─► NOT_INSTALLED
 * VERIFYING ─mismatch─► delete file ─► FAILED(CHECKSUM_MISMATCH)        any ─no space─► FAILED(NO_SPACE)
 * FAILED ─Try again─► QUEUED
 * ```
 * State is persisted in `device_state` ([store]) on every status change and every 5 % of progress, so it survives
 * process death; [reconcile] repairs it at start. Downloads run in [scope]; callers return at once (AC-F1-6).
 */
class DefaultModelManager(
    private val manifest: ModelManifest,
    private val delivery: ModelDelivery,
    private val fileSystem: FileSystem,
    private val device: DeviceInfo,
    private val localTierEnabled: Boolean,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
    private val clock: () -> EpochMs,
    private val store: DeviceStateRepository? = null,
    private val speedProbe: ModelSpeedProbe? = null,
    /** Debug side-load only: accept an entry with an unknown SHA-256 after the size check. */
    private val allowUnknownChecksum: Boolean = false,
) : ModelManager {

    private val mutex = Mutex()
    private val _state = MutableStateFlow(
        if (localTierEnabled) NOT_INSTALLED else NOT_INSTALLED.copy(status = LocalModelStatus.NOT_ELIGIBLE),
    )
    override val state: StateFlow<LocalModel> = _state.asStateFlow()

    private val _verifiedBytes = MutableStateFlow(0L)
    override val verifiedBytes: StateFlow<Long> = _verifiedBytes.asStateFlow()

    private var job: Job? = null
    private var activeEntry: ModelManifestEntry? = null
    private var wifiOnly = true

    /** The model that was INSTALLED when a new download started; restored on cancel, removed after the new one verifies. */
    private var previous: LocalModel? = null
    private var reconciled = false

    /** Set by [reconcile] when the persisted state was a transfer that no longer runs; consumed by [resumeInterrupted]. */
    private var interrupted = false
    private var lastPersisted: LocalModel? = null

    override fun eligibility(): LocalEligibility = LocalTierGate.eligibility(device, localTierEnabled)

    override suspend fun startDownload(modelId: String, wifiOnly: Boolean) {
        reconcile()
        mutex.withLock {
            val entry = manifest.byId(modelId) ?: throw IllegalArgumentException("Unknown model $modelId")
            val s = _state.value
            if (s.status in ACTIVE && s.modelId == modelId) return
            if (s.status == LocalModelStatus.INSTALLED && s.modelId == modelId) return
            check(eligibility() is LocalEligibility.Eligible) { "LOCAL is not available on this device" }
            check(device.totalRamBytes >= entry.minTotalRamBytes) { "$modelId needs more memory than this device has" }
            job?.cancel()
            previous = s.takeIf { it.status == LocalModelStatus.INSTALLED } ?: previous
            activeEntry = entry
            this.wifiOnly = wifiOnly
            if (!LocalTierGate.canDownload(device, entry.sizeBytes)) {
                publish(entry.model(LocalModelStatus.FAILED, failure = ModelFailure.NO_SPACE))
                return
            }
            publish(entry.model(LocalModelStatus.QUEUED))
            launchFetch(entry, wifiOnly)
        }
    }

    override suspend fun pause() = mutex.withLock {
        if (_state.value.status !in setOf(LocalModelStatus.QUEUED, LocalModelStatus.DOWNLOADING)) return@withLock
        job?.cancel()
        job = null
        interrupted = false
        runCatchingNonCancel { delivery.pause() }
        publish(_state.value.copy(status = LocalModelStatus.PAUSED))
    }

    override suspend fun resume() = mutex.withLock { resumeLocked() }

    override suspend fun resumeInterrupted(): Boolean {
        reconcile()
        return mutex.withLock {
            if (interrupted) {
                interrupted = false
                if (_state.value.status == LocalModelStatus.PAUSED) resumeLocked()
            }
            _state.value.status in ACTIVE
        }
    }

    /** Must hold [mutex]. */
    private suspend fun resumeLocked() {
        val s = _state.value
        val retryable = s.status == LocalModelStatus.PAUSED ||
            (s.status == LocalModelStatus.FAILED && s.failure == ModelFailure.NO_NETWORK)
        if (!retryable) return
        val entry = activeEntry ?: manifest.byId(s.modelId) ?: return publish(NOT_INSTALLED)
        interrupted = false
        activeEntry = entry
        runCatchingNonCancel { delivery.resume() }
        publish(s.copy(status = LocalModelStatus.QUEUED, failure = null))
        launchFetch(entry, wifiOnly)
    }

    override suspend fun cancel() = mutex.withLock {
        if (_state.value.status !in ACTIVE + LocalModelStatus.PAUSED) return@withLock
        job?.cancel()
        job = null
        runCatchingNonCancel { delivery.cancel() }
        activeEntry = null
        publish(previous ?: NOT_INSTALLED)
        previous = null
    }

    override suspend fun delete() = mutex.withLock {
        job?.cancel()
        job = null
        runCatchingNonCancel { delivery.cancel() }
        listOfNotNull(manifest.byId(_state.value.modelId), activeEntry, manifest.byId(previous?.modelId))
            .distinct()
            .forEach { removeFiles(it) }
        activeEntry = null
        previous = null
        publish(NOT_INSTALLED)
    }

    override suspend fun installedModelPath(): String? {
        reconcile()
        val s = _state.value
        if (s.status != LocalModelStatus.INSTALLED) return null
        val entry = manifest.byId(s.modelId) ?: return null
        val path = runCatchingNonCancel { delivery.locate(entry) }
        if (path != null && withContext(io) { sizeOf(path) } == entry.sizeBytes) return path
        // The file vanished or was truncated: a truncated GGUF can crash the native loader (plan §6.6.5).
        mutex.withLock { if (_state.value == s) publish(NOT_INSTALLED) }
        return null
    }

    override fun installedEntry(): ModelManifestEntry? =
        _state.value.takeIf { it.status == LocalModelStatus.INSTALLED }?.let { manifest.byId(it.modelId) }

    override suspend fun reconcile() {
        mutex.withLock {
            if (reconciled) {
                // Play can finish installing a pack after this process first looked (an app update installs the
                // pack after the app itself), so a later look adopts it without a restart.
                if (delivery.storeManaged && job?.isActive != true && _state.value.status == LocalModelStatus.NOT_INSTALLED) {
                    adoptStoreFileLocked()
                }
                return
            }
            reconciled = true
            if (!localTierEnabled) return publish(_state.value.copy(status = LocalModelStatus.NOT_ELIGIBLE))
            val persisted = runCatchingNonCancel { store?.state?.first()?.localModel } ?: _state.value
            val entry = manifest.byId(persisted.modelId)
            val repaired = when (persisted.status) {
                LocalModelStatus.INSTALLED -> when {
                    entry == null || entry.version != persisted.version -> NOT_INSTALLED
                    !fileMatches(entry) -> NOT_INSTALLED
                    else -> persisted
                }
                // No transfer survives process death: DOWNLOADING with no active transfer → PAUSED, marked as
                // interrupted so resumeInterrupted() restarts it (the user did not pause it).
                LocalModelStatus.QUEUED, LocalModelStatus.DOWNLOADING, LocalModelStatus.VERIFYING ->
                    if (entry == null) NOT_INSTALLED else persisted.copy(status = LocalModelStatus.PAUSED).also { interrupted = true }
                LocalModelStatus.PAUSED, LocalModelStatus.FAILED -> if (entry == null) NOT_INSTALLED else persisted
                LocalModelStatus.NOT_ELIGIBLE, LocalModelStatus.NOT_INSTALLED -> NOT_INSTALLED
            }
            if (repaired.status == LocalModelStatus.PAUSED || repaired.status == LocalModelStatus.FAILED) activeEntry = entry
            publish(repaired)
            if (repaired.status == LocalModelStatus.NOT_INSTALLED && delivery.storeManaged) adoptStoreFileLocked()
        }
    }

    /**
     * Must hold [mutex]. The store may hold a model file the app has not recorded: Play finished the pack while the
     * app was not running, or an app update re-installed it after the app had already seen it missing. Takes the
     * first one this device may run through the usual Delivered → VERIFYING (size + SHA-256) → INSTALLED path; fetch
     * finds the file at once, so nothing is downloaded.
     */
    private suspend fun adoptStoreFileLocked() {
        val eligible = eligibility() as? LocalEligibility.Eligible ?: return
        val entry = listOfNotNull(eligible.recommended, eligible.smallerOption)
            .map(manifest::entry)
            .filter { device.totalRamBytes >= it.minTotalRamBytes }
            .firstOrNull { fileMatches(it) } ?: return
        activeEntry = entry
        publish(entry.model(LocalModelStatus.QUEUED))
        launchFetch(entry, wifiOnly = true)
    }

    override suspend fun recordTokensPerSecond(value: Float) = mutex.withLock {
        val s = _state.value
        if (s.status == LocalModelStatus.INSTALLED) publish(s.copy(measuredTokensPerSec = value))
    }

    // ── internals ──────────────────────────────────────────────────────────────────────────────────────────────────

    /** Must hold [mutex]. */
    private fun launchFetch(entry: ModelManifestEntry, wifiOnly: Boolean) {
        job = scope.launch {
            try {
                delivery.fetch(entry, wifiOnly).collect { event -> onEvent(entry, event) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                mutex.withLock { if (activeEntry == entry) publish(entry.model(LocalModelStatus.FAILED, failure = ModelFailure.UNKNOWN)) }
            }
        }
    }

    private suspend fun onEvent(entry: ModelManifestEntry, event: DeliveryEvent) {
        when (event) {
            is DeliveryEvent.Progress -> update(entry) {
                entry.model(LocalModelStatus.DOWNLOADING, downloaded = event.bytes)
            }
            DeliveryEvent.WaitingForWifi, DeliveryEvent.NeedsUserConfirmation -> update(entry) {
                _state.value.copy(status = LocalModelStatus.QUEUED)
            }
            is DeliveryEvent.Failed -> update(entry) { entry.model(LocalModelStatus.FAILED, failure = event.reason) }
            is DeliveryEvent.Delivered -> {
                update(entry) { entry.model(LocalModelStatus.VERIFYING, downloaded = entry.sizeBytes) }
                val ok = verify(event.path, entry)
                if (!ok) {
                    runCatchingNonCancel { fileSystem.delete(event.path.toPath(), mustExist = false) }
                    removeFiles(entry)
                    update(entry) { entry.model(LocalModelStatus.FAILED, failure = ModelFailure.CHECKSUM_MISMATCH) }
                    return
                }
                val old = previous
                update(entry) {
                    entry.model(LocalModelStatus.INSTALLED, downloaded = entry.sizeBytes).copy(installedAt = clock())
                }
                // A new model version: delete the old file only after the new one verified (plan §6.8).
                manifest.byId(old?.modelId)?.takeIf { it.fileName != entry.fileName }?.let { removeFiles(it) }
                previous = null
                speedProbe?.let { probe ->
                    scope.launch { runCatchingNonCancel { probe.measure(event.path) }?.let { recordTokensPerSecond(it) } }
                }
            }
        }
    }

    /** Applies [next] only while [entry] is still the active download (a pause or cancel may have won the race). */
    private suspend fun update(entry: ModelManifestEntry, next: () -> LocalModel) = mutex.withLock {
        if (activeEntry == entry) publish(next())
    }

    private suspend fun verify(path: String, entry: ModelManifestEntry): Boolean = withContext(io) {
        if (sizeOf(path) != entry.sizeBytes) return@withContext false
        val expected = entry.sha256?.lowercase() ?: return@withContext allowUnknownChecksum
        try {
            sha256Hex(path) { _verifiedBytes.value = it } == expected
        } finally {
            _verifiedBytes.value = 0L
        }
    }

    /** Streams the file through Okio SHA-256 (plan §6.8), reporting the bytes hashed every [VERIFY_REPORT_STEP]. */
    private fun sha256Hex(path: String, onProgress: (Long) -> Unit): String? = runCatching {
        val hashing = HashingSink.sha256(blackholeSink())
        fileSystem.source(path.toPath()).buffer().use { src ->
            val chunk = Buffer()
            var hashed = 0L
            var reported = 0L
            while (true) {
                val read = src.read(chunk, VERIFY_CHUNK)
                if (read == -1L) break
                hashing.write(chunk, read)
                hashed += read
                if (hashed - reported >= VERIFY_REPORT_STEP) {
                    reported = hashed
                    onProgress(hashed)
                }
            }
            onProgress(hashed)
        }
        hashing.hash.hex()
    }.getOrNull()

    private suspend fun fileMatches(entry: ModelManifestEntry): Boolean {
        val path = runCatchingNonCancel { delivery.locate(entry) } ?: return false
        return withContext(io) { sizeOf(path) } == entry.sizeBytes
    }

    private fun sizeOf(path: String): Long? = runCatching { fileSystem.metadata(path.toPath()).size }.getOrNull()

    private suspend fun removeFiles(entry: ModelManifestEntry) {
        runCatchingNonCancel { delivery.remove(entry) }
    }

    /** Must hold [mutex]. */
    private suspend fun publish(model: LocalModel) {
        _state.value = model
        val last = lastPersisted
        val size = model.sizeBytes ?: 0L
        val bigStep = last == null || last.status != model.status || last.modelId != model.modelId ||
            last.failure != model.failure || last.measuredTokensPerSec != model.measuredTokensPerSec ||
            size <= 0L || (model.downloadedBytes - last.downloadedBytes) * 20 >= size
        if (!bigStep) return
        lastPersisted = model
        runCatchingNonCancel { store?.setLocalModel(model) }
    }

    private fun ModelManifestEntry.model(
        status: LocalModelStatus,
        downloaded: Long = 0L,
        failure: ModelFailure? = null,
    ): LocalModel = LocalModel(
        status = status,
        modelId = id,
        version = version,
        sizeBytes = sizeBytes,
        downloadedBytes = downloaded,
        sha256 = sha256,
        failure = failure,
        installedAt = null,
        measuredTokensPerSec = null,
    )

    private companion object {
        val NOT_INSTALLED: LocalModel = DeviceState.DEFAULT_LOCAL_MODEL
        val ACTIVE = setOf(LocalModelStatus.QUEUED, LocalModelStatus.DOWNLOADING, LocalModelStatus.VERIFYING)
        const val VERIFY_CHUNK = 1L shl 20
        const val VERIFY_REPORT_STEP = 8L shl 20
    }
}

internal suspend fun <T> runCatchingNonCancel(block: suspend () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (_: Throwable) {
    null
}
