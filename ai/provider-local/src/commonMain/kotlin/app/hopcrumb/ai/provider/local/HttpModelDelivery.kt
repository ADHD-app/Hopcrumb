package app.hopcrumb.ai.provider.local

import app.hopcrumb.core.domain.model.ModelFailure
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import okio.FileSystem
import okio.Path
import okio.buffer
import okio.use

/** The network facts the HTTP channel needs (plan §6.8 "Wi-Fi only"). Implemented per platform in `platformLocalModule`. */
interface NetworkStatus {
    fun isOnline(): Boolean

    /** Wi-Fi, Ethernet or any network the system does not treat as metered (Android) or expensive / constrained (iOS). */
    fun isUnmetered(): Boolean
}

/** Used when no platform implementation is bound (tests, a missing Context). */
object AssumeUnmeteredNetwork : NetworkStatus {
    override fun isOnline(): Boolean = true
    override fun isUnmetered(): Boolean = true
}

/**
 * Plan §6.8 channels B (Android) and D (iOS): a resumable HTTPS download of the model file from the owner's bucket.
 * Common code for both platforms; the engine (OkHttp / Darwin) comes from [createModelHttpClient].
 *
 * - Bytes go to `<dir>/<fileName>.part`. A later fetch continues with `Range: bytes=<offset>-` and `If-Range: <etag>`,
 *   so a pause, a dropped network, process death or a reboot keeps what already arrived. A server that ignores the
 *   range (200) or no longer has the same file (ETag changed) starts the file again.
 * - When every byte is there the part file is moved to `<dir>/<fileName>` atomically and [DeliveryEvent.Delivered]
 *   is emitted; [ModelManager] then checks the size and SHA-256 like for every channel.
 * - Wi-Fi only: waits on a metered network ([DeliveryEvent.WaitingForWifi]) and stops a transfer when the phone moves
 *   to one. Offline for longer than [offlineGiveUpMs], or [retryDelaysMs] failed attempts in a row without progress,
 *   ends in `FAILED(NO_NETWORK)`, which the user (or the next app start) can retry.
 * - Requests carry no cookies, no query parameters and no identifiers; the user agent is generic (plan §6.8).
 * - [urlFor] null (no bucket configured) fails at once; the DI turns the download offer off before that can happen.
 */
