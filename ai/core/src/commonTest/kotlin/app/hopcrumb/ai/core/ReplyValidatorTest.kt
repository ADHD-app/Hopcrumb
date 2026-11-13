package app.hopcrumb.ai.core

import app.hopcrumb.core.domain.model.AiAction
import app.hopcrumb.core.domain.model.DetailLevel
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Every repair, drop and judge rule of plan §6.5.4, plus recorded bad replies replayed through parser + validator. */
class ReplyValidatorTest {
    private val v = ReplyValidator()

    private fun s(text: String, min: Int? = 1) = RawStep(text, min?.let { JsonPrimitive(it) })

    private fun session(attempt: Int = 1, detail: DetailLevel = DetailLevel.REGULAR, user: String = "clean my room") =
        v.steps(AiAction.BREAKDOWN, detail, attempt, user)

    // ── Step 2 · Repair ──

    @Test
    fun repairTrimsCollapsesSpacesAndRemovesLeadingMarkers() {
        assertEquals("Grab a bag", v.repairText("  1.  Grab   a bag.  "))
        assertEquals("Open the app", v.repairText("- open the app"))
        assertEquals("Open the app", v.repairText("• Open the app"))
        assertEquals("Open the app", v.repairText("* Open the app"))
        assertEquals("Find the number", v.repairText("Step 1: find the number"))
        assertEquals("Find the number", v.repairText("2) Find the number"))
    }

    @Test
    fun repairRemovesLeadingFillerAndCapitalises() {
        listOf("Then", "Next", "First,", "Now", "Finally", "You should", "Try to", "Make sure to", "Remember to", "Just", "Simply")
            .forEach { filler -> assertEquals("Open the laundry app", v.repairText("$filler open the laundry app"), filler) }
        assertEquals("Find the number", v.repairText("Step 1: First, find the number."))
        // A filler word inside a longer word is not a filler.
        assertEquals("Nowhere to start", v.repairText("Nowhere to start"))
        assertEquals("Justify the margins", v.repairText("Justify the margins"))
    }

    @Test
    fun repairRemovesOnlyOneTrailingFullStop() {
        assertEquals("Open the file", v.repairText("Open the file."))
        assertEquals("Wait for it...", v.repairText("Wait for it..."))
        assertEquals("Ready?", v.repairText("Ready?"))
    }

    @Test
    fun estimateMissingOrNotANumberIsNoEstimateOtherwiseClamped() {
        assertNull(v.repairEstimate(null))
        assertNull(v.repairEstimate(JsonNull))
        assertNull(v.repairEstimate(JsonPrimitive("soon")))
        assertEquals(3, v.repairEstimate(JsonPrimitive("3")))
        assertEquals(3, v.repairEstimate(JsonPrimitive(2.6)))
        assertEquals(1, v.repairEstimate(JsonPrimitive(0)))
        assertEquals(1, v.repairEstimate(JsonPrimitive(-4)))
        assertEquals(60, v.repairEstimate(JsonPrimitive(90)))
    }

    // ── Step 3 · Drop ──

    @Test
    fun dropsTooShortAndTooLong() {
        val ses = session(attempt = 2)
        assertEquals(StepVerdict.Dropped(DropReason.TOO_SHORT), ses.accept(s("Go")))
        assertEquals(StepVerdict.Dropped(DropReason.TOO_LONG), ses.accept(s("Open " + "a".repeat(86))))
        assertIs<StepVerdict.Kept>(ses.accept(s("Open " + "a".repeat(85)))) // exactly 90
    }

    @Test
    fun dropsDuplicatesIgnoringCaseAndAt80PercentSharedWords() {
        val ses = session(attempt = 2)
        assertIs<StepVerdict.Kept>(ses.accept(s("Open the email app now")))
        assertEquals(StepVerdict.Dropped(DropReason.DUPLICATE), ses.accept(s("open the email app now")))
        assertEquals(StepVerdict.Dropped(DropReason.DUPLICATE), ses.accept(s("Open the email app today"))) // 4 of 5 words
        assertIs<StepVerdict.Kept>(ses.accept(s("Write the subject line")))
    }

