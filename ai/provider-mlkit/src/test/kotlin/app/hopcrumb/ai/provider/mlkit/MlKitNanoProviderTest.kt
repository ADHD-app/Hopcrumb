package app.hopcrumb.ai.provider.mlkit

import app.hopcrumb.ai.core.AiChunk
import app.hopcrumb.ai.core.AiProviderException
import app.hopcrumb.ai.core.ModelAllowList
import app.hopcrumb.ai.core.StreamMode
import app.hopcrumb.ai.core.StructuredOutput
import app.hopcrumb.core.domain.ai.StageKind
import app.hopcrumb.core.domain.model.AiFailure
import app.hopcrumb.core.domain.model.PlatformAiStatus
import app.hopcrumb.core.domain.port.AppForegroundState
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class FakeNanoModel(
    var status: Int = 3,
    var baseName: String? = "nano-v3-test",
    var caching: Boolean = true,
    var stream: (NanoRequest) -> Flow<String> = { flowOf("{\"steps\":[", "{\"text\":\"Open\",\"min\":1}", "]}") },
    var downloadFlow: Flow<NanoDownload> = flowOf(NanoDownload.Completed),
) : NanoModel {
    val requests = mutableListOf<NanoRequest>()
    var warmups = 0
    var closed = 0
    var statusError: NanoError? = null

    override suspend fun checkStatus(): Int = statusError?.let { throw it } ?: status
    override suspend fun baseModelName(): String? = baseName
    override suspend fun tokenLimit(): Int? = 4096
    override suspend fun isPrefixCachingAvailable(): Boolean = caching
    override fun download(): Flow<NanoDownload> = downloadFlow
    override suspend fun warmup() {
        warmups++
    }

    override fun generateStream(request: NanoRequest): Flow<String> {
        requests += request
        return stream(request)
    }

    override fun close() {
        closed++
    }
}

private class Fg(value: Boolean) : AppForegroundState {
    val state = MutableStateFlow(value)
    override val isForeground: StateFlow<Boolean> = state
}

private val ALLOW_V3 = ModelAllowList(androidModelPrefixes = setOf("nano-v3"), iosVersionRanges = emptyList())

class MlKitNanoProviderTest {

    private fun provider(model: FakeNanoModel, fg: Fg? = Fg(true), allow: ModelAllowList = ALLOW_V3) =
        MlKitNanoProvider(modelFactory = { model }, allowList = allow, foreground = fg)

    @Test
    fun capabilityAvailableAndAllowListed() = runTest {
        val cap = provider(FakeNanoModel()).capability()
        assertEquals(PlatformAiStatus.AVAILABLE, cap.status)
        assertEquals("nano-v3-test", cap.modelName)
        assertTrue(cap.allowListed)
        assertEquals(StreamMode.DELTA, cap.streamMode)
        assertEquals(StructuredOutput.PROMPT_ONLY, cap.structuredOutput)
        assertTrue(cap.supportsPrefixCache)
        assertEquals(4096, cap.tokenLimit)
    }

    @Test
    fun capabilityNotAllowListedWithShippedList() = runTest {
        val cap = provider(FakeNanoModel(), allow = ModelAllowList.CURRENT).capability()
        assertEquals(PlatformAiStatus.AVAILABLE, cap.status)
        assertFalse(cap.allowListed)
    }

    @Test
    fun capabilityDownloadableAndErrors() = runTest {
        val model = FakeNanoModel(status = 1)
        val p = provider(model)
        val cap = p.capability()
        assertEquals(PlatformAiStatus.NEEDS_SETUP, cap.status)
        assertNull(cap.modelName) // not read until AVAILABLE
        model.statusError = NanoError(8, "not available")
        assertEquals(PlatformAiStatus.UNKNOWN, p.capability().status)
        val broken = MlKitNanoProvider(modelFactory = { error("no AICore") }, allowList = ALLOW_V3)
        assertEquals(PlatformAiStatus.UNKNOWN, broken.capability().status)
    }

