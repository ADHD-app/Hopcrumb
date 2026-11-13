package app.hopcrumb.ai.provider.mlkit

import app.hopcrumb.ai.core.AiCapability
import app.hopcrumb.ai.core.AiChunk
import app.hopcrumb.ai.core.AiProvider
import app.hopcrumb.ai.core.AiProviderException
import app.hopcrumb.ai.core.ModelAllowList
import app.hopcrumb.ai.core.PlatformStatusMapping
import app.hopcrumb.ai.core.PromptSpec
import app.hopcrumb.ai.core.StreamMode
import app.hopcrumb.ai.core.StructuredOutput
import app.hopcrumb.core.common.Log
import app.hopcrumb.core.domain.ai.StageKind
import app.hopcrumb.core.domain.model.AiFailure
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.PlatformAiStatus
import app.hopcrumb.core.domain.port.AppForegroundState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * PLATFORM tier on Android: Gemini Nano through ML Kit Prompt API (plan §6.4.1).
 *
 * - D-15: streamed plain text; the prompt asks for JSON and `:ai:core` parses it. No typed / `@Generable` API.
 * - D-16: one block; the constant prefix is a cached `promptPrefix` when AICore supports prefix caching.
 * - Status → plan §6.3.1 via [PlatformStatusMapping.fromAndroid]; `getBaseModelName()` → [ModelAllowList].
 * - Errors → [NanoErrorMapping] (quota 27 sets [AiProviderException.isQuota]).
 *
 * One client per process ([modelFactory] is called lazily, again after [release]).
 */
class MlKitNanoProvider(
    private val modelFactory: () -> NanoModel,
    private val allowList: ModelAllowList,
    private val foreground: AppForegroundState? = null,
    private val isDebug: Boolean = false,
) : AiProvider {
    override val tier: AiTier = AiTier.PLATFORM

    private val log = Log.tag("MlKitNano")
    private val lock = Any()
    private var client: NanoModel? = null

    /** Per client: prefix caching does not change while the process lives. */
    private var prefixCaching: Boolean? = null

    private fun model(): NanoModel = synchronized(lock) { client ?: modelFactory().also { client = it } }

    override suspend fun capability(): AiCapability {
        val m = try {
            model()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            return AiCapability.unknown(tier)
        }
        val status = try {
            PlatformStatusMapping.fromAndroid(NanoStatusMapping.featureStatusName(m.checkStatus()))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            PlatformAiStatus.UNKNOWN // never persisted; re-checked on every launch and resume
        }
        val available = status == PlatformAiStatus.AVAILABLE
        val name = if (available) safe { m.baseModelName() } else null
        val limit = if (available) safe { m.tokenLimit() } else null
        val caching = available && prefixCachingAvailable(m)
        if (isDebug && available) log.d { "Nano base model=$name tokenLimit=$limit prefixCaching=$caching" }
        return AiCapability(
            tier = tier,
            status = status,
            modelName = name,
            allowListed = allowList.isAndroidModelAllowed(name),
            streamMode = StreamMode.DELTA,
            structuredOutput = StructuredOutput.PROMPT_ONLY,
            supportsPrefixCache = caching,
            tokenLimit = limit,
        )
    }

    /**
     * "Set it up" (plan §6.4.1): AICore downloads the model (Wi-Fi, may take minutes). Emits a percent; completes when
     * ready; fails with [AiProviderException]. Already AVAILABLE → emits 100 at once.
     */
    override fun setUp(): Flow<Int> = flow {
        val m = model()
        val status = try {
            m.checkStatus()
        } catch (e: NanoError) {
            throw NanoErrorMapping.toException(e)
        }
        if (NanoStatusMapping.featureStatusName(status) == "AVAILABLE") {
            emit(100)
            return@flow
        }
        var total = 0L
        try {
            m.download().collect { s ->
                when (s) {
                    is NanoDownload.Started -> {
                        total = s.bytesToDownload
                        emit(0)
                    }
                    is NanoDownload.Progress -> emit(NanoPromptAssembly.percent(s.totalBytesDownloaded, total))
                    NanoDownload.Completed -> emit(100)
                    is NanoDownload.Failed -> throw NanoErrorMapping.toException(s.error)
                }
            }
        } catch (e: NanoError) {
            throw NanoErrorMapping.toException(e)
        }
    }

    /** Plan §6.4.1: `warmup()` when D1 or T1 opens and the active tier is PLATFORM. Never throws. */
    override suspend fun prewarm(spec: PromptSpec) {
        if (foreground?.isForeground?.value == false) return
        safe {
            val m = model()
            if (NanoStatusMapping.featureStatusName(m.checkStatus()) == "AVAILABLE") m.warmup()
        }
    }

    override fun generate(spec: PromptSpec): Flow<AiChunk> = flow {
        if (foreground?.isForeground?.value == false) throw AiProviderException(AiFailure.NOT_FOREGROUND)
        val m = try {
            model()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            throw AiProviderException(AiFailure.UNAVAILABLE, "ML Kit client: ${e.message}", e)
        }
        val request = NanoPromptAssembly.build(spec, usePrefixCache = prefixCachingAvailable(m))
        emit(AiChunk.Stage(StageKind.WRITING))
        try {
            m.generateStream(request).collect { emit(AiChunk.Delta(it)) }
        } catch (e: NanoError) {
            throw NanoErrorMapping.toException(e)
        }
    }

    override suspend fun release() {
        val c = synchronized(lock) {
            client.also {
                client = null
                prefixCaching = null
            }
        }
        safe { c?.close() }
    }

    private suspend fun prefixCachingAvailable(m: NanoModel): Boolean {
        prefixCaching?.let { return it }
        val v = safe { m.isPrefixCachingAvailable() } ?: false
        synchronized(lock) { if (client === m) prefixCaching = v }
        return v
    }

    private suspend fun <T> safe(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        null
    }
}
