package app.hopcrumb.ai.provider.local

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath

/**
 * Wraps a store delivery (Play AI packs) so that an app update never downloads the model again. Play updates every
 * installed pack together with the app, and on the Pixel 6a it re-downloaded the unchanged 731 MB pack on three of
 * four updates (docs/spikes/RESULTS.md). So once the store has delivered the file, it is moved (a rename, same
 * partition, no extra space) into [dir], app-owned storage, and the pack is removed from the store; a pack the store no
 * longer considers installed is not part of later app updates. A new model version is a new manifest entry, fetched
 * from the store again.
 *
 * If the move fails the store's file is used where it is, as before.
 */
class DetachingStoreDelivery(
    private val store: ModelDelivery,
    private val dir: Path,
    private val fileSystem: FileSystem,
) : ModelDelivery {

    /** The store still delivers new files, and [locate] still finds one it installed by itself. */
    override val storeManaged: Boolean get() = store.storeManaged

    override fun fetch(entry: ModelManifestEntry, wifiOnly: Boolean): Flow<DeliveryEvent> = flow {
        owned(entry)?.let {
            emit(DeliveryEvent.Delivered(it.toString()))
            return@flow
        }
        store.fetch(entry, wifiOnly).collect { event ->
            emit(if (event is DeliveryEvent.Delivered) DeliveryEvent.Delivered(detach(entry, event.path)) else event)
        }
    }

    override suspend fun pause() = store.pause()
    override suspend fun resume() = store.resume()
    override suspend fun cancel() = store.cancel()

    override suspend fun remove(entry: ModelManifestEntry) {
        runCatching { fileSystem.delete(target(entry)) }
        runCatching { fileSystem.delete(target(entry).parent!!) }
        store.remove(entry)
    }

    /** The app-owned file; else a file the store holds (for example installed by an app update), detached first. */
    override suspend fun locate(entry: ModelManifestEntry): String? {
        owned(entry)?.let { return it.toString() }
        val inStore = store.locate(entry) ?: return null
        return detach(entry, inStore)
    }

    /** Per version, so a file left from an older model is never taken for a newer one. */
    private fun target(entry: ModelManifestEntry): Path = dir / "${entry.id}-v${entry.version}" / entry.fileName

    private fun owned(entry: ModelManifestEntry): Path? =
        target(entry).takeIf { runCatching { fileSystem.metadataOrNull(it)?.size }.getOrNull() == entry.sizeBytes }

    /** Returns the path to use: the app-owned one once moved, else [storePath] unchanged. */
    private suspend fun detach(entry: ModelManifestEntry, storePath: String): String {
        val target = target(entry)
        val moved = runCatching {
            fileSystem.createDirectories(target.parent!!)
            fileSystem.atomicMove(storePath.toPath(), target)
        }.isSuccess
        if (!moved) return storePath
        // The file is out of the pack; removing the pack frees nothing more but takes it out of later app updates.
        runCatchingNonCancel { store.remove(entry) }
        return target.toString()
    }
}
