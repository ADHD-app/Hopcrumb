package app.hopcrumb.ai.provider.local

import app.hopcrumb.ai.core.AiChunk
import app.hopcrumb.ai.core.AiProviderException
import app.hopcrumb.ai.core.IncrementalJsonParser
import app.hopcrumb.ai.core.LocalEligibility
import app.hopcrumb.ai.core.LocalModelRole
import app.hopcrumb.ai.core.LocalTierGate
import app.hopcrumb.ai.core.OutputKind
import app.hopcrumb.ai.core.PromptCatalog
import app.hopcrumb.ai.core.RawItem
import app.hopcrumb.ai.core.StreamMode
import app.hopcrumb.core.domain.model.AiFailure
import app.hopcrumb.core.domain.model.DetailLevel
import app.hopcrumb.core.domain.model.LocalModel
import app.hopcrumb.core.domain.model.ModelFailure
import app.hopcrumb.core.domain.port.DeviceInfo
import app.hopcrumb.core.domain.port.LocalModelController
import app.hopcrumb.core.domain.port.LocalModelOffer
import app.hopcrumb.core.domain.port.NotEligibleReason
import app.hopcrumb.core.domain.port.TryItResult
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.TimeSource

/**
 * Domain port [LocalModelController] (Settings → helper card S2, AC-F10-*). Thin: eligibility and the offer come from
 * the RAM gate + manifest, transfers from [ModelManager], "Try it" runs one real breakdown through [provider].
 */
class DefaultLocalModelController(
    private val manager: ModelManager,
    private val provider: LocalLlmProvider,
    private val manifest: ModelManifest,
    private val device: DeviceInfo,
    private val catalog: PromptCatalog = PromptCatalog(),
    private val timeSource: TimeSource = TimeSource.Monotonic,
) : LocalModelController {

    override val state: StateFlow<LocalModel> get() = manager.state

    override fun offer(): LocalModelOffer {
        val eligibility = manager.eligibility()
        if (eligibility is LocalEligibility.NotEligible) return LocalModelOffer.NotEligible(eligibility.reason)
        eligibility as LocalEligibility.Eligible
        val recommended = manifest.entry(eligibility.recommended)
        val smaller = eligibility.smallerOption?.let(manifest::entry)
        val fits = { e: ModelManifestEntry -> LocalTierGate.canDownload(device, e.sizeBytes) }
        return when {
            fits(recommended) -> recommended.toOffer(smaller?.takeIf(fits)?.toOffer(null))
            smaller != null && fits(smaller) -> smaller.toOffer(null)
            else -> LocalModelOffer.NotEligible(NotEligibleReason.NOT_ENOUGH_SPACE)
        }
    }

    override suspend fun download(modelId: String, wifiOnly: Boolean) = manager.startDownload(modelId, wifiOnly)

    override suspend fun pause() = manager.pause()

    override suspend fun resume() = manager.resume()

    override suspend fun cancel() = manager.cancel()

    override suspend fun resumeInterrupted(): Boolean = manager.resumeInterrupted()

    override suspend fun delete() {
        provider.release() // unload before the file goes away
        manager.delete()
    }

    /** AC-F10-8: one breakdown of a sample task; reports the time to the first step and the total time. */
    override suspend fun tryIt(): TryItResult {
        if (manager.installedModelPath() == null) return TryItResult.Failed(ModelFailure.LOAD_FAILED)
        val spec = catalog.breakdown(title = SAMPLE_TASK, notes = null, detail = DetailLevel.REGULAR)
        val parser = IncrementalJsonParser(OutputKind.STEPS, StreamMode.DELTA)
        val start = timeSource.markNow()
        var first: String? = null
        var firstMs = 0L
        fun take(items: List<RawItem>) {
            if (first != null) return
            items.firstOrNull { it is RawItem.Step && it.value.text.isNotBlank() }?.let {
                first = (it as RawItem.Step).value.text
                firstMs = start.elapsedNow().inWholeMilliseconds
            }
        }
        try {
            provider.generate(spec).collect { chunk -> if (chunk is AiChunk.Delta) take(parser.feed(chunk.text)) }
        } catch (e: AiProviderException) {
            return TryItResult.Failed(if (e.failure == AiFailure.UNAVAILABLE) ModelFailure.LOAD_FAILED else ModelFailure.UNKNOWN)
        }
        take(parser.finish().items)
        val text = first ?: return TryItResult.Failed(ModelFailure.UNKNOWN)
        return TryItResult.Success(firstStepText = text, firstStepMs = firstMs, totalMs = start.elapsedNow().inWholeMilliseconds)
    }

    private fun ModelManifestEntry.toOffer(smallerOption: LocalModelOffer.Offer?) = LocalModelOffer.Offer(
        modelId = id,
        name = displayName,
        sizeBytes = sizeBytes,
        freeBytesNeeded = sizeBytes + LocalTierGate.DOWNLOAD_HEADROOM,
        licenceName = license.name,
        licenceUrl = license.url,
        smallerOption = smallerOption?.takeIf { role == LocalModelRole.PRIMARY },
    )

    private companion object {
        const val SAMPLE_TASK = "Clean the kitchen"
    }
}
