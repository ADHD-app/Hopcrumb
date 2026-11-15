package app.hopcrumb.ai.provider.local

import app.hopcrumb.ai.core.ChatMessage
import app.hopcrumb.core.domain.model.ModelFailure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.concurrent.Volatile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** Records every LlamaBridge call in order; scripted output. */
private class FakeLlamaApi : LlamaApi {
    val calls = mutableListOf<String>()
    val params = mutableListOf<List<Any>>()
    var initResult = true
    var initThrows: Throwable? = null
    var template: ((List<Pair<String, String>>) -> String?)? = { msgs ->
        "<|startoftext|>" + msgs.joinToString("") { (r, t) -> "<|im_start|>$r\n$t<|im_end|>\n" } + "<|im_start|>assistant\n"
    }
    var deltas = listOf("{\"steps\":[", "]}")
    var nativeError: String? = null
    var blockUntilCancel = false
    var lastPrompt: String? = null
    var lastSchema: String? = null
    var cancels = 0

    @Volatile
    var cancelRequested = false

    override fun setParams(
        temperature: Float, maxTokens: Int, topP: Float, topK: Int, repeatPenalty: Float,
        contextLength: Int, threads: Int, useMmap: Boolean, batchSize: Int, gpuLayers: Int,
    ) {
        calls += "params"
        params += listOf(temperature, maxTokens, topP, topK, repeatPenalty, contextLength, threads, useMmap, batchSize, gpuLayers)
    }

    override fun initGenerateModel(path: String): Boolean {
        calls += "init:$path"
        initThrows?.let { throw it }
        return initResult
    }

    override fun applyChatTemplate(messages: List<Pair<String, String>>, addAssistantPrefix: Boolean): String? {
        calls += "template"
        return template?.invoke(messages)
    }

    override fun generateJsonStream(prompt: String, jsonSchema: String, callback: LlamaStream) {
        calls += "json"
        lastSchema = jsonSchema
        stream(prompt, callback)
    }

    override fun generateStream(prompt: String, callback: LlamaStream) {
        calls += "stream"
        stream(prompt, callback)
    }

    private fun stream(prompt: String, callback: LlamaStream) {
        lastPrompt = prompt
        cancelRequested = false // like llama_embed.cpp: each call resets the global cancel flag
        if (blockUntilCancel) {
            callback.onDelta("{")
            val mark = TimeSource.Monotonic.markNow()
            while (!cancelRequested && mark.elapsedNow() < 5.seconds) { /* blocking native loop */ }
            callback.onComplete()
            return
        }
        nativeError?.let {
            callback.onError(it)
            return
        }
        deltas.forEach(callback::onDelta)
        callback.onComplete()
    }

    override fun cancel() {
        cancels++
        cancelRequested = true
    }

    override fun shutdown() {
        calls += "shutdown"
    }
}

class LlamatikEngineTest {

    private fun TestScope.engine(api: FakeLlamaApi) = LlamatikEngine(StandardTestDispatcher(testScheduler), api)

    private val config = EngineConfig(contextTokens = 2048, threads = 4, gpuLayers = 0)

    private fun request(constraint: OutputConstraint = OutputConstraint.JsonSchema("{\"type\":\"object\"}")) = EngineRequest(
        prefix = listOf(ChatMessage(ChatMessage.Role.SYSTEM, "sys"), ChatMessage(ChatMessage.Role.USER, "ex")),
        turn = listOf(ChatMessage(ChatMessage.Role.USER, "do it")),
        constraint = constraint,
        temperature = 0.1f,
        sampling = Sampling(temperature = 0.1f, topK = 50, topP = null, repeatPenalty = 1.05f),
        seed = 0,
        maxTokens = 400,
    )

    @Test
    fun paramsAreSetBeforeInitAndLoadIsIdempotent() = runTest {
        val api = FakeLlamaApi()
        val e = engine(api)
        e.load("/m/a.gguf", config)
        assertEquals(listOf("params", "init:/m/a.gguf"), api.calls)
        assertEquals(2048, api.params.single()[5]) // contextLength read by llama_generate_init
        assertTrue(e.isLoaded)
        assertEquals("/m/a.gguf", e.loadedModelPath)
        e.load("/m/a.gguf", config)
        assertEquals(2, api.calls.size)
        e.load("/m/b.gguf", config) // switching models frees the old one first
        assertEquals(listOf("params", "init:/m/a.gguf", "shutdown", "params", "init:/m/b.gguf"), api.calls)
    }

