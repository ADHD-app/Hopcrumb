package app.hopcrumb.ai.provider.local

import app.cash.turbine.test
import app.hopcrumb.ai.core.ChatMessage
import app.hopcrumb.ai.core.LocalModelRole
import app.hopcrumb.ai.core.LocalTierGate
import app.hopcrumb.ai.core.RetryTurn
import app.hopcrumb.core.domain.model.ModelFailure
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModelManifestTest {

    @Test
    fun currentManifestIsTheLfmPair() {
        val m = ModelManifest.CURRENT
        assertEquals("lfm2.5-1.2b-instruct-q4_k_m", m.primary.id)
        assertEquals("lfm2.5-350m-q4_k_m", m.lowRam.id)
        assertEquals(m.primary, m.entry(LocalModelRole.PRIMARY))
        assertEquals(m.lowRam, m.entry(LocalModelRole.LOW_RAM))
        assertEquals("qwen3-1.7b-q4_k_m", ModelManifest.QWEN_ALTERNATIVE.primary.id)
        assertNull(m.byId("nope"))
    }

    @Test
    fun everyEntryIsPinnedAndConsistent() {
        val hex = Regex("^[0-9a-f]{64}$")
        val commit = Regex("^[0-9a-f]{40}$")
        // LFM3 is deliberately un-pinned (null sha256, TODO commit) until its exact HF listing is
        // checked; it is asserted separately in Lfm3ManifestTest. Every shipped entry is pinned.
        for (e in ModelManifest.CURRENT.entries.filter { it.sha256 != null }) {
            assertTrue(e.sha256!!.matches(hex), e.id)
            assertTrue(e.sizeBytes > 100_000_000L, e.id)
            assertTrue(e.fileName.endsWith(".gguf"), e.id)
            assertEquals(2048, e.contextTokens, e.id)
            assertEquals(ChatTemplate.GGUF_EMBEDDED, e.chatTemplate, e.id)
            assertEquals(PromptVariant.COMPACT, e.promptVariant, e.id) // no KV reuse in Llamatik 2.2.2
            val hf = e.sources.filterIsInstance<ModelSource.HuggingFace>().single()
            assertTrue(hf.commit.matches(commit), e.id)
            assertEquals(e.fileName, hf.file, e.id)
            val expectedRam = if (e.role == LocalModelRole.PRIMARY) LocalTierGate.PRIMARY_TOTAL_RAM else LocalTierGate.MIN_TOTAL_RAM
            assertEquals(expectedRam, e.minTotalRamBytes, e.id)
        }
        // Plan §6.7 sizes (MB)
        assertEquals(731, kotlin.math.round(ModelManifest.LFM2_5_1_2B_INSTRUCT.sizeBytes / 1_000_000.0).toInt())
        assertEquals(229, (ModelManifest.LFM2_5_350M.sizeBytes / 1_000_000).toInt())
        assertEquals("/no_think", ModelManifest.QWEN3_1_7B.userTurnSuffix)
        assertNull(ModelManifest.LFM2_5_1_2B_INSTRUCT.userTurnSuffix)
    }
}

class LocalRequestBuilderTest {

    @Test
    fun compactMessagesKeepFirstExampleOnly() {
        val spec = breakdownSpec()
        val r = LocalRequestBuilder.build(spec, ModelManifest.LFM2_5_1_2B_INSTRUCT)
        assertEquals(
            listOf(
                ChatMessage(ChatMessage.Role.SYSTEM, spec.system),
                ChatMessage(ChatMessage.Role.USER, spec.examples[0].first),
                ChatMessage(ChatMessage.Role.ASSISTANT, spec.examples[0].second),
            ),
            r.prefix,
        )
        assertEquals(listOf(ChatMessage(ChatMessage.Role.USER, spec.request)), r.turn)
        assertEquals(OutputConstraint.JsonSchema(spec.jsonSchema), r.constraint)
        assertEquals(0.1f, r.temperature)
        assertEquals(0, r.seed)
    }

    @Test
    fun fullVariantKeepsAllExamples() {
        val r = LocalRequestBuilder.build(breakdownSpec(), ModelManifest.LFM2_5_1_2B_INSTRUCT.copy(promptVariant = PromptVariant.FULL))
        assertEquals(7, r.prefix.size)
    }

