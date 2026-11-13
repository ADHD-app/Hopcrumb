package app.hopcrumb.core.testing

import app.hopcrumb.ai.core.AiCapability
import app.hopcrumb.ai.core.AiChunk
import app.hopcrumb.ai.core.AiProvider
import app.hopcrumb.ai.core.AiProviderException
import app.hopcrumb.ai.core.PromptSpec
import app.hopcrumb.ai.core.StreamMode
import app.hopcrumb.ai.core.StructuredOutput
import app.hopcrumb.core.domain.ai.StageKind
import app.hopcrumb.core.domain.model.AiFailure
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.PlatformAiStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onCompletion

/**
 * Scripted [AiProvider] (plan §10.2): each [generate] call plays the next enqueued [Script] (chunks, delays, failures,
 * DELTA or SNAPSHOT). With no script left it plays [fallbackScript], or fails with UNAVAILABLE. Delays use coroutine
 * time, so tests run on virtual time.
 *
 * ```
 * val provider = FakeAiProvider(AiTier.PLATFORM)
 * provider.enqueue(FakeAiProvider.reply("""{"steps":[…]}""", chunkSize = 5, delayMs = 100))
 * provider.enqueue(FakeAiProvider.failure(AiFailure.BUSY_OR_QUOTA))
 * ```
 */
class FakeAiProvider(
    override val tier: AiTier = AiTier.PLATFORM,
    var capability: AiCapability = available(tier),
    var fallbackScript: Script? = null,
) : AiProvider {

    sealed interface Action {
        data class Emit(val chunk: AiChunk) : Action
        data class Wait(val ms: Long) : Action
        data class Fail(val error: Throwable) : Action

        /** Suspends until cancelled (a model that never answers). */
        data object Hang : Action
    }

    class Script(val actions: List<Action>)

    private val scripts = ArrayDeque<Script>()

    /** Every spec passed to [generate], in order. */
    val requests: MutableList<PromptSpec> = mutableListOf()

    /** Generations whose collector was cancelled before the script finished (native cancel must happen). */
    var cancellations: Int = 0
        private set
    var prewarmCalls: Int = 0
        private set
    var releaseCalls: Int = 0
        private set
    var capabilityCalls: Int = 0
        private set

    /** Percent steps for [setUp]. */
    var setUpProgress: List<Int> = listOf(0, 50, 100)

    fun enqueue(vararg script: Script): FakeAiProvider = apply { scripts.addAll(script) }

    val pendingScripts: Int get() = scripts.size

    override suspend fun capability(): AiCapability {
        capabilityCalls++
        return capability
    }

    override fun setUp(): Flow<Int> = flowOf(*setUpProgress.toTypedArray())

    override suspend fun prewarm(spec: PromptSpec) {
        prewarmCalls++
    }

    override fun generate(spec: PromptSpec): Flow<AiChunk> {
        var finished = false
        return flow {
            requests += spec
            val script = scripts.removeFirstOrNull() ?: fallbackScript
                ?: throw AiProviderException(AiFailure.UNAVAILABLE, "no script")
            for (action in script.actions) {
                when (action) {
                    is Action.Emit -> emit(action.chunk)
                    is Action.Wait -> delay(action.ms)
                    is Action.Fail -> throw action.error
                    Action.Hang -> awaitCancellation()
                }
            }
            finished = true
        }.onCompletion { cause -> if (cause is CancellationException && !finished) cancellations++ }
    }

    override suspend fun release() {
        releaseCalls++
    }

    /** Builds a [Script] step by step. */
    class ScriptBuilder {
        private val actions = mutableListOf<Action>()
        fun stage(kind: StageKind) = apply { actions += Action.Emit(AiChunk.Stage(kind)) }
        fun delta(text: String) = apply { actions += Action.Emit(AiChunk.Delta(text)) }
        fun snapshot(json: String) = apply { actions += Action.Emit(AiChunk.Snapshot(json)) }
        fun wait(ms: Long) = apply { actions += Action.Wait(ms) }
        fun fail(failure: AiFailure, isQuota: Boolean = false) =
            apply { actions += Action.Fail(AiProviderException(failure, failure.name, isQuota = isQuota)) }
        fun throwError(error: Throwable) = apply { actions += Action.Fail(error) }
        fun hang() = apply { actions += Action.Hang }

        /** [text] in pieces of [chunkSize], [delayMs] before each piece, as DELTA or growing SNAPSHOT chunks. */
        fun text(text: String, chunkSize: Int = 8, delayMs: Long = 0, mode: StreamMode = StreamMode.DELTA) = apply {
            var i = 0
            while (i < text.length) {
                val end = minOf(text.length, i + chunkSize)
                if (delayMs > 0) actions += Action.Wait(delayMs)
                actions += Action.Emit(
                    if (mode == StreamMode.DELTA) AiChunk.Delta(text.substring(i, end)) else AiChunk.Snapshot(text.substring(0, end)),
                )
                i = end
            }
        }

        fun build(): Script = Script(actions.toList())
    }

    companion object {
        fun script(block: ScriptBuilder.() -> Unit): Script = ScriptBuilder().apply(block).build()

        /** `Stage(WRITING)` then [text] streamed. */
        fun reply(
            text: String,
            chunkSize: Int = 8,
            delayMs: Long = 0,
            mode: StreamMode = StreamMode.DELTA,
            firstDelayMs: Long = 0,
        ): Script = script {
            stage(StageKind.WRITING)
            if (firstDelayMs > 0) wait(firstDelayMs)
            text(text, chunkSize, delayMs, mode)
        }

        /** Fails at once (after [afterMs]) with [failure]. */
        fun failure(failure: AiFailure, isQuota: Boolean = false, afterMs: Long = 0): Script = script {
            if (afterMs > 0) wait(afterMs)
            fail(failure, isQuota)
        }

        /** Never produces text. */
        fun silent(): Script = script {
            stage(StageKind.WRITING)
            hang()
        }

        fun available(
            tier: AiTier,
            mode: StreamMode = StreamMode.DELTA,
            modelName: String = "fake-${tier.name.lowercase()}",
            allowListed: Boolean = true,
        ): AiCapability = AiCapability(
            tier = tier,
            status = PlatformAiStatus.AVAILABLE,
            modelName = modelName,
            allowListed = allowListed,
            streamMode = mode,
            structuredOutput = when (tier) {
                AiTier.LOCAL -> StructuredOutput.GRAMMAR
                else -> if (mode == StreamMode.SNAPSHOT) StructuredOutput.GUIDED else StructuredOutput.PROMPT_ONLY
            },
            supportsPrefixCache = true,
            tokenLimit = 4_096,
        )
    }
}
