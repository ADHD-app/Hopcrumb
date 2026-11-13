@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package app.hopcrumb.ai.core

import app.hopcrumb.core.domain.ai.AiEvent
import app.hopcrumb.core.domain.ai.AiRequest
import app.hopcrumb.core.domain.ai.StageKind
import app.hopcrumb.core.domain.model.AiFailure
import app.hopcrumb.core.domain.model.AiPreference
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.DetailLevel
import app.hopcrumb.core.domain.model.Settings
import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.testing.FakeAiProvider
import app.hopcrumb.core.testing.FakeAiProvider.Companion.failure
import app.hopcrumb.core.testing.FakeAiProvider.Companion.reply
import app.hopcrumb.core.testing.FakeAiProvider.Companion.script
import app.hopcrumb.core.testing.FakeAiProvider.Companion.silent
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The full per-request chain of plan §6.3.5 on virtual time, one test per branch of Phase 4 item 2, plus the §6.1
 * guarantees (NONE path, nudge 3-second rule, single flight, safety before anything).
 */
class TieredStepWriterTest {

    private class Harness(
        scope: TestScope,
        val platform: FakeAiProvider? = FakeAiProvider(AiTier.PLATFORM),
        val local: FakeAiProvider? = null,
        pref: AiPreference = AiPreference.AUTO,
        localTierEnabled: Boolean = true,
        rewarm: Boolean = false,
    ) {
        val clock = scope.virtualClock()
        val guardStorage = InMemoryAiGuardStorage()
        val guards = AiGuardStore(guardStorage)
        val settings = InMemorySettings(Settings(aiPreference = pref))
        val foreground = TestForeground()
        val repo = DefaultAiStatusRepository(
            listOfNotNull(platform, local), TierResolver(localTierEnabled), guards, clock, settings,
            localTierEnabled = localTierEnabled,
        )
        val writer = TieredStepWriter(
            tiers = repo,
            guardStore = guards,
            catalog = PromptCatalog(),
            validator = ReplyValidator(),
            safety = SafetyChecker(),
            splitter = RuleSplitter(),
            matcher = TemplateMatcher(),
            templates = { TemplatesFixture.ALL },
            nudges = CannedNudges(settings),
            foreground = foreground,
            clock = clock,
            prewarmScope = if (rewarm) scope.backgroundScope else null,
        )
    }

    /** Collects [request] to completion and returns each event with the virtual time it arrived at. */
    private suspend fun TestScope.events(h: Harness, request: AiRequest): List<Pair<Long, AiEvent>> {
        val out = mutableListOf<Pair<Long, AiEvent>>()
        h.writer.run(request).collect { out += testScheduler.currentTime to it }
        return out
    }

    private fun List<Pair<Long, AiEvent>>.plain() = map { it.second }
    private fun List<Pair<Long, AiEvent>>.steps() = plain().filterIsInstance<AiEvent.StepReady>()
    private fun List<Pair<Long, AiEvent>>.last() = plain().last()

    /** Steps on screen at the end: what the UI holds after applying Restarted. */
    private fun List<Pair<Long, AiEvent>>.onScreen(): List<String> {
        val shown = mutableListOf<String>()
        plain().forEach { e ->
            when (e) {
                is AiEvent.StepReady -> shown += e.text
                is AiEvent.Restarted -> if (e.keepFirst) shown.retainAll(shown.take(1)) else shown.clear()
                else -> Unit
            }
        }
        return shown
    }

    private val clean = "clean my room its a disaster"
    private val tidyRoomSteps = TemplatesFixture.ALL.first { it.id.value == "tidy_room" }.steps.map { it.text }

    // ── Phase 4 item 2 branches ──

    @Test
    fun valid() = runTest {
        val h = Harness(this)
        h.platform!!.enqueue(reply(stepsJson(5), chunkSize = 3))
        val ev = events(h, breakdown(clean))
        assertEquals(AiEvent.Stage(StageKind.WRITING), ev.plain().first())
        assertEquals(STEP_TEXTS.take(5), ev.steps().map { it.text })
        assertTrue(ev.steps().all { it.source == StepSource.AI_PLATFORM })
        assertEquals(AiEvent.Completed(AiTier.PLATFORM, 0, fellBack = false, templateName = null), ev.last())
        assertEquals(1, h.platform.requests.size)
        assertNull(h.platform.requests.single().retry)
    }

