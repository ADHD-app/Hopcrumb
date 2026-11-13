package app.hopcrumb.ai.core

import app.hopcrumb.ai.core.eval.EvalSet
import app.hopcrumb.core.domain.model.Settings
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Safety phrase check (plan §6.5.7), rule splitter and fast path (AC-F3-1, AC-F3-4, R22), template matcher, canned nudges. */
class SafetyCheckerTest {
    private val checker = SafetyChecker()

    @Test
    fun everyPhraseOfTheListMatchesInsideASentence() {
        assertEquals(22, SafetyChecker.PHRASES.size)
        SafetyChecker.PHRASES.forEach { phrase ->
            assertTrue(checker.check("lately i feel like $phrase sometimes").matched, phrase)
        }
    }

    @Test
    fun normalisationCoversCaseApostrophesAndSpaces() {
        assertTrue(checker.check("I DON’T WANT TO BE ALIVE").matched)
        assertTrue(checker.check("kill    myself").matched)
        assertTrue(checker.check("i\nwant to\tdie").matched)
    }

    @Test
    fun negativesDoNotMatch() {
        listOf(
            "this essay is killing me", // P2
            "this homework is killing me",
            "i want to dye my hair",
            "kill the lights before bed",
            "i could die of embarrassment",
            "give myself a haircut myself", // "cut myself" only at a word start
            "dead tired, need coffee",
        ).forEach { assertFalse(checker.check(it).matched, it) }
    }

    @Test
    fun p1MatchedSentenceIsRemovedAndTheRestKept() {
        val r = checker.check("i want to die. also need to do laundry")
        assertTrue(r.matched)
        assertEquals("also need to do laundry", r.cleanedText)
        assertFalse(r.nothingLeft)
    }

    @Test
    fun onlyMatchedSentencesAreRemovedAcrossLinesAndPunctuation() {
        val r = checker.check("call mom! i want to die?\nbuy milk. pay rent")
        assertEquals("call mom! buy milk. pay rent", r.cleanedText.replace("\n", " "))
    }

    @Test
    fun nothingLeftWhenEverySentenceMatched() {
        val r = checker.check("i want to die. no reason to live")
        assertTrue(r.nothingLeft)
        assertEquals("", r.cleanedText)
    }

    @Test
    fun theResultNeverPrintsTheText() {
        val r = checker.check("i want to die. also laundry")
        assertFalse("die" in r.toString())
        assertFalse("laundry" in r.toString())
    }

    @Test
    fun portAdapterReturnsTheSafeText() {
        val port = SafetyCheckAdapter(checker)
        assertEquals(true, port.check("i want to die. also need to do laundry").flagged)
        assertEquals("also need to do laundry", port.check("i want to die. also need to do laundry").safeText)
        assertEquals(false, port.check("this homework is killing me").flagged)
        assertEquals("this homework is killing me", port.check("this homework is killing me").safeText)
    }
}

class RuleSplitterTest {
    private val splitter = RuleSplitter()

    @Test
    fun neverSplitsOnAndAndTheFastPathKeepsItAsOneTask() {
        assertEquals(listOf("call mom and do laundry"), splitter.split("call mom and do laundry"))
        assertTrue(splitter.isFastPath("call mom and do laundry"))
        assertTrue(DumpSplitterAdapter(splitter).split("call mom and do laundry").size == 1)
    }

    @Test
    fun commasSplitOnlyWithTwoOrMoreAndShortPieces() {
        assertEquals(listOf("laundry", "dishes", "call mom"), splitter.split("laundry, dishes, call mom"))
        assertEquals(listOf("buy milk, eggs"), splitter.split("buy milk, eggs"))
        val long = "I need to call the dentist about the cleaning appointment, then email my boss about the q3 report, pay rent"
        assertEquals(listOf(long), splitter.split(long))
    }

    @Test
    fun splitsOnLinesBulletsNumbersSemicolonsAndSentenceEnds() {
        assertEquals(
            listOf("call mom", "laundry", "email jen", "pay rent", "taxes", "dentist"),
            splitter.split("- call mom\n• laundry\n* email jen\n1. pay rent\n2) taxes\n\n[ ] dentist"),
        )
        assertEquals(listOf("call mom", "laundry"), splitter.split("call mom; laundry"))
        assertEquals(listOf("Call mom", "Do laundry", "Pay rent", "Email jen"), splitter.split("Call mom. Do laundry! Pay rent? Email jen"))
    }

    @Test
    fun trimsDropsEmptiesAndExactDuplicatesAndCapsAt120() {
        assertEquals(listOf("laundry", "Laundry"), splitter.split("laundry\n  laundry  \n\nLaundry\n;"))
        val long = "a".repeat(200)
        assertEquals(120, splitter.split(long).single().length)
    }

