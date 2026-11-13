package app.hopcrumb.ai.provider.mlkit

import app.hopcrumb.ai.core.OutputKind
import app.hopcrumb.ai.core.PlatformStatusMapping
import app.hopcrumb.ai.core.PromptSpec
import app.hopcrumb.ai.core.RetryTurn
import app.hopcrumb.core.domain.model.AiAction
import app.hopcrumb.core.domain.model.AiFailure
import app.hopcrumb.core.domain.model.PlatformAiStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal fun testSpec(retry: RetryTurn? = null) = PromptSpec(
    action = AiAction.BREAKDOWN,
    outputKind = OutputKind.STEPS,
    system = "Break the task into tiny steps. Reply with JSON only.",
    examples = listOf(
        "<task>wash the car</task>" to """{"steps":[{"text":"Fill a bucket","min":2}]}""",
        "<task>call mum</task>" to """{"steps":[{"text":"Find her number","min":1}]}""",
    ),
    request = "<task>do my taxes</task>\nNotes: none\nSteps: 4 to 7",
    retry = retry,
    jsonSchema = "{}",
    temperature = 0.4f,
    maxOutputTokens = 400,
    localeTag = "en-US",
)

class NanoErrorMappingTest {

    /** Plan §6.4.1 table, by numeric code. */
    @Test
    fun errorCodeTable() {
        val busy = NanoErrorMapping.Mapped(AiFailure.BUSY_OR_QUOTA, isQuota = false)
        val quota = NanoErrorMapping.Mapped(AiFailure.BUSY_OR_QUOTA, isQuota = true)
        val table = mapOf(
            9 to busy,
            27 to quota,
            30 to NanoErrorMapping.Mapped(AiFailure.NOT_FOREGROUND),
            4 to NanoErrorMapping.Mapped(AiFailure.BLOCKED),
            11 to NanoErrorMapping.Mapped(AiFailure.BLOCKED),
            15 to NanoErrorMapping.Mapped(AiFailure.BLOCKED),
            8 to NanoErrorMapping.Mapped(AiFailure.UNAVAILABLE),
            16 to NanoErrorMapping.Mapped(AiFailure.UNAVAILABLE),
            501 to NanoErrorMapping.Mapped(AiFailure.UNAVAILABLE),
            604 to NanoErrorMapping.Mapped(AiFailure.UNAVAILABLE),
            -101 to NanoErrorMapping.Mapped(AiFailure.UNAVAILABLE),
            601 to NanoErrorMapping.Mapped(AiFailure.UNAVAILABLE),
            606 to NanoErrorMapping.Mapped(AiFailure.UNAVAILABLE),
            7 to NanoErrorMapping.Mapped(AiFailure.CANCELLED),
            12 to NanoErrorMapping.Mapped(AiFailure.UNKNOWN),
            -100 to NanoErrorMapping.Mapped(AiFailure.UNKNOWN),
            -103 to NanoErrorMapping.Mapped(AiFailure.UNKNOWN),
            0 to NanoErrorMapping.Mapped(AiFailure.UNKNOWN),
            12345 to NanoErrorMapping.Mapped(AiFailure.UNKNOWN),
        )
        for ((code, expected) in table) assertEquals(expected, NanoErrorMapping.map(code), "code $code")
    }

    @Test
    fun toExceptionKeepsQuotaFlagAndCause() {
        val err = NanoError(27, "quota")
        val e = NanoErrorMapping.toException(err)
        assertEquals(AiFailure.BUSY_OR_QUOTA, e.failure)
        assertTrue(e.isQuota)
        assertEquals(err, e.cause)
        assertFalse(NanoErrorMapping.toException(NanoError(9, "busy")).isQuota)
    }

    /** Plan §6.3.1 through the shared table. */
    @Test
    fun featureStatusMapsToPlatformStatus() {
        fun map(i: Int) = PlatformStatusMapping.fromAndroid(NanoStatusMapping.featureStatusName(i))
        assertEquals(PlatformAiStatus.UNSUPPORTED, map(0))
        assertEquals(PlatformAiStatus.NEEDS_SETUP, map(1))
        assertEquals(PlatformAiStatus.SETTING_UP, map(2))
        assertEquals(PlatformAiStatus.AVAILABLE, map(3))
        assertEquals(PlatformAiStatus.UNKNOWN, map(42))
        assertNull(NanoStatusMapping.featureStatusName(-1))
    }
}

class NanoPromptAssemblyTest {

    @Test
    fun withPrefixCachingThePrefixIsCachedAndTextIsRequestOnly() {
        val spec = testSpec()
        val r = NanoPromptAssembly.build(spec, usePrefixCache = true)
        assertEquals(spec.prefixBlock(), r.promptPrefix)
        assertEquals(spec.requestBlock(), r.text)
        assertTrue(r.text.startsWith("## Now do this one\n"))
        assertFalse(r.text.contains("## Instructions"))
        assertEquals(0.4f, r.temperature)
        assertEquals(400, r.maxOutputTokens)
        assertEquals(1, r.candidateCount)
    }

    @Test
    fun withoutPrefixCachingTheWholePromptIsOneBlock() {
        val spec = testSpec()
        val r = NanoPromptAssembly.build(spec, usePrefixCache = false)
        assertNull(r.promptPrefix)
        assertEquals(spec.prefixBlock() + "\n" + spec.requestBlock(), r.text)
        assertTrue(r.text.startsWith("## Instructions\n"))
        assertTrue(r.text.contains("## Example 2\nInput:\n<task>call mum</task>"))
    }

    /** The cached prefix must be byte-identical across requests of one action, or AICore cannot reuse it. */
    @Test
    fun prefixIsIdenticalAcrossRequestsAndRetries() {
        val a = NanoPromptAssembly.build(testSpec(), usePrefixCache = true)
        val b = NanoPromptAssembly.build(
            testSpec(retry = RetryTurn("""{"steps":[]}""", "Return 4 to 7 steps.")).copy(temperature = 0.2f),
            usePrefixCache = true,
        )
        assertEquals(a.promptPrefix, b.promptPrefix)
        assertTrue(b.text.contains("## Your previous reply\n{\"steps\":[]}"))
        assertTrue(b.text.endsWith("## Correction\nReturn 4 to 7 steps."))
        assertEquals(0.2f, b.temperature)
    }

    @Test
    fun downloadPercent() {
        assertEquals(0, NanoPromptAssembly.percent(10, 0))
        assertEquals(50, NanoPromptAssembly.percent(50, 100))
        assertEquals(99, NanoPromptAssembly.percent(100, 100))
        assertEquals(99, NanoPromptAssembly.percent(150, 100))
        assertEquals(0, NanoPromptAssembly.percent(-5, 100))
    }
}