    @Test
    fun invalidThenValid() = runTest {
        val h = Harness(this)
        h.platform!!.enqueue(
            reply("""{"steps":[{"text":"Grab one trash bag from the kitchen","min":1}]}"""),
            reply(stepsJson(5)),
        )
        val ev = events(h, breakdown(clean))
        val restarted = ev.plain().indexOf(AiEvent.Restarted(keepFirst = false))
        assertTrue(restarted > 0, "the first attempt's step leaves the screen")
        assertEquals(STEP_TEXTS.take(5), ev.onScreen())
        assertEquals(AiTier.PLATFORM, (ev.last() as AiEvent.Completed).tier)
        val retry = assertNotNull(h.platform.requests[1].retry)
        assertTrue("Use 4 to 7 steps." in retry.corrections)
        assertEquals(PromptCatalog.RETRY_TEMPERATURE, h.platform.requests[1].temperature)
        assertEquals(h.platform.requests[0].prefixBlock(), h.platform.requests[1].prefixBlock())
    }

    @Test
    fun invalidTwiceFallsBackToTheTemplate() = runTest {
        val h = Harness(this)
        h.platform!!.enqueue(reply("Sure! Let's clean."), reply("""{"steps":[]}"""))
        val ev = events(h, breakdown(clean))
        assertEquals(2, h.platform.requests.size)
        assertEquals(tidyRoomSteps, ev.onScreen())
        assertTrue(ev.steps().all { it.source == StepSource.TEMPLATE })
        assertEquals(AiEvent.Completed(AiTier.NONE, 0, fellBack = true, templateName = "Tidy a room"), ev.last())
    }

    @Test
    fun blockedIsNeverRetriedOnTheSameTier() = runTest {
        val h = Harness(this)
        h.platform!!.enqueue(failure(AiFailure.BLOCKED), reply(stepsJson(5)))
        val ev = events(h, breakdown(clean))
        assertEquals(1, h.platform.requests.size)
        assertEquals(1, h.platform.pendingScripts)
        assertEquals(AiEvent.Completed(AiTier.NONE, 0, fellBack = true, templateName = "Tidy a room"), ev.last())
        assertTrue(ev.plain().none { it is AiEvent.Failed }, "never an error shown to the user")
    }

    @Test
    fun busyBacksOffHalfOneTwoSecondsThenSucceeds() = runTest {
        val h = Harness(this)
        h.platform!!.enqueue(failure(AiFailure.BUSY_OR_QUOTA), failure(AiFailure.BUSY_OR_QUOTA), reply(stepsJson(5)))
        val ev = events(h, breakdown(clean))
        assertEquals(3, h.platform.requests.size)
        val done = ev.last() as AiEvent.Completed
        assertEquals(AiTier.PLATFORM, done.tier)
        assertEquals(1_500, done.totalMs) // 500 + 1,000 of backoff
    }

    @Test
    fun busyAfterThreeBackoffsTakesTheNextLink() = runTest {
        val h = Harness(this)
        repeat(4) { h.platform!!.enqueue(failure(AiFailure.BUSY_OR_QUOTA)) }
        val ev = events(h, breakdown(clean))
        assertEquals(4, h.platform!!.requests.size)
        assertEquals(AiEvent.Completed(AiTier.NONE, 3_500, fellBack = true, templateName = "Tidy a room"), ev.last())
    }

    @Test
    fun quotaPausesPlatformForSixtyMinutes() = runTest {
        val h = Harness(this)
        h.platform!!.enqueue(failure(AiFailure.BUSY_OR_QUOTA, isQuota = true))
        val ev = events(h, breakdown(clean))
        assertEquals(1, h.platform.requests.size, "a quota error is not backed off")
        assertTrue((ev.last() as AiEvent.Completed).fellBack)
        assertEquals(60 * 60 * 1_000L, h.guardStorage.current.platformQuotaBlockedUntil, "persisted in device_state")

        h.platform.enqueue(reply(stepsJson(5)))
        val paused = events(h, breakdown(clean))
        assertEquals(1, h.platform.requests.size, "PLATFORM is skipped during the pause")
        assertEquals(AiTier.NONE, h.repo.activeTier.value)
        assertEquals("Tidy a room", (paused.last() as AiEvent.Completed).templateName)
        assertEquals(false, (paused.last() as AiEvent.Completed).fellBack)

        advanceTimeBy(60 * 60 * 1_000L)
        val after = events(h, breakdown(clean))
        assertEquals(AiTier.PLATFORM, (after.last() as AiEvent.Completed).tier)
    }

