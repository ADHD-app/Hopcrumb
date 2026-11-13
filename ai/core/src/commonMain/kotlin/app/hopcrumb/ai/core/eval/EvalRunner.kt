package app.hopcrumb.ai.core.eval

import app.hopcrumb.ai.core.AiCapability
import app.hopcrumb.ai.core.AiChunk
import app.hopcrumb.ai.core.AiGuardStore
import app.hopcrumb.ai.core.AiProvider
import app.hopcrumb.ai.core.AiRunObserver
import app.hopcrumb.ai.core.AiTimeouts
import app.hopcrumb.ai.core.AttemptReport
import app.hopcrumb.ai.core.CannedNudges
import app.hopcrumb.ai.core.PromptCatalog
import app.hopcrumb.ai.core.PromptSpec
import app.hopcrumb.ai.core.ReplyValidator
import app.hopcrumb.ai.core.RuleSplitter
import app.hopcrumb.ai.core.SafetyChecker
import app.hopcrumb.ai.core.StreamMode
import app.hopcrumb.ai.core.StructuredOutput
import app.hopcrumb.ai.core.TemplateMatcher
import app.hopcrumb.ai.core.TieredStepWriter
import app.hopcrumb.ai.core.TierGuards
import app.hopcrumb.ai.core.TierResolution
import app.hopcrumb.ai.core.WriterOptions
import app.hopcrumb.core.domain.ai.AiEvent
import app.hopcrumb.core.domain.ai.AiRequest
import app.hopcrumb.core.domain.ai.StageKind
import app.hopcrumb.core.domain.model.AiAction
import app.hopcrumb.core.domain.model.AiPreference
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.DetailLevel
import app.hopcrumb.core.domain.model.PlatformAiStatus
import app.hopcrumb.core.domain.model.Template
import app.hopcrumb.core.domain.port.AppForegroundState
import app.hopcrumb.core.domain.port.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow

/**
 * Eval runner of plan §6.9.1: runs each task at the eval detail level, N runs, through the production
 * [TieredStepWriter] path with the fallback chain switched off, and records raw text, steps, validator verdicts,
 * attempts used, time to first step and total time. The template baseline runs the same path on the NONE tier.
 */