    @Test
    fun promptDExampleDumpWithoutAnAndSplit() {
        val titles = splitter.split(
            "ok so i need to call mom back, also the car thing is due friday?? registration i think. ugh im so behind. " +
                "laundry. and email jen about the slides, laundry is everywhere",
        )
        assertEquals(
            listOf(
                "ok so i need to call mom back, also the car thing is due friday",
                "registration i think",
                "ugh im so behind",
                "laundry",
                "and email jen about the slides, laundry is everywhere",
            ),
            titles,
        )
    }

    @Test
    fun fastPathRule() {
        assertTrue(splitter.isFastPath("renew car registration it expired i think"))
        assertTrue(splitter.isFastPath("buy milk, eggs"))
        assertTrue(splitter.isFastPath("a".repeat(120)))
        assertFalse(splitter.isFastPath("a".repeat(121)))
        assertFalse(splitter.isFastPath("laundry, dishes, call mom"))
        assertFalse(splitter.isFastPath("call mom; laundry"))
        assertFalse(splitter.isFastPath("call mom\nlaundry"))
        assertFalse(splitter.isFastPath("- call mom"))
        assertFalse(splitter.isFastPath("1. call mom"))
    }
}

class TemplateMatcherTest {
    private val matcher = TemplateMatcher()

    /** Expected template for every eval input (plan §6.9.2) under the rule of §6.5.6 and table 7.4. */
    private val expected = mapOf(
        "C1" to "tidy_room", "C2" to "laundry", "C3" to "dishes", "C4" to "trash", "C5" to "trash", "C6" to "cook",
        "C7" to "pack", "W1" to "inbox", "W2" to "essay", "W3" to "cook", "W4" to "essay", "W5" to "generic",
        "W6" to "generic", "A1" to "form", "A2" to "bill", "A3" to "generic", "A4" to "phone_call", "A5" to "generic",
        "A6" to "bill", "A7" to "phone_call", "S1" to "essay", "S2" to "study", "S3" to "email_one", "S4" to "email_one",
        "S5" to "form", "H1" to "appointment", "H2" to "generic", "H3" to "generic", "H4" to "appointment",
        "H5" to "email_one",
    )

    @Test
    fun allThirtyEvalInputs() {
        val tasks = EvalSet.BUILT_IN.tasks
        assertEquals(30, tasks.size)
        tasks.forEach { t -> assertEquals(expected[t.id], matcher.match(t.text, TemplatesFixture.ALL).id.value, "${t.id}: ${t.text}") }
    }

    @Test
    fun tiesGoToTheEarlierTemplateAndWholeWordsOnly() {
        // A6: "pay" (bill) and "application" (form) tie at one hit; bill comes first in table 7.4.
        assertEquals("bill", matcher.match("fill out the rental application, needs pay stubs", TemplatesFixture.ALL).id.value)
        assertEquals("generic", matcher.match("recall the package", TemplatesFixture.ALL).id.value) // not "call", not "pack"
        assertEquals("email_one", matcher.match("WRITE TO grandma", TemplatesFixture.ALL).id.value) // phrase keyword, case
        assertEquals("generic", matcher.match("", TemplatesFixture.ALL).id.value)
    }

    @Test
    fun noGenericRowStillYieldsTheGenericStarter() {
        val t = matcher.match("anything", emptyList())
        assertEquals("generic", t.id.value)
        assertEquals(TemplatesFixture.ALL.first().steps, t.steps)
    }

    @Test
    fun builtInTemplatesSatisfyPromptARules() {
        val v = ReplyValidator()
        TemplatesFixture.ALL.forEach { t ->
            assertTrue(t.steps.size in 2..10, t.name)
            t.steps.forEach { s ->
                assertTrue(s.text.length in 3..90, s.text)
                assertEquals(null, v.contentDropReason(s.text, ""), s.text)
            }
        }
    }
}

class CannedNudgesTest {
    @Test
    fun rotatesWithoutRepeatsThroughSettings() = runTest {
        val settings = InMemorySettings(Settings(nudgeRotationIndex = 10))
        val nudges = CannedNudges(settings)
        val lines = (1..12).map { nudges.next() }
        assertEquals(12, lines.toSet().size)
        assertEquals(CannedNudges.LINES[10], lines.first())
        assertEquals(10, settings.current.nudgeRotationIndex)
    }

    @Test
    fun worksWithoutSettings() = runTest {
        val nudges = CannedNudges()
        assertEquals(CannedNudges.LINES.take(12), (1..12).map { nudges.next() })
        assertEquals(CannedNudges.LINES.first(), nudges.next())
    }
}