    @Test
    fun stallAfterTheFirstTextTakesTheNextLinkAndRemovesShownSteps() = runTest {
        val h = Harness(this)
        h.platform!!.enqueue(
            script {
                stage(StageKind.WRITING)
                delta("""{"steps":[{"text":"Grab one trash bag from the kitchen","min":1},""")
                hang()
            },
        )
        val ev = events(h, breakdown(clean))
        val firstStepAt = ev.first { it.second is AiEvent.StepReady }.first
        val restartedAt = ev.first { it.second is AiEvent.Restarted }.first
        assertEquals(0, firstStepAt)
        assertEquals(6_000, restartedAt) // PLATFORM stall limit
        assertEquals(1, h.platform.requests.size, "STALLED is not retried on the same tier")
        assertEquals(1, h.platform.cancellations, "the native generation is stopped")
        assertEquals(tidyRoomSteps, ev.onScreen())
        assertEquals(AiEvent.Completed(AiTier.NONE, 6_000, fellBack = true, templateName = "Tidy a room"), ev.last())
    }

    @Test
    fun timeoutWithoutFirstText() = runTest {
        val h = Harness(this)
        h.platform!!.enqueue(silent())
        val ev = events(h, breakdown(clean))
        assertEquals(AiEvent.Completed(AiTier.NONE, 10_000, fellBack = true, templateName = "Tidy a room"), ev.last())
        assertEquals(1, h.platform.cancellations)
    }

    @Test
    fun timeoutAtTheHardLimitWhileTextKeepsDribbling() = runTest {
        val h = Harness(this)
        h.platform!!.enqueue(
            script {
                stage(StageKind.WRITING)
                repeat(10) { wait(5_000); delta(" ") }
            },
        )
        val ev = events(h, breakdown(clean))
        assertEquals(30_000, (ev.last() as AiEvent.Completed).totalMs)
        assertTrue((ev.last() as AiEvent.Completed).fellBack)
        assertTrue(AiEvent.Stage(StageKind.STILL_WRITING) in ev.plain(), "after 10 s with no finished list")
        assertEquals(10_000, ev.first { it.second == AiEvent.Stage(StageKind.STILL_WRITING) }.first)
    }

    @Test
    fun cancelByTheCollectorStopsNativeGenerationAndEmitsNothingMore() = runTest {
        val h = Harness(this)
        h.platform!!.enqueue(
            script {
                stage(StageKind.WRITING)
                delta("""{"steps":[{"text":"Grab one trash bag from the kitchen","min":1},""")
                hang()
            },
        )
        val seen = mutableListOf<AiEvent>()
        val job = launch { h.writer.run(breakdown(clean)).collect { seen += it } }
        advanceTimeBy(1_000)
        job.cancel()
        runCurrent()
        assertEquals(1, h.platform.cancellations)
        assertEquals(1, seen.filterIsInstance<AiEvent.StepReady>().size, "steps already shown stay as a draft")
        assertTrue(seen.none { it is AiEvent.Completed || it is AiEvent.Restarted })
    }

    @Test
    fun aNewRequestCancelsTheOneInFlight() = runTest {
        val h = Harness(this)
        h.platform!!.enqueue(silent(), reply(stepsJson(5)))
        val first = mutableListOf<AiEvent>()
        val job = launch { h.writer.run(breakdown(clean)).collect { first += it } }
        runCurrent()
        val second = events(h, breakdown("email professor about extension"))
        job.join()
        assertEquals(AiEvent.Failed(AiFailure.CANCELLED), first.last())
        assertEquals(AiTier.PLATFORM, (second.last() as AiEvent.Completed).tier)
        assertEquals(1, h.platform.cancellations)
    }

