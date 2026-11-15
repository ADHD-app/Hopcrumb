package app.hopcrumb.feature

import app.hopcrumb.core.domain.logic.ToneRules
import app.hopcrumb.feature.focus.CompanionLines
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * AC-V2-3-5: every focus companion line passes the v1 tone checker and none sounds like treatment
 * (docs/plans/FOCUS_COMPANION.md C4). Reads the string resources the app ships.
 */
class CompanionLinesTest {
    private val xml = File("../core/designsystem/src/commonMain/composeResources/values/strings_companion.xml").readText()

    /** name → text for every `<string>` and every plural `<item>` in the file. */
    private val lines: Map<String, String> = buildMap {
        Regex("""<string name="([^"]+)">(.*?)</string>""").findAll(xml).forEach { put(it.groupValues[1], it.groupValues[2]) }
        Regex("""<plurals name="([^"]+)">(.*?)</plurals>""", RegexOption.DOT_MATCHES_ALL).findAll(xml).forEach { p ->
            Regex("""<item quantity="([^"]+)">(.*?)</item>""").findAll(p.groupValues[2]).forEach {
                put("${p.groupValues[1]}:${it.groupValues[1]}", it.groupValues[2])
            }
        }
    }

    @Test
    fun everyCompanionLine_passesTheToneRules() {
        assertTrue(lines.size > 20, "the companion strings were read")
        val bad = lines.mapValues { ToneRules.violations(it.value) }.filterValues { it.isNotEmpty() }
        assertTrue(bad.isEmpty(), "lines that break the tone rules: $bad")
    }

    @Test
    fun theLineSets_matchWhatTheViewModelRotates() {
        assertEquals(CompanionLines.START, lines.keys.count { it.matches(Regex("companion_start_\\d+")) })
        assertEquals(CompanionLines.CHECK_IN, lines.keys.count { it.matches(Regex("companion_checkin_\\d+")) })
        assertEquals(CompanionLines.END_FOR_NOW, lines.keys.count { it.matches(Regex("companion_end_\\d+")) })
    }

    @Test
    fun theToneRules_catchTheBlockedPhrases() {
        assertTrue(ToneRules.violations("Stop procrastinating and just do it").isNotEmpty())
        assertTrue(ToneRules.violations("This helps with ADHD symptoms").isNotEmpty())
        assertTrue(ToneRules.violations("I'll start mine too. Just this step, go.").isEmpty())
    }
}
