package app.hopcrumb.ai.provider.local

import app.hopcrumb.ai.core.JsonSchemas
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class StructuredOutputGuardTest {
    private val schema = JsonSchemas.SMALLER_STEPS
    private val valid = """{"steps":[{"text":"Pick up the trash bags","min":5},{"text":"Wipe the kitchen counter","min":10}]}"""

    @Test
    fun validJsonPassesWithoutRepair() {
        val out = StructuredOutputGuard.guard(valid, schema)
        val ok = assertIs<StructuredOutputGuard.Outcome.Valid>(out)
        assertEquals(0, ok.repairs)
        assertEquals(valid, ok.json)
    }

    @Test
    fun fencedJsonIsUnfenced() {
        val out = StructuredOutputGuard.guard("```json\n$valid\n```", schema)
        val ok = assertIs<StructuredOutputGuard.Outcome.Valid>(out)
        assertTrue(ok.repairs >= 1)
        assertEquals(valid, ok.json)
    }

    @Test
    fun trailingCommasAreRemovedOutsideStrings() {
        val messy = """{"steps":[{"text":"Pick up the trash bags","min":5,},{"text":"Wipe the kitchen counter","min":10}],}"""
        val out = StructuredOutputGuard.guard(messy, schema)
        val ok = assertIs<StructuredOutputGuard.Outcome.Valid>(out)
        assertEquals(valid, ok.json)
        assertTrue(ok.repairs >= 1)
        // A comma inside a quoted value is not a trailing comma.
        val withTextComma = """{"steps":[{"text":"Pick up, then bag","min":5},{"text":"Wipe the counter","min":10}]}"""
        assertEquals(withTextComma, assertIs<StructuredOutputGuard.Outcome.Valid>(StructuredOutputGuard.guard(withTextComma, schema)).json)
    }

    @Test
    fun truncatedJsonFailsClearly() {
        val cut = """{"steps":[{"text":"Pick up the trash bags","min":5}"""
        val out = StructuredOutputGuard.guard(cut, schema)
        val bad = assertIs<StructuredOutputGuard.Outcome.Invalid>(out)
        assertEquals(StructuredOutputGuard.Reason.TRUNCATED_JSON, bad.reason)
        assertTrue(bad.detail.isNotBlank())
    }

    @Test
    fun garbageInputFailsClearly() {
        val out = StructuredOutputGuard.guard("sorry, I cannot help with that", schema)
        val bad = assertIs<StructuredOutputGuard.Outcome.Invalid>(out)
        assertEquals(StructuredOutputGuard.Reason.NO_JSON_OBJECT, bad.reason)
    }

    @Test
    fun compoundTokenStartIsAFailureNotACrash() {
        // The first piece of a JSON grammar token in the aborting Llamatik build. It must never be
        // returned as "valid" and must never throw (a C++ throw would kill the process).
        for (raw in listOf("{\"", "{\"st", "{\"steps\":[")) {
            val bad = assertIs<StructuredOutputGuard.Outcome.Invalid>(StructuredOutputGuard.guard(raw, schema))
            assertEquals(StructuredOutputGuard.Reason.TRUNCATED_JSON, bad.reason, raw)
        }
    }

    @Test
    fun emptyInputFailsClearly() {
        val bad = assertIs<StructuredOutputGuard.Outcome.Invalid>(StructuredOutputGuard.guard("   ", schema))
        assertEquals(StructuredOutputGuard.Reason.EMPTY, bad.reason)
        assertEquals(0, bad.repairs)
    }

    @Test
    fun schemaMismatchIsNotReturnedAsValid() {
        val shortSteps = """{"steps":[{"text":"ab","min":5},{"text":"cd","min":10}]}"""
        val bad = assertIs<StructuredOutputGuard.Outcome.Invalid>(StructuredOutputGuard.guard(shortSteps, schema))
        assertEquals(StructuredOutputGuard.Reason.SCHEMA_MISMATCH, bad.reason)
    }

    @Test
    fun proseBracesAreSkippedAndRepairsAreBounded() {
        val prose = "Here {as asked} is the plan: $valid Hope that helps."
        assertEquals(valid, assertIs<StructuredOutputGuard.Outcome.Valid>(StructuredOutputGuard.guard(prose, schema)).json)
        // With no repairs allowed, only the untouched input is tried.
        val noRepairs = StructuredOutputGuard.guard("```json\n$valid\n```", schema, maxRepairs = 0)
        assertEquals(0, assertIs<StructuredOutputGuard.Outcome.Invalid>(noRepairs).repairs)
    }
}