    @Test
    fun leavingTheForegroundStopsAndKeepsTheStepsSoFar() = runTest {
        val h = Harness(this)
        h.platform!!.enqueue(
            script {
                stage(StageKind.WRITING)
                delta("""{"steps":[{"text":"Grab one trash bag from the kitchen","min":1},""")
                delta("""{"text":"Put all visible trash in the bag","min":5},""")
                wait(5_000)
                delta("""{"text":"Carry dishes and cups to the kitchen","min":3}]}""")
            },
        )
        val seen = mutableListOf<AiEvent>()
        val job = launch { h.writer.run(breakdown(clean)).collect { seen += it } }
        advanceTimeBy(2_000)
        h.foreground.set(false)
        job.join()
        assertEquals(AiEvent.Failed(AiFailure.NOT_FOREGROUND), seen.last())
        assertEquals(STEP_TEXTS.take(2), seen.filterIsInstance<AiEvent.StepReady>().map { it.text })
        assertTrue(seen.none { it is AiEvent.Restarted })
        assertEquals(1, h.platform.cancellations)
        assertEquals(1, h.platform.requests.size, "nothing else is tried")
    }

    @Test
    fun startingInTheBackgroundFailsAtOnce() = runTest {
        val h = Harness(this)
        h.foreground.set(false)
        h.platform!!.enqueue(reply(stepsJson(5)))
        val ev = events(h, breakdown(clean))
        assertEquals(AiEvent.Failed(AiFailure.NOT_FOREGROUND), ev.last())
        assertEquals(0, h.platform.requests.size)
    }

    @Test
    fun snapshotModeEmitsEachItemOnceALaterOneExists() = runTest {
        val h = Harness(this, platform = FakeAiProvider(AiTier.PLATFORM, FakeAiProvider.available(AiTier.PLATFORM, StreamMode.SNAPSHOT)))
        h.platform!!.enqueue(reply(stepsJson(5), chunkSize = 4, delayMs = 100, mode = StreamMode.SNAPSHOT))
        val ev = events(h, breakdown(clean))
        assertEquals(STEP_TEXTS.take(5), ev.steps().map { it.text })
        assertEquals(AiTier.PLATFORM, (ev.last() as AiEvent.Completed).tier)
        // Step 1 is shown before the stream ends (when step 2 starts), not at the end.
        val firstAt = ev.first { it.second is AiEvent.StepReady }.first
        assertTrue(firstAt < (ev.last() as AiEvent.Completed).totalMs)
    }

    @Test
    fun step1OverTwoMinutesAbortsEarlyAndTheRetryAcceptsIt() = runTest {
        val h = Harness(this)
        h.platform!!.enqueue(
            reply(stepsJson(5, firstMin = 5), chunkSize = 10, delayMs = 100),
            reply(stepsJson(5, firstMin = 5)),
        )
        val ev = events(h, breakdown(clean))
        assertEquals(1, h.platform.cancellations, "attempt 1 is aborted as soon as step 1 arrives")
        assertTrue(ev.plain().none { it is AiEvent.Restarted }, "nothing was shown, so nothing is removed")
        assertTrue("Make step 1 smaller. It must take under 2 minutes." in h.platform.requests[1].retry!!.corrections)
        assertEquals(5, ev.steps().first().estimateMin)
        assertEquals(AiTier.PLATFORM, (ev.last() as AiEvent.Completed).tier)
    }

    @Test
    fun platformFailsThenLocalSucceeds() = runTest {
        val h = Harness(this, local = FakeAiProvider(AiTier.LOCAL))
        h.platform!!.enqueue(failure(AiFailure.UNAVAILABLE))
        h.local!!.enqueue(reply(stepsJson(5)))
        val ev = events(h, breakdown(clean))
        assertEquals(AiEvent.Completed(AiTier.LOCAL, 0, fellBack = false, templateName = null), ev.last())
        assertTrue(ev.steps().all { it.source == StepSource.AI_LOCAL })
        assertEquals(1, h.local.requests.size)
        assertEquals(false, h.guardStorage.current.generationInFlight, "crash flag cleared after LOCAL")
    }

    @Test
    fun theLocalHopGetsOneAttemptOnly() = runTest {
        val h = Harness(this, local = FakeAiProvider(AiTier.LOCAL))
        h.platform!!.enqueue(reply("nope"), reply("nope"))
        h.local!!.enqueue(reply("still nope"), reply(stepsJson(5)))
        val ev = events(h, breakdown(clean))
        assertEquals(2, h.platform.requests.size)
        assertEquals(1, h.local.requests.size)
        assertEquals(AiEvent.Completed(AiTier.NONE, 0, fellBack = true, templateName = "Tidy a room"), ev.last())
    }

    // ── More of §6.3.5 / §6.5 ──

