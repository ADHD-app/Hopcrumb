package app.hopcrumb.ai.core

/**
 * Result of the self-harm phrase check. It deliberately does not say which phrase matched or where: the match is never
 * stored, counted, logged or exported (plan §6.5.7 item 4, AC-F13-6). Do not add a `toString` that prints text.
 */
class SafetyCheckResult(
    /** True when any phrase of the list matched. The caller shows the X1 card (at most once per dump). */
    val matched: Boolean,
    /** The input with every matched sentence removed; equal to the trimmed input when nothing matched. */
    val cleanedText: String,
) {
    /** "Saved. Nothing to turn into tasks right now." */
    val nothingLeft: Boolean get() = matched && cleanedText.isBlank()

    override fun toString(): String = "SafetyCheckResult(matched=$matched)"
}

/**
 * Fixed, on-device self-harm phrase check of plan §6.5.7. Runs before any model call, split or template match, and on
 * model output (ReplyValidator drop rules). English-only and phrase-based; it will miss things and is not a crisis
 * service ("this essay is killing me" does not match, on purpose).
 */
class SafetyChecker {

    fun check(text: String): SafetyCheckResult {
        if (!containsCrisisPhrase(text)) return SafetyCheckResult(matched = false, cleanedText = text.trim())
        val kept = sentences(text).filterNot { containsCrisisPhrase(it) }
        return SafetyCheckResult(matched = true, cleanedText = kept.joinToString("").trim())
    }

    fun containsCrisisPhrase(text: String): Boolean {
        val normalized = normalize(text)
        return PHRASES.any { phrase -> containsAtWordStart(normalized, phrase) }
    }

    companion object {
        /** Plan §6.5.7, exact list. */
        val PHRASES: List<String> = listOf(
            "kill myself", "killing myself", "end my life", "ending my life", "take my own life", "want to die",
            "wanna die", "wish i was dead", "wish i were dead", "better off dead", "better off without me",
            "don't want to be alive", "dont want to be alive", "no reason to live", "suicide", "suicidal", "self harm",
            "self-harm", "hurt myself", "hurting myself", "cut myself", "cutting myself",
        )

        private val APOSTROPHES = Regex("[‘’‛ʼ`´]")
        private val SPACES = Regex("\\s+")

        /** Lower-case, straight apostrophes, single spaces. */
        fun normalize(text: String): String = text.lowercase().replace(APOSTROPHES, "'").replace(SPACES, " ").trim()

        /** Substring match that starts at a word start, so "haircut myself" does not read as "cut myself". */
        private fun containsAtWordStart(haystack: String, phrase: String): Boolean {
            var from = 0
            while (true) {
                val idx = haystack.indexOf(phrase, from)
                if (idx < 0) return false
                if (idx == 0 || !haystack[idx - 1].isLetterOrDigit()) return true
                from = idx + 1
            }
        }

        private val SENTENCE_BOUNDARY = Regex("(?<=[.!?])\\s+|\\n")

        /** Sentences with their trailing separators, so the kept ones join back into the original text. */
        internal fun sentences(text: String): List<String> {
            val out = mutableListOf<String>()
            var start = 0
            SENTENCE_BOUNDARY.findAll(text).forEach { m ->
                out += text.substring(start, m.range.last + 1)
                start = m.range.last + 1
            }
            if (start < text.length) out += text.substring(start)
            return out
        }
    }
}
