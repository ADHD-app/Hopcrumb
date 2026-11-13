package app.hopcrumb.ai.provider.mlkit

import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.PromptPrefix
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull

/**
 * [NanoModel] over ML Kit `com.google.mlkit:genai-prompt:1.0.0-beta5`. Signatures confirmed with `javap` on the AAR
 * (see docs/spikes/RESULTS.md, S2 "API surface"):
 * - `GenerativeModel` suspend funs `checkStatus(): Int`, `getBaseModelName(): String`, `getTokenLimit(): Int`,
 *   `isCachingFeatureAvailable(): Boolean`, `warmup()`; `download(): Flow<DownloadStatus>`;
 *   `generateContentStream(GenerateContentRequest): Flow<GenerateContentResponse>`; `close()`.
 * - `generateContentRequest(TextPart) { temperature; topK; seed; candidateCount; maxOutputTokens; promptPrefix }`.
 *
 * Created through `Generation.getClient()` (default config = release stage STABLE; never PREVIEW).
 */
class MlKitNanoModel(private val model: GenerativeModel) : NanoModel {

    override suspend fun checkStatus(): Int = call { model.checkStatus() }

    override suspend fun baseModelName(): String? = call { model.getBaseModelName() }

    override suspend fun tokenLimit(): Int? = call { model.getTokenLimit() }

    override suspend fun isPrefixCachingAvailable(): Boolean = call { model.isCachingFeatureAvailable() }

    override fun download(): Flow<NanoDownload> = model.download()
        .map { s ->
            when (s) {
                is DownloadStatus.DownloadStarted -> NanoDownload.Started(s.bytesToDownload)
                is DownloadStatus.DownloadProgress -> NanoDownload.Progress(s.totalBytesDownloaded)
                is DownloadStatus.DownloadCompleted -> NanoDownload.Completed
                is DownloadStatus.DownloadFailed -> NanoDownload.Failed(NanoError(s.e.errorCode, s.e.message, s.e))
                else -> NanoDownload.Progress(0L)
            }
        }
        .catch { e -> throw e.toNanoError() }

    override suspend fun warmup() = call { model.warmup() }

    override fun generateStream(request: NanoRequest): Flow<String> {
        val mlRequest = generateContentRequest(TextPart(request.text)) {
            temperature = request.temperature // topK stays at the default (3)
            maxOutputTokens = request.maxOutputTokens
            candidateCount = request.candidateCount
            request.promptPrefix?.let { promptPrefix = PromptPrefix(it) }
        }
        return model.generateContentStream(mlRequest)
            .mapNotNull { response -> response.candidates.firstOrNull()?.text?.takeIf { it.isNotEmpty() } }
            .catch { e -> throw e.toNanoError() }
    }

    override fun close() = model.close()

    private suspend fun <T> call(block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        throw e.toNanoError()
    }
}

private fun Throwable.toNanoError(): Throwable = when (this) {
    is CancellationException, is NanoError -> this
    is GenAiException -> NanoError(errorCode, message, this)
    else -> (cause as? GenAiException)?.let { NanoError(it.errorCode, it.message, this) }
        ?: NanoError(NanoErrorMapping.UNKNOWN, message ?: this::class.simpleName, this)
}
