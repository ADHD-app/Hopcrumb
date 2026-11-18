package app.hopcrumb.ai.provider.local

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * Last line of defence for unconstrained local output.
 *
 * Llamatik's JSON-grammar path aborts the process because it accepts every sampled token twice
 * (see docs/spikes/RESULTS.md), so [LlamatikEngine] currently generates with the JSON schema only
 * in the prompt. This guard takes the assembled reply and either returns a **validated** JSON
 * string or a clear failure. It never returns text that failed validation, and it never throws on
 * garbage input.
 *
 * Repairs are a short, deterministic ladder applied at most [maxRepairs] times (code fences →
 * first `{` / last `}` → trailing commas). No model call is repeated here: "retries" are bounded
 * repair steps, so the cost and the result are identical on every device.
 */
object StructuredOutputGuard {
    const val DEFAULT_MAX_REPAIRS = 3

    sealed interface Outcome {
        /** [json] is the (possibly repaired) text that parsed strictly and matched the schema. */
        data class Valid(val json: String, val repairs: Int) : Outcome

        /** [reason] says why no valid output could be produced; [detail] is for logs, not the UI. */
        data class Invalid(val reason: Reason, val repairs: Int, val detail: String) : Outcome
    }

    enum class Reason(val message: String) {
        EMPTY("model returned no text"),
        NO_JSON_OBJECT("no JSON object in model output"),
        MALFORMED_JSON("model output is not valid JSON"),
        TRUNCATED_JSON("model output ended before the JSON object closed"),
        SCHEMA_MISMATCH("parsed JSON does not match the expected step schema"),
    }

    // Default Json settings already reject trailing commas and unquoted keys — that is what makes
    // the repair ladder below necessary and measurable.
    private val strictJson = Json {
        isLenient = false
        ignoreUnknownKeys = false
    }
    private val schemaJson = Json { isLenient = true; ignoreUnknownKeys = true }

    /**
     * Validates [raw] against the (small) JSON-Schema subset used by `JsonSchemas`: `type`,
     * `required`, `properties`, `additionalProperties`, `items`, `minItems`/`maxItems`,
     * `minLength`/`maxLength`, `minimum`/`maximum`.
     */
    fun guard(raw: String, schema: String, maxRepairs: Int = DEFAULT_MAX_REPAIRS): Outcome {
        if (raw.isBlank()) return Outcome.Invalid(Reason.EMPTY, 0, Reason.EMPTY.message)

        val schemaObj = runCatching { schemaJson.parseToJsonElement(schema).jsonObject }
            .getOrElse { return Outcome.Invalid(Reason.SCHEMA_MISMATCH, 0, "unreadable schema: ${it.message}") }

        var parsedMismatch = false
        fun tryCandidate(value: String): String? {
            parsedMismatch = false
            return validate(value, schemaObj) { parsedMismatch = true }
        }

        var candidate = raw.trim()
        tryCandidate(candidate)?.let { return Outcome.Valid(it, 0) }

        var repairs = 0
        if (repairs < maxRepairs) {
            candidate = stripFences(candidate).trim()
            repairs++
            tryCandidate(candidate)?.let { return Outcome.Valid(it, repairs) }
        }
        if (repairs < maxRepairs) {
            candidate = trimToObject(candidate)
            repairs++
            tryCandidate(candidate)?.let { return Outcome.Valid(it, repairs) }
        }
        if (repairs < maxRepairs) {
            candidate = removeTrailingCommas(candidate)
            repairs++
            tryCandidate(candidate)?.let { return Outcome.Valid(it, repairs) }
        }

        val reason = when {
            parsedMismatch -> Reason.SCHEMA_MISMATCH
            looksTruncated(candidate) -> Reason.TRUNCATED_JSON
            firstObjectStart(candidate) == null -> Reason.NO_JSON_OBJECT
            else -> Reason.MALFORMED_JSON
        }
        val detail = when (reason) {
            Reason.SCHEMA_MISMATCH -> reason.message
            Reason.TRUNCATED_JSON, Reason.MALFORMED_JSON ->
                "${reason.message}; candidate=${candidate.take(160)}"
            else -> "${reason.message}; input=${raw.take(160)}"
        }
        return Outcome.Invalid(reason, repairs, detail)
    }

    private fun validate(candidate: String, schema: JsonObject, onParsed: (JsonObject) -> Unit): String? {
        val element = runCatching { strictJson.parseToJsonElement(candidate) }.getOrNull() as? JsonObject
            ?: return null
        onParsed(element)
        return candidate.takeIf { matches(element, schema) }
    }

