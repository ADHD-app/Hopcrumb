package app.hopcrumb.ai.provider.apple

import app.hopcrumb.ai.core.AiCapability
import app.hopcrumb.ai.core.AiChunk
import app.hopcrumb.ai.core.AiProvider
import app.hopcrumb.ai.core.AiProviderException
import app.hopcrumb.ai.core.ModelAllowList
import app.hopcrumb.ai.core.OutputKind
import app.hopcrumb.ai.core.PlatformStatusMapping
import app.hopcrumb.ai.core.PromptSpec
import app.hopcrumb.ai.core.StreamMode
import app.hopcrumb.ai.core.StructuredOutput
import app.hopcrumb.bridge.NativeLlmBridge
import app.hopcrumb.bridge.NativeLlmListener
import app.hopcrumb.core.domain.ai.StageKind
import app.hopcrumb.core.domain.model.AiFailure
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.PlatformAiStatus
import app.hopcrumb.core.domain.port.AppForegroundState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import platform.Foundation.NSLocale
import platform.Foundation.currentLocale
import platform.Foundation.localeIdentifier

/** `statusJson()` payload of [NativeLlmBridge]. */
@Serializable
internal data class BridgeStatus(val status: String = "unknown", val contextSize: Int? = null, val os: String? = null)

/** `generate()` request payload of [NativeLlmBridge]; property names are the JSON contract with Swift `BridgeRequest`. */
@Serializable
internal data class BridgeRequest(
    val instructions: String,
    val prompt: String,
    val outputKind: String,
    val temperature: Double,
    val maxTokens: Int,
    val localeTag: String,
)

/** Plan §6.4.2: instructions = the cacheable prefix block, prompt = the request block (+ retry turns). */
internal fun PromptSpec.toBridgeRequest(): BridgeRequest = BridgeRequest(
    instructions = prefixBlock(),
    prompt = requestBlock(),
    outputKind = outputKind.bridgeName,
    temperature = temperature.toDouble(),
    maxTokens = maxOutputTokens,
    localeTag = localeTag,
)

internal val OutputKind.bridgeName: String
    get() = when (this) {
        OutputKind.STEPS -> "steps"
        OutputKind.SMALLER_STEPS -> "smallerSteps"
        OutputKind.NUDGE -> "nudge"
        OutputKind.TASKS -> "tasks"
    }

/** Swift error code → [AiFailure] (plan §6.4.2 notes) and whether it is a quota (pause PLATFORM 60 min). */
object AppleErrorMapping {
    fun map(code: String): Pair<AiFailure, Boolean> = when (code) {
        "guardrailViolation", "refusal" -> AiFailure.BLOCKED to false
        "rateLimited" -> AiFailure.BUSY_OR_QUOTA to true
        "concurrentRequests" -> AiFailure.BUSY_OR_QUOTA to false
        "unsupportedLanguageOrLocale", "assetsUnavailable" -> AiFailure.UNAVAILABLE to false
        "decodingFailure" -> AiFailure.INVALID_OUTPUT to false
        "cancelled" -> AiFailure.CANCELLED to false
        else -> AiFailure.UNKNOWN to false // exceededContextWindowSize, unsupportedGuide, badRequest, other
    }
}

/**
 * PLATFORM tier on iOS: Apple Foundation Models through the Swift [NativeLlmBridge] (plan §6.4.2). [bridge] is null
 * when iosApp did not pass one in (then the tier reports UNKNOWN and is never used).
 *
 * Streams guided-generation snapshots ([StreamMode.SNAPSHOT], [StructuredOutput.GUIDED]). The allow-list check is by
 * iOS version, because the iOS 26 SDK cannot read the model variant (plan §6.3.3).
 */
class FoundationModelsProvider(
    private val bridge: NativeLlmBridge?,
    private val allowList: ModelAllowList,
    private val foreground: AppForegroundState? = null,
    private val localeTag: () -> String = { NSLocale.currentLocale.localeIdentifier.replace('_', '-') },
) : AiProvider {
    override val tier: AiTier = AiTier.PLATFORM

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    internal fun status(): BridgeStatus? {
        val b = bridge ?: return null
        return try {
            json.decodeFromString(BridgeStatus.serializer(), b.statusJson(localeTag()))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }

    override suspend fun capability(): AiCapability {
        val s = status() ?: return AiCapability.unknown(tier)
        val status = PlatformStatusMapping.fromIos(s.status)
        return AiCapability(
            tier = tier,
            status = status,
            modelName = s.os?.let { "afm-ios$it" },
            allowListed = allowList.isIosVersionAllowed(s.os),
            streamMode = StreamMode.SNAPSHOT,
            structuredOutput = StructuredOutput.GUIDED,
            // The bridge keeps the pre-warmed session (instructions already processed) for the next request.
            supportsPrefixCache = true,
            tokenLimit = s.contextSize,
        )
    }

    override suspend fun prewarm(spec: PromptSpec) {
        val b = bridge ?: return
        if (foreground?.isForeground?.value == false) return
        try {
            if (PlatformStatusMapping.fromIos(status()?.status) != PlatformAiStatus.AVAILABLE) return
            b.prewarm(spec.prefixBlock())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // never throws
        }
    }

    override fun generate(spec: PromptSpec): Flow<AiChunk> = callbackFlow {
        val b = bridge ?: throw AiProviderException(AiFailure.UNAVAILABLE, "no Foundation Models bridge")
        if (foreground?.isForeground?.value == false) throw AiProviderException(AiFailure.NOT_FOREGROUND)
        val requestJson = json.encodeToString(BridgeRequest.serializer(), spec.toBridgeRequest())
        trySend(AiChunk.Stage(StageKind.WRITING))
        val handle = b.generate(
            requestJson,
            object : NativeLlmListener {
                override fun onSnapshot(json: String) {
                    trySend(AiChunk.Snapshot(json))
                }

                override fun onDone(json: String) {
                    trySend(AiChunk.Snapshot(json))
                    close()
                }

                override fun onError(code: String, message: String) {
                    val (failure, quota) = AppleErrorMapping.map(code)
                    close(AiProviderException(failure, "$code: $message", isQuota = quota))
                }
            },
        )
        awaitClose { handle.cancel() }
    }.buffer(Channel.UNLIMITED) // never drop a snapshot; the last one is the final JSON
}
