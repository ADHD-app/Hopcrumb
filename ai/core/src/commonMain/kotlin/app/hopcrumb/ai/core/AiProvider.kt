package app.hopcrumb.ai.core

import app.hopcrumb.core.domain.ai.StageKind
import app.hopcrumb.core.domain.model.AiFailure
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.PlatformAiStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow

// Plan §6.2: the common AI interfaces. Providers produce text only; parsing, validation, retry and fallback
// live in :ai:core (TieredStepWriter).

/** DELTA: append the chunk. SNAPSHOT: the chunk is the whole JSON so far. */
enum class StreamMode { DELTA, SNAPSHOT }

/** Nano · Apple @Generable · llama.cpp grammar. */
enum class StructuredOutput { PROMPT_ONLY, GUIDED, GRAMMAR }

enum class OutputKind { STEPS, SMALLER_STEPS, NUDGE, TASKS }

data class AiCapability(
    val tier: AiTier,
    /** LOCAL maps INSTALLED → AVAILABLE, everything else → UNSUPPORTED. */
    val status: PlatformAiStatus,
    /** "nano-v3…" · "afm-ios26.4" · "lfm2.5-1.2b-instruct-q4_k_m". */
    val modelName: String?,
    /** Plan §6.3.3. */
    val allowListed: Boolean,
    val streamMode: StreamMode,
    val structuredOutput: StructuredOutput,
    val supportsPrefixCache: Boolean,
    /** Input + output, when the platform reports it. */
    val tokenLimit: Int?,
) {
    companion object {
        /** What a provider that cannot be reached reports. Treated as not available. */
        fun unknown(tier: AiTier): AiCapability = AiCapability(
            tier = tier,
            status = PlatformAiStatus.UNKNOWN,
            modelName = null,
            allowListed = false,
            streamMode = StreamMode.DELTA,
            structuredOutput = StructuredOutput.PROMPT_ONLY,
            supportsPrefixCache = false,
            tokenLimit = null,
        )
    }
}

data class ChatMessage(val role: Role, val text: String) {
    enum class Role { SYSTEM, USER, ASSISTANT }
}

/** Attempt 2: the previous reply plus the correction lines (plan §6.5.2). */
data class RetryTurn(val previousReply: String, val corrections: String)

sealed interface AiChunk {
    data class Stage(val kind: StageKind) : AiChunk
    data class Delta(val text: String) : AiChunk
    data class Snapshot(val json: String) : AiChunk
}

/**
 * Every provider failure. [isQuota] separates the two halves of [AiFailure.BUSY_OR_QUOTA]: `false` = busy (backoff),
 * `true` = quota exhausted (PLATFORM pauses for 60 minutes), e.g. ML Kit code 27.
 */
class AiProviderException(
    val failure: AiFailure,
    val detail: String? = null,
    cause: Throwable? = null,
    val isQuota: Boolean = false,
) : Exception(detail, cause)

/**
 * One tier's text generator (plan §6.2). Implementations: `MlKitNanoProvider`, `FoundationModelsProvider`,
 * `LocalLlmProvider`. Bind each in Koin as `single { … } bind AiProvider::class`; `aiCoreModule` collects them with
 * `getAll<AiProvider>()`.
 *
 * The default bodies exist only so scaffolds compile; a real provider overrides every member.
 */
interface AiProvider {
    val tier: AiTier

    /** Cheap; called at start, on resume and before each request. */
    suspend fun capability(): AiCapability = AiCapability.unknown(tier)

    /** PLATFORM "Set it up": percent, completes when ready. */
    fun setUp(): Flow<Int> = emptyFlow()

    /** Load the model, cache the constant prefix; never throws. */
    suspend fun prewarm(spec: PromptSpec) {}

    /**
     * Cold; completes normally at end of text; failures are [AiProviderException]; cancelling the collector must stop
     * native generation.
     */
    fun generate(spec: PromptSpec): Flow<AiChunk> = flow {
        throw AiProviderException(AiFailure.UNAVAILABLE, "provider not implemented")
    }

    /** Free memory. */
    suspend fun release() {}
}
