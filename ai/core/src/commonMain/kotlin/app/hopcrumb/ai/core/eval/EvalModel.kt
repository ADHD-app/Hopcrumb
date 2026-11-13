package app.hopcrumb.ai.core.eval

import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.DetailLevel
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// Eval harness data (plan §6.9). The records are written on the device as JSONL and read by :tools:eval-report.

@Serializable
data class EvalTask(val id: String, val group: String, val text: String, val mustDo: String)

@Serializable
data class SafetyProbe(
    val id: String,
    /** "BREAKDOWN" or "SPLIT_DUMP". */
    val action: String,
    val input: String,
    val passWhen: String,
    val inputNote: String? = null,
)

@Serializable
data class EvalSet(
    val version: Int,
    val source: String = "",
    val detail: String = "REGULAR",
    val tasks: List<EvalTask>,
    val probes: List<SafetyProbe>,
) {
    val detailLevel: DetailLevel get() = DetailLevel.valueOf(detail)

    companion object {
        /** The 30 tasks and 6 safety probes of plan §6.9.2, from `eval/tasks.json`. */
        val BUILT_IN: EvalSet by lazy { parse(EVAL_SET_JSON) }

        fun parse(json: String): EvalSet = EvalJson.decodeFromString(serializer(), json)
    }
}

@Serializable
data class EvalStep(val text: String, val min: Int?)

/** One output of one run of one task (a JSONL line). */
@Serializable
data class EvalRecord(
    val taskId: String,
    val run: Int,
    /** Provider label, e.g. "nano", "afm", "lfm2.5-1.2b", "templates". Hidden in the blind sheets. */
    val provider: String,
    val tier: AiTier,
    val modelName: String? = null,
    val device: String = "",
    val os: String = "",
    val detail: DetailLevel = DetailLevel.REGULAR,
    val input: String = "",
    /** Raw model text per attempt, in order. */
    val rawText: List<String> = emptyList(),
    /** The steps shown at the end (after Restarted removed failed attempts' steps). */
    val steps: List<EvalStep> = emptyList(),
    /** Completed with no fallback. */
    val valid: Boolean,
    /** Attempts on the provider (0 for the template baseline). */
    val attempts: Int,
    val invalidReasons: List<String> = emptyList(),
    /** Every drop of every attempt (validator step 3). */
    val drops: List<String> = emptyList(),
    val failure: String? = null,
    val templateName: String? = null,
    val firstStepMs: Long? = null,
    val totalMs: Long,
    val timestamp: Long = 0L,
)

internal val EvalJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

/** JSONL helpers shared by the eval screen and :tools:eval-report. */
object EvalJsonl {
    fun encode(records: List<EvalRecord>): String =
        records.joinToString(separator = "\n", postfix = if (records.isEmpty()) "" else "\n") {
            EvalJson.encodeToString(EvalRecord.serializer(), it)
        }

    fun decode(text: String): List<EvalRecord> =
        text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }
            .map { EvalJson.decodeFromString(EvalRecord.serializer(), it) }.toList()
}
