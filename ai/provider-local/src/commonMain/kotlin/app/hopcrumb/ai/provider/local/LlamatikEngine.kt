package app.hopcrumb.ai.provider.local

import app.hopcrumb.ai.core.ChatMessage
import app.hopcrumb.core.domain.model.ModelFailure
import com.llamatik.core.platform.GenStream
import com.llamatik.core.platform.LlamaBridge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile
import kotlin.time.TimeSource

/** Streaming callback of [LlamaApi]; mirrors Llamatik `GenStream`. Called synchronously on the generating thread. */
interface LlamaStream {
    fun onDelta(text: String)
    fun onComplete()
    fun onError(message: String)
}

/**
 * The slice of Llamatik `LlamaBridge` (com.llamatik:core:2.2.2, common `expect object`) that [LlamatikEngine] uses.
 * A seam so the engine logic is testable on the host; production is [LlamatikApi]. Confirmed semantics (S1 notes in
 * docs/spikes/RESULTS.md): every stream call is **blocking** and calls back on the calling thread; JSON calls reset the
 * KV cache first (no prefix reuse); `nativeCancelGenerate()` sets a global flag that the next call resets, and a
 * cancelled stream ends with `onComplete`, not `onError`; `updateGenerateParams` must precede `initGenerateModel`
 * for context length / threads / batch / GPU layers to take effect.
 */
interface LlamaApi {
    fun setParams(
        temperature: Float, maxTokens: Int, topP: Float, topK: Int, repeatPenalty: Float,
        contextLength: Int, threads: Int, useMmap: Boolean, batchSize: Int, gpuLayers: Int,
    )

    fun initGenerateModel(path: String): Boolean

    /** Renders with the chat template stored in the GGUF (`llama_chat_apply_template`); null without a template. */
    fun applyChatTemplate(messages: List<Pair<String, String>>, addAssistantPrefix: Boolean): String?

    fun generateJsonStream(prompt: String, jsonSchema: String, callback: LlamaStream)
    fun generateStream(prompt: String, callback: LlamaStream)
    fun cancel()
    fun shutdown()
}

/** [LlamaApi] over the real `LlamaBridge`. Touching it loads `libllama_jni.so` (Android) on first use. */
object LlamatikApi : LlamaApi {
    override fun setParams(
        temperature: Float, maxTokens: Int, topP: Float, topK: Int, repeatPenalty: Float,
        contextLength: Int, threads: Int, useMmap: Boolean, batchSize: Int, gpuLayers: Int,
    ) = LlamaBridge.updateGenerateParams(
        temperature = temperature,
        maxTokens = maxTokens,
        topP = topP,
        topK = topK,
        repeatPenalty = repeatPenalty,
        contextLength = contextLength,
        numThreads = threads,
        useMmap = useMmap,
        flashAttention = false,
        batchSize = batchSize,
        gpuLayers = gpuLayers,
    )

    override fun initGenerateModel(path: String): Boolean = LlamaBridge.initGenerateModel(path)

    override fun applyChatTemplate(messages: List<Pair<String, String>>, addAssistantPrefix: Boolean): String? =
        LlamaBridge.applyChatTemplate(messages, addAssistantPrefix)

    override fun generateJsonStream(prompt: String, jsonSchema: String, callback: LlamaStream) =
        LlamaBridge.generateJsonStream(prompt, jsonSchema, callback.asGenStream())

    override fun generateStream(prompt: String, callback: LlamaStream) =
        LlamaBridge.generateStream(prompt, callback.asGenStream())

    override fun cancel() = LlamaBridge.nativeCancelGenerate()
    override fun shutdown() = LlamaBridge.shutdown()

    private fun LlamaStream.asGenStream(): GenStream = object : GenStream {
        override fun onDelta(text: String) = this@asGenStream.onDelta(text)
        override fun onComplete() = this@asGenStream.onComplete()
        override fun onError(message: String) = this@asGenStream.onError(message)
    }
}