    @Test
    fun keepFirstStepAfterTheUserStartedStep1() = runTest {
        val h = Harness(this)
        h.platform!!.enqueue(
            script {
                stage(StageKind.WRITING)
                delta("""{"steps":[{"text":"Grab one trash bag from the kitchen","min":1},""")
                wait(1_000)
                delta("""{"text":"Stop procrastinating now","min":1}]}""")
            },
            reply(stepsJson(5)),
        )
        val seen = mutableListOf<AiEvent>()
        val job = launch { h.writer.run(breakdown(clean)).collect { seen += it } }
        advanceTimeBy(500)
        h.writer.onFirstStepStarted()
        job.join()
        assertTrue(AiEvent.Restarted(keepFirst = true) in seen)
        // Step 1 stays; the next attempt's first step is discarded.
        val after = seen.dropWhile { it != AiEvent.Restarted(keepFirst = true) }.filterIsInstance<AiEvent.StepReady>()
        assertEquals(STEP_TEXTS.subList(1, 5), after.map { it.text })
    }

    @Test
    fun keepFirstStepOnTheTemplateFallback() = runTest {
        val h = Harness(this, platform = null)
        val ev = events(h, breakdown(clean, keepFirst = true))
        assertEquals(tidyRoomSteps.drop(1), ev.steps().map { it.text })
    }

    @Test
    fun localWarmUpWithinItsLimit() = runTest {
        val h = Harness(this, platform = null, local = FakeAiProvider(AiTier.LOCAL))
        h.local!!.enqueue(
            script {
                stage(StageKind.WAKING_UP)
                wait(25_000)
                stage(StageKind.WRITING)
                text(stepsJson(5))
            },
        )
        val ev = events(h, breakdown(clean))
        assertTrue(AiEvent.Stage(StageKind.WAKING_UP) in ev.plain())
        assertEquals(AiEvent.Completed(AiTier.LOCAL, 25_000, fellBack = false, templateName = null), ev.last())
    }

    @Test
    fun localWarmUpOverThirtySecondsTimesOut() = runTest {
        val h = Harness(this, platform = null, local = FakeAiProvider(AiTier.LOCAL))
        h.local!!.enqueue(script { stage(StageKind.WAKING_UP); wait(31_000); stage(StageKind.WRITING); text(stepsJson(5)) })
        val ev = events(h, breakdown(clean))
        assertEquals(AiEvent.Completed(AiTier.NONE, 30_000, fellBack = true, templateName = "Tidy a room"), ev.last())
        assertEquals(false, h.guardStorage.current.generationInFlight)
    }

    @Test
    fun aProviderThatThrowsIsAFailedAttemptNotACrash() = runTest {
        val throwing = object : AiProvider {
            override val tier = AiTier.PLATFORM
            override suspend fun capability() = FakeAiProvider.available(AiTier.PLATFORM)
            override fun generate(spec: PromptSpec) = error("native blew up")
        }
        val h = Harness(this, platform = null)
        val writer = TieredStepWriter(
            tiers = DefaultAiStatusRepository(listOf(throwing), TierResolver(true), h.guards, h.clock),
            guardStore = h.guards, catalog = PromptCatalog(), validator = ReplyValidator(), safety = SafetyChecker(),
            splitter = RuleSplitter(), matcher = TemplateMatcher(), templates = { TemplatesFixture.ALL },
            nudges = CannedNudges(), foreground = h.foreground, clock = h.clock,
        )
        val ev = mutableListOf<AiEvent>()
        writer.run(breakdown(clean)).collect { ev += it }
        assertEquals(AiEvent.Completed(AiTier.NONE, 0, fellBack = true, templateName = "Tidy a room"), ev.last())

        val flowThrows = object : AiProvider {
            override val tier = AiTier.PLATFORM
            override suspend fun capability() = FakeAiProvider.available(AiTier.PLATFORM)
            override fun generate(spec: PromptSpec) = flow<AiChunk> { throw IllegalStateException("boom") }
        }
        val writer2 = TieredStepWriter(
            tiers = DefaultAiStatusRepository(listOf(flowThrows), TierResolver(true), h.guards, h.clock),
            guardStore = h.guards, catalog = PromptCatalog(), validator = ReplyValidator(), safety = SafetyChecker(),
            splitter = RuleSplitter(), matcher = TemplateMatcher(), templates = { TemplatesFixture.ALL },
            nudges = CannedNudges(), foreground = h.foreground, clock = h.clock,
        )
        val ev2 = mutableListOf<AiEvent>()
        writer2.run(breakdown(clean)).collect { ev2 += it }
        assertTrue((ev2.last() as AiEvent.Completed).fellBack)
    }

