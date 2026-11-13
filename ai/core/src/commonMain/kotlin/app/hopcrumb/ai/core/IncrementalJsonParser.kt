package app.hopcrumb.ai.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

@Serializable
data class RawStep(val text: String = "", val min: JsonElement? = null)

@Serializable
data class RawTitle(val title: String = "")

/** One item the parser closed. */
sealed interface RawItem {
    data class Step(val value: RawStep) : RawItem
    data class Title(val value: RawTitle) : RawItem
    data class Nudge(val text: String) : RawItem
}

/** What the parser knows at the end of the stream. */
data class ParseOutcome(
    /** Every item emitted, in order (from [IncrementalJsonParser.feed] and [IncrementalJsonParser.finish]). */
    val items: List<RawItem>,
    /** The whole reply parsed as one JSON object (after removing fences and prose). */
    val wholeParsed: Boolean,
    /** The `steps` / `tasks` array (or the `nudge` key) was found, while streaming or in the whole parse. */
    val hasArray: Boolean,
)

/**
 * Streaming JSON reader of plan §6.5.3. Feed it text as it arrives; it returns each array item once its object closes.
 *
 * - [StreamMode.DELTA]: each chunk is appended. An item is emitted when its closing brace arrives.
 * - [StreamMode.SNAPSHOT]: each chunk replaces the buffer (the whole JSON so far). An item is emitted when a later item
 *   exists in the array, or when the stream ends.
 * - NUDGE waits for the whole object.
 *
 * Robust to code fences, prose before and after the JSON, extra keys and truncated output. It never throws; malformed
 * input yields zero items.
 */
class IncrementalJsonParser(val kind: OutputKind, val mode: StreamMode) {
    private val buffer = StringBuilder()
    private val emitted = mutableListOf<RawItem>()
    private var arraySeen = false
    private var finished = false

    private val arrayKey: String? = when (kind) {
        OutputKind.STEPS, OutputKind.SMALLER_STEPS -> "steps"
        OutputKind.TASKS -> "tasks"
        OutputKind.NUDGE -> null
    }

    /** The text the parser holds now: the concatenated deltas, or the last snapshot. */
    val text: String get() = buffer.toString()

    /** Adds a chunk and returns the items that closed because of it. */
    fun feed(chunk: String): List<RawItem> {
        if (finished) return emptyList()
        if (mode == StreamMode.SNAPSHOT) buffer.clear()
        buffer.append(chunk)
        if (arrayKey == null) return emptyList()
        val scan = scan(buffer, arrayKey)
        if (scan.arrayFound) arraySeen = true
        val closable = when (mode) {
            StreamMode.DELTA -> scan.closedItems.size
            // A closed object may still be a partial snapshot of a guided item; it counts only once a later one exists.
            StreamMode.SNAPSHOT -> minOf(scan.closedItems.size, scan.startedItems - 1)
        }
        return emitNew(scan.closedItems.take(closable.coerceAtLeast(0)))
    }

    /** Ends the stream: emits what is left and reports the outcome. Idempotent. */
    fun finish(): ParseOutcome {
        if (!finished) {
            finished = true
            val whole = parseWhole(buffer.toString())
            when {
                arrayKey == null -> {
                    val nudge = (whole?.get("nudge") as? JsonPrimitive)?.contentOrNull
                        ?: scanNudge(buffer.toString())
                    if (nudge != null) {
                        arraySeen = true
                        emitted += RawItem.Nudge(nudge)
                    }
                    if (whole != null && whole.containsKey("nudge")) arraySeen = true
                }
                whole != null -> {
                    val array = whole[arrayKey] as? JsonArray
                    if (array != null) {
                        arraySeen = true
                        val all = array.map { decode(it.toString()) }
                        if (all.size > emitted.size) emitted += all.drop(emitted.size)
                    }
                }
                else -> {
                    // Truncation repair: keep what was emitted, and in snapshot mode the last object if it closed.
                    val scan = scan(buffer, arrayKey)
                    if (scan.arrayFound) arraySeen = true
                    emitNew(scan.closedItems)
                }
            }
            wholeParsedFlag = whole != null
        }
        return ParseOutcome(emitted.toList(), wholeParsedFlag, arraySeen)
    }

    private var wholeParsedFlag = false

    private fun emitNew(closed: List<String>): List<RawItem> {
        if (closed.size <= emitted.size) return emptyList()
        val fresh = closed.drop(emitted.size).map(::decode)
        emitted += fresh
        return fresh
    }

    private fun decode(itemJson: String): RawItem = when (kind) {
        OutputKind.TASKS -> RawItem.Title(runCatching { LENIENT.decodeFromString<RawTitle>(itemJson) }.getOrDefault(RawTitle()))
        else -> RawItem.Step(runCatching { LENIENT.decodeFromString<RawStep>(itemJson) }.getOrDefault(RawStep()))
    }

    private class Scan(val arrayFound: Boolean, val closedItems: List<String>, val startedItems: Int)

