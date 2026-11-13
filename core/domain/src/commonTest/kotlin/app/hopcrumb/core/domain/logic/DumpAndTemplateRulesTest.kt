package app.hopcrumb.core.domain.logic

import app.hopcrumb.core.testing.Fixtures
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DumpAndTemplateRulesTest {
    @Test
    fun fastPath_acceptsOneShortLine() {
        assertTrue(DumpRules.isFastPath("call mom about the party"))
        assertTrue(DumpRules.isFastPath("buy milk, eggs"))
        assertTrue(DumpRules.isFastPath("call mom and do laundry"))
    }

    @Test
    fun fastPath_rejectsSplittableDumps() {
        assertFalse(DumpRules.isFastPath("x".repeat(121)))
        assertFalse(DumpRules.isFastPath("call mom\nlaundry"))
        assertFalse(DumpRules.isFastPath("call mom; laundry"))
        assertFalse(DumpRules.isFastPath("laundry, dishes, call mom"))
        assertFalse(DumpRules.isFastPath("- laundry"))
        assertFalse(DumpRules.isFastPath("1. laundry 2. dishes"))
        assertFalse(DumpRules.isFastPath("   "))
    }

    private val templates = Fixtures.builtInTemplates()

    @Test
    fun templateMatch_mostHitsWins() {
        assertEquals("tidy_room", TemplateMatching.best("clean my messy bedroom", templates)?.id?.value)
        assertEquals("laundry", TemplateMatching.best("Wash clothes", templates)?.id?.value)
    }

    @Test
    fun templateMatch_tieGoesToEarlierTemplate() {
        // "pay" (bill) and "call" (phone_call): one hit each; phone_call comes first in the table.
        assertEquals("phone_call", TemplateMatching.best("call to pay", templates)?.id?.value)
    }

    @Test
    fun templateMatch_noHitIsGeneric_andWordBoundariesApply() {
        assertEquals("generic", TemplateMatching.best("fix the bike", templates)?.id?.value)
        assertEquals("generic", TemplateMatching.best("recall the details", templates)?.id?.value)
        assertEquals("email_one", TemplateMatching.best("write to the landlord", templates)?.id?.value)
    }
}
