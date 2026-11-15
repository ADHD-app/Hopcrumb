package app.hopcrumb.data.export

import androidx.room3.withWriteTransaction
import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.logic.TaskRules
import app.hopcrumb.core.domain.model.BrainDump
import app.hopcrumb.core.domain.model.BrainDumpId
import app.hopcrumb.core.domain.model.BrainDumpStatus
import app.hopcrumb.core.domain.model.DetailLevel
import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.model.InputMethod
import app.hopcrumb.core.domain.model.Step
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.Task
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.model.Template
import app.hopcrumb.core.domain.model.TemplateId
import app.hopcrumb.core.domain.model.TemplateOrigin
import app.hopcrumb.core.domain.model.TemplateStep
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.IdGenerator
import app.hopcrumb.core.domain.port.ImportReader
import app.hopcrumb.core.domain.port.ImportResult
import app.hopcrumb.core.domain.port.StatCounter
import app.hopcrumb.core.domain.usecase.ExportSnapshot
import app.hopcrumb.core.domain.usecase.SaveAsTemplate
import app.hopcrumb.data.db.AppDatabase
import app.hopcrumb.data.db.toEntity
import app.hopcrumb.data.db.toUserEntity
import app.hopcrumb.data.repository.StatsWriter
import kotlinx.coroutines.CoroutineDispatcher
import app.hopcrumb.core.domain.model.RecurrenceRule
import app.hopcrumb.core.domain.model.Routine
import app.hopcrumb.core.domain.model.RoutineId
import app.hopcrumb.core.domain.model.RoutineStep
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlin.time.Instant

/**
 * Reads a Hopcrumb JSON export (plan §5.5) back in, in one write transaction ([ImportReader] has the rules: add only,
 * skip what is already here, refuse newer versions).
 *
 * The export does not carry every column, so imported rows get: dumps `PROCESSED` (drafts included), tasks with the
 * regular detail level and no template link, new step ids, and step completion times from the task. A task's
 * `brainDumpId` is kept only when that dump is on the phone after the import. Text is cleaned with the same rules as
 * typed text (title 120, notes 500, step 140 characters, estimates 1..180), so a hand-edited file cannot break a screen.
 *
 * "Your numbers": every imported task and done step counts as created / completed. On a phone that had no tasks and
 * no dumps before (a new phone), the completed counters are also raised to the export's own counters, which include
 * tasks deleted before the export.
 */
