package app.hopcrumb.core.testing

import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.port.DumpSplitter
import app.hopcrumb.core.domain.port.IdGenerator
import app.hopcrumb.core.domain.port.LocalTimeCalculator
import app.hopcrumb.core.domain.port.SafetyCheck
import app.hopcrumb.core.domain.port.SafetyResult

/** Deterministic ids: "id-1", "id-2", … (or with another [prefix]). */
class FakeIdGenerator(private val prefix: String = "id") : IdGenerator {
    private var next = 0
    override fun newId(): String = "$prefix-${++next}"
}

/**
 * Local time at a fixed UTC offset (no DST). [offsetMinutes] = 0 means local time is UTC, which makes fixtures easy
 * to read: `FakeLocalTimeCalculator.at(day = 0, hour = 9)` is 09:00 on the reference day.
 */
class FakeLocalTimeCalculator(private val offsetMinutes: Int = 0) : LocalTimeCalculator {
    private val offsetMs get() = offsetMinutes * MINUTE_MS

    override fun minuteOfDay(at: EpochMs): Int = ((at + offsetMs).mod(DAY_MS) / MINUTE_MS).toInt()

    override fun atMinuteOfDay(at: EpochMs, minuteOfDay: Int, dayOffset: Int): EpochMs {
        val localMidnight = (at + offsetMs).floorDiv(DAY_MS) * DAY_MS
        return localMidnight + dayOffset * DAY_MS + minuteOfDay * MINUTE_MS - offsetMs
    }

    companion object {
        const val MINUTE_MS: Long = 60_000L
        const val DAY_MS: Long = 86_400_000L

        /** 2025-11-13T00:00Z, a reference local midnight for fixtures (offset 0). */
        const val REFERENCE_MIDNIGHT: EpochMs = 1_762_992_000_000L

        fun at(day: Int = 0, hour: Int = 0, minute: Int = 0): EpochMs =
            REFERENCE_MIDNIGHT + day * DAY_MS + (hour * 60 + minute) * MINUTE_MS
    }
}

/**
 * A small stand-in for `:ai:core` SafetyChecker: flags any sentence containing one of [phrases] (case-insensitive) and
 * removes those sentences from `safeText`.
 */
class FakeSafetyCheck(private val phrases: List<String> = DEFAULT_PHRASES) : SafetyCheck {
    val checked = mutableListOf<String>()

    override fun check(text: String): SafetyResult {
        checked += text
        val sentences = text.split(SENTENCE_END).filter { it.isNotBlank() }
        val kept = sentences.filterNot { s -> phrases.any { s.lowercase().contains(it) } }
        if (kept.size == sentences.size) return SafetyResult.clear(text)
        return SafetyResult(flagged = true, safeText = kept.joinToString("\n") { it.trim() })
    }

    companion object {
        val DEFAULT_PHRASES = listOf("kill myself", "want to die", "hurt myself", "suicide")
        private val SENTENCE_END = Regex("(?<=[.!?])\\s+|\\n+")
    }
}

/** A small stand-in for `:ai:core` RuleSplitter: splits on line breaks and ";", trims, drops empties and duplicates. */
class FakeDumpSplitter(private val override: ((String) -> List<String>)? = null) : DumpSplitter {
    val calls = mutableListOf<String>()

    override fun split(text: String): List<String> {
        calls += text
        override?.let { return it(text) }
        return text.split('\n', ';').map { it.trim().removePrefix("- ").trim() }.filter { it.isNotEmpty() }.distinct()
            .map { it.take(120) }
    }
}