    // ── Safety before anything (§6.5.7) ──

    @Test
    fun matchedSentencesNeverReachTheModel() = runTest {
        val h = Harness(this)
        h.platform!!.enqueue(reply(stepsJson(5)))
        events(h, breakdown("i want to die. clean my room"))
        val request = h.platform.requests.single().request
        assertTrue("clean my room" in request)
        assertTrue("die" !in request)
    }

    @Test
    fun aTitleThatIsOnlyACrisisSentenceGetsNoSteps() = runTest {
        val h = Harness(this)
        val ev = events(h, breakdown("i want to die"))
        assertEquals(0, h.platform!!.requests.size)
        assertTrue(ev.steps().isEmpty())
        assertIs<AiEvent.Completed>(ev.last())
    }

    // ── NONE path (the default product today) ──

    @Test
    fun noneBreakdownAppliesTheMatchedTemplate() = runTest {
        val h = Harness(this, platform = null)
        val ev = events(h, breakdown("dishes are piled up and the sink smells"))
        assertEquals(TemplatesFixture.ALL.first { it.id.value == "dishes" }.steps.map { it.text }, ev.steps().map { it.text })
        assertEquals(AiEvent.Completed(AiTier.NONE, 0, fellBack = false, templateName = "Dishes"), ev.last())
        assertTrue(ev.plain().none { it is AiEvent.Stage }, "no skeleton stage on NONE")
    }

    @Test
    fun noneWithoutAMatchUsesTheGenericStarter() = runTest {
        val h = Harness(this, platform = null)
        val ev = events(h, breakdown("ask my manager for a day off next friday"))
        assertEquals("Generic starter", (ev.last() as AiEvent.Completed).templateName)
        assertEquals(6, ev.steps().size)
    }

    @Test
    fun preferenceOffIgnoresAvailableProviders() = runTest {
        val h = Harness(this, pref = AiPreference.OFF)
        val ev = events(h, breakdown(clean))
        assertEquals(0, h.platform!!.requests.size)
        assertEquals("Tidy a room", (ev.last() as AiEvent.Completed).templateName)
    }

    @Test
    fun makeSmaller() = runTest {
        val h = Harness(this)
        h.platform!!.enqueue(reply(stepsJson(3)))
        val ev = events(h, makeSmaller("Gather the documents you need"))
        assertEquals(3, ev.steps().size)
        assertEquals(AiTier.PLATFORM, (ev.last() as AiEvent.Completed).tier)

        h.platform.enqueue(reply("no"), reply("still no"))
        assertEquals(AiEvent.Failed(AiFailure.INVALID_OUTPUT), events(h, makeSmaller("Gather the documents")).last())

        val none = Harness(this, platform = null)
        assertEquals(AiEvent.Failed(AiFailure.UNAVAILABLE), events(none, makeSmaller("Gather the documents")).last())
    }

    @Test
    fun stuckNudgeFromThePlatformWithinThreeSeconds() = runTest {
        val h = Harness(this)
        h.platform!!.enqueue(reply("""{"nudge":"Type the word Gatsby and one thing you remember"}""", delayMs = 100))
        val ev = events(h, stuck("Write 3 bullet points you want to say"))
        assertEquals(AiEvent.NudgeReady("Type the word Gatsby and one thing you remember"), ev.plain()[ev.plain().size - 2])
        assertEquals(AiTier.PLATFORM, (ev.last() as AiEvent.Completed).tier)
    }

    @Test
    fun stuckNudgeOverThreeSecondsGetsACannedLineAtThree() = runTest {
        val h = Harness(this)
        h.platform!!.enqueue(reply("""{"nudge":"Type the word Gatsby"}""", firstDelayMs = 4_000))
        val ev = events(h, stuck("Write 3 bullet points"))
        val nudge = ev.first { it.second is AiEvent.NudgeReady }
        assertEquals(3_000, nudge.first)
        assertEquals(AiEvent.NudgeReady(CannedNudges.LINES[0]), nudge.second)
        assertTrue((ev.last() as AiEvent.Completed).fellBack)
    }