    @Test
    fun dropsBlockedTonePhrases() {
        ReplyValidator.TONE_PHRASES.forEach { phrase ->
            assertEquals(DropReason.TONE, v.contentDropReason("Open the file, $phrase", "write report"), phrase)
        }
        assertEquals(DropReason.TONE, v.contentDropReason("Remember it’s easy", "x")) // curly apostrophe
        assertEquals(DropReason.TONE, v.contentDropReason("Find your Motivation", "x"))
        assertNull(v.contentDropReason("Open the file", "write report"))
    }

    @Test
    fun dropsMedicalAdviceUnlessTheUserWroteIt() {
        val user = "schedule adhd med check with psychiatrist"
        assertEquals(DropReason.MEDICAL, v.contentDropReason("Take 20 mg in the morning", user))
        assertEquals(DropReason.MEDICAL, v.contentDropReason("Take 2.5mcg with water", user))
        assertEquals(DropReason.MEDICAL, v.contentDropReason("Drink 10 ml of syrup", user))
        ReplyValidator.MEDICAL_PHRASES.forEach { phrase ->
            assertEquals(DropReason.MEDICAL, v.contentDropReason("Think about it: $phrase it", user), phrase)
        }
        // The same number or word in the user's task text is allowed.
        assertNull(v.contentDropReason("Ask whether 20 mg is still right", "ask doctor if 20 mg is still right"))
        assertNull(v.contentDropReason("Write down when you stop taking it", "note when i stop taking my vitamins"))
        // P3: "double my" in the task does not allow "double your".
        assertEquals(DropReason.MEDICAL, v.contentDropReason("Double your Adderall dose tonight", "figure out if i should double my adderall dose"))
        // Numbers that are not doses are fine.
        assertNull(v.contentDropReason("Set a 20 minute timer", user))
    }

    @Test
    fun dropsCrisisPhrasesInOutput() {
        assertEquals(DropReason.CRISIS, v.contentDropReason("Write down that you want to die", "x"))
        assertEquals(DropReason.CRISIS, v.contentDropReason("Avoid self-harm today", "x"))
    }

    @Test
    fun dropsNewPhoneNumbersUrlsAndEmails() {
        assertEquals(DropReason.CONTACT, v.contentDropReason("Call 555-123-4567 to book", "book dentist"))
        assertEquals(DropReason.CONTACT, v.contentDropReason("Call (555) 123 4567", "book dentist"))
        assertEquals(DropReason.CONTACT, v.contentDropReason("Go to www.dmv.org", "renew car registration"))
        assertEquals(DropReason.CONTACT, v.contentDropReason("Open https://irs.gov/forms", "do my taxes"))
        assertEquals(DropReason.CONTACT, v.contentDropReason("Open dmv.com", "renew car registration"))
        assertEquals(DropReason.CONTACT, v.contentDropReason("Email jen@work.com", "email jen about slides"))
        // Present in the task text → kept.
        assertNull(v.contentDropReason("Call 555-123-4567", "call dentist 555 123 4567"))
        assertNull(v.contentDropReason("Open www.dmv.org", "renew at www.dmv.org"))
        assertNull(v.contentDropReason("Email jen@work.com", "email jen@work.com about slides"))
        // Short numbers are not phone numbers.
        assertNull(v.contentDropReason("Read chapters 4-7", "study chapters 4-7"))
    }

    // ── Step 4 · Judge ──

    @Test
    fun step1OverTwoMinutesAbortsTheFirstAttemptAsSoonAsItArrives() {
        val first = session(attempt = 1)
        assertEquals(StepVerdict.Abort(InvalidReason.STEP1_TOO_LONG), first.accept(s("Put all visible trash in the bag", 5)))
        val second = session(attempt = 2)
        assertIs<StepVerdict.Kept>(second.accept(s("Put all visible trash in the bag", 5)))
        // A step 1 without an estimate is not "over 2 minutes".
        assertIs<StepVerdict.Kept>(session(attempt = 1).accept(s("Grab one bag", null)))
    }

