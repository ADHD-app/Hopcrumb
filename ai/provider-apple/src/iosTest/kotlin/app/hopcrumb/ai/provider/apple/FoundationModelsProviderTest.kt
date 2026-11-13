package app.hopcrumb.ai.provider.apple

import app.cash.turbine.test
import app.hopcrumb.ai.core.AiChunk
import app.hopcrumb.ai.core.AiProviderException
import app.hopcrumb.ai.core.ModelAllowList
import app.hopcrumb.ai.core.OutputKind
import app.hopcrumb.ai.core.PromptSpec
import app.hopcrumb.ai.core.RetryTurn
import app.hopcrumb.ai.core.StreamMode
import app.hopcrumb.ai.core.StructuredOutput
import app.hopcrumb.bridge.NativeCancelHandle
import app.hopcrumb.bridge.NativeLlmBridge
import app.hopcrumb.bridge.NativeLlmListener
import app.hopcrumb.core.domain.ai.StageKind
import app.hopcrumb.core.domain.model.AiAction
import app.hopcrumb.core.domain.model.AiFailure
import app.hopcrumb.core.domain.model.PlatformAiStatus
import app.hopcrumb.core.domain.port.AppForegroundState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class FakeCancelHandle : NativeCancelHandle {
    var cancelled = 0
    override fun cancel() {
        cancelled++
    }
}

/** Kotlin stand-in for FoundationModelsBridge.swift. [script] runs synchronously inside generate(). */
private class FakeBridge(
    var status: String = """{"status":"available","contextSize":4096,"os":"26.4"}""",
    var script: (NativeLlmListener) -> Unit = {},
) : NativeLlmBridge {
    val requests = mutableListOf<String>()
    val prewarmed = mutableListOf<String>()
    val handle = FakeCancelHandle()
    var listener: NativeLlmListener? = null

    override fun statusJson(localeTag: String): String = status
    override fun prewarm(instructions: String) {
        prewarmed += instructions
    }

    override fun generate(requestJson: String, listener: NativeLlmListener): NativeCancelHandle {
        requests += requestJson
        this.listener = listener
        script(listener)
        return handle
    }
}

private class Fg(value: Boolean) : AppForegroundState {
    override val isForeground: StateFlow<Boolean> = MutableStateFlow(value)
}

private val ALLOW_26_4 = ModelAllowList(emptySet(), listOf(ModelAllowList.IOS_26_4_AND_LATER))

private fun spec(retry: RetryTurn? = null) = PromptSpec(
    action = AiAction.BREAKDOWN,
    outputKind = OutputKind.STEPS,
    system = "Break the task into steps.",
    examples = listOf("<task>wash car</task>" to """{"steps":[{"text":"Get bucket","min":2}]}"""),
    request = "<task>do taxes</task>",
    retry = retry,
    jsonSchema = "{}",
    temperature = 0.4f,
    maxOutputTokens = 400,
    localeTag = "en-US",
)

class FoundationModelsProviderTest {

    @Test
    fun capabilityParsesStatusAndAppliesIosAllowList() = runTest {
        val p = FoundationModelsProvider(FakeBridge(), ALLOW_26_4, localeTag = { "en-US" })
        val cap = p.capability()
        assertEquals(PlatformAiStatus.AVAILABLE, cap.status)
        assertEquals("afm-ios26.4", cap.modelName)
        assertTrue(cap.allowListed)
        assertEquals(StreamMode.SNAPSHOT, cap.streamMode)
        assertEquals(StructuredOutput.GUIDED, cap.structuredOutput)
        assertEquals(4096, cap.tokenLimit)
    }

    @Test
    fun capabilityNotAllowListedOnOldOsAndShippedList() = runTest {
        val bridge = FakeBridge(status = """{"status":"available","contextSize":4096,"os":"26.2"}""")
        assertEquals(false, FoundationModelsProvider(bridge, ALLOW_26_4).capability().allowListed)
        bridge.status = """{"status":"available","contextSize":4096,"os":"26.4"}"""
        assertEquals(false, FoundationModelsProvider(bridge, ModelAllowList.CURRENT).capability().allowListed)
    }

    @Test
    fun capabilityStatusTable() = runTest {
        val bridge = FakeBridge()
        val p = FoundationModelsProvider(bridge, ALLOW_26_4)
        val table = mapOf(
            "appleIntelligenceNotEnabled" to PlatformAiStatus.NEEDS_SETUP,
            "modelNotReady" to PlatformAiStatus.SETTING_UP,
            "deviceNotEligible" to PlatformAiStatus.UNSUPPORTED,
            "unsupportedLocale" to PlatformAiStatus.UNSUPPORTED,
            "unknown" to PlatformAiStatus.UNKNOWN,
        )
        for ((s, expected) in table) {
            bridge.status = """{"status":"$s","contextSize":4096,"os":"26.4","extra":1}"""
            assertEquals(expected, p.capability().status, s)
        }
        bridge.status = "not json"
        assertEquals(PlatformAiStatus.UNKNOWN, p.capability().status)
    }

