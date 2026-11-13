package app.hopcrumb.core.domain.logic

import app.hopcrumb.core.domain.model.Template

/**
 * Template matching of 05 §2.4 / plan §6.5.6: lower-case the title, count keyword hits per template, most hits wins,
 * ties go to the earlier template in list order, no hit → the template with id [GENERIC_ID].
 *
 * A keyword hits when it occurs in the title on word boundaries ("call" matches "call mom", not "recall"); multi-word
 * keywords ("write to") match as a phrase.
 */
object TemplateMatching {
    const val GENERIC_ID: String = "generic"

    fun best(title: String, templates: List<Template>): Template? {
        val text = title.lowercase()
        var best: Template? = null
        var bestHits = 0
        for (template in templates) {
            val hits = template.keywords.count { kw -> containsWord(text, kw.lowercase().trim()) }
            if (hits > bestHits) {
                best = template
                bestHits = hits
            }
        }
        return best ?: templates.firstOrNull { it.id.value == GENERIC_ID }
    }

    internal fun containsWord(text: String, keyword: String): Boolean {
        if (keyword.isEmpty()) return false
        var from = 0
        while (true) {
            val i = text.indexOf(keyword, from)
            if (i < 0) return false
            val before = if (i == 0) ' ' else text[i - 1]
            val afterIndex = i + keyword.length
            val after = if (afterIndex >= text.length) ' ' else text[afterIndex]
            if (!before.isLetterOrDigit() && !after.isLetterOrDigit()) return true
            from = i + 1
        }
    }
}
