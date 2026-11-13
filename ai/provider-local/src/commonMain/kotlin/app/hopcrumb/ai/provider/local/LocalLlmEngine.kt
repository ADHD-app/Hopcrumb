package app.hopcrumb.ai.provider.local

import app.hopcrumb.ai.core.ChatMessage
import app.hopcrumb.core.domain.model.ModelFailure
import kotlinx.coroutines.flow.Flow

/** Runtime configuration applied at load (plan §6.6.1: mmap on, never mlock, 4 threads, 2,048-token context). */
data class EngineConfig(
    val contextTokens: Int = 2048,
    val threads: Int = 4,
    val useMmap: Boolean = true,
    val useMlock: Boolean = false,
    val batchSize: Int = 512,
    /** 0 = CPU only (Android AAR is CPU-only anyway); iOS devices may offload to Metal. */
    val gpuLayers: Int = 0,
)

/** Sampling for one request. [temperature] null = take the PromptSpec's temperature. */
data class Sampling(val temperature: Float?, val topK: Int, val topP: Float?, val repeatPenalty: Float?)

/** What constrains the output. Llamatik 2.2.2 supports [JsonSchema] and [None]; [Grammar] is for contingency engines. */
sealed interface OutputConstraint {
    /** The engine converts the schema to a GBNF grammar (llama.cpp `json_schema_to_grammar`). */
    data class JsonSchema(val schema: String) : OutputConstraint
    data class Grammar(val gbnf: String) : OutputConstraint
    data object None : OutputConstraint
}

data class EngineRequest(
    /** Constant; an engine with [LocalLlmEngine.supportsPrefixCache] reuses its KV state for it. */
    val prefix: List<ChatMessage>,
    /** Request (+ retry turns). */
    val turn: List<ChatMessage>,
    val constraint: OutputConstraint,
    /** Final values (the provider already resolved a null temperature). */
    val temperature: Float,
    val sampling: Sampling,
    /** Ignored by Llamatik 2.2.2 (it samples with LLAMA_DEFAULT_SEED). */
    val seed: Int,
    val maxTokens: Int,
)

class EngineException(val failure: ModelFailure, message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * LOCAL runtime boundary (plan §6.2, D-05). Every llama.cpp call goes through this interface so the contingency engines
 * of §6.6.4 can replace Llamatik without touching the provider, the manifest or the download manager.
 *
 * Implementations serialise all native calls; callers may call from any coroutine.
 */
interface LocalLlmEngine {
    val isLoaded: Boolean

    /** The file currently loaded, or null. */
    val loadedModelPath: String?

    /** True when [warmUp] makes the next [generate] skip evaluating the prefix (KV reuse). Llamatik 2.2.2: false. */
    val supportsPrefixCache: Boolean

    /** Loads (or switches to) [modelPath]. Throws [EngineException] with [ModelFailure.LOAD_FAILED]. */
    suspend fun load(modelPath: String, config: EngineConfig)

    /** Evaluates the constant prefix once (or, without KV reuse, pages the weights in). Requires [load]. */
    suspend fun warmUp(prefix: List<ChatMessage>)

    /** Text deltas; completes at end of text; cancelling the collector stops native generation. */
    fun generate(request: EngineRequest): Flow<String>

    /** Stops a running generation (also done by cancelling the [generate] collector). */
    fun cancel()

    /** One-off speed check after install (AC-F10-9). Approximate: counts streamed pieces. */
    suspend fun measureTokensPerSecond(): Float

    suspend fun unload()
}
