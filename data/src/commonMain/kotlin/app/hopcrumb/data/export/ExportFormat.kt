package app.hopcrumb.data.export

import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.usecase.ExportSnapshot
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Instant

/** Pure formatting of the two export files (plan §5.5, AC-F11-4) from the domain [ExportSnapshot]. */
object ExportFormat {
    const val APP_NAME = "Hopcrumb"

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = true
    }

    /** `schemaVersion` is the export's own version (currently 1), independent of the Room version (plan §5.4). */
    fun json(snapshot: ExportSnapshot, appVersion: String): String {
        val doc = ExportDocument(
            schemaVersion = snapshot.schemaVersion,
            exportedAt = iso(snapshot.exportedAt),
            app = ExportApp(name = APP_NAME, version = appVersion),
            brainDumps = snapshot.brainDumps.map {
                ExportBrainDump(id = it.id.value, rawText = it.rawText, inputMethod = it.inputMethod.name, createdAt = iso(it.createdAt))
            },
            tasks = snapshot.tasks.map { (task, steps) ->
                ExportTask(
                    id = task.id.value,
                    title = task.title,
                    notes = task.notes,
                    status = task.status.name,
                    brainDumpId = task.brainDumpId?.value,
                    createdAt = iso(task.createdAt),
                    completedAt = task.completedAt?.let(::iso),
                    routineId = task.routineId?.value,
                    occurrenceDay = task.occurrenceDay,
                    steps = steps.map {
                        ExportStep(
                            position = it.position, text = it.text, estimateMin = it.estimateMin,
                            status = it.status.name, source = it.source.name,
                        )
                    },
                )
            },
            userTemplates = snapshot.userTemplates.map { t ->
                ExportTemplate(name = t.name, steps = t.steps.map { ExportTemplateStep(it.text, it.estimateMin) })
            },
            stats = ExportStats(tasksCompleted = snapshot.stats.tasksCompleted, stepsCompleted = snapshot.stats.stepsCompleted),
            routines = snapshot.routines.map { r ->
                ExportRoutine(
                    id = r.id.value, title = r.title, notes = r.notes,
                    steps = r.steps.map { ExportRoutineStep(it.text, it.estimateMin, it.source.name) },
                    days = r.rule.days, everyWeeks = r.rule.everyWeeks, startDay = r.rule.startDay,
                    reminderMinute = r.reminderMinute, autoAdvance = r.autoAdvance,
                    createdAt = iso(r.createdAt), stopped = r.archivedAt != null,
                )
            },
        )
        return json.encodeToString(ExportDocument.serializer(), doc)
    }

    /**
     * One `##` heading per task with a checkbox list of its steps, then a "Brain dumps" section with each dump's
     * local date and time and its raw text as a block quote (so text that looks like Markdown cannot break the file).
     */
    fun markdown(snapshot: ExportSnapshot, timeZone: TimeZone): String = buildString {
        appendLine("# $APP_NAME export")
        appendLine()
        appendLine("Exported ${localDateTime(snapshot.exportedAt, timeZone)}")
        snapshot.tasks.forEach { (task, steps) ->
            appendLine()
            appendLine("## ${oneLine(task.title)}")
            task.notes?.takeIf { it.isNotBlank() }?.let {
                appendLine()
                appendLine(it.trim())
            }
            if (steps.isNotEmpty()) {
                appendLine()
                steps.forEach { step ->
                    val box = if (step.status == StepStatus.DONE) "[x]" else "[ ]"
                    val minutes = step.estimateMin?.let { " ($it min)" }.orEmpty()
                    val skipped = if (step.status == StepStatus.SKIPPED) " (skipped)" else ""
                    appendLine("- $box ${oneLine(step.text)}$minutes$skipped")
                }
            }
        }
        val active = snapshot.routines.filter { it.archivedAt == null }
        if (active.isNotEmpty()) {
            appendLine()
            appendLine("## Routines")
            appendLine()
            active.forEach { r ->
                val days = DAY_NAMES.filterIndexed { i, _ -> r.rule.days and (1 shl i) != 0 }.joinToString(" ")
                val weeks = if (r.rule.everyWeeks > 1) ", every ${r.rule.everyWeeks} weeks" else ""
                appendLine("- ${oneLine(r.title)} ($days$weeks)")
            }
        }
        appendLine()
        appendLine("## Brain dumps")
        snapshot.brainDumps.forEach { dump ->
            appendLine()
            appendLine("### ${localDateTime(dump.createdAt, timeZone)}")
            appendLine()
            dump.rawText.trimEnd().lines().forEach { line -> appendLine(if (line.isEmpty()) ">" else "> $line") }
        }
    }

    /** ISO-8601 UTC, e.g. `2026-11-13T10:00:00Z`. */
    fun iso(ms: EpochMs): String = Instant.fromEpochMilliseconds(ms).toString()

    private fun localDateTime(ms: EpochMs, timeZone: TimeZone): String {
        val t = Instant.fromEpochMilliseconds(ms).toLocalDateTime(timeZone)
        return "${t.date} ${t.hour.pad()}:${t.minute.pad()}"
    }

    internal fun localDate(ms: EpochMs, timeZone: TimeZone): String =
        Instant.fromEpochMilliseconds(ms).toLocalDateTime(timeZone).date.toString()

    private fun Int.pad() = toString().padStart(2, '0')

    private val DAY_NAMES = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    private fun oneLine(text: String) = text.replace('\n', ' ').trim()
}

@Serializable
internal data class ExportDocument(
    val schemaVersion: Int,
    val exportedAt: String,
    val app: ExportApp,
    val brainDumps: List<ExportBrainDump>,
    val tasks: List<ExportTask>,
    val userTemplates: List<ExportTemplate>,
    val stats: ExportStats,
    /** v2. Absent in v1 files. */
    val routines: List<ExportRoutine> = emptyList(),
)

@Serializable
internal data class ExportApp(val name: String, val version: String)

@Serializable
internal data class ExportBrainDump(val id: String, val rawText: String, val inputMethod: String, val createdAt: String)

@Serializable
internal data class ExportTask(
    val id: String,
    val title: String,
    val notes: String?,
    val status: String,
    val brainDumpId: String?,
    val createdAt: String,
    val completedAt: String?,
    /** v2: the routine this task is an occurrence of, and its local date (days since 1970-01-01). */
    val routineId: String? = null,
    val occurrenceDay: Long? = null,
    val steps: List<ExportStep>,
)

@Serializable
internal data class ExportStep(val position: Int, val text: String, val estimateMin: Int?, val status: String, val source: String)

@Serializable
internal data class ExportTemplate(val name: String, val steps: List<ExportTemplateStep>)

@Serializable
internal data class ExportTemplateStep(val text: String, val estimateMin: Int?)

@Serializable
internal data class ExportStats(val tasksCompleted: Int, val stepsCompleted: Int)

/** v2 (docs/plans/ROUTINES.md R9). */
@Serializable
internal data class ExportRoutine(
    val id: String,
    val title: String,
    val notes: String?,
    val steps: List<ExportRoutineStep>,
    val days: Int,
    val everyWeeks: Int,
    val startDay: Long,
    val reminderMinute: Int?,
    val autoAdvance: Boolean,
    val createdAt: String,
    val stopped: Boolean,
)

@Serializable
internal data class ExportRoutineStep(val text: String, val estimateMin: Int?, val source: String)
