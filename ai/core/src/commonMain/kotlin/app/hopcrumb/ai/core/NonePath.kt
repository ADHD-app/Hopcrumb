package app.hopcrumb.ai.core

import app.hopcrumb.core.domain.logic.DumpRules
import app.hopcrumb.core.domain.logic.TemplateMatching
import app.hopcrumb.core.domain.model.Template
import app.hopcrumb.core.domain.model.TemplateId
import app.hopcrumb.core.domain.model.TemplateOrigin
import app.hopcrumb.core.domain.model.TemplateStep
import app.hopcrumb.core.domain.port.PurchaseRepository
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.port.TemplateRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// The NONE path of plan §6.5.6: rule splitter, template matcher, canned nudges. It is the default product today, so
// every function here is total: it always returns something usable.

/**
 * Rule-based dump splitter (AC-F3-4) and the fast-path rule (AC-F3-1). Run it on text that already went through
 * [SafetyChecker] (matched sentences removed).
 */
class RuleSplitter {

    /**
     * Split on line breaks, bullet and number markers, ";" and sentence ends (". ", "! ", "? "). Split on commas only
     * when a line has two or more commas and every piece is 6 words or fewer. Never split on "and". Trim, drop empties,
     * drop exact duplicates, cap each title at 120 characters.
     */
    fun split(text: String): List<String> {
        val out = LinkedHashSet<String>()
        text.split(LINE_BREAK)
            .flatMap { it.split(INLINE_BULLET) }
            .map { it.replace(LEADING_MARKER, "") }
            .flatMap { it.split(';') }
            .flatMap { it.split(SENTENCE_END) }
            .flatMap(::splitCommas)
            .map { it.trim().trimEnd('.', '!', '?', ',', ';', ':').trim() }
            .filter { it.isNotEmpty() }
            .forEach { out += it.take(MAX_TITLE).trim() }
        return out.toList()
    }

    /**
     * ≤ 120 characters, no line break, no bullet or number marker, no ";", fewer than two commas → one task. Same rule
     * as the domain's [DumpRules.isFastPath] used by `ProcessDump` (a mid-line " - " counts as a marker there, which
     * only sends the dump to review).
     */
    fun isFastPath(text: String): Boolean = DumpRules.isFastPath(text)

    private fun splitCommas(piece: String): List<String> {
        if (piece.count { it == ',' } < 2) return listOf(piece)
        val parts = piece.split(',')
        val short = parts.all { ReplyValidator.words(it).size <= MAX_WORDS_PER_COMMA_PIECE }
        return if (short) parts else listOf(piece)
    }

    companion object {
        const val MAX_TITLE = 120
        const val FAST_PATH_MAX = DumpRules.FAST_PATH_MAX_CHARS
        private const val MAX_WORDS_PER_COMMA_PIECE = 6
        private val LINE_BREAK = Regex("\\r?\\n|\\r")
        private val INLINE_BULLET = Regex("[•▪◦·☐]")
        private val LEADING_MARKER = Regex("^\\s*(?:[-*–—](?=\\s)|\\[[ xX]?]|\\(?\\d{1,3}[.)](?=\\s))\\s*")
        private val SENTENCE_END = Regex("(?<=[.!?])\\s+")
    }
}

/** Where the matcher gets templates: built-ins (owned by `:data`, `BuiltInTemplates.kt`) plus the user's own. */
fun interface TemplateSource {
    suspend fun templates(): List<Template>
}

/** [TemplateSource] backed by the domain [TemplateRepository]; Plus templates count only with the Plus entitlement. */
class RepositoryTemplateSource(
    private val repository: TemplateRepository,
    private val purchases: PurchaseRepository? = null,
) : TemplateSource {
    override suspend fun templates(): List<Template> {
        val plus = purchases?.entitlement?.value?.plus ?: false
        return repository.observeAll().first().filter { plus || it.origin != TemplateOrigin.BUILT_IN_PLUS }
    }
}

/**
 * Template matcher of plan §6.5.6: lower-case the task title; count keyword hits per template; most hits wins; ties go
 * to the earlier template in the list (table 7.4 order); no hit → `generic`. A keyword hits as a whole word or phrase
 * ("call" hits "call mom", not "recall"; "pack" does not hit "package").
 *
 * The counting rule is the domain's [TemplateMatching] (also used by the `MatchTemplate` use case for T2), so the NONE
 * path and the template picker can never disagree.
 */
class TemplateMatcher {

    fun match(title: String, templates: List<Template>): Template =
        TemplateMatching.best(title, templates) ?: FALLBACK_GENERIC

    /** The template with the most hits, or null when no keyword hits. */
    fun bestMatch(title: String, templates: List<Template>): Template? =
        TemplateMatching.best(title, templates.filter { it.id != GENERIC_ID })

    companion object {
        val GENERIC_ID = TemplateId("generic")

        /**
         * Used only when the template source has no `generic` row (for example an empty repository), so a breakdown
         * always ends with steps. Same content as the built-in `generic` template of plan §7.4.
         */
        val FALLBACK_GENERIC = Template(
            id = GENERIC_ID,
            name = "Generic starter",
            keywords = emptyList(),
            steps = listOf(
                TemplateStep("Put what you need for this in front of you", 2),
                TemplateStep("Open or pick up the first thing", 1),
                TemplateStep("Do the first 2 minutes, badly is fine", 2),
                TemplateStep("Do the next small part", 10),
                TemplateStep("Do the last part", 10),
                TemplateStep("Put things away or close the tabs", 2),
            ),
            origin = TemplateOrigin.BUILT_IN_FREE,
            packId = null,
            createdAt = 0L,
            useCount = 0,
        )
    }
}

/**
 * The 12 canned starter nudges of plan §7.5, rotated without repeats through `Settings.nudgeRotationIndex`
 * (falls back to an in-memory counter when no [SettingsRepository] is given).
 */
class CannedNudges(private val settings: SettingsRepository? = null) {
    private val mutex = Mutex()
    private var localIndex = 0

    suspend fun next(): String = mutex.withLock {
        val index = if (settings != null) {
            var picked = 0
            settings.update { s ->
                picked = s.nudgeRotationIndex
                s.copy(nudgeRotationIndex = (s.nudgeRotationIndex + 1) % LINES.size)
            }
            picked
        } else {
            localIndex.also { localIndex = (localIndex + 1) % LINES.size }
        }
        LINES[index.mod(LINES.size)]
    }

    companion object {
        val LINES: List<String> = listOf(
            "Stand up. That's the whole first move.",
            "Put the thing you need in front of you. Nothing else yet.",
            "Open the app or page. You don't have to do anything in it yet.",
            "Set 2 minutes and do it badly on purpose.",
            "Say the step out loud once.",
            "Touch the first object. Then decide.",
            "Do the easiest 10% of this step.",
            "Move one thing out of the way.",
            "Take a sip of water, then touch the first thing.",
            "Read the step once more, slowly. Then do just the first verb.",
            "What would you do if this only had to be half done?",
            "Start in the middle if the beginning feels stuck.",
        )
    }
}
