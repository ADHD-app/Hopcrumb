package app.hopcrumb.core.domain.logic

/** Brain dump rules (AC-F2-2, AC-F3-1). */
object DumpRules {
    const val MAX_DUMP_CHARS: Int = 5_000
    const val FAST_PATH_MAX_CHARS: Int = 120

    private val MARKER = Regex("""(^|\s)([-*•·–—]|\d{1,3}[.)])\s""")

    /**
     * AC-F3-1 fast path: ≤ 120 characters, no line break, no bullet or number marker, no ";" and fewer than two commas
     * → one task with no split step.
     */
    fun isFastPath(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty() || t.length > FAST_PATH_MAX_CHARS) return false
        if ('\n' in t || '\r' in t || ';' in t) return false
        if (t.count { it == ',' } >= 2) return false
        return !MARKER.containsMatchIn(t)
    }
}