class EvalRunner(
    private val clock: Clock,
    private val device: String = "",
    private val os: String = "",
    private val foreground: AppForegroundState = EvalForeground,
    private val timeouts: AiTimeouts = AiTimeouts(),
) {
    /** Runs [tasks] [runs] times each on [provider]. [label] names the provider in the report. */
    suspend fun run(
        provider: AiProvider,
        label: String,
        tasks: List<EvalTask> = EvalSet.BUILT_IN.tasks,
        runs: Int = 1,
        detail: DetailLevel = EvalSet.BUILT_IN.detailLevel,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): List<EvalRecord> {
        val cap = runCatching { provider.capability() }.getOrNull()
        val total = tasks.size * runs
        val out = mutableListOf<EvalRecord>()
        for (run in 1..runs) {
            for (task in tasks) {
                out += runOne(provider, label, cap, task.id, task.text, run, detail, templates = emptyList())
                onProgress(out.size, total)
            }
        }
        return out
    }

    /** One deterministic run per task with the template matcher as the "provider" (plan §6.9.1 template baseline). */
    suspend fun runTemplateBaseline(
        templates: List<Template>,
        tasks: List<EvalTask> = EvalSet.BUILT_IN.tasks,
        detail: DetailLevel = EvalSet.BUILT_IN.detailLevel,
    ): List<EvalRecord> = tasks.map { runOne(null, TEMPLATE_LABEL, null, it.id, it.text, 1, detail, templates) }

    private suspend fun runOne(
        provider: AiProvider?,
        label: String,
        cap: AiCapability?,
        taskId: String,
        text: String,
        run: Int,
        detail: DetailLevel,
        templates: List<Template>,
    ): EvalRecord {
        val attempts = mutableListOf<AttemptReport>()
        val tier = provider?.tier ?: AiTier.NONE
        val resolution = TierResolution(
            tier = tier,
            preference = AiPreference.AUTO,
            platform = provider?.takeIf { it.tier == AiTier.PLATFORM },
            platformCapability = cap?.takeIf { it.tier == AiTier.PLATFORM },
            local = provider?.takeIf { it.tier == AiTier.LOCAL },
            localCapability = cap?.takeIf { it.tier == AiTier.LOCAL },
            guards = TierGuards(),
        )
        val writer = TieredStepWriter(
            tiers = { resolution },
            guardStore = AiGuardStore(),
            catalog = PromptCatalog(),
            validator = ReplyValidator(),
            safety = SafetyChecker(),
            splitter = RuleSplitter(),
            matcher = TemplateMatcher(),
            templates = { templates },
            nudges = CannedNudges(),
            foreground = foreground,
            clock = clock,
            timeouts = timeouts,
            options = WriterOptions(fallbackChain = false, forcedTier = tier),
            observer = AiRunObserver { attempts += it },
        )
        val request = AiRequest(
            action = AiAction.BREAKDOWN, taskTitle = text, taskNotes = null, detail = detail,
            stepText = null, prevStepText = null, nextStepText = null, dumpText = null,
        )
        val start = clock.nowMs()
        var firstStepMs: Long? = null
        val steps = mutableListOf<EvalStep>()
        var valid = false
        var failure: String? = null
        var templateName: String? = null
        var totalMs = 0L
        writer.run(request).collect { e ->
            when (e) {
                is AiEvent.StepReady -> {
                    if (firstStepMs == null) firstStepMs = clock.nowMs() - start
                    steps += EvalStep(e.text, e.estimateMin)
                }
                is AiEvent.Restarted -> steps.clear()
                is AiEvent.Completed -> {
                    valid = !e.fellBack
                    templateName = e.templateName
                    totalMs = e.totalMs
                }
                is AiEvent.Failed -> {
                    failure = e.reason.name
                    totalMs = clock.nowMs() - start
                }
                else -> Unit
            }
        }
        return EvalRecord(
            taskId = taskId,
            run = run,
            provider = label,
            tier = tier,
            modelName = cap?.modelName,
            device = device,
            os = os,
            detail = detail,
            input = text,
            rawText = attempts.map { it.rawText },
            steps = steps.toList(),
            valid = valid,
            attempts = attempts.size,
            invalidReasons = attempts.flatMap { it.invalidReasons }.map { it.name }.distinct(),
            drops = attempts.flatMap { it.drops }.map { it.name },
            failure = failure,
            templateName = templateName,
            firstStepMs = firstStepMs,
            totalMs = totalMs,
            timestamp = start,
        )
    }

    companion object {
        const val TEMPLATE_LABEL = "templates"
    }
}

private object EvalForeground : AppForegroundState {
    override val isForeground: StateFlow<Boolean> = MutableStateFlow(true)
}

/**
 * Replays recorded model replies (plan §6.9.1 "fake-provider tests"): call n of [generate] streams `replies[n]` (the
 * last one again once they run out), in chunks of [chunkSize] characters as DELTA or growing SNAPSHOT chunks.
 */
class RecordedReplyProvider(
    private val replies: List<String>,
    override val tier: AiTier = AiTier.PLATFORM,
    private val mode: StreamMode = StreamMode.DELTA,
    private val chunkSize: Int = 7,
    private val modelName: String = "recorded",
) : AiProvider {
    private var calls = 0

    override suspend fun capability(): AiCapability = AiCapability(
        tier = tier,
        status = PlatformAiStatus.AVAILABLE,
        modelName = modelName,
        allowListed = true,
        streamMode = mode,
        structuredOutput = StructuredOutput.PROMPT_ONLY,
        supportsPrefixCache = false,
        tokenLimit = null,
    )

    override fun generate(spec: PromptSpec): Flow<AiChunk> = flow {
        val reply = replies.getOrElse(calls) { replies.lastOrNull().orEmpty() }
        calls++
        emit(AiChunk.Stage(StageKind.WRITING))
        var i = 0
        while (i < reply.length) {
            val end = minOf(reply.length, i + chunkSize)
            emit(if (mode == StreamMode.DELTA) AiChunk.Delta(reply.substring(i, end)) else AiChunk.Snapshot(reply.substring(0, end)))
            i = end
        }
    }
}
