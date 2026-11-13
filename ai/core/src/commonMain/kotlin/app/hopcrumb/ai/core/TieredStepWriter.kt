package app.hopcrumb.ai.core

import app.hopcrumb.core.domain.ai.AiEvent
import app.hopcrumb.core.domain.ai.AiRequest
import app.hopcrumb.core.domain.ai.StageKind
import app.hopcrumb.core.domain.model.AiAction
import app.hopcrumb.core.domain.model.AiFailure
import app.hopcrumb.core.domain.model.AiPreference
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.DetailLevel
import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.Template
import app.hopcrumb.core.domain.port.AppForegroundState
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.StepWriter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.produce
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Limits of one tier (plan §6.3.5 table). */
data class TierTimeouts(
    /** `prewarm` or cold load, measured from `Stage(WAKING_UP)` to `Stage(WRITING)`. */
    val warmUpMs: Long,
    /** First text after generation starts → TIMEOUT. */
    val firstTextMs: Long,
    /** No new text after the first → STALLED. */
    val stallMs: Long,
    /** Per attempt, from generation start → TIMEOUT. */
    val hardLimitMs: Long,
)

data class AiTimeouts(
    val platform: TierTimeouts = TierTimeouts(warmUpMs = 10_000, firstTextMs = 10_000, stallMs = 6_000, hardLimitMs = 30_000),
    val local: TierTimeouts = TierTimeouts(warmUpMs = 30_000, firstTextMs = 20_000, stallMs = 10_000, hardLimitMs = 60_000),
    /** `Stage(STILL_WRITING)` after this long with no finished list (plan §6.5.9 item 6). */
    val stillWritingMs: Long = 10_000,
    /** Stuck nudge: model line within this, else a canned line. */
    val nudgeMs: Long = 3_000,
    /** BUSY: retry after each of these, inside the hard limit, then the next link. */
    val busyBackoffMs: List<Long> = listOf(500, 1_000, 2_000),
    /** Quota: PLATFORM is skipped for this long. */
    val quotaPauseMs: Long = 60 * 60 * 1_000L,
) {
    fun forTier(tier: AiTier): TierTimeouts = if (tier == AiTier.LOCAL) local else platform
}

data class WriterOptions(
    /**
     * When false (eval only, plan §6.9.1), a failed AI attempt ends with `Failed(reason)`: no second tier, no template,
     * rule splitter or canned line.
     */
    val fallbackChain: Boolean = true,
    /** Eval only: use this tier's provider whatever the resolution says. */
    val forcedTier: AiTier? = null,
)

/** One attempt as the eval harness records it. Never logged: it holds model output about the user's task. */
data class AttemptReport(
    val tier: AiTier,
    val attempt: Int,
    val rawText: String,
    /** Null when the attempt was valid. INVALID_OUTPUT when the validator rejected it. */
    val failure: AiFailure?,
    val invalidReasons: Set<InvalidReason>,
    val drops: List<DropReason>,
)

/** Eval hook (plan §6.9.1: raw text, validator verdicts, attempts used). Production passes null. */
fun interface AiRunObserver {
    fun onAttempt(report: AttemptReport)
}

/** Where the writer gets the tier and providers before each request. */
fun interface TierResolutionSource {
    suspend fun resolve(): TierResolution
}

/**
 * [StepWriter] of plan §6.1: safety check → tier → prompt → provider stream → incremental parser → validator → retry →
 * next tier → NONE path (templates, rule splitter, canned lines). Guarantees of §6.1:
 *
 * - BREAKDOWN ends with `Completed` (AI steps, or template steps with `fellBack = true` after an AI failure).
 * - SPLIT_DUMP ends with `Completed` (AI titles or rule-splitter titles).
 * - STUCK_NUDGE emits `NudgeReady` within 3 s (model line or canned line), then `Completed`.
 * - MAKE_SMALLER ends with `Completed` or `Failed(reason)`.
 * - Any action: `Failed(CANCELLED)` when a newer request replaces it; `Failed(NOT_FOREGROUND)` when the app leaves the
 *   foreground during generation (steps so far are kept). Cancelling the collector stops everything silently.
 *
 * Only one request runs at a time per instance (bind it as a Koin `single`): a new [run] cancels the one in flight and
 * waits for it to stop before starting.
 */
