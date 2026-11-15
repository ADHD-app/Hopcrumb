package app.hopcrumb.feature.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LicenceCatalogTest {
    @Test
    fun helperModelComesFirst_withAFallbackUntilTheBundledTextLoads() {
        val first = LicenceCatalog.entries.first()
        assertEquals(LicenceCatalog.HELPER_MODEL_ID, first.id)
        assertEquals("LFM Open License v1.0", first.licenceName)
        assertTrue("huggingface.co/LiquidAI/" in first.text)
    }

    @Test
    fun mitEntriesCarryTheirCopyrightAndPermissionNotice() {
        val mit = LicenceCatalog.entries.filter { it.licenceName == "MIT License" }
        assertEquals(setOf("llamatik", "llama-cpp"), mit.map { it.id }.toSet())
        mit.forEach {
            assertTrue(it.text.contains("Copyright (c)"), it.id)
            assertTrue(it.text.contains("The above copyright notice and this permission notice shall be included"), it.id)
        }
    }

    @Test
    fun forDisplayKeepsTheWordsButDropsTheBlankLinePadding() {
        val raw = "LICENSE TEXT\r\n\r\n\r\n\r\n\r\nLFM Open License v1.0 \r\n1. Definitions.\r\n"
        assertEquals("LICENSE TEXT\n\nLFM Open License v1.0 \n1. Definitions.", LicenceCatalog.forDisplay(raw))
    }

    @Test
    fun idsAreUnique() {
        val ids = LicenceCatalog.entries.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }
}