class DataImporter internal constructor(
    private val db: AppDatabase,
    private val stats: StatsWriter,
    private val ids: IdGenerator,
    private val clock: Clock,
    private val io: CoroutineDispatcher,
) : ImportReader {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun import(json: String): ImportResult = withContext(io) {
        val root = runCatching { this@DataImporter.json.parseToJsonElement(json) as? JsonObject }.getOrNull()
            ?: return@withContext ImportResult.NotAnExport
        val version = (root["schemaVersion"] as? JsonPrimitive)?.intOrNull ?: return@withContext ImportResult.NotAnExport
        if (version < 1) return@withContext ImportResult.NotAnExport
        if (version > ExportSnapshot.SCHEMA_VERSION) return@withContext ImportResult.NewerVersion
        val doc = runCatching { this@DataImporter.json.decodeFromJsonElement(ExportDocument.serializer(), root) }.getOrNull()
            ?.takeIf { it.app.name == ExportFormat.APP_NAME }
            ?: return@withContext ImportResult.NotAnExport
        db.withWriteTransaction { write(doc) }
    }

    private suspend fun write(doc: ExportDocument): ImportResult.Imported {
        val now = clock.nowMs()
        val dumpDao = db.brainDumpDao()
        val taskDao = db.taskDao()
        val stepDao = db.stepDao()
        val templateDao = db.userTemplateDao()

        val dumpIds = dumpDao.getAll().mapTo(mutableSetOf()) { it.id }
        val newPhone = dumpIds.isEmpty() && taskDao.count() == 0

        var dumpsAdded = 0
        for (d in doc.brainDumps) {
            if (d.rawText.isBlank()) continue
            val id = d.id.ifBlank { ids.newId() }
            if (!dumpIds.add(id)) continue
            val at = epochMs(d.createdAt, now)
            val dump = BrainDump(
                id = BrainDumpId(id), rawText = d.rawText, inputMethod = enumOr(d.inputMethod, InputMethod.TYPED),
                status = BrainDumpStatus.PROCESSED, splitMethod = null, createdAt = at, processedAt = at,
            )
            dumpDao.upsert(dump.toEntity())
            dumpsAdded++
        }

        // v2: routines first, so occurrences can keep their link. Added by id; never replaces one already here.
        val routineDao = db.routineDao()
        val routineIds = routineDao.getAll().mapTo(mutableSetOf()) { it.id }
        for (r in doc.routines) {
            val title = TaskRules.cleanTitle(r.title)
            if (title.isEmpty() || r.id.isBlank() || r.id in routineIds) continue
            val rule = runCatching { RecurrenceRule(r.days, r.everyWeeks, r.startDay) }.getOrNull() ?: continue
            val steps = r.steps.mapNotNull { s ->
                StepRules.cleanText(s.text)?.let { RoutineStep(it, StepRules.clampEstimate(s.estimateMin), enumOr(s.source, StepSource.MANUAL)) }
            }.take(TaskRules.MAX_STEPS)
            val at = epochMs(r.createdAt, now)
            val routine = Routine(
                id = RoutineId(r.id), title = title, notes = r.notes?.trim()?.take(TaskRules.MAX_NOTES_CHARS)?.ifEmpty { null },
                steps = steps, rule = rule, reminderMinute = r.reminderMinute?.takeIf { it in 0 until 24 * 60 },
                autoAdvance = r.autoAdvance, createdAt = at, updatedAt = at, archivedAt = if (r.stopped) now else null,
            )
            routineDao.upsert(routine.toEntity())
            routineIds += r.id
        }

        val taskIds = taskDao.getAll().mapTo(mutableSetOf()) { it.id }
        var tasksAdded = 0
        var tasksDone = 0
        var stepsDone = 0
        for (t in doc.tasks) {
            val title = TaskRules.cleanTitle(t.title)
            if (title.isEmpty()) continue
            val id = t.id.ifBlank { ids.newId() }
            if (!taskIds.add(id)) continue
            val status = enumOr(t.status, TaskStatus.INBOX)
            val createdAt = epochMs(t.createdAt, now)
            val completedAt = t.completedAt?.let { epochMs(it, now) } ?: if (status == TaskStatus.DONE) createdAt else null
            val touched = completedAt ?: createdAt
            val task = Task(
                id = TaskId(id),
                title = title,
                notes = t.notes?.trim()?.take(TaskRules.MAX_NOTES_CHARS)?.ifEmpty { null },
                status = status,
                brainDumpId = t.brainDumpId?.takeIf { it in dumpIds }?.let(::BrainDumpId),
                detailLevel = DetailLevel.REGULAR,
                templateId = null,
                createdAt = createdAt,
                updatedAt = touched,
                lastTouchedAt = touched,
                completedAt = completedAt,
                archivedAt = if (status == TaskStatus.ARCHIVED) touched else null,
            ).let { base ->
                // Keep the occurrence link only when its routine is here and that day has no occurrence yet.
                val routineId = t.routineId?.takeIf { it in routineIds }
                val day = t.occurrenceDay
                if (routineId != null && day != null && taskDao.findOccurrence(routineId, day) == null) {
                    base.copy(routineId = RoutineId(routineId), occurrenceDay = day)
                } else {
                    base
                }
            }
            taskDao.upsert(task.toEntity())
            val steps = t.steps.sortedBy { it.position }
                .mapNotNull { s -> StepRules.cleanText(s.text)?.let { text -> s to text } }
                .take(TaskRules.MAX_STEPS)
                .mapIndexed { position, (s, text) ->
                    val stepStatus = enumOr(s.status, StepStatus.TODO)
                    Step(
                        id = StepId(ids.newId()), taskId = task.id, position = position, text = text,
                        estimateMin = StepRules.clampEstimate(s.estimateMin), status = stepStatus,
                        source = enumOr(s.source, StepSource.MANUAL), editedByUser = false, parentStepId = null,
                        createdAt = createdAt, completedAt = if (stepStatus == StepStatus.DONE) touched else null,
                    )
                }
            steps.forEach { stepDao.upsert(it.toEntity()) }
            tasksAdded++
            if (status == TaskStatus.DONE) tasksDone++
            stepsDone += steps.count { it.status == StepStatus.DONE }
        }

        val templateNames = templateDao.getAll().mapTo(mutableSetOf()) { it.name.lowercase() }
        var templatesAdded = 0
        for (t in doc.userTemplates) {
            val name = TaskRules.cleanTitle(t.name)
            val steps = t.steps.mapNotNull { s -> StepRules.cleanText(s.text)?.let { TemplateStep(it, StepRules.clampEstimate(s.estimateMin)) } }
                .take(TaskRules.MAX_STEPS)
            if (name.isEmpty() || steps.isEmpty() || !templateNames.add(name.lowercase())) continue
            val template = Template(
                id = TemplateId(ids.newId()), name = name, keywords = SaveAsTemplate.keywordsOf(name), steps = steps,
                origin = TemplateOrigin.USER, packId = null, createdAt = now, useCount = 0,
            )
            templateDao.upsert(template.toUserEntity())
            templatesAdded++
        }

        stats.add(StatCounter.TASKS_CREATED, tasksAdded)
        stats.add(StatCounter.TASKS_COMPLETED, tasksDone)
        stats.add(StatCounter.STEPS_COMPLETED, stepsDone)
        if (newPhone && tasksAdded > 0) {
            val current = db.localStatsDao().get()
            stats.add(StatCounter.TASKS_COMPLETED, (doc.stats.tasksCompleted - (current?.tasksCompleted ?: 0)).coerceAtLeast(0))
            stats.add(StatCounter.STEPS_COMPLETED, (doc.stats.stepsCompleted - (current?.stepsCompleted ?: 0)).coerceAtLeast(0))
        }
        return ImportResult.Imported(tasks = tasksAdded, brainDumps = dumpsAdded, templates = templatesAdded)
    }

    private fun epochMs(iso: String, fallback: EpochMs): EpochMs =
        runCatching { Instant.parse(iso).toEpochMilliseconds() }.getOrDefault(fallback)

    private inline fun <reified E : Enum<E>> enumOr(name: String, fallback: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: fallback
}