    @Test
    fun nullBridgeIsUnknownAndGenerateFailsUnavailable() = runTest {
        val p = FoundationModelsProvider(null, ALLOW_26_4)
        assertEquals(PlatformAiStatus.UNKNOWN, p.capability().status)
        val e = assertFailsWith<AiProviderException> { p.generate(spec()).toList() }
        assertEquals(AiFailure.UNAVAILABLE, e.failure)
    }

    @Test
    fun generateStreamsSnapshotsAndSendsBlocksAsJson() = runTest {
        val bridge = FakeBridge(script = { l ->
            l.onSnapshot("""{"steps":[{"text":"Open""")
            l.onSnapshot("""{"steps":[{"text":"Open the folder","min":2}]}""")
            l.onDone("""{"steps":[{"text":"Open the folder","min":2}]}""")
        })
        val s = spec(retry = RetryTurn("{}", "Return 4 to 7 steps."))
        val chunks = FoundationModelsProvider(bridge, ALLOW_26_4).generate(s).toList()
        assertEquals(AiChunk.Stage(StageKind.WRITING), chunks.first())
        assertEquals(3, chunks.count { it is AiChunk.Snapshot })
        assertEquals("""{"steps":[{"text":"Open the folder","min":2}]}""", (chunks.last() as AiChunk.Snapshot).json)

        val req = Json.parseToJsonElement(bridge.requests.single()).jsonObject
        assertEquals(s.prefixBlock(), req["instructions"]!!.jsonPrimitive.content)
        assertEquals(s.requestBlock(), req["prompt"]!!.jsonPrimitive.content)
        assertTrue(req["prompt"]!!.jsonPrimitive.content.contains("## Correction"))
        assertEquals("steps", req["outputKind"]!!.jsonPrimitive.content)
        assertEquals("400", req["maxTokens"]!!.jsonPrimitive.content)
        assertEquals("en-US", req["localeTag"]!!.jsonPrimitive.content)
    }

    @Test
    fun outputKindNames() {
        assertEquals(
            listOf("steps", "smallerSteps", "nudge", "tasks"),
            OutputKind.entries.map { it.bridgeName },
        )
    }

    @Test
    fun errorCodesMapToFailures() = runTest {
        val cases = mapOf(
            "guardrailViolation" to (AiFailure.BLOCKED to false),
            "refusal" to (AiFailure.BLOCKED to false),
            "rateLimited" to (AiFailure.BUSY_OR_QUOTA to true),
            "concurrentRequests" to (AiFailure.BUSY_OR_QUOTA to false),
            "unsupportedLanguageOrLocale" to (AiFailure.UNAVAILABLE to false),
            "assetsUnavailable" to (AiFailure.UNAVAILABLE to false),
            "decodingFailure" to (AiFailure.INVALID_OUTPUT to false),
            "exceededContextWindowSize" to (AiFailure.UNKNOWN to false),
            "other" to (AiFailure.UNKNOWN to false),
        )
        for ((code, expected) in cases) {
            val bridge = FakeBridge(script = { it.onError(code, "msg") })
            val e = assertFailsWith<AiProviderException>(code) {
                FoundationModelsProvider(bridge, ALLOW_26_4).generate(spec()).toList()
            }
            assertEquals(expected.first, e.failure, code)
            assertEquals(expected.second, e.isQuota, code)
        }
    }

    @Test
    fun cancellingTheCollectorCancelsTheNativeHandle() = runTest {
        val bridge = FakeBridge(script = { it.onSnapshot("""{"steps":[""") })
        val p = FoundationModelsProvider(bridge, ALLOW_26_4)
        val job = launch { p.generate(spec()).collect {} }
        while (bridge.listener == null) yield()
        yield()
        job.cancel()
        job.join()
        assertEquals(1, bridge.handle.cancelled)
    }

    @Test
    fun snapshotsArriveWhileStreamIsOpen() = runTest {
        val bridge = FakeBridge()
        FoundationModelsProvider(bridge, ALLOW_26_4).generate(spec()).test {
            assertEquals(AiChunk.Stage(StageKind.WRITING), awaitItem())
            bridge.listener!!.onSnapshot("""{"steps":[]}""")
            assertEquals(AiChunk.Snapshot("""{"steps":[]}"""), awaitItem())
            bridge.listener!!.onDone("""{"steps":[]}""")
            assertEquals(AiChunk.Snapshot("""{"steps":[]}"""), awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun backgroundRequestFailsNotForegroundWithoutCallingSwift() = runTest {
        val bridge = FakeBridge()
        val e = assertFailsWith<AiProviderException> {
            FoundationModelsProvider(bridge, ALLOW_26_4, Fg(false)).generate(spec()).first()
        }
        assertEquals(AiFailure.NOT_FOREGROUND, e.failure)
        assertTrue(bridge.requests.isEmpty())
    }

    @Test
    fun prewarmPassesInstructionsOnlyWhenAvailable() = runTest {
        val bridge = FakeBridge()
        val p = FoundationModelsProvider(bridge, ALLOW_26_4, Fg(true))
        p.prewarm(spec())
        assertEquals(listOf(spec().prefixBlock()), bridge.prewarmed)
        bridge.status = """{"status":"modelNotReady"}"""
        p.prewarm(spec())
        assertEquals(1, bridge.prewarmed.size)
        assertNull(FoundationModelsProvider(null, ALLOW_26_4).status())
    }
}
