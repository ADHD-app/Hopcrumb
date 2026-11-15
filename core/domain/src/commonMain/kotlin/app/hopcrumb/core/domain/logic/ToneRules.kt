package app.hopcrumb.core.domain.logic

/**
 * Words and phrases Hopcrumb never says (v1 plan §6.5.4, docs/plans/FOCUS_COMPANION.md C4): no shaming, no hustle, and
 * nothing that sounds like treatment. Checked against every companion line by test; meant for the AI reply validator
 * too.
 */
object ToneRules {
    /** v1 §6.5.4 blocked tone phrases. */
    val BLOCKED: List<String> = listOf(
        "lazy", "you should have", "stop procrastinating", "just do it", "no excuses", "be productive", "it's easy",
        "motivat", "willpower", "discipline",
    )

    /** The companion is a focus companion, never therapy (v2 plan §4, AC-V2-3-5). */
    val NOT_CLINICAL: List<String> = listOf("therapy", "therapist", "treatment", "symptom", "adhd", "disorder", "cure", "diagnos")

    /** The blocked phrases [text] contains (case-insensitive, apostrophes normalised); empty when it is fine. */
    fun violations(text: String): List<String> {
        val t = text.lowercase().replace('’', '\'')
        return (BLOCKED + NOT_CLINICAL).filter { it in t }
    }
}
