package app.hopcrumb.ai.provider.local

import app.hopcrumb.ai.core.LocalModelRole
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class Lfm3ManifestTest {
    private val entry get() = ModelManifest.LFM3_1_7B

    @Test
    fun lfm3IsAnAlternativeNotTheCurrentPrimary() {
        assertEquals("lfm3-1.7b-q4_k_m", entry.id)
        assertEquals("LFM3 1.7B (Q4_K_M)", entry.displayName)
        assertEquals("1", entry.version)
        assertEquals(LocalModelRole.PRIMARY, entry.role)
        assertEquals("LFM3-1.7B-Q4_K_M.gguf", entry.fileName)

        // Present for discovery, but CURRENT / QWEN_ALTERNATIVE still choose the older pairs.
        assertTrue(entry in ModelManifest.CURRENT.entries)
        assertEquals("lfm2.5-1.2b-instruct-q4_k_m", ModelManifest.CURRENT.primary.id)
        assertEquals("lfm2.5-350m-q4_k_m", ModelManifest.CURRENT.lowRam.id)
        assertEquals("qwen3-1.7b-q4_k_m", ModelManifest.QWEN_ALTERNATIVE.primary.id)
        assertEquals(entry, ModelManifest.CURRENT.byId(entry.id))
    }

    @Test
    fun lfm3IsUnpinnedUntilTheHfListingIsVerified() {
        assertNull(entry.sha256) // never installs outside debug side-loading
        assertTrue(entry.sizeBytes > 0L)
        assertEquals(1_100_000_000L, entry.sizeBytes)

        val hf = entry.sources.filterIsInstance<ModelSource.HuggingFace>().single()
        assertEquals("LiquidAI/LFM3-1.7B-GGUF", hf.repo)
        assertEquals("TODO", hf.commit)
        assertEquals(entry.fileName, hf.file)
    }

    @Test
    fun lfm3CapsTheNativeContextForMobileUse() {
        assertEquals(262144, entry.nativeContextTokens)
        assertEquals(2048, entry.contextTokens)
        assertEquals(0.1f, entry.sampling.temperature)
        assertEquals(50, entry.sampling.topK)
        assertEquals(1.1f, entry.sampling.repeatPenalty)
        assertEquals(PromptVariant.COMPACT, entry.promptVariant)
        assertEquals(PromptStyle.MESSAGES, entry.promptStyle)
        assertEquals(ChatTemplate.GGUF_EMBEDDED, entry.chatTemplate)
        assertEquals("LFM Open License v1.0", entry.license.name)
    }
}
