package app.hopcrumb.ai.provider.local

import app.hopcrumb.ai.core.AiCapability
import app.hopcrumb.ai.core.AiChunk
import app.hopcrumb.ai.core.AiGuardStore
import app.hopcrumb.ai.core.AiProvider
import app.hopcrumb.ai.core.AiProviderException
import app.hopcrumb.ai.core.LocalTierGate
import app.hopcrumb.ai.core.PlatformStatusMapping
import app.hopcrumb.ai.core.PromptSpec
import app.hopcrumb.ai.core.StreamMode
import app.hopcrumb.ai.core.StructuredOutput
import app.hopcrumb.core.domain.ai.StageKind
import app.hopcrumb.core.domain.model.AiAction
import app.hopcrumb.core.domain.model.AiFailure
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.port.AppForegroundState
import app.hopcrumb.core.domain.port.DeviceInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** D-20: keep the model 5 minutes after last use in front; unload 60 s after going to the background; at once on pressure. */
data class UnloadPolicy(val idleMs: Long = 5 * 60_000L, val backgroundMs: Long = 60_000L)

/**
 * LOCAL tier (plan §6.6): an [AiProvider] over a [LocalLlmEngine] and the [ModelManager].
 *
 * - Loads on demand (emitting `Stage(WAKING_UP)`), after the load precondition `availableRam >= size + 400 MiB` and
 *   not system-low-memory (plan §6.3.2); a failed precondition is UNAVAILABLE and the model stays installed.
 * - Crash-loop guard (plan §6.6.5): every native load or generation runs between
 *   [AiGuardStore.beginLocalGeneration] and [AiGuardStore.endLocalGeneration] (TieredStepWriter does the same around
 *   requests; double marking is harmless). With `localDisabledByGuard` the provider refuses work.
 * - Prompt C (stuck nudge) is never run on LOCAL (D-30): UNAVAILABLE, so the chain falls to the canned line.
 * - Unload policy [UnloadPolicy] (D-20) driven by [foreground] and [memory].
 */
