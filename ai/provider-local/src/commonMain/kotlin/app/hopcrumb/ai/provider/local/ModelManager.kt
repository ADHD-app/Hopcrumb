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

    /** App start: file still there? state consistent? manifest version changed? Idempotent. */
    suspend fun reconcile()

    suspend fun recordTokensPerSecond(value: Float)
}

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

    private var job: Job? = null
    private var activeEntry: ModelManifestEntry? = null
    private var wifiOnly = true

    /** The model that was INSTALLED when a new download started; restored on cancel, removed after the new one verifies. */
    private var previous: LocalModel? = null
    private var reconciled = false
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
        runCatchingNonCancel { delivery.pause() }
        publish(_state.value.copy(status = LocalModelStatus.PAUSED))
    }

    override suspend fun resume() = mutex.withLock {
        val s = _state.value
        val retryable = s.status == LocalModelStatus.PAUSED ||
            (s.status == LocalModelStatus.FAILED && s.failure == ModelFailure.NO_NETWORK)
        if (!retryable) return@withLock
        val entry = activeEntry ?: manifest.byId(s.modelId) ?: return@withLock publish(NOT_INSTALLED)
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
            if (reconciled) return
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
                // No transfer survives process death: DOWNLOADING with no active transfer → PAUSED.
                LocalModelStatus.QUEUED, LocalModelStatus.DOWNLOADING, LocalModelStatus.VERIFYING ->
                    if (entry == null) NOT_INSTALLED else persisted.copy(status = LocalModelStatus.PAUSED)
                LocalModelStatus.PAUSED, LocalModelStatus.FAILED -> if (entry == null) NOT_INSTALLED else persisted
                LocalModelStatus.NOT_ELIGIBLE, LocalModelStatus.NOT_INSTALLED -> NOT_INSTALLED
            }
            if (repaired.status == LocalModelStatus.PAUSED || repaired.status == LocalModelStatus.FAILED) activeEntry = entry
            publish(repaired)
        }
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
        sha256Hex(path) == expected
    }

    /** Streams the file through Okio SHA-256 (plan §6.8). */
    private fun sha256Hex(path: String): String? = runCatching {
        val hashing = HashingSink.sha256(blackholeSink())
        fileSystem.source(path.toPath()).buffer().use { src -> hashing.buffer().use { it.writeAll(src) } }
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
    }
}

internal suspend fun <T> runCatchingNonCancel(block: suspend () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (_: Throwable) {
    null
}