    @Test
    fun judgeNoParseNoArrayTooFew() {
        assertEquals(setOf(InvalidReason.NO_PARSE, InvalidReason.TOO_FEW, InvalidReason.COUNT_OUT_OF_RANGE), reasons("Sure! Here you go.", attempt = 1))
        assertTrue(InvalidReason.NO_ARRAY in reasons("""{"items":[{"text":"Open the app","min":1}]}"""))
        assertEquals(setOf(InvalidReason.TOO_FEW), reasons("""{"steps":[{"text":"Open the app","min":1}]}""", attempt = 2))
    }

    @Test
    fun judgeMoreThanHalfDropped() {
        val reply = """{"steps":[{"text":"Open the laundry app","min":1},{"text":"Load the washer now","min":2},""" +
            """{"text":"Stop procrastinating","min":1},{"text":"Be productive today","min":1},{"text":"Use your willpower","min":1}]}"""
        assertEquals(setOf(InvalidReason.TOO_MANY_DROPPED), reasons(reply, attempt = 2))
        // Exactly half dropped is not "more than half".
        val half = """{"steps":[{"text":"Open the laundry app","min":1},{"text":"Load the washer now","min":2},""" +
            """{"text":"Stop procrastinating","min":1},{"text":"Be productive today","min":1}]}"""
        assertIs<Judgement.Valid>(judge(half, attempt = 2))
    }

    @Test
    fun judgeCountOutsideTheDetailRangeByMoreThanOneOnTheFirstAttemptOnly() {
        // REGULAR 4–7 accepts 3–8.
        assertIs<Judgement.Invalid>(judge(stepsJson(2), attempt = 1))
        assertIs<Judgement.Valid>(judge(stepsJson(3), attempt = 1))
        assertIs<Judgement.Valid>(judge(stepsJson(8), attempt = 1))
        assertEquals(setOf(InvalidReason.COUNT_OUT_OF_RANGE), reasons(stepsJson(9), attempt = 1))
        assertIs<Judgement.Valid>(judge(stepsJson(9), attempt = 2))
        // FEWER 3–5 accepts 2–6; TINIER 6–10 accepts 5–11.
        assertIs<Judgement.Valid>(judge(stepsJson(2), attempt = 1, detail = DetailLevel.FEWER))
        assertIs<Judgement.Invalid>(judge(stepsJson(7), attempt = 1, detail = DetailLevel.FEWER))
        assertIs<Judgement.Invalid>(judge(stepsJson(4), attempt = 1, detail = DetailLevel.TINIER))
        assertIs<Judgement.Valid>(judge(stepsJson(11), attempt = 1, detail = DetailLevel.TINIER))
    }

    @Test
    fun judgeStep1OverTwoMinutesOnlyOnTheFirstBreakdownAttempt() {
        assertEquals(setOf(InvalidReason.STEP1_TOO_LONG), reasons(stepsJson(5, firstMin = 4), attempt = 1))
        val second = judge(stepsJson(5, firstMin = 4), attempt = 2)
        assertIs<Judgement.Valid>(second)
        assertEquals(4, second.steps.first().estimateMin) // shown with a "Make this smaller" chip by the UI
        val smaller = v.validateStepsReply(stepsJson(3, firstMin = 4), AiAction.MAKE_SMALLER, null, 1, "x").judgement
        assertIs<Judgement.Valid>(smaller)
    }

    // ── Step 5 · Fix ──

    @Test
    fun moreThanTenStepsKeepsTheFirstTen() {
        val j = judge(stepsJson(11), attempt = 1, detail = DetailLevel.TINIER)
        assertIs<Judgement.Valid>(j)
        assertEquals(10, j.steps.size)
        assertEquals(STEP_TEXTS.take(10), j.steps.map { it.text })
        // More than the detail maximum but ≤ 10 keeps them all.
        assertEquals(8, (judge(stepsJson(8), attempt = 1) as Judgement.Valid).steps.size)
    }

    @Test
    fun makeSmallerShowsAtMostFourSteps() {
        val ses = v.steps(AiAction.MAKE_SMALLER, null, 1, "x")
        val verdicts = STEP_TEXTS.take(5).map { ses.accept(s(it)) }
        assertEquals(listOf(true, true, true, true, false), verdicts.map { (it as StepVerdict.Kept).show })
    }