    @Test
    fun loadFailuresAreLoadFailed() = runTest {
        val api = FakeLlamaApi().apply { initResult = false }
        val e = engine(api)
        assertEquals(ModelFailure.LOAD_FAILED, assertFailsWith<EngineException> { e.load("/m/a.gguf", config) }.failure)
        assertFalse(e.isLoaded)
        api.initThrows = IllegalStateException("UnsatisfiedLinkError stand-in")
        assertEquals(ModelFailure.LOAD_FAILED, assertFailsWith<EngineException> { e.load("/m/a.gguf", config) }.failure)
        assertEquals(ModelFailure.LOAD_FAILED, assertFailsWith<EngineException> { e.generate(request()).toList() }.failure)
    }

    @Test
    fun generateRendersWithGgufTemplateAndStreamsJson() = runTest {
        val api = FakeLlamaApi()
        val e = engine(api)
        e.load("/m/a.gguf", config)
        val out = e.generate(request()).toList()
        assertEquals(listOf("{\"steps\":[", "]}"), out)
        // Llamatik 2.2.2/2.3.0 abort the process on the grammar path (double llama_sampler_accept, LlamatikEngine):
        // a JSON-schema request must go through the unconstrained stream until a fixed release passes a device run.
        assertNull(api.lastSchema)
        assertTrue("stream" in api.calls && "json" !in api.calls)
        // GGUF template used, leading BOS text stripped (llama.cpp adds BOS itself)
        assertEquals(
            "<|im_start|>system\nsys<|im_end|>\n<|im_start|>user\nex<|im_end|>\n<|im_start|>user\ndo it<|im_end|>\n<|im_start|>assistant\n",
            api.lastPrompt,
        )
        val sampling = api.params.last()
        assertEquals(listOf<Any>(0.1f, 400, 1f, 50, 1.05f), sampling.take(5))
    }

    @Test
    fun chatMlFallbackWithoutEmbeddedTemplate() = runTest {
        val api = FakeLlamaApi().apply { template = null }
        val e = engine(api)
        e.load("/m/a.gguf", config)
        e.generate(request()).toList()
        assertTrue(api.lastPrompt!!.startsWith("<|im_start|>system\nsys<|im_end|>\n"))
        assertTrue(api.lastPrompt!!.endsWith("<|im_start|>assistant\n"))
    }

    @Test
    fun nativeErrorFailsTheFlow() = runTest {
        val api = FakeLlamaApi().apply { nativeError = "decode prompt failed" }
        val e = engine(api)
        e.load("/m/a.gguf", config)
        val ex = assertFailsWith<EngineException> { e.generate(request()).toList() }
        assertTrue(ex.message!!.contains("decode prompt failed"))
    }

    @Test
    fun plainAndGrammarConstraints() = runTest {
        val api = FakeLlamaApi()
        val e = engine(api)
        e.load("/m/a.gguf", config)
        e.generate(request(OutputConstraint.None)).toList()
        assertEquals("stream", api.calls.last())
        assertFailsWith<EngineException> { e.generate(request(OutputConstraint.Grammar("root ::= \"x\""))).toList() }
    }

    @Test
    fun warmUpMeasureAndUnload() = runTest {
        val api = FakeLlamaApi()
        val e = engine(api)
        assertFailsWith<EngineException> { e.warmUp(emptyList()) }
        e.load("/m/a.gguf", config)
        e.warmUp(request().prefix)
        assertEquals(1, api.params.last()[1]) // one token: pages the weights in
        assertTrue(e.measureTokensPerSecond() >= 0f)
        e.unload()
        assertFalse(e.isLoaded)
        assertEquals("shutdown", api.calls.last())
        assertFalse(e.supportsPrefixCache)
    }

    /** Collector cancel → native cancel, on a real thread because the native call blocks. */
    @Test
    fun cancellingTheCollectorCancelsNativeGeneration() = runTest {
        val api = FakeLlamaApi().apply { blockUntilCancel = true }
        val e = LlamatikEngine(Dispatchers.Default.limitedParallelism(1), api)
        e.load("/m/a.gguf", config)
        assertEquals(listOf("{"), e.generate(request()).take(1).toList())
        e.unload() // waits for the engine lock, i.e. for the native call to return
        assertTrue(api.cancels >= 1)
        assertEquals("shutdown", api.calls.last())
    }
}