    @Test
    fun generateStreamsDeltasWithCachedPrefix() = runTest {
        val model = FakeNanoModel()
        val chunks = provider(model).generate(testSpec()).toList()
        assertEquals(AiChunk.Stage(StageKind.WRITING), chunks.first())
        assertEquals("{\"steps\":[{\"text\":\"Open\",\"min\":1}]}", chunks.filterIsInstance<AiChunk.Delta>().joinToString("") { it.text })
        val req = model.requests.single()
        assertEquals(testSpec().prefixBlock(), req.promptPrefix)
        assertEquals(testSpec().requestBlock(), req.text)
    }

    @Test
    fun generateWithoutCachingSendsOneBlock() = runTest {
        val model = FakeNanoModel(caching = false)
        provider(model).generate(testSpec()).toList()
        val req = model.requests.single()
        assertNull(req.promptPrefix)
        assertEquals(testSpec().prefixBlock() + "\n" + testSpec().requestBlock(), req.text)
    }

    @Test
    fun generateMapsMlKitErrors() = runTest {
        for ((code, failure) in listOf(9 to AiFailure.BUSY_OR_QUOTA, 30 to AiFailure.NOT_FOREGROUND, 15 to AiFailure.BLOCKED)) {
            val model = FakeNanoModel(stream = { flow { throw NanoError(code, "x") } })
            val e = assertFailsWith<AiProviderException> { provider(model).generate(testSpec()).toList() }
            assertEquals(failure, e.failure, "code $code")
        }
        val quota = FakeNanoModel(stream = { flow { throw NanoError(27, "quota") } })
        val e = assertFailsWith<AiProviderException> { provider(quota).generate(testSpec()).toList() }
        assertTrue(e.isQuota)
    }

    @Test
    fun backgroundRequestFailsBeforeCallingMlKit() = runTest {
        val model = FakeNanoModel()
        val e = assertFailsWith<AiProviderException> { provider(model, Fg(false)).generate(testSpec()).first() }
        assertEquals(AiFailure.NOT_FOREGROUND, e.failure)
        assertTrue(model.requests.isEmpty())
    }

    @Test
    fun cancellingTheCollectorCancelsMlKitStream() = runTest {
        var cancelled = false
        val model = FakeNanoModel(stream = {
            flow {
                emit("{")
                try {
                    awaitCancellation()
                } finally {
                    cancelled = true
                }
            }
        })
        val job = launch { provider(model).generate(testSpec()).collect {} }
        while (model.requests.isEmpty()) yield()
        yield()
        job.cancel()
        job.join()
        assertTrue(cancelled)
    }

    @Test
    fun setUpReportsPercentAndCompletes() = runTest {
        val model = FakeNanoModel(
            status = 1,
            downloadFlow = flowOf(
                NanoDownload.Started(1000),
                NanoDownload.Progress(250),
                NanoDownload.Progress(1000),
                NanoDownload.Completed,
            ),
        )
        assertEquals(listOf(0, 25, 99, 100), provider(model).setUp().toList())
        assertEquals(listOf(100), provider(FakeNanoModel(status = 3)).setUp().toList())
    }

    @Test
    fun setUpFailureIsMapped() = runTest {
        val model = FakeNanoModel(status = 1, downloadFlow = flowOf(NanoDownload.Failed(NanoError(501, "disk"))))
        val e = assertFailsWith<AiProviderException> { provider(model).setUp().toList() }
        assertEquals(AiFailure.UNAVAILABLE, e.failure)
    }

    @Test
    fun prewarmOnlyWhenForegroundAndAvailable() = runTest {
        val model = FakeNanoModel()
        val fg = Fg(true)
        val p = provider(model, fg)
        p.prewarm(testSpec())
        assertEquals(1, model.warmups)
        fg.state.value = false
        p.prewarm(testSpec())
        model.status = 1
        fg.state.value = true
        p.prewarm(testSpec())
        assertEquals(1, model.warmups)
    }

    @Test
    fun releaseClosesAndNextCallCreatesANewClient() = runTest {
        var created = 0
        val model = FakeNanoModel()
        val p = MlKitNanoProvider(modelFactory = { created++; model }, allowList = ALLOW_V3)
        p.capability()
        p.release()
        assertEquals(1, model.closed)
        p.capability()
        assertEquals(2, created)
    }
}