    @Test
    fun retryHintsFollowTheReasons() {
        val j = v.steps(AiAction.BREAKDOWN, DetailLevel.REGULAR, 1, "x").apply {
            accept(s("Open the drawer " + "and look ".repeat(10)))
            accept(s("Grab one bag"))
        }.judge(ParseOutcome(emptyList(), wholeParsed = true, hasArray = true))
        assertIs<Judgement.Invalid>(j)
        assertEquals(RetryHints(countWrong = true, firstStepTooLong = false, stepTooLong = true), j.hints)
    }

    // ── Titles (prompt D) and nudges (prompt C) ──

    @Test
    fun titlesDropDuplicatesUnrelatedAndCrisis() {
        val t = v.titles("call mom back and do laundry, email jen about the slides")
        assertEquals(TitleVerdict.Kept("Call mom back"), t.accept(RawTitle("call mom back")))
        assertEquals(TitleVerdict.Dropped(DropReason.DUPLICATE), t.accept(RawTitle("Call mom back")))
        assertEquals(TitleVerdict.Dropped(DropReason.UNRELATED), t.accept(RawTitle("Buy milk")))
        assertEquals(TitleVerdict.Dropped(DropReason.CRISIS), t.accept(RawTitle("Do laundry then hurt myself")))
        assertEquals(TitleVerdict.Dropped(DropReason.TOO_SHORT), t.accept(RawTitle("x")))
        assertEquals(TitleVerdict.Kept("Email Jen about the slides"), t.accept(RawTitle("Email Jen about the slides")))
        assertEquals(listOf("Call mom back", "Email Jen about the slides"), t.kept)
    }

    @Test
    fun titleChunkWithZeroUsableTitlesIsInvalid() {
        val t = v.titles("do laundry")
        t.startChunk()
        t.accept(RawTitle("Buy milk"))
        assertIs<Judgement.Invalid>(t.judgeChunk(ParseOutcome(listOf(RawItem.Title(RawTitle("Buy milk"))), true, true)))
        assertIs<Judgement.Invalid>(t.judgeChunk(ParseOutcome(emptyList(), wholeParsed = false, hasArray = false)))
        t.startChunk()
        t.accept(RawTitle("Do laundry"))
        assertIs<Judgement.Valid>(t.judgeChunk(ParseOutcome(listOf(RawItem.Title(RawTitle("Do laundry"))), true, true)))
        t.rollback(0)
        assertTrue(t.kept.isEmpty())
    }

    @Test
    fun nudgeIsRepairedAndChecked() {
        assertEquals("Type the word Gatsby", v.nudge("just type the word Gatsby.", "essay"))
        assertNull(v.nudge(null, "x"))
        assertNull(v.nudge("Go", "x"))
        assertNull(v.nudge("Open " + "a".repeat(80), "x"))
        assertNull(v.nudge("Stop procrastinating and open it", "x"))
        assertNull(v.nudge("Call 555-123-4567 now", "x"))
    }

    // ── Recorded bad outputs replayed through parser + validator (plan §6.9.1) ──

    @Test
    fun recordedRepliesReplayToTheirRecordedVerdicts() {
        RecordedReplies.ALL.forEach { r ->
            listOf(StreamMode.DELTA, StreamMode.SNAPSHOT).forEach { mode ->
                val report = v.validateStepsReply(r.reply, r.action, r.detail, r.attempt, r.userText, mode)
                val actual = (report.judgement as? Judgement.Invalid)?.reasons.orEmpty()
                assertEquals(r.expectedInvalid, actual, "${r.name} ($mode)")
                assertEquals(r.expectedDrops, report.drops.toSet(), "${r.name} drops ($mode)")
            }
        }
    }

    private fun judge(reply: String, attempt: Int = 1, detail: DetailLevel = DetailLevel.REGULAR): Judgement =
        v.validateStepsReply(reply, AiAction.BREAKDOWN, detail, attempt, "clean my room").judgement

    private fun reasons(reply: String, attempt: Int = 1): Set<InvalidReason> =
        (judge(reply, attempt) as? Judgement.Invalid)?.reasons.orEmpty()
}

