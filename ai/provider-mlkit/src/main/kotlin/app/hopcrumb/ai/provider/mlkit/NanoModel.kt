package app.hopcrumb.ai.provider.mlkit

import kotlinx.coroutines.flow.Flow

/**
 * The part of ML Kit `GenerativeModel` the provider uses, behind our own types so [MlKitNanoProvider] is testable on the
 * host without AICore. Production: [MlKitNanoModel]. Every failure is a [NanoError] carrying the numeric ML Kit code.
 */
interface NanoModel {
    /** ML Kit `FeatureStatus` int: 0 UNAVAILABLE, 1 DOWNLOADABLE, 2 DOWNLOADING, 3 AVAILABLE. */
    suspend fun checkStatus(): Int

    /** `getBaseModelName()`, e.g. "nano-v3…" (exact strings recorded in S2). */
    suspend fun baseModelName(): String?

    /** `getTokenLimit()` (input + output). */
    suspend fun tokenLimit(): Int?

    /** `isCachingFeatureAvailable()`: whether `promptPrefix` is honoured (Feature.PREFIX_CACHING). */
    suspend fun isPrefixCachingAvailable(): Boolean

    /** `download()`; cold. */
    fun download(): Flow<NanoDownload>

    /** `warmup()`. */
    suspend fun warmup()

    /** `generateContentStream(request)`: text deltas of candidate 0. Cancelling the collector stops inference. */
    fun generateStream(request: NanoRequest): Flow<String>

    fun close()
}

/** One request in the D-15/D-16 form: one text block, optional cached prefix, no `SystemInstruction`. */
data class NanoRequest(
    val text: String,
    /** `PromptPrefix(text)`; null when prefix caching is unavailable (then [text] holds prefix + request). */
    val promptPrefix: String?,
    val temperature: Float,
    val maxOutputTokens: Int,
    val candidateCount: Int = 1,
)

sealed interface NanoDownload {
    data class Started(val bytesToDownload: Long) : NanoDownload
    data class Progress(val totalBytesDownloaded: Long) : NanoDownload
    data object Completed : NanoDownload
    data class Failed(val error: NanoError) : NanoDownload
}

/** A `GenAiException` (or any failure inside ML Kit) with its numeric `errorCode`. */
class NanoError(val code: Int, message: String?, cause: Throwable? = null) : Exception(message, cause)