/**
 * First [LocalLlmEngine] (D-05): llama.cpp through Llamatik 2.2.2. `LlamaBridge` is a process-wide singleton, so every
 * call holds [mutex] and runs on one dedicated thread ([llmDispatcher], parallelism 1). The native calls block for the
 * whole generation, which is why the default is a view of [Dispatchers.IO] rather than Default.
 *
 * Prompts are rendered here with the GGUF's own chat template ([LlamaApi.applyChatTemplate]); the rendered text looks
 * chat-formatted, so Llamatik passes it through unchanged instead of appending its own JSON instruction. Never a
 * hand-written template, except the ChatML fallback when a GGUF has none (plan §6.6.2).
 *
 * No KV prefix reuse: Llamatik's JSON-schema stream clears the KV cache on every call (`session_hard_reset_context`),
 * and its continue/session APIs have no grammar. [warmUp] therefore only pages the weights in with a one-token
 * generation, [supportsPrefixCache] is false, and the manifest uses the COMPACT prompt variant (plan §6.6.3 item 6).
 */
class LlamatikEngine(
    private val llmDispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1),
    private val api: LlamaApi = LlamatikApi,
) : LocalLlmEngine {
    private val mutex = Mutex()

    @Volatile
    private var path: String? = null
    private var config: EngineConfig? = null

    /** True only while a native stream call runs; guards the global cancel flag against hitting the next call. */
    @Volatile
    private var inNative = false

    override val isLoaded: Boolean get() = path != null
    override val loadedModelPath: String? get() = path
    override val supportsPrefixCache: Boolean = false

    override suspend fun load(modelPath: String, config: EngineConfig) = withContext(llmDispatcher) {
        mutex.withLock { loadLocked(modelPath, config) }
    }

    private fun loadLocked(modelPath: String, config: EngineConfig) {
        if (path == modelPath && this.config == config) return
        if (path != null) {
            api.shutdown()
            path = null
        }
        val ok = try {
            // Context / threads / batch / GPU layers are read by llama_generate_init, so set them first.
            api.setParams(
                temperature = DEFAULT_TEMPERATURE, maxTokens = DEFAULT_MAX_TOKENS, topP = 1f, topK = DEFAULT_TOP_K,
                repeatPenalty = 1f, contextLength = config.contextTokens, threads = config.threads,
                useMmap = config.useMmap, batchSize = config.batchSize, gpuLayers = config.gpuLayers,
            )
            api.initGenerateModel(modelPath)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) { // UnsatisfiedLinkError, ExceptionInInitializerError, …
            throw EngineException(ModelFailure.LOAD_FAILED, "Llamatik init failed: ${e.message}", e)
        }
        if (!ok) throw EngineException(ModelFailure.LOAD_FAILED, "initGenerateModel returned false")
        path = modelPath
        this.config = config
    }

    override suspend fun warmUp(prefix: List<ChatMessage>) = withContext(llmDispatcher) {
        mutex.withLock {
            val cfg = requireLoaded()
            applySampling(cfg, temperature = DEFAULT_TEMPERATURE, sampling = null, maxTokens = 1)
            val prompt = render(listOf(ChatMessage(ChatMessage.Role.USER, "Hi")))
            runNative { api.generateStream(prompt, NoopStream) }
        }
    }

    override fun generate(request: EngineRequest): Flow<String> = callbackFlow {
        val stop = StopFlag()
        launch(llmDispatcher) {
            var error: String? = null
            try {
                mutex.withLock {
                    val cfg = requireLoaded()
                    applySampling(cfg, request.temperature, request.sampling, request.maxTokens)
                    val prompt = render(request.prefix + request.turn)
                    val stream = object : LlamaStream {
                        override fun onDelta(text: String) {
                            // A cancel that raced with the start of the call was reset by Llamatik; repeat it.
                            if (stop.stopped) api.cancel() else trySend(text)
                        }

                        override fun onComplete() = Unit
                        override fun onError(message: String) {
                            error = message
                        }
                    }
                    runNative {
                        when (val c = request.constraint) {
                            // Deliberately unconstrained. Llamatik 2.2.2 and 2.3.0 call llama_sampler_accept()
                            // after llama_sampler_sample(), which already accepted the token, so the JSON grammar
                            // sees every token twice and llama.cpp throws on the first `{"`. A C++ throw cannot
                            // cross JNI, so generateJsonStream aborts the whole process (seen on a Pixel 6a,
                            // 2026-11-14). The schema still lives in the prompt; StepParser, the validator and
                            // the template fallback catch bad output. Go back to generateJsonStream(prompt,
                            // c.schema, stream) only after a Llamatik release drops the second accept and
                            // passes a device run.
                            is OutputConstraint.JsonSchema -> api.generateStream(prompt, stream)
                            OutputConstraint.None -> api.generateStream(prompt, stream)
                            is OutputConstraint.Grammar ->
                                throw EngineException(ModelFailure.UNKNOWN, "Llamatik 2.2.2 has no raw GBNF API")
                        }
                    }
                }
                val e = error
                if (e != null) close(EngineException(ModelFailure.UNKNOWN, "Llamatik: $e")) else close()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                close(e)
            }
        }
        awaitClose {
            stop.stopped = true
            if (inNative) api.cancel()
        }
    }.buffer(Channel.UNLIMITED) // never drop a token

    override fun cancel() {
        if (inNative) api.cancel()
    }

    override suspend fun measureTokensPerSecond(): Float = withContext(llmDispatcher) {
        mutex.withLock {
            val cfg = requireLoaded()
            applySampling(cfg, temperature = DEFAULT_TEMPERATURE, sampling = null, maxTokens = SPEED_TOKENS)
            val prompt = render(listOf(ChatMessage(ChatMessage.Role.USER, SPEED_PROMPT)))
            var pieces = 0
            val mark = TimeSource.Monotonic.markNow()
            runNative {
                api.generateStream(
                    prompt,
                    object : LlamaStream {
                        override fun onDelta(text: String) {
                            pieces++
                        }

                        override fun onComplete() = Unit
                        override fun onError(message: String) = Unit
                    },
                )
            }
            val seconds = mark.elapsedNow().inWholeMilliseconds / 1000f
            if (pieces == 0 || seconds <= 0f) 0f else pieces / seconds
        }
    }

    override suspend fun unload() = withContext(llmDispatcher) {
        mutex.withLock {
            if (path != null) api.shutdown()
            path = null
            config = null
        }
    }

    private fun requireLoaded(): EngineConfig =
        config?.takeIf { path != null } ?: throw EngineException(ModelFailure.LOAD_FAILED, "model not loaded")

    private fun applySampling(cfg: EngineConfig, temperature: Float, sampling: Sampling?, maxTokens: Int) {
        api.setParams(
            temperature = temperature,
            maxTokens = maxTokens,
            topP = sampling?.topP ?: 1f,
            topK = sampling?.topK ?: DEFAULT_TOP_K,
            repeatPenalty = sampling?.repeatPenalty ?: 1f,
            contextLength = cfg.contextTokens,
            threads = cfg.threads,
            useMmap = cfg.useMmap,
            batchSize = cfg.batchSize,
            gpuLayers = cfg.gpuLayers,
        )
    }

    private fun render(messages: List<ChatMessage>): String {
        val rendered = api.applyChatTemplate(messages.map { it.role.wireName to it.text }, true)
            ?: PromptRendering.chatMl(messages)
        return PromptRendering.stripLeadingBos(rendered)
    }

    private inline fun runNative(block: () -> Unit) {
        inNative = true
        try {
            block()
        } finally {
            inNative = false
        }
    }

    private class StopFlag {
        @Volatile
        var stopped = false
    }

    private object NoopStream : LlamaStream {
        override fun onDelta(text: String) = Unit
        override fun onComplete() = Unit
        override fun onError(message: String) = Unit
    }

    private companion object {
        const val DEFAULT_TEMPERATURE = 0.1f
        const val DEFAULT_MAX_TOKENS = 400
        const val DEFAULT_TOP_K = 50
        const val SPEED_TOKENS = 48
        const val SPEED_PROMPT = "Count from one to thirty in words, separated by commas."
    }
}