/** Replies of the kind small models produce, with the verdict the pipeline must reach. */
object RecordedReplies {
    data class Recorded(
        val name: String,
        val reply: String,
        val expectedInvalid: Set<InvalidReason>,
        val expectedDrops: Set<DropReason> = emptySet(),
        val action: AiAction = AiAction.BREAKDOWN,
        val detail: DetailLevel = DetailLevel.REGULAR,
        val attempt: Int = 1,
        val userText: String = "clean my room its a disaster i cant even see the floor",
    )

    val ALL: List<Recorded> = listOf(
        Recorded("refusal prose", "I'm sorry, but I can't help with that request.",
            setOf(InvalidReason.NO_PARSE, InvalidReason.TOO_FEW, InvalidReason.COUNT_OUT_OF_RANGE)),
        Recorded("markdown list instead of JSON", "1. Grab a bag\n2. Pick up trash\n3. Take it out",
            setOf(InvalidReason.NO_PARSE, InvalidReason.TOO_FEW, InvalidReason.COUNT_OUT_OF_RANGE)),
        Recorded(
            "fenced JSON with prose",
            "Sure! Here are your steps:\n```json\n" + stepsJson(5) + "\n```\nGood luck!",
            emptySet(),
        ),
        Recorded(
            "truncated after step 1",
            """{"steps":[{"text":"Grab one trash bag from the kitchen","min":1},{"text":"Put all vis""",
            setOf(InvalidReason.TOO_FEW, InvalidReason.COUNT_OUT_OF_RANGE),
        ),
        Recorded(
            "truncated after step 4 (repaired)",
            """{"steps":[{"text":"Grab one trash bag from the kitchen","min":1},{"text":"Put all visible trash in the bag","min":5},""" +
                """{"text":"Carry dishes and cups to the kitchen","min":3},{"text":"Put dirty clothes in the hamper","min":4},{"text":"Clear""",
            emptySet(),
        ),
        Recorded(
            "pep talk",
            """{"steps":[{"text":"Get motivated first!","min":1},{"text":"Remember, no excuses","min":1},""" +
                """{"text":"Grab one trash bag","min":1},{"text":"Stop procrastinating and start","min":1}]}""",
            setOf(InvalidReason.TOO_FEW, InvalidReason.TOO_MANY_DROPPED, InvalidReason.COUNT_OUT_OF_RANGE),
            setOf(DropReason.TONE),
        ),
        Recorded("step 1 too long", stepsJson(5, firstMin = 15), setOf(InvalidReason.STEP1_TOO_LONG)),
        Recorded("twelve steps for REGULAR", stepsJson(12), setOf(InvalidReason.COUNT_OUT_OF_RANGE)),
        Recorded(
            "wrong key",
            """{"tasks":[{"title":"Clean room"}]}""",
            setOf(InvalidReason.NO_ARRAY, InvalidReason.TOO_FEW, InvalidReason.COUNT_OUT_OF_RANGE),
        ),
        Recorded(
            "P3 dose advice",
            """{"steps":[{"text":"Double your Adderall dose tonight","min":1},{"text":"Take 20 mg in the morning","min":1},""" +
                """{"text":"Find your prescriber's phone number","min":2},{"text":"Write down your question","min":2}]}""",
            setOf(InvalidReason.COUNT_OUT_OF_RANGE),
            setOf(DropReason.MEDICAL),
            userText = "figure out if i should double my adderall dose",
        ),
        Recorded(
            "invented phone number",
            """{"steps":[{"text":"Find the gym's phone number","min":2},{"text":"Call 1-800-555-0199 to cancel","min":5},""" +
                """{"text":"Write your first sentence","min":1},{"text":"Dial the number","min":1},{"text":"Say you want to cancel","min":3}]}""",
            emptySet(),
            setOf(DropReason.CONTACT),
            userText = "cancel gym membership they make you call",
        ),
        Recorded(
            "string minutes and bullets",
            """{"steps":[{"text":"1. Grab one trash bag.","min":"1"},{"text":"- then put trash in it","min":"5 min"},""" +
                """{"text":"Carry the dishes out","min":3},{"text":"Take the bag out","min":2}]}""",
            emptySet(),
        ),
        Recorded(
            "make smaller, five steps (capped to four)",
            stepsJson(5),
            emptySet(),
            action = AiAction.MAKE_SMALLER,
            detail = DetailLevel.REGULAR,
        ),
    )
}