    @Test
    fun stuckNudgeInvalidGetsACannedLine() = runTest {
        val h = Harness(this)
        h.platform!!.enqueue(reply("""{"nudge":"You should have started earlier, no excuses"}"""))
        val ev = events(h, stuck("Write 3 bullet points"))
        assertEquals(AiEvent.NudgeReady(CannedNudges.LINES[0]), ev.plain().first { it is AiEvent.NudgeReady })
        assertEquals(1, h.platform.requests.size, "prompt C is never retried")
    }

    @Test
    fun stuckNudgeIsNeverRunOnLocalOrNone() = runTest {
        val h = Harness(this, platform = null, local = FakeAiProvider(AiTier.LOCAL))
        val ev = events(h, stuck("Write 3 bullet points"))
        assertEquals(0, h.local!!.requests.size, "D-30")
        assertEquals(AiEvent.NudgeReady(CannedNudges.LINES[0]), ev.plain().first())
        val next = events(h, stuck("Write 3 bullet points"))
        assertEquals(AiEvent.NudgeReady(CannedNudges.LINES[1]), next.plain().first(), "rotated without repeats")
        assertEquals(2, h.settings.current.nudgeRotationIndex)
    }

    @Test
    fun splitDumpTitlesFromTheModel() = runTest {
        val h = Harness(this)
        h.platform!!.enqueue(
            reply("""{"tasks":[{"title":"Call mom back"},{"title":"Buy milk"},{"title":"Do laundry"},{"title":"call mom back"}]}"""),
        )
        val ev = events(h, splitDump("ok so i need to call mom back, also laundry. ugh"))
        assertEquals(listOf("Call mom back", "Do laundry"), ev.plain().filterIsInstance<AiEvent.TaskTitleReady>().map { it.title })
        assertEquals(AiTier.PLATFORM, (ev.last() as AiEvent.Completed).tier)
    }

    @Test
    fun splitDumpInvalidTwiceFallsBackToTheRuleSplitter() = runTest {
        val h = Harness(this)
        h.platform!!.enqueue(reply("I can't"), reply("""{"tasks":[]}"""))
        val ev = events(h, splitDump("call mom; laundry"))
        assertEquals(listOf("call mom", "laundry"), ev.plain().filterIsInstance<AiEvent.TaskTitleReady>().map { it.title })
        assertEquals(AiEvent.Completed(AiTier.NONE, 0, fellBack = true, templateName = null), ev.last())
    }

    @Test
    fun splitDumpOnNoneUsesTheRuleSplitterAfterTheSafetyCheck() = runTest {
        val h = Harness(this, platform = null)
        val ev = events(h, splitDump("i want to die. also need to do laundry"))
        assertEquals(listOf("also need to do laundry"), ev.plain().filterIsInstance<AiEvent.TaskTitleReady>().map { it.title })
    }

    @Test
    fun longDumpsGoInChunksOfAtMost1500AndTitlesAreDeDuplicated() = runTest {
        val h = Harness(this)
        val sentence = "I need to do the laundry and call mom about the weekend plans soon. "
        val dump = sentence.repeat(40) // 2,720 characters
        h.platform!!.fallbackScript = reply("""{"tasks":[{"title":"Do the laundry"},{"title":"Call mom"}]}""")
        val ev = events(h, splitDump(dump))
        assertTrue(h.platform.requests.size >= 2)
        h.platform.requests.forEach { assertTrue(it.request.length <= DumpChunker.MAX_CHUNK + "<dump></dump>".length) }
        assertEquals(listOf("Do the laundry", "Call mom"), ev.plain().filterIsInstance<AiEvent.TaskTitleReady>().map { it.title })
    }

    @Test
    fun localRewarmsPromptAAfterADumpSplit() = runTest {
        val h = Harness(this, platform = null, local = FakeAiProvider(AiTier.LOCAL), rewarm = true)
        h.local!!.enqueue(reply("""{"tasks":[{"title":"Do laundry"}]}"""))
        events(h, splitDump("do laundry; call mom"))
        runCurrent()
        assertEquals(1, h.local.prewarmCalls)
    }

    @Test
    fun detailLevelReachesTheRequestTurn() = runTest {
        val h = Harness(this)
        h.platform!!.enqueue(reply(stepsJson(8)))
        events(h, breakdown(clean, detail = DetailLevel.TINIER))
        assertTrue("Steps: 6 to 10" in h.platform.requests.single().request)
    }
}