class HttpModelDelivery(
    private val urlFor: (ModelManifestEntry) -> String?,
    private val dir: Path,
    private val fileSystem: FileSystem,
    private val client: HttpClient,
    private val network: NetworkStatus = AssumeUnmeteredNetwork,
    private val io: CoroutineDispatcher = Dispatchers.Default,
    private val waitPollMs: Long = 5_000L,
    private val retryDelaysMs: List<Long> = listOf(2_000L, 5_000L, 15_000L, 30_000L),
    private val offlineGiveUpMs: Long = 2 * 60_000L,
    private val progressStepBytes: Long = 512L * 1024,
) : ModelDelivery {

    private var lastEntry: ModelManifestEntry? = null

    override fun fetch(entry: ModelManifestEntry, wifiOnly: Boolean): Flow<DeliveryEvent> = channelFlow {
        lastEntry = entry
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
        var failuresInARow = 0
        while (true) {
            if (!awaitNetwork(wifiOnly)) {
                send(DeliveryEvent.Failed(ModelFailure.NO_NETWORK))
                return@channelFlow
            }
            val outcome = try {
                transfer(entry, url, wifiOnly)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                Outcome.Retry(progressed = false)
            }
            when (outcome) {
                Outcome.Done -> {
                    if (sizeOf(target) != null) fileSystem.delete(target)
                    fileSystem.atomicMove(partOf(entry), target)
                    fileSystem.delete(tagOf(entry), mustExist = false)
                    send(DeliveryEvent.Delivered(target.toString()))
                    return@channelFlow
                }
                Outcome.NeedsUnmetered -> failuresInARow = 0
                is Outcome.Fatal -> {
                    send(DeliveryEvent.Failed(outcome.reason))
                    return@channelFlow
                }
                is Outcome.Retry -> {
                    failuresInARow = if (outcome.progressed) 1 else failuresInARow + 1
                    if (failuresInARow > retryDelaysMs.size) {
                        send(DeliveryEvent.Failed(ModelFailure.NO_NETWORK))
                        return@channelFlow
                    }
                    delay(retryDelaysMs[failuresInARow - 1])
                }
            }
        }
    }.flowOn(io)

    /** Pausing is the manager cancelling the collector; the part file stays for the next fetch. */
    override suspend fun pause() = Unit
    override suspend fun resume() = Unit

    /** The user gave up on this download: drop the partial bytes. */
    override suspend fun cancel() {
        lastEntry?.let { deletePartial(it) }
    }

    override suspend fun remove(entry: ModelManifestEntry) {
        fileSystem.delete(dir / entry.fileName, mustExist = false)
        deletePartial(entry)
    }

    override suspend fun locate(entry: ModelManifestEntry): String? =
        (dir / entry.fileName).takeIf { sizeOf(it) != null }?.toString()

    // ── internals ──────────────────────────────────────────────────────────────────────────────────────────────────

    private sealed interface Outcome {
        data object Done : Outcome
        data object NeedsUnmetered : Outcome
        data class Retry(val progressed: Boolean) : Outcome
        data class Fatal(val reason: ModelFailure) : Outcome
    }

    /** False when the phone stayed offline for [offlineGiveUpMs]. Waits without limit for Wi-Fi when only that is missing. */
    private suspend fun ProducerScope<DeliveryEvent>.awaitNetwork(wifiOnly: Boolean): Boolean {
        var offlineMs = 0L
        var announced = false
        while (true) {
            val online = network.isOnline()
            if (online && (!wifiOnly || network.isUnmetered())) return true
            if (!online) {
                if (offlineMs >= offlineGiveUpMs) return false
                offlineMs += waitPollMs
            } else if (!announced) {
                send(DeliveryEvent.WaitingForWifi)
                announced = true
            }
            delay(waitPollMs)
        }
    }

    private suspend fun ProducerScope<DeliveryEvent>.transfer(
        entry: ModelManifestEntry,
        url: String,
        wifiOnly: Boolean,
    ): Outcome {
        val part = partOf(entry)
        val tag = tagOf(entry)
        var offset = sizeOf(part) ?: 0L
        if (offset > entry.sizeBytes) {
            deletePartial(entry)
            offset = 0L
        }
        if (offset == entry.sizeBytes) return Outcome.Done
        val etag = if (offset > 0L) readTag(tag) else null

        return client.prepareGet(url) {
            header(HttpHeaders.UserAgent, USER_AGENT)
            // A compressed body would break the byte offsets (OkHttp adds gzip to requests without a Range).
            header(HttpHeaders.AcceptEncoding, "identity")
            if (offset > 0L) {
                header(HttpHeaders.Range, "bytes=$offset-")
                etag?.let { header(HttpHeaders.IfRange, it) }
            }
        }.execute { response -> receive(response, entry, offset, wifiOnly) }
    }

    private suspend fun ProducerScope<DeliveryEvent>.receive(
        response: HttpResponse,
        entry: ModelManifestEntry,
        offset: Long,
        wifiOnly: Boolean,
    ): Outcome {
        val part = partOf(entry)
        val tag = tagOf(entry)
        val start: Long = when (val code = response.status.value) {
            206 -> {
                val range = parseContentRange(response.headers[HttpHeaders.ContentRange])
                if (range == null || range.first != offset) {
                    deletePartial(entry)
                    return Outcome.Retry(progressed = false)
                }
                if (range.second != null && range.second != entry.sizeBytes) return wrongFile(entry)
                offset
            }
            200 -> {
                val length = response.headers[HttpHeaders.ContentLength]?.toLongOrNull()
                if (length != null && length != entry.sizeBytes) return wrongFile(entry)
                0L
            }
            // The stored bytes no longer fit the server's file: start again.
            416 -> {
                deletePartial(entry)
                return Outcome.Retry(progressed = false)
            }
            408, 425, 429, in 500..599 -> return Outcome.Retry(progressed = false)
            else -> return Outcome.Fatal(if (code == 404 || code == 410) ModelFailure.UNKNOWN else ModelFailure.NO_NETWORK)
        }
        val newTag = response.headers[HttpHeaders.ETag]?.takeIf { !it.startsWith("W/") }
        if (newTag != null) writeTag(tag, newTag) else fileSystem.delete(tag, mustExist = false)

        var written = start
        val sink = if (start == 0L) fileSystem.sink(part) else fileSystem.appendingSink(part)
        val outcome: Outcome? = sink.buffer().use { out ->
            val body = response.bodyAsChannel()
            val buffer = ByteArray(BUFFER_BYTES)
            var reported = written
            send(DeliveryEvent.Progress(written, entry.sizeBytes))
            while (true) {
                val read = body.readAvailable(buffer, 0, buffer.size)
                if (read == -1) break
                if (read == 0) continue
                if (written + read > entry.sizeBytes) {
                    out.close()
                    return@use wrongFile(entry)
                }
                out.write(buffer, 0, read)
                written += read
                if (written - reported >= progressStepBytes) {
                    out.flush()
                    reported = written
                    send(DeliveryEvent.Progress(written, entry.sizeBytes))
                    if (wifiOnly && !network.isUnmetered()) return@use Outcome.NeedsUnmetered
                }
            }
            null
        }
        if (outcome != null) return outcome
        send(DeliveryEvent.Progress(written, entry.sizeBytes))
        return if (written == entry.sizeBytes) Outcome.Done else Outcome.Retry(progressed = written > start)
    }

    /** The server's file has a different length than the manifest: never write past it, never keep it. */
    private fun wrongFile(entry: ModelManifestEntry): Outcome {
        deletePartial(entry)
        return Outcome.Fatal(ModelFailure.CHECKSUM_MISMATCH)
    }

    private fun partOf(entry: ModelManifestEntry): Path = dir / "${entry.fileName}.part"
    private fun tagOf(entry: ModelManifestEntry): Path = dir / "${entry.fileName}.etag"

    private fun deletePartial(entry: ModelManifestEntry) {
        runCatching { fileSystem.delete(partOf(entry), mustExist = false) }
        runCatching { fileSystem.delete(tagOf(entry), mustExist = false) }
    }

    private fun readTag(path: Path): String? = runCatching { fileSystem.read(path) { readUtf8() }.trim() }
        .getOrNull()?.takeIf { it.isNotEmpty() }

    private fun writeTag(path: Path, value: String) {
        runCatching { fileSystem.write(path) { writeUtf8(value) } }
    }

    private fun sizeOf(path: Path): Long? = runCatching { fileSystem.metadataOrNull(path)?.size }.getOrNull()

    internal companion object {
        /** Generic on purpose: no app version, device or OS (plan §6.8). */
        const val USER_AGENT = "ModelDownloader/1"
        const val BUFFER_BYTES = 64 * 1024

        /** `bytes <first>-<last>/<total|*>` → (first, total or null). */
        fun parseContentRange(value: String?): Pair<Long, Long?>? {
            val m = value?.trim()?.let { Regex("""bytes\s+(\d+)-(\d+)/(\d+|\*)""").matchEntire(it) } ?: return null
            return m.groupValues[1].toLong() to m.groupValues[3].toLongOrNull()
        }

        /** `<base>/<fileName>`; a manifest `Http` source wins over the configured folder. */
        fun urlFor(entry: ModelManifestEntry, baseUrl: String?): String? =
            entry.sources.filterIsInstance<ModelSource.Http>().firstOrNull()?.url
                ?: baseUrl?.trim()?.takeIf { it.isNotEmpty() }?.let { "${it.trimEnd('/')}/${entry.fileName}" }
    }
}