class TieredStepWriter(
    private val tiers: TierResolutionSource,
    private val guardStore: AiGuardStore,
    private val catalog: PromptCatalog,
    private val validator: ReplyValidator,
    private val safety: SafetyChecker,
    private val splitter: RuleSplitter,
    private val matcher: TemplateMatcher,
    private val templates: TemplateSource,
    private val nudges: CannedNudges,
    private val foreground: AppForegroundState,
    private val clock: Clock,
    private val timeouts: AiTimeouts = AiTimeouts(),
    private val options: WriterOptions = WriterOptions(),
    private val observer: AiRunObserver? = null,
    /**
     * Where the LOCAL prompt-A prefix is re-warmed after a "Make this smaller" or dump-split request (plan §6.6.3 item
     * 3). Null: no re-warm (tests, eval).
     */
    private val prewarmScope: CoroutineScope? = null,
) : StepWriter {

    private val registry = Mutex()
    private var inFlight: RunHandle? = null

    private class RunHandle {
        val termination = CompletableDeferred<AiFailure>()
        val done = CompletableDeferred<Unit>()
        var work: Job? = null
        var firstStepStarted = false
    }

    /**
     * The user tapped "Start step 1" during generation: if this attempt fails, step 1 stays on screen
     * (`Restarted(keepFirst = true)`) and the next attempt's first step is discarded (plan §6.5.5).
     */
    fun onFirstStepStarted() {
        inFlight?.firstStepStarted = true
    }

    override fun run(request: AiRequest): Flow<AiEvent> = channelFlow {
        val handle = RunHandle()
        try {
            acquire(handle)
            val ctx = RunContext(request, clock.nowMs(), handle, this)
            val work = launch { execute(ctx) }
            registry.withLock {
                handle.work = work
                if (handle.termination.isCompleted) work.cancel()
            }
            work.join()
            if (handle.termination.isCompleted) {
                // trySend: a replaced run must never block the request that replaced it.
                trySend(AiEvent.Failed(handle.termination.await()))
            }
        } finally {
            withContext(NonCancellable) {
                registry.withLock { if (inFlight === handle) inFlight = null }
                handle.done.complete(Unit)
            }
        }
    }

    private suspend fun acquire(handle: RunHandle) {
        val previous = registry.withLock { inFlight.also { inFlight = handle } } ?: return
        previous.termination.complete(AiFailure.CANCELLED)
        registry.withLock { previous.work }?.cancel()
        previous.done.await()
    }

    // ───────────────────────────── run ─────────────────────────────

    private inner class RunContext(
        val request: AiRequest,
        val startMs: Long,
        val handle: RunHandle,
        val sink: ProducerScope<AiEvent>,
    ) {
        var lastStage: StageKind? = null
        var shown = 0 // items emitted by the current attempt, cleared on Restarted
        fun elapsed(): Long = clock.nowMs() - startMs
        val keepFirst: Boolean get() = request.keepFirstStep || handle.firstStepStarted

        suspend fun emit(event: AiEvent) = sink.send(event)

        suspend fun stage(kind: StageKind) {
            if (kind != lastStage) {
                lastStage = kind
                emit(AiEvent.Stage(kind))
            }
        }

        /** A failed attempt's items must leave the screen before anything else is shown. */
        suspend fun restartIfShown() {
            if (shown > 0) {
                shown = 0
                emit(AiEvent.Restarted(keepFirst))
            }
        }
    }

    private class CleanInput(
        val title: String,
        val notes: String?,
        val step: String,
        val prev: String?,
        val next: String?,
        val dump: String,
        val userText: String,
    )

    private suspend fun execute(ctx: RunContext) = coroutineScope {
        val r = ctx.request
        val input = clean(r)
        val resolution = try {
            resolveTier()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
        val stillWriting = if (r.action != AiAction.STUCK_NUDGE && resolution?.tier != AiTier.NONE) {
            launch {
                delay(timeouts.stillWritingMs)
                ctx.stage(StageKind.STILL_WRITING)
            }
        } else {
            null
        }
        val terminal = when (r.action) {
            AiAction.BREAKDOWN, AiAction.MAKE_SMALLER -> runSteps(ctx, input, resolution)
            AiAction.SPLIT_DUMP -> runTitles(ctx, input, resolution)
            AiAction.STUCK_NUDGE -> runNudge(ctx, input, resolution)
        }
        stillWriting?.cancelAndJoin()
        ctx.emit(terminal)
    }

    private suspend fun resolveTier(): TierResolution {
        val res = tiers.resolve()
        val forced = options.forcedTier ?: return res
        return res.copy(tier = forced)
    }

    /** Safety check before anything (plan §6.5.7): matched sentences never reach a model, splitter or matcher. */
    private fun clean(r: AiRequest): CleanInput {
        fun c(text: String?): String? = text?.let { safety.check(it).cleanedText }
        val title = c(r.taskTitle).orEmpty()
        val notes = c(r.taskNotes)?.takeIf { it.isNotBlank() }
        val step = c(r.stepText).orEmpty()
        val prev = c(r.prevStepText)
        val next = c(r.nextStepText)
        val dump = c(r.dumpText).orEmpty()
        val userText = listOfNotNull(title, notes, step.takeIf { it.isNotEmpty() }, prev, next).joinToString("\n")
        return CleanInput(title, notes, step, prev, next, dump, userText)
    }

    // ───────────────────────────── links ─────────────────────────────

    private class Link(val tier: AiTier, val provider: AiProvider, val maxAttempts: Int)

    private sealed interface LinkOutcome {
        data object Success : LinkOutcome
        data class Failed(val reason: AiFailure) : LinkOutcome
        data class Terminal(val reason: AiFailure) : LinkOutcome
    }

    /** Plan §6.3.5: attempt 1 + retry on T; if T is PLATFORM and LOCAL is usable, ONE attempt on LOCAL. */
    private fun links(res: TierResolution?): List<Link> {
        if (res == null) return emptyList()
        val primary = res.provider ?: return emptyList()
        val out = mutableListOf(Link(res.tier, primary, maxAttempts = 2))
        val local = res.local
        if (options.fallbackChain && options.forcedTier == null && res.tier == AiTier.PLATFORM &&
            res.preference == AiPreference.AUTO && local != null && res.localUsable
        ) {
            out += Link(AiTier.LOCAL, local, maxAttempts = 1)
        }
        return out
    }

    private fun isTerminal(f: AiFailure) = f == AiFailure.CANCELLED || f == AiFailure.NOT_FOREGROUND

    private fun sourceOf(tier: AiTier) = if (tier == AiTier.LOCAL) StepSource.AI_LOCAL else StepSource.AI_PLATFORM

    // ───────────────────────────── BREAKDOWN / MAKE_SMALLER ─────────────────────────────

    private suspend fun runSteps(ctx: RunContext, input: CleanInput, res: TierResolution?): AiEvent {
        val action = ctx.request.action
        if (action == AiAction.BREAKDOWN && input.title.isBlank()) {
            // Everything was a crisis sentence (or empty): no steps are generated for it (AC-F13-3).
            return AiEvent.Completed(AiTier.NONE, ctx.elapsed(), fellBack = false, templateName = null)
        }
        if (action == AiAction.MAKE_SMALLER && input.step.isBlank()) return AiEvent.Failed(AiFailure.BLOCKED)

        var lastFailure: AiFailure? = null
        val links = links(res)
        if (links.isNotEmpty()) ctx.stage(StageKind.WRITING)
        for (link in links) {
            when (val out = runStepsLink(ctx, input, link)) {
                LinkOutcome.Success -> {
                    if (action == AiAction.MAKE_SMALLER) rewarmLocal(link)
                    return AiEvent.Completed(link.tier, ctx.elapsed(), fellBack = false, templateName = null)
                }
                is LinkOutcome.Terminal -> return AiEvent.Failed(out.reason)
                is LinkOutcome.Failed -> lastFailure = out.reason
            }
        }
        val aiTried = links.isNotEmpty()
        if (aiTried && !options.fallbackChain) return AiEvent.Failed(lastFailure ?: AiFailure.UNKNOWN)
        return when (action) {
            AiAction.MAKE_SMALLER -> AiEvent.Failed(lastFailure ?: AiFailure.UNAVAILABLE)
            else -> applyTemplate(ctx, input, fellBack = aiTried)
        }
    }

    /**
     * Prompts B and D overwrite the LOCAL prefix cache; re-warm prompt A at once while the app is in front (plan §6.6.3
     * item 3). Fire and forget: `prewarm` never throws and never delays the result.
     */
    private fun rewarmLocal(link: Link) {
        val scope = prewarmScope ?: return
        if (link.tier != AiTier.LOCAL || !foreground.isForeground.value) return
        val prefixSpec = catalog.breakdown(title = "", notes = null, detail = DetailLevel.REGULAR)
        scope.launch { runCatchingNonCancel { link.provider.prewarm(prefixSpec) } }
    }

    private suspend fun applyTemplate(ctx: RunContext, input: CleanInput, fellBack: Boolean): AiEvent {
        val list: List<Template> = try {
            templates.templates()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            emptyList()
        }
        val template = matcher.match(input.title, list)
        val skipFirst = ctx.keepFirst
        template.steps.forEachIndexed { i, s ->
            if (i == 0 && skipFirst) return@forEachIndexed
            ctx.emit(AiEvent.StepReady(s.text, s.estimateMin, StepSource.TEMPLATE))
        }
        return AiEvent.Completed(AiTier.NONE, ctx.elapsed(), fellBack = fellBack, templateName = template.name)
    }

    private suspend fun runStepsLink(ctx: RunContext, input: CleanInput, link: Link): LinkOutcome {
        val r = ctx.request
        val detail = r.detail ?: DetailLevel.REGULAR
        var retry: RetryTurn? = null
        for (attempt in 1..link.maxAttempts) {
            val spec = catalog.forRequest(
                r.copy(taskTitle = input.title, taskNotes = input.notes, stepText = input.step,
                    prevStepText = input.prev, nextStepText = input.next),
                retry = retry,
            )
            val session = validator.steps(r.action, detail, attempt, input.userText)
            val skipFirst = ctx.keepFirst && r.action == AiAction.BREAKDOWN
            var skipped = false
            val kind = if (r.action == AiAction.MAKE_SMALLER) OutputKind.SMALLER_STEPS else OutputKind.STEPS
            val result = streamWithBusyRetry(ctx, link, spec, kind) { item ->
                val raw = (item as? RawItem.Step)?.value ?: return@streamWithBusyRetry true
                when (val v = session.accept(raw)) {
                    is StepVerdict.Kept -> {
                        if (v.show) {
                            if (skipFirst && !skipped) {
                                skipped = true
                            } else {
                                ctx.emit(AiEvent.StepReady(v.step.text, v.step.estimateMin, sourceOf(link.tier)))
                                ctx.shown++
                            }
                        }
                        true
                    }
                    is StepVerdict.Dropped -> true
                    is StepVerdict.Abort -> false
                }
            }
            when (result) {
                is StreamResult.Finished, is StreamResult.Aborted -> {
                    val judgement = when (result) {
                        is StreamResult.Finished -> session.judge(result.outcome)
                        else -> Judgement.Invalid(
                            setOf(InvalidReason.STEP1_TOO_LONG),
                            RetryHints(firstStepTooLong = true, stepTooLong = DropReason.TOO_LONG in session.drops),
                        )
                    }
                    val text = result.text
                    when (judgement) {
                        is Judgement.Valid -> {
                            report(link.tier, attempt, text, null, emptySet(), session.drops)
                            ctx.shown = 0
                            return LinkOutcome.Success
                        }
                        is Judgement.Invalid -> {
                            report(link.tier, attempt, text, AiFailure.INVALID_OUTPUT, judgement.reasons, session.drops)
                            ctx.restartIfShown()
                            retry = RetryTurn(text, catalog.corrections(r.action, judgement.hints, detail))
                        }
                    }
                }
                is StreamResult.Failure -> {
                    report(link.tier, attempt, result.text, result.failure, emptySet(), session.drops)
                    if (isTerminal(result.failure)) return LinkOutcome.Terminal(result.failure)
                    ctx.restartIfShown()
                    return LinkOutcome.Failed(result.failure)
                }
            }
        }
        return LinkOutcome.Failed(AiFailure.INVALID_OUTPUT)
    }

    // ───────────────────────────── SPLIT_DUMP ─────────────────────────────

    private suspend fun runTitles(ctx: RunContext, input: CleanInput, res: TierResolution?): AiEvent {
        val chunks = DumpChunker.chunks(input.dump)
        if (chunks.isEmpty()) {
            // "Saved. Nothing to turn into tasks right now."
            return AiEvent.Completed(AiTier.NONE, ctx.elapsed(), fellBack = false, templateName = null)
        }
        var lastFailure: AiFailure? = null
        val links = links(res)
        if (links.isNotEmpty()) ctx.stage(StageKind.WRITING)
        for (link in links) {
            when (val out = runTitlesLink(ctx, input, chunks, link)) {
                LinkOutcome.Success -> {
                    rewarmLocal(link)
                    return AiEvent.Completed(link.tier, ctx.elapsed(), fellBack = false, templateName = null)
                }
                is LinkOutcome.Terminal -> return AiEvent.Failed(out.reason)
                is LinkOutcome.Failed -> lastFailure = out.reason
            }
        }
        val aiTried = links.isNotEmpty()
        if (aiTried && !options.fallbackChain) return AiEvent.Failed(lastFailure ?: AiFailure.UNKNOWN)
        splitter.split(input.dump).forEach { ctx.emit(AiEvent.TaskTitleReady(it)) }
        return AiEvent.Completed(AiTier.NONE, ctx.elapsed(), fellBack = aiTried, templateName = null)
    }

    private suspend fun runTitlesLink(ctx: RunContext, input: CleanInput, chunks: List<String>, link: Link): LinkOutcome {
        val titles = validator.titles(input.dump)
        for (chunk in chunks) {
            var retry: RetryTurn? = null
            var chunkDone = false
            for (attempt in 1..link.maxAttempts) {
                titles.startChunk()
                val sizeBefore = titles.kept.size
                val spec = catalog.splitDump(chunk, retry)
                val result = streamWithBusyRetry(ctx, link, spec, OutputKind.TASKS) { item ->
                    val raw = (item as? RawItem.Title)?.value ?: return@streamWithBusyRetry true
                    val v = titles.accept(raw)
                    if (v is TitleVerdict.Kept) {
                        ctx.emit(AiEvent.TaskTitleReady(v.title))
                        ctx.shown++
                    }
                    true
                }
                when (result) {
                    is StreamResult.Failure -> {
                        report(link.tier, attempt, result.text, result.failure, emptySet(), titles.drops)
                        if (isTerminal(result.failure)) return LinkOutcome.Terminal(result.failure)
                        ctx.restartIfShown()
                        return LinkOutcome.Failed(result.failure)
                    }
                    is StreamResult.Finished, is StreamResult.Aborted -> {
                        val judgement = if (result is StreamResult.Finished) {
                            titles.judgeChunk(result.outcome)
                        } else {
                            Judgement.Invalid(setOf(InvalidReason.NO_PARSE), RetryHints())
                        }
                        if (judgement is Judgement.Valid) {
                            report(link.tier, attempt, result.text, null, emptySet(), titles.drops)
                            chunkDone = true
                            break
                        }
                        val reasons = (judgement as Judgement.Invalid).reasons
                        report(link.tier, attempt, result.text, AiFailure.INVALID_OUTPUT, reasons, titles.drops)
                        // Drop this attempt's titles; re-show the earlier chunks' titles after the restart.
                        val addedHere = titles.kept.size > sizeBefore
                        titles.rollback(sizeBefore)
                        if (addedHere || ctx.shown > 0) {
                            ctx.restartIfShown()
                            titles.kept.forEach {
                                ctx.emit(AiEvent.TaskTitleReady(it))
                                ctx.shown++
                            }
                        }
                        retry = RetryTurn(result.text, catalog.corrections(AiAction.SPLIT_DUMP, RetryHints()))
                    }
                }
            }
            if (!chunkDone) {
                ctx.restartIfShown()
                return LinkOutcome.Failed(AiFailure.INVALID_OUTPUT)
            }
        }
        ctx.shown = 0
        return LinkOutcome.Success
    }

    // ───────────────────────────── STUCK_NUDGE ─────────────────────────────

    private suspend fun runNudge(ctx: RunContext, input: CleanInput, res: TierResolution?): AiEvent {
        val provider = res?.platform
        // D-30: prompt C runs only on PLATFORM; LOCAL and NONE use a canned line at once.
        if (res?.tier == AiTier.PLATFORM && provider != null && input.step.isNotBlank()) {
            val link = Link(AiTier.PLATFORM, provider, maxAttempts = 1)
            val budget = timeouts.nudgeMs - ctx.elapsed()
            var failure: AiFailure? = AiFailure.TIMEOUT
            val text = withTimeoutOrNull(budget.coerceAtLeast(1)) {
                var nudge: String? = null
                val result = streamAttempt(ctx, link, catalog.stuckNudge(input.title, input.step), OutputKind.NUDGE) { item ->
                    if (item is RawItem.Nudge) nudge = item.text
                    true
                }
                when (result) {
                    is StreamResult.Failure -> {
                        failure = result.failure
                        report(AiTier.PLATFORM, 1, result.text, result.failure, emptySet(), emptyList())
                        null
                    }
                    else -> {
                        val valid = validator.nudge(nudge, input.userText)
                        failure = if (valid == null) AiFailure.INVALID_OUTPUT else null
                        report(AiTier.PLATFORM, 1, result.text, failure,
                            if (valid == null) setOf(InvalidReason.NO_PARSE) else emptySet(), emptyList())
                        valid
                    }
                }
            }
            if (text != null) {
                ctx.emit(AiEvent.NudgeReady(text))
                return AiEvent.Completed(AiTier.PLATFORM, ctx.elapsed(), fellBack = false, templateName = null)
            }
            val f = failure ?: AiFailure.UNKNOWN
            if (isTerminal(f)) return AiEvent.Failed(f)
            if (!options.fallbackChain) return AiEvent.Failed(f)
            ctx.emit(AiEvent.NudgeReady(cannedNudge()))
            return AiEvent.Completed(AiTier.NONE, ctx.elapsed(), fellBack = true, templateName = null)
        }
        ctx.emit(AiEvent.NudgeReady(cannedNudge()))
        return AiEvent.Completed(AiTier.NONE, ctx.elapsed(), fellBack = false, templateName = null)
    }

    private suspend fun cannedNudge(): String = try {
        nudges.next()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        CannedNudges.LINES.first()
    }

    // ───────────────────────────── one attempt ─────────────────────────────

    private sealed interface StreamResult {
        val text: String

        data class Finished(override val text: String, val outcome: ParseOutcome) : StreamResult
        data class Aborted(override val text: String) : StreamResult
        data class Failure(val failure: AiFailure, val isQuota: Boolean, override val text: String) : StreamResult
    }

    private sealed interface Signal {
        data class Chunk(val chunk: AiChunk) : Signal
        data class Error(val error: Throwable) : Signal
    }

    /** BUSY: back off 0.5 s, 1 s, 2 s inside the hard limit, then give up. Quota: pause PLATFORM for 60 minutes. */
    private suspend fun streamWithBusyRetry(
        ctx: RunContext,
        link: Link,
        spec: PromptSpec,
        kind: OutputKind,
        onItem: suspend (RawItem) -> Boolean,
    ): StreamResult {
        val deadline = clock.nowMs() + timeouts.forTier(link.tier).hardLimitMs
        var busyIndex = 0
        while (true) {
            val result = streamAttempt(ctx, link, spec, kind, onItem)
            if (result !is StreamResult.Failure || result.failure != AiFailure.BUSY_OR_QUOTA) return result
            if (result.isQuota) {
                if (link.tier == AiTier.PLATFORM) guardStore.blockPlatformUntil(clock.nowMs() + timeouts.quotaPauseMs)
                return result
            }
            val wait = timeouts.busyBackoffMs.getOrNull(busyIndex++) ?: return result
            if (clock.nowMs() + wait >= deadline) return result
            ctx.restartIfShown()
            delay(wait)
        }
    }

    /**
     * Runs one provider stream with the limits of plan §6.3.5 and feeds closed items to [onItem] (false = abort).
     * Stops the provider (by cancelling its flow) on timeout, stall, abort or when the app leaves the foreground.
     */
    @OptIn(ExperimentalCoroutinesApi::class) // produce: stable in practice, still marked experimental
    private suspend fun streamAttempt(
        ctx: RunContext,
        link: Link,
        spec: PromptSpec,
        kind: OutputKind,
        onItem: suspend (RawItem) -> Boolean,
    ): StreamResult = coroutineScope {
        if (!foreground.isForeground.value) return@coroutineScope StreamResult.Failure(AiFailure.NOT_FOREGROUND, false, "")
        val t = timeouts.forTier(link.tier)
        if (link.tier == AiTier.LOCAL) guardStore.beginLocalGeneration()
        var nativeReturned = false
        val signals = produce {
            try {
                link.provider.generate(spec).collect { send(Signal.Chunk(it)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                // A provider that throws (from generate() itself or from its flow) is a failed attempt, never a crash.
                send(Signal.Error(e))
            }
        }
        var lostForeground = false
        val watcher = launch {
            foreground.isForeground.first { !it }
            lostForeground = true
            signals.cancel()
        }
        var parser: IncrementalJsonParser? = null
        var delivered = 0
        val attemptStart = clock.nowMs()
        var warmingSince: Long? = null
        var genStart = attemptStart
        var lastText: Long? = null
        fun text() = parser?.text.orEmpty()

        try {
            while (true) {
                val now = clock.nowMs()
                val ws = warmingSince
                val lt = lastText
                val (deadline, onExpiry) = when {
                    ws != null -> (ws + t.warmUpMs) to AiFailure.TIMEOUT
                    lt == null -> minOf(genStart + t.firstTextMs, genStart + t.hardLimitMs) to AiFailure.TIMEOUT
                    lt + t.stallMs < genStart + t.hardLimitMs -> (lt + t.stallMs) to AiFailure.STALLED
                    else -> (genStart + t.hardLimitMs) to AiFailure.TIMEOUT
                }
                val wait = deadline - now
                if (wait <= 0) return@coroutineScope StreamResult.Failure(onExpiry, false, text())
                val received = withTimeoutOrNull(wait) { signals.receiveCatching() }
                    ?: return@coroutineScope StreamResult.Failure(onExpiry, false, text())
                if (received.isClosed) {
                    if (lostForeground) return@coroutineScope StreamResult.Failure(AiFailure.NOT_FOREGROUND, false, text())
                    if (received.exceptionOrNull() != null) {
                        return@coroutineScope StreamResult.Failure(AiFailure.UNKNOWN, false, text())
                    }
                    nativeReturned = true
                    val p = parser ?: IncrementalJsonParser(kind, StreamMode.DELTA)
                    val outcome = p.finish()
                    for (item in outcome.items.drop(delivered)) {
                        delivered++
                        if (!onItem(item)) return@coroutineScope StreamResult.Aborted(p.text)
                    }
                    return@coroutineScope StreamResult.Finished(p.text, outcome)
                }
                when (val signal = received.getOrThrow()) {
                    is Signal.Error -> {
                        nativeReturned = true
                        val e = signal.error
                        val failure = (e as? AiProviderException)?.failure ?: AiFailure.UNKNOWN
                        val quota = (e as? AiProviderException)?.isQuota ?: false
                        return@coroutineScope StreamResult.Failure(failure, quota, text())
                    }
                    is Signal.Chunk -> when (val chunk = signal.chunk) {
                        is AiChunk.Stage -> {
                            when (chunk.kind) {
                                StageKind.WAKING_UP -> if (lastText == null) warmingSince = clock.nowMs()
                                StageKind.WRITING -> if (warmingSince != null) {
                                    warmingSince = null
                                    genStart = clock.nowMs()
                                }
                                StageKind.STILL_WRITING -> Unit
                            }
                            ctx.stage(chunk.kind)
                        }
                        is AiChunk.Delta, is AiChunk.Snapshot -> {
                            val nowText = clock.nowMs()
                            if (warmingSince != null) {
                                warmingSince = null
                                genStart = nowText
                            }
                            lastText = nowText
                            val isSnapshot = chunk is AiChunk.Snapshot
                            val p = parser ?: IncrementalJsonParser(kind, if (isSnapshot) StreamMode.SNAPSHOT else StreamMode.DELTA)
                                .also { parser = it }
                            val piece = if (chunk is AiChunk.Snapshot) chunk.json else (chunk as AiChunk.Delta).text
                            for (item in p.feed(piece)) {
                                delivered++
                                if (!onItem(item)) return@coroutineScope StreamResult.Aborted(p.text)
                            }
                        }
                    }
                }
            }
            @Suppress("UNREACHABLE_CODE")
            StreamResult.Failure(AiFailure.UNKNOWN, false, text())
        } finally {
            watcher.cancel()
            signals.cancel()
            if (link.tier == AiTier.LOCAL) {
                // Cleared on success, failure or cancel (plan §6.6.5); only a dead process leaves it set.
                withContext(NonCancellable) { guardStore.endLocalGeneration(success = nativeReturned) }
            }
        }
    }

    private fun report(
        tier: AiTier,
        attempt: Int,
        text: String,
        failure: AiFailure?,
        reasons: Set<InvalidReason>,
        drops: List<DropReason>,
    ) {
        observer?.onAttempt(AttemptReport(tier, attempt, text, failure, reasons, drops.toList()))
    }
}
