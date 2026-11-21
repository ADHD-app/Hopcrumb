package app.hopcrumb.ai.provider.local

import app.hopcrumb.core.domain.model.ModelFailure
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import okio.FileSystem
import okio.Path

/** One implementation per channel (plan §6.8). Transport only; [ModelManager] owns the state machine and verification. */
interface ModelDelivery {
    /** Cold; ends after [DeliveryEvent.Delivered] or [DeliveryEvent.Failed]. Cancelling the collector stops it. */
    fun fetch(entry: ModelManifestEntry, wifiOnly: Boolean): Flow<DeliveryEvent>
    suspend fun pause()
    suspend fun resume()
    suspend fun cancel()

    /** Frees the space of [entry] (file, pack). */
    suspend fun remove(entry: ModelManifestEntry)

    /** Path if the file is already on the device (unverified). */
    suspend fun locate(entry: ModelManifestEntry): String?

    /**
     * True when the store, not the app, owns the file (Play AI packs): it can arrive or be replaced while the app is
     * not running (an app update brings the pack with it), so the persisted state is only a cache and [ModelManager]
     * adopts a file it finds at start ([ModelManager.reconcile]).
     */
    val storeManaged: Boolean get() = false
}

sealed interface DeliveryEvent {
    data class Progress(val bytes: Long, val total: Long) : DeliveryEvent
    data object WaitingForWifi : DeliveryEvent

    /** Play's mobile-data dialog. */
    data object NeedsUserConfirmation : DeliveryEvent
    data class Delivered(val path: String) : DeliveryEvent
    data class Failed(val reason: ModelFailure) : DeliveryEvent
}

/**
 * Channel E (plan §6.8): debug side-load. Waits for `entry.fileName` to appear in one of [searchDirs] (the first is
 * `AppPaths.modelsDir`) and delivers it once its size reaches `entry.sizeBytes`. Nothing is downloaded. The file is
 * then verified by [ModelManager] like any other channel (size + SHA-256).
 *
 * Android debug build: see docs/spikes/RESULTS.md (S1 "Side-loading a GGUF") for the `adb push` + `run-as` commands.
 */
class DebugModelDelivery(
    private val searchDirs: List<Path>,
    private val fileSystem: FileSystem,
    private val pollIntervalMs: Long = 2_000L,
    private val maxWaitMs: Long = 15 * 60_000L,
) : ModelDelivery {

    override fun fetch(entry: ModelManifestEntry, wifiOnly: Boolean): Flow<DeliveryEvent> = flow {
        var waited = 0L
        var lastSize = -1L
        while (true) {
            val found = find(entry)
            val size = found?.let { sizeOf(it) } ?: 0L
            if (size != lastSize) emit(DeliveryEvent.Progress(size.coerceAtMost(entry.sizeBytes), entry.sizeBytes))
            if (found != null && size >= entry.sizeBytes) {
                emit(DeliveryEvent.Delivered(found.toString()))
                return@flow
            }
            lastSize = size
            if (waited >= maxWaitMs) {
                emit(DeliveryEvent.Failed(ModelFailure.UNKNOWN))
                return@flow
            }
            delay(pollIntervalMs)
            waited += pollIntervalMs
        }
    }

    override suspend fun pause() = Unit
    override suspend fun resume() = Unit
    override suspend fun cancel() = Unit

    override suspend fun remove(entry: ModelManifestEntry) {
        searchDirs.forEach { dir -> runCatching { fileSystem.delete(dir / entry.fileName, mustExist = false) } }
    }

    override suspend fun locate(entry: ModelManifestEntry): String? = find(entry)?.toString()

    private fun find(entry: ModelManifestEntry): Path? =
        searchDirs.map { it / entry.fileName }.firstOrNull { runCatching { fileSystem.exists(it) }.getOrDefault(false) }

    private fun sizeOf(path: Path): Long = runCatching { fileSystem.metadata(path).size }.getOrNull() ?: 0L
}