    private fun matches(value: JsonElement, schema: JsonObject): Boolean {
        schema["type"]?.scalar()?.let { if (!hasType(value, it)) return false }

        when (value) {
            is JsonObject -> {
                val required = schema["required"]?.jsonArray
                    ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
                if (required.any { it !in value }) return false

                val props = schema["properties"]?.jsonObject
                if (props != null) {
                    for ((key, sub) in props) {
                        val child = value[key] ?: continue
                        if (sub is JsonObject && !matches(child, sub)) return false
                    }
                    if (schema["additionalProperties"]?.scalar() == "false" &&
                        value.keys.any { it !in props }
                    ) return false
                }
            }

            is JsonArray -> {
                val items = schema["items"] as? JsonObject
                if (items != null && value.any { !matches(it, items) }) return false
                schema["minItems"]?.integer()?.let { if (value.size < it) return false }
                schema["maxItems"]?.integer()?.let { if (value.size > it) return false }
            }

            is JsonPrimitive -> {
                val content = value.contentOrNull ?: return false
                schema["minLength"]?.integer()?.let { if (content.length < it) return false }
                schema["maxLength"]?.integer()?.let { if (content.length > it) return false }
                val number = content.toDoubleOrNull()
                schema["minimum"]?.number()?.let { if (number == null || number < it) return false }
                schema["maximum"]?.number()?.let { if (number == null || number > it) return false }
            }

            JsonNull -> Unit
        }
        return true
    }

    private fun hasType(value: JsonElement, type: String): Boolean = when (type) {
        "object" -> value is JsonObject
        "array" -> value is JsonArray
        "string" -> value is JsonPrimitive && value.isString
        "integer" -> value is JsonPrimitive && value.contentOrNull?.toIntOrNull() != null
        "number" -> value is JsonPrimitive && value.contentOrNull?.toDoubleOrNull() != null
        "boolean" -> value is JsonPrimitive && value.content in setOf("true", "false")
        "null" -> value === JsonNull
        else -> true // unknown keywords are not a reason to reject otherwise valid output
    }

    private fun JsonElement?.scalar(): String? = (this as? JsonPrimitive)?.contentOrNull
    private fun JsonElement?.integer(): Int? = scalar()?.toIntOrNull()
    private fun JsonElement?.number(): Double? = scalar()?.toDoubleOrNull()

    /** Removes ```/```json fences wherever they occur (leading, trailing or inline). */
    private fun stripFences(text: String): String = text.replace(FENCE, "")

    /** First `{` that really opens an object, then its balanced close; falls back to first→last brace. */
    private fun trimToObject(text: String): String {
        val start = firstObjectStart(text) ?: return text
        val balanced = balancedEnd(text, start)
        val end = if (balanced > start) balanced else text.lastIndexOf('}')
        return if (end > start) text.substring(start, end + 1) else text
    }

    /**
     * Finds the first `{` whose next non-whitespace character is a quote (or end of input), so a
     * prose brace such as "Here {as asked}:" is skipped. A lone `{"` start still counts; it will
     * simply fail validation as [Reason.TRUNCATED_JSON] instead of throwing.
     */
    private fun firstObjectStart(text: String): Int? {
        var from = 0
        while (true) {
            val idx = text.indexOf('{', from)
            if (idx < 0) return null
            var j = idx + 1
            while (j < text.length && text[j].isWhitespace()) j++
            if (j >= text.length || text[j] == '"') return idx
            from = idx + 1
        }
    }

    private fun balancedEnd(text: String, open: Int): Int {
        var depth = 0
        var inString = false
        var escape = false
        for (i in open until text.length) {
            val c = text[i]
            if (inString) {
                when {
                    escape -> escape = false
                    c == '\\' -> escape = true
                    c == '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> if (--depth == 0) return i
            }
        }
        return -1
    }

    /** Drops `,` immediately before `}` or `]`, outside strings. */
    private fun removeTrailingCommas(text: String): String {
        val out = StringBuilder(text.length)
        var inString = false
        var escape = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (inString) {
                out.append(c)
                when {
                    escape -> escape = false
                    c == '\\' -> escape = true
                    c == '"' -> inString = false
                }
                i++
                continue
            }
            if (c == '"') {
                inString = true
                out.append(c)
                i++
                continue
            }
            if (c == ',') {
                var j = i + 1
                while (j < text.length && text[j].isWhitespace()) j++
                if (j < text.length && (text[j] == '}' || text[j] == ']')) {
                    i++ // skip the comma
                    continue
                }
            }
            out.append(c)
            i++
        }
        return out.toString()
    }

    /** True when a `{` or `[` opened outside a string and was never closed. */
    private fun looksTruncated(text: String): Boolean {
        var braces = 0
        var brackets = 0
        var inString = false
        var escape = false
        for (c in text) {
            if (inString) {
                when {
                    escape -> escape = false
                    c == '\\' -> escape = true
                    c == '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                '{' -> braces++
                '}' -> braces--
                '[' -> brackets++
                ']' -> brackets--
            }
            if (braces < 0 || brackets < 0) return false // prose with stray closers, not truncation
        }
        return braces > 0 || brackets > 0 || inString
    }

    private val FENCE = Regex("```[a-zA-Z]*")
}