    companion object {
        val LENIENT: Json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        private val FENCE = Regex("```[a-zA-Z]*")

        /**
         * Removes code fences, takes the text from the first `{` to the last `}` and parses it as one object (plan
         * §6.5.3). When prose around the JSON holds braces too ("Here is your plan {as asked}: {…}"), the balanced object
         * that starts at the first `{"` is tried as well. Null when nothing parses.
         */
        fun parseWhole(text: String): JsonObject? {
            val unfenced = text.replace(FENCE, "")
            val start = unfenced.indexOf('{')
            val end = unfenced.lastIndexOf('}')
            if (start < 0 || end <= start) return null
            tryParse(unfenced.substring(start, end + 1))?.let { return it }
            val jsonAt = jsonStart(unfenced)
            if (jsonAt < 0) return null
            val close = balancedEnd(unfenced, jsonAt)
            if (close > jsonAt) tryParse(unfenced.substring(jsonAt, close + 1))?.let { return it }
            return if (jsonAt != start) tryParse(unfenced.substring(jsonAt, end + 1)) else null
        }

        private fun tryParse(candidate: String): JsonObject? =
            runCatching { LENIENT.parseToJsonElement(candidate).jsonObject }.getOrNull()

        /** Index of the brace that closes the object opened at [open], tracking strings; -1 when it never closes. */
        private fun balancedEnd(text: String, open: Int): Int {
            var depth = 0
            var inString = false
            var escape = false
            for (i in open until text.length) {
                val c = text[i]
                if (inString) {
                    when {
                        escape -> escape = false
                        c == '\\' -> escape = true
                        c == '"' -> inString = false
                    }
                    continue
                }
                when (c) {
                    '"' -> inString = true
                    '{' -> depth++
                    '}' -> if (--depth == 0) return i
                }
            }
            return -1
        }

        /**
         * One pass over [text]: finds the array under [key] (at any depth) and returns the source text of each object
         * directly inside it that has closed, plus how many objects were started. Tracks strings and escapes so braces
         * inside step text do not count.
         */
        private fun scan(text: CharSequence, key: String): Scan {
            val start = jsonStart(text)
            if (start < 0) return Scan(false, emptyList(), 0)
            var inString = false
            var escape = false
            var depth = 0
            var arrayDepth = -1
            var arrayClosed = false
            var lastString: String? = null
            val stringBuf = StringBuilder()
            var itemStart = -1
            var started = 0
            val closed = mutableListOf<String>()
            var i = start
            while (i < text.length) {
                val c = text[i]
                if (inString) {
                    when {
                        escape -> { escape = false; stringBuf.append(c) }
                        c == '\\' -> escape = true
                        c == '"' -> { inString = false; lastString = stringBuf.toString() }
                        else -> stringBuf.append(c)
                    }
                    i++
                    continue
                }
                when (c) {
                    '"' -> { inString = true; stringBuf.clear() }
                    '{' -> {
                        depth++
                        if (arrayDepth >= 0 && !arrayClosed && depth == arrayDepth + 1) {
                            itemStart = i
                            started++
                        }
                        lastString = null
                    }
                    '}' -> {
                        if (arrayDepth >= 0 && !arrayClosed && depth == arrayDepth + 1 && itemStart >= 0) {
                            closed += text.substring(itemStart, i + 1)
                            itemStart = -1
                        }
                        depth--
                        lastString = null
                        if (depth <= 0) break // the top-level object closed; anything after it is prose
                    }
                    '[' -> {
                        depth++
                        if (arrayDepth < 0 && lastString == key) arrayDepth = depth
                        lastString = null
                    }
                    ']' -> {
                        if (depth == arrayDepth) arrayClosed = true
                        depth--
                        lastString = null
                    }
                    // A key stays "last" across the colon and whitespace that follow it.
                    ':' -> Unit
                    else -> if (!c.isWhitespace()) lastString = null
                }
                i++
            }
            return Scan(arrayDepth >= 0, closed, started)
        }

        /** First `{` that opens a JSON object (followed by a quote or by nothing yet), skipping prose such as "{your}". */
        private fun jsonStart(text: CharSequence): Int {
            var from = 0
            while (true) {
                val idx = text.indexOf('{', from)
                if (idx < 0) return -1
                var j = idx + 1
                while (j < text.length && text[j].isWhitespace()) j++
                if (j >= text.length || text[j] == '"') return idx
                from = idx + 1
            }
        }

        private fun CharSequence.indexOf(c: Char, from: Int): Int {
            for (k in from until length) if (this[k] == c) return k
            return -1
        }

        private val NUDGE_VALUE = Regex("\"nudge\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")

        /** Nudge from text that is not one valid object (prose after it, a missing final brace). */
        private fun scanNudge(text: String): String? {
            val m = NUDGE_VALUE.find(text) ?: return null
            return runCatching { LENIENT.decodeFromString<String>("\"" + m.groupValues[1] + "\"") }.getOrNull()
        }
    }
}