class LocalLlmProvider(
    private val engine: LocalLlmEngine,
    private val models: ModelManager,
    private val device: DeviceInfo,
    private val guardStore: AiGuardStore,
    private val scope: CoroutineScope,
    private val foreground: AppForegroundState? = null,
    private val memory: MemoryPressureSource = NoMemoryPressure,
    private val engineConfig: EngineConfig = EngineConfig(gpuLayers = defaultGpuLayers),
    private val policy: UnloadPolicy = UnloadPolicy(),
) : AiProvider, ModelSpeedProbe {
    override val tier: AiTier = AiTier.LOCAL

    /** Serialises loads, generations and unloads of this provider. */
    private val opLock = Mutex()
    private var busy = 0
    private var unloadWhenIdle = false
    private var idleJob: Job? = null
    private var backgroundJob: Job? = null
    private var watchers: Job? = null

    override suspend fun capability(): AiCapability {
        models.reconcile()
        val s = models.state.value
        val entry = models.installedEntry()
        return AiCapability(
            tier = tier,
            status = PlatformStatusMapping.fromLocal(s.status),
            modelName = s.modelId,
            // LOCAL models are pinned in the manifest and evaluated before they are listed there.
            allowListed = true,
            streamMode = StreamMode.DELTA,
            structuredOutput = StructuredOutput.GRAMMAR,
            supportsPrefixCache = engine.supportsPrefixCache,
            tokenLimit = entry?.contextTokens,
        )
    }

    /** Load the model and warm the prefix in the background (plan §6.6.3). Never throws. */
    override suspend fun prewarm(spec: PromptSpec) {
        try {
            if (spec.action == AiAction.STUCK_NUDGE || foreground?.isForeground?.value == false) return
            guardStore.load()
            if (guardStore.guards.value.localDisabledByGuard) return
            val path = models.installedModelPath() ?: return
            val entry = models.installedEntry() ?: return
            withOp {
                guarded(countsAsGeneration = false) {
                    ensureLoaded(path, entry)
                    engine.warmUp(LocalRequestBuilder.build(spec, entry).prefix)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // never throws; the request itself will report the failure
        }
    }

    override fun generate(spec: PromptSpec): Flow<AiChunk> = flow {
        if (spec.action == AiAction.STUCK_NUDGE) throw AiProviderException(AiFailure.UNAVAILABLE, "D-30: no nudge on LOCAL")
        if (foreground?.isForeground?.value == false) throw AiProviderException(AiFailure.NOT_FOREGROUND)
        guardStore.load()
        if (guardStore.guards.value.localDisabledByGuard) {
            throw AiProviderException(AiFailure.UNAVAILABLE, "LOCAL switched off by the crash guard")
        }
        val path = models.installedModelPath() ?: throw AiProviderException(AiFailure.UNAVAILABLE, "no installed model")
        val entry = models.installedEntry() ?: throw AiProviderException(AiFailure.UNAVAILABLE, "no manifest entry")
        val request = LocalRequestBuilder.build(spec, entry)
        // Before waiting for the lock: a background pre-warm may be loading right now, and the wait counts as warm-up.
        var wakingUp = needsLoad(path)
        if (wakingUp) emit(AiChunk.Stage(StageKind.WAKING_UP))
        withOp {
            guarded(countsAsGeneration = true) {
                if (needsLoad(path)) {
                    if (!wakingUp) emit(AiChunk.Stage(StageKind.WAKING_UP))
                    wakingUp = true
                    ensureLoaded(path, entry)
                }
                emit(AiChunk.Stage(StageKind.WRITING))
                try {
                    engine.generate(request).collect { emit(AiChunk.Delta(it)) }
                } catch (e: EngineException) {
                    throw AiProviderException(AiFailure.UNKNOWN, e.message, e)
                }
            }
        }
    }

    /** [ModelSpeedProbe]: one-off check after install (AC-F10-9). */
    override suspend fun measure(modelPath: String): Float? = runCatchingNonCancel {
        val entry = models.installedEntry() ?: return@runCatchingNonCancel null
        withOp {
            guarded(countsAsGeneration = false) {
                ensureLoaded(modelPath, entry)
                engine.measureTokensPerSecond()
            }
        }
    }

    override suspend fun release() {
        idleJob?.cancel()
        backgroundJob?.cancel()
        opLock.withLock { if (engine.isLoaded) engine.unload() }
    }

    /** Memory-pressure signal (also wired to [memory]): unload at once, or right after the running generation. */
    fun onMemoryPressure() {
        scope.launch {
            if (busy > 0) unloadWhenIdle = true else unloadIfLoaded()
        }
    }

    // ── internals ──────────────────────────────────────────────────────────────────────────────────────────────────

    private fun needsLoad(path: String) = !engine.isLoaded || engine.loadedModelPath != path

    /** Must hold [opLock]. */
    private suspend fun ensureLoaded(path: String, entry: ModelManifestEntry) {
        if (!needsLoad(path)) return
        if (!LocalTierGate.canLoad(device, entry.sizeBytes, memory.isSystemLowMemory())) {
            throw AiProviderException(AiFailure.UNAVAILABLE, "not enough free memory to load the model")
        }
        try {
            engine.load(path, engineConfig.copy(contextTokens = entry.contextTokens))
        } catch (e: EngineException) {
            throw AiProviderException(AiFailure.UNAVAILABLE, e.message, e)
        }
        startWatchers()
    }

    private suspend fun <T> withOp(block: suspend () -> T): T = opLock.withLock {
        busy++
        idleJob?.cancel()
        try {
            block()
        } finally {
            busy--
            if (unloadWhenIdle) {
                unloadWhenIdle = false
                withContext(NonCancellable) { if (engine.isLoaded) engine.unload() }
            } else if (engine.isLoaded) {
                scheduleIdleUnload()
            }
        }
    }

    /** Crash-loop guard around native work. A load is not a generation: it leaves the crash count unchanged. */
    private suspend fun <T> guarded(countsAsGeneration: Boolean, block: suspend () -> T): T {
        guardStore.beginLocalGeneration()
        var ok = false
        try {
            return block().also { ok = true }
        } finally {
            withContext(NonCancellable) { guardStore.endLocalGeneration(success = ok && countsAsGeneration) }
        }
    }

    private fun scheduleIdleUnload() {
        idleJob?.cancel()
        idleJob = scope.launch {
            delay(policy.idleMs)
            unloadIfLoaded()
        }
    }

    private fun startWatchers() {
        if (watchers != null) return
        watchers = scope.launch {
            launch {
                foreground?.isForeground?.collect { fg ->
                    backgroundJob?.cancel()
                    if (!fg) {
                        backgroundJob = scope.launch {
                            delay(policy.backgroundMs)
                            unloadIfLoaded()
                        }
                    }
                }
            }
            launch { memory.events.collect { onMemoryPressure() } }
        }
    }

    private suspend fun unloadIfLoaded() {
        opLock.withLock { if (engine.isLoaded) engine.unload() }
    }
}
