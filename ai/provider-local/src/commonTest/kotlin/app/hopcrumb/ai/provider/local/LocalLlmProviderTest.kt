package app.hopcrumb.ai.provider.local

import app.hopcrumb.ai.core.AiChunk
import app.hopcrumb.ai.core.AiGuardStore
import app.hopcrumb.ai.core.AiProviderException
import app.hopcrumb.ai.core.ChatMessage
import app.hopcrumb.ai.core.RetryTurn
import app.hopcrumb.ai.core.StreamMode
import app.hopcrumb.ai.core.StructuredOutput
import app.hopcrumb.core.domain.ai.StageKind
import app.hopcrumb.core.domain.model.AiAction
import app.hopcrumb.core.domain.model.AiFailure
import app.hopcrumb.core.domain.model.ModelFailure
import app.hopcrumb.core.domain.model.PlatformAiStatus
import app.hopcrumb.core.domain.port.TryItResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class LocalLlmProviderTest {

    private class Env(scope: TestScope, val manager: FakeModelManager = FakeModelManager()) {
        val engine = FakeLocalLlmEngine()
        val fg = FakeForeground(true)
        val memory = FakeMemoryPressure()
        val provider = LocalLlmProvider(
            engine = engine,
            models = manager,
            device = FakeDeviceInfo(),
            guardStore = AiGuardStore(),
            scope = scope.backgroundScope,
            foreground = fg,
            memory = memory,
            engineConfig = EngineConfig(gpuLayers = 0),
        )
    }

    @Test
    fun capabilityReflectsInstalledModel() = runTest {
        val env = Env(this)
        val cap = env.provider.capability()
        assertEquals(PlatformAiStatus.AVAILABLE, cap.status)
        assertEquals(TestModels.PRIMARY.id, cap.modelName)
        assertTrue(cap.allowListed)
        assertEquals(StreamMode.DELTA, cap.streamMode)
        assertEquals(StructuredOutput.GRAMMAR, cap.structuredOutput)
        assertFalse(cap.supportsPrefixCache) // Llamatik 2.2.2: no KV reuse on the JSON path
        assertEquals(2048, cap.tokenLimit)
        env.manager.uninstall()
        assertEquals(PlatformAiStatus.UNSUPPORTED, env.provider.capability().status)
    }

    @Test
    fun coldRequestWakesUpThenWritesWarmRequestOnlyWrites() = runTest {
        val env = Env(this)
        val first = env.provider.generate(breakdownSpec()).toList()
        assertEquals(
            listOf(AiChunk.Stage(StageKind.WAKING_UP), AiChunk.Stage(StageKind.WRITING)),
            first.filterIsInstance<AiChunk.Stage>(),
        )
        assertEquals(env.engine.output.joinToString(""), first.filterIsInstance<AiChunk.Delta>().joinToString("") { it.text })
        val (path, config) = env.engine.loads.single()
        assertEquals(env.manager.path, path)
        assertEquals(2048, config.contextTokens)
        assertTrue(config.useMmap && !config.useMlock)

        val second = env.provider.generate(breakdownSpec()).toList()
        assertEquals(listOf(AiChunk.Stage(StageKind.WRITING)), second.filterIsInstance<AiChunk.Stage>())
        assertEquals(1, env.engine.loads.size)
    }

    @Test
    fun requestIsBuiltFromManifestEntry() = runTest {
        val env = Env(this)
        env.provider.generate(breakdownSpec()).toList()
        val r = env.engine.requests.single()
        assertEquals(OutputConstraint.JsonSchema(breakdownSpec().jsonSchema), r.constraint)
        assertEquals(3, r.prefix.size) // COMPACT: system + first example (user, assistant)
        assertEquals(0.1f, r.temperature) // LFM2.5 vendor temperature
        assertEquals(400, r.maxTokens)
    }

    @Test
    fun stuckNudgeIsNeverRunOnLocal() = runTest {
        val env = Env(this)
        val e = assertFailsWith<AiProviderException> {
            env.provider.generate(breakdownSpec(action = AiAction.STUCK_NUDGE)).toList()
        }
        assertEquals(AiFailure.UNAVAILABLE, e.failure)
        env.provider.prewarm(breakdownSpec(action = AiAction.STUCK_NUDGE))
        assertTrue(env.engine.loads.isEmpty() && env.engine.requests.isEmpty())
    }

    @Test
    fun backgroundAndMissingModelFailures() = runTest {
        val env = Env(this)
        env.fg.state.value = false
        assertEquals(
            AiFailure.NOT_FOREGROUND,
            assertFailsWith<AiProviderException> { env.provider.generate(breakdownSpec()).first() }.failure,
        )
        env.fg.state.value = true
        env.manager.uninstall()
        assertEquals(
            AiFailure.UNAVAILABLE,
            assertFailsWith<AiProviderException> { env.provider.generate(breakdownSpec()).toList() }.failure,
        )
    }

    @Test
    fun engineErrorIsUnknown() = runTest {
        val env = Env(this)
        env.engine.generateError = EngineException(ModelFailure.UNKNOWN, "decode prompt failed")
        val e = assertFailsWith<AiProviderException> { env.provider.generate(breakdownSpec()).toList() }
        assertEquals(AiFailure.UNKNOWN, e.failure)
    }

    @Test
    fun prewarmLoadsAndWarmsTheCompactPrefix() = runTest {
        val env = Env(this)
        env.provider.prewarm(breakdownSpec())
        assertEquals(1, env.engine.loads.size)
        val prefix = env.engine.warmUps.single()
        assertEquals(listOf(ChatMessage.Role.SYSTEM, ChatMessage.Role.USER, ChatMessage.Role.ASSISTANT), prefix.map { it.role })
        env.fg.state.value = false
        env.provider.prewarm(breakdownSpec())
        assertEquals(1, env.engine.warmUps.size)
    }

    @Test
    fun idleUnloadAfterFiveMinutes() = runTest {
        val env = Env(this)
        env.provider.generate(breakdownSpec()).toList()
        advanceTimeBy(5 * 60_000L - 1)
        assertTrue(env.engine.isLoaded)
        advanceTimeBy(2)
        runCurrent()
        assertFalse(env.engine.isLoaded)
    }

    @Test
    fun backgroundUnloadAfterSixtySeconds() = runTest {
        val env = Env(this)
        env.provider.generate(breakdownSpec()).toList()
        runCurrent()
        env.fg.state.value = false
        advanceTimeBy(59_000)
        assertTrue(env.engine.isLoaded)
        advanceTimeBy(1_001)
        runCurrent()
        assertFalse(env.engine.isLoaded)
    }

    @Test
    fun returningToForegroundCancelsBackgroundUnload() = runTest {
        val env = Env(this)
        env.provider.generate(breakdownSpec()).toList()
        runCurrent()
        env.fg.state.value = false
        advanceTimeBy(30_000)
        env.fg.state.value = true
        advanceTimeBy(40_000)
        runCurrent()
        assertTrue(env.engine.isLoaded)
    }

    @Test
    fun memoryPressureUnloadsAtOnceOrAfterTheRunningGeneration() = runTest {
        val env = Env(this)
        env.provider.generate(breakdownSpec()).toList()
        runCurrent()
        env.memory.signals.emit(Unit)
        runCurrent()
        assertFalse(env.engine.isLoaded)

        val gate = CompletableDeferred<Unit>()
        env.engine.gate = gate
        val job = launch { env.provider.generate(breakdownSpec()).toList() }
        runCurrent()
        assertTrue(env.engine.isLoaded)
        env.memory.signals.emit(Unit)
        runCurrent()
        assertTrue(env.engine.isLoaded) // never under a running generation
        gate.complete(Unit)
        job.join()
        assertFalse(env.engine.isLoaded)
    }

    @Test
    fun cancellingTheCollectorCancelsTheEngine() = runTest {
        val env = Env(this)
        env.engine.gate = CompletableDeferred()
        val job = launch { env.provider.generate(breakdownSpec()).toList() }
        runCurrent()
        job.cancel()
        job.join()
        assertEquals(1, env.engine.cancelledGenerations)
    }

    @Test
    fun releaseUnloads() = runTest {
        val env = Env(this)
        env.provider.generate(breakdownSpec()).toList()
        env.provider.release()
        assertFalse(env.engine.isLoaded)
    }

    @Test
    fun speedProbeLoadsAndMeasures() = runTest {
        val env = Env(this)
        assertEquals(12.5f, env.provider.measure(env.manager.path!!))
    }

    @Test
    fun tryItReportsFirstStep() = runTest {
        val env = Env(this)
        val controller = DefaultLocalModelController(env.manager, env.provider, TestModels.MANIFEST, FakeDeviceInfo())
        val r = controller.tryIt()
        assertIs<TryItResult.Success>(r)
        assertEquals("Wipe the counter", r.firstStepText)
        assertTrue(r.totalMs >= r.firstStepMs)
        env.manager.uninstall()
        assertEquals(TryItResult.Failed(ModelFailure.LOAD_FAILED), controller.tryIt())
    }

    @Test
    fun retryHalvesTemperature() = runTest {
        val env = Env(this)
        env.provider.generate(breakdownSpec(retry = RetryTurn("{}", "Return 4 to 7 steps."))).toList()
        assertEquals(0.05f, env.engine.requests.single().temperature)
    }
}
