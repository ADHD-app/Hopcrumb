package app.hopcrumb.ai.core

import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IncrementalJsonParserTest {

    private val good = """{"steps":[{"text":"Grab one bag","min":1},{"text":"Put trash {all} in it","min":5},{"text":"Say \"done\" out loud","min":2}]}"""

    /** Feeds [text] one character at a time; returns, per item, the character index at which it was emitted. */
    private fun feedByChar(kind: OutputKind, text: String): Pair<List<Pair<Int, RawItem>>, ParseOutcome> {
        val parser = IncrementalJsonParser(kind, StreamMode.DELTA)
        val emitted = mutableListOf<Pair<Int, RawItem>>()
        text.forEachIndexed { i, c -> parser.feed(c.toString()).forEach { emitted += i to it } }
        val outcome = parser.finish()
        outcome.items.drop(emitted.size).forEach { emitted += text.length to it }
        return emitted to outcome
    }

    /** Snapshot mode: each chunk is the whole text so far, growing by one character. */
    private fun snapshotByChar(kind: OutputKind, text: String): Pair<List<Pair<Int, RawItem>>, ParseOutcome> {
        val parser = IncrementalJsonParser(kind, StreamMode.SNAPSHOT)
        val emitted = mutableListOf<Pair<Int, RawItem>>()
        for (i in 1..text.length) parser.feed(text.substring(0, i)).forEach { emitted += i - 1 to it }
        val outcome = parser.finish()
        outcome.items.drop(emitted.size).forEach { emitted += text.length to it }
        return emitted to outcome
    }

    private fun texts(items: List<Pair<Int, RawItem>>) = items.map { (it.second as RawItem.Step).value.text }

    @Test
    fun deltaOneCharAtATimeEmitsEachItemWhenItsBraceCloses() {
        val (items, outcome) = feedByChar(OutputKind.STEPS, good)
        assertEquals(listOf("Grab one bag", "Put trash {all} in it", "Say \"done\" out loud"), texts(items))
        // Each item is emitted exactly at its closing brace, before the stream ends.
        val closes = Regex("\\}(?=,\\{|])").findAll(good).map { it.range.first }.toList()
        assertEquals(closes, items.map { it.first })
        assertTrue(outcome.wholeParsed)
        assertTrue(outcome.hasArray)
        assertEquals(JsonPrimitive(1), (items[0].second as RawItem.Step).value.min)
    }

    @Test
    fun snapshotOneCharAtATimeClosesAnItemOnlyWhenALaterOneExists() {
        val (items, outcome) = snapshotByChar(OutputKind.STEPS, good)
        assertEquals(listOf("Grab one bag", "Put trash {all} in it", "Say \"done\" out loud"), texts(items))
        val secondItemStart = good.indexOf("{\"text\":\"Put")
        val thirdItemStart = good.indexOf("{\"text\":\"Say")
        assertEquals(listOf(secondItemStart, thirdItemStart, good.length), items.map { it.first })
        assertTrue(outcome.wholeParsed)
    }

    @Test
    fun snapshotPartialGuidedItemIsNotEmittedEarly() {
        // Foundation Models snapshots are well formed at every step; the last item may be unfinished.
        val parser = IncrementalJsonParser(OutputKind.STEPS, StreamMode.SNAPSHOT)
        assertEquals(0, parser.feed("""{"steps":[{"text":"Op"}]}""").size)
        assertEquals(0, parser.feed("""{"steps":[{"text":"Open the app","min":1}]}""").size)
        val second = parser.feed("""{"steps":[{"text":"Open the app","min":1},{"text":"Ty"}]}""")
        assertEquals(listOf("Open the app"), second.map { (it as RawItem.Step).value.text })
        parser.feed("""{"steps":[{"text":"Open the app","min":1},{"text":"Type a title","min":2}]}""")
        val outcome = parser.finish()
        assertEquals(listOf("Open the app", "Type a title"), outcome.items.map { (it as RawItem.Step).value.text })
    }

    @Test
    fun codeFencesAndProseAroundTheJson() {
        val reply = "Sure! Here is your plan {as asked}:\n```json\n$good\n```\nGood luck, you've got this!"
        val (items, outcome) = feedByChar(OutputKind.STEPS, reply)
        assertEquals(3, items.size)
        assertTrue(outcome.wholeParsed)
        val (snapItems, _) = snapshotByChar(OutputKind.STEPS, reply)
        assertEquals(3, snapItems.size)
    }

    @Test
    fun truncatedJsonKeepsTheItemsThatClosed() {
        val truncated = good.substring(0, good.indexOf("Say") + 2)
        val (items, outcome) = feedByChar(OutputKind.STEPS, truncated)
        assertEquals(listOf("Grab one bag", "Put trash {all} in it"), texts(items))
        assertFalse(outcome.wholeParsed)
        assertTrue(outcome.hasArray)
        // Snapshot mode emits the second item only at the end, and never the unfinished third.
        val (snapItems, snapOutcome) = snapshotByChar(OutputKind.STEPS, truncated)
        assertEquals(listOf("Grab one bag", "Put trash {all} in it"), texts(snapItems))
        assertFalse(snapOutcome.wholeParsed)
    }

    @Test
    fun extraKeysAreIgnored() {
        val reply = """{"note":"here","steps":[{"text":"Open the app","min":1,"why":"easy","tags":["a"]},{"text":"Type","min":"2","extra":{"x":[1,2]}}],"done":true}"""
        val (items, outcome) = feedByChar(OutputKind.STEPS, reply)
        assertEquals(listOf("Open the app", "Type"), texts(items))
        assertTrue(outcome.wholeParsed)
    }

    @Test
    fun theArrayIsFoundOnlyUnderItsKey() {
        val reply = """{"steps_note":[{"text":"no"}],"other":{"x":[{"text":"no"}]},"steps":[{"text":"yes","min":1}]}"""
        val (items, _) = feedByChar(OutputKind.STEPS, reply)
        assertEquals(listOf("yes"), texts(items))
        val keyInsideString = """{"text":"the steps are","steps":[{"text":"real","min":1}]}"""
        assertEquals(listOf("real"), texts(feedByChar(OutputKind.STEPS, keyInsideString).first))
    }

    @Test
    fun noArrayMeansNoItems() {
        val (items, outcome) = feedByChar(OutputKind.STEPS, """{"tasks":[{"title":"x"}]}""")
        assertTrue(items.isEmpty())
        assertTrue(outcome.wholeParsed)
        assertFalse(outcome.hasArray)
    }

    @Test
    fun tasksAreParsed() {
        val reply = """{"tasks":[{"title":"Call mom back"},{"title":"Do laundry"}]}"""
        val (items, outcome) = feedByChar(OutputKind.TASKS, reply)
        assertEquals(listOf("Call mom back", "Do laundry"), items.map { (it.second as RawItem.Title).value.title })
        assertTrue(outcome.hasArray)
        val (snap, _) = snapshotByChar(OutputKind.TASKS, reply)
        assertEquals(2, snap.size)
    }

    @Test
    fun nudgeWaitsForTheWholeObject() {
        val reply = """```{"nudge":"Type the word \"Gatsby\" now"}``` hope it helps"""
        val parser = IncrementalJsonParser(OutputKind.NUDGE, StreamMode.DELTA)
        reply.forEach { assertTrue(parser.feed(it.toString()).isEmpty()) }
        val outcome = parser.finish()
        assertEquals(listOf<RawItem>(RawItem.Nudge("Type the word \"Gatsby\" now")), outcome.items)
        // Missing final brace: the value is still recovered.
        val cut = IncrementalJsonParser(OutputKind.NUDGE, StreamMode.SNAPSHOT)
        cut.feed("""{"nudge":"Open the doc"""")
        assertEquals(listOf<RawItem>(RawItem.Nudge("Open the doc")), cut.finish().items)
    }

    @Test
    fun malformedInputNeverThrowsAndYieldsZeroItems() {
        val inputs = listOf(
            "", "no json here", "{", "}", "{{{{", "[]", "{\"steps\":", "{\"steps\":[", "{\"steps\":[{\"text\":",
            "```", "{\"steps\":[1,2,3]}", "\\\\\\\"", "{\"steps\":[{\"text\":5}]}".substring(0, 10), "\u0000￿",
        )
        for (input in inputs) {
            for (mode in StreamMode.entries) {
                for (kind in OutputKind.entries) {
                    val parser = IncrementalJsonParser(kind, mode)
                    input.forEach { parser.feed(it.toString()) }
                    val outcome = parser.finish()
                    assertTrue(outcome.items.all { it is RawItem.Step || it is RawItem.Title || it is RawItem.Nudge })
                }
            }
        }
        val p = IncrementalJsonParser(OutputKind.STEPS, StreamMode.DELTA)
        p.feed("garbage {not json} more")
        assertEquals(0, p.finish().items.size)
    }

    @Test
    fun nonObjectArrayItemsAreNotSteps() {
        val (items, _) = feedByChar(OutputKind.STEPS, """{"steps":["Open the app","Type"]}""")
        // Whole parse decodes them into empty steps, which the validator drops.
        assertTrue(items.all { (it.second as RawItem.Step).value.text.isEmpty() })
    }

    @Test
    fun finishIsIdempotentAndFeedAfterFinishIsIgnored() {
        val parser = IncrementalJsonParser(OutputKind.STEPS, StreamMode.DELTA)
        parser.feed(good)
        val a = parser.finish()
        assertTrue(parser.feed("""{"steps":[{"text":"late"}]}""").isEmpty())
        assertEquals(a, parser.finish())
    }
}