    @Test
    fun retryTurnsAndQwenSuffix() {
        val spec = breakdownSpec(retry = RetryTurn("{\"steps\":[]}", "Return 4 to 7 steps."))
        val r = LocalRequestBuilder.build(spec, ModelManifest.QWEN3_0_6B)
        assertEquals(listOf(ChatMessage.Role.USER, ChatMessage.Role.ASSISTANT, ChatMessage.Role.USER), r.turn.map { it.role })
        assertEquals("Return 4 to 7 steps. /no_think", r.turn.last().text)
        assertEquals(spec.request, r.turn.first().text) // suffix only on the last user turn
        assertEquals(0.2f, r.temperature) // Qwen has no vendor temperature yet: spec 0.4, halved on retry
        assertEquals(1, r.seed)
    }

    @Test
    fun singleBlockStyle() {
        val spec = breakdownSpec()
        val r = LocalRequestBuilder.build(spec, ModelManifest.LFM2_5_350M.copy(promptStyle = PromptStyle.SINGLE_BLOCK))
        assertTrue(r.prefix.isEmpty())
        val text = r.turn.single().text
        assertTrue(text.startsWith("## Instructions\n"))
        assertTrue(text.contains("## Example 1"))
        assertFalse(text.contains("## Example 2"))
        assertTrue(text.endsWith(spec.requestBlock()))
    }

    @Test
    fun promptRendering() {
        val msgs = listOf(ChatMessage(ChatMessage.Role.SYSTEM, "s"), ChatMessage(ChatMessage.Role.USER, "u"))
        assertEquals(
            "<|im_start|>system\ns<|im_end|>\n<|im_start|>user\nu<|im_end|>\n<|im_start|>assistant\n",
            PromptRendering.chatMl(msgs),
        )
        assertEquals("<|im_start|>x", PromptRendering.stripLeadingBos("<|startoftext|><|im_start|>x"))
        assertEquals("<|im_start|>x", PromptRendering.stripLeadingBos("<|im_start|>x"))
    }
}

class DebugModelDeliveryTest {
    private val entry = TestModels.SMALL
    private val dir = TestModels.DIR

    @Test
    fun waitsForAdbPushThenDelivers() = runTest {
        val fs = FakeFileSystem().apply { createDirectories(dir) }
        val d = DebugModelDelivery(listOf(dir), fs, pollIntervalMs = 1_000)
        d.fetch(entry, wifiOnly = true).test {
            assertEquals(DeliveryEvent.Progress(0, entry.sizeBytes), awaitItem())
            fs.write(dir / entry.fileName) { writeUtf8("small") } // push in progress
            assertEquals(DeliveryEvent.Progress(5, entry.sizeBytes), awaitItem())
            fs.write(dir / entry.fileName) { writeUtf8(TestModels.SMALL_CONTENT) }
            assertEquals(DeliveryEvent.Progress(entry.sizeBytes, entry.sizeBytes), awaitItem())
            assertEquals(DeliveryEvent.Delivered((dir / entry.fileName).toString()), awaitItem())
            awaitComplete()
        }
        assertEquals((dir / entry.fileName).toString(), d.locate(entry))
        d.remove(entry)
        assertNull(d.locate(entry))
    }

    @Test
    fun searchesExtraDirsAndTimesOut() = runTest {
        val fs = FakeFileSystem()
        val extra = "/sdcard/models".toPath()
        fs.createDirectories(extra)
        fs.write(extra / entry.fileName) { writeUtf8(TestModels.SMALL_CONTENT) }
        val found = DebugModelDelivery(listOf(dir, extra), fs)
        assertEquals((extra / entry.fileName).toString(), found.locate(entry))

        val none = DebugModelDelivery(listOf(dir), FakeFileSystem(), pollIntervalMs = 1_000, maxWaitMs = 3_000)
        none.fetch(entry, wifiOnly = true).test {
            assertEquals(DeliveryEvent.Progress(0, entry.sizeBytes), awaitItem())
            assertEquals(DeliveryEvent.Failed(ModelFailure.UNKNOWN), awaitItem())
            awaitComplete()
        }
    }
}
