package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.model.BrainDump
import app.hopcrumb.core.domain.model.BrainDumpStatus
import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.model.LocalStats
import app.hopcrumb.core.domain.model.Step
import app.hopcrumb.core.domain.model.Task
import app.hopcrumb.core.domain.model.Template
import app.hopcrumb.core.domain.model.TemplateOrigin
import app.hopcrumb.core.domain.port.BrainDumpRepository
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.ExportWriter
import app.hopcrumb.core.domain.port.StatsRepository
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TemplateRepository
import kotlinx.coroutines.flow.first

/** A task with its steps ordered by position. */
data class ExportedTask(val task: Task, val steps: List<Step>)

/**
 * Everything the export contains (AC-F11-4, plan §5.5): every dump that is not a discarded draft, every task (any
 * status) with its steps, the user's own templates and the local counters. The JSON (`schemaVersion`) and Markdown
 * serialisation live in `:data`. The safety match is never part of any record (AC-F13-6).
 */
data class ExportSnapshot(
    val schemaVersion: Int,
    val exportedAt: EpochMs,
    val brainDumps: List<BrainDump>,
    val tasks: List<ExportedTask>,
    val userTemplates: List<Template>,
    val stats: LocalStats,
    /** v2: routines, stopped ones included (docs/plans/ROUTINES.md R9). */
    val routines: List<app.hopcrumb.core.domain.model.Routine> = emptyList(),
) {
    companion object {
        /** 2 adds routines and the occurrence fields of tasks (docs/plans/ROUTINES.md R9); v1 files still import. */
        const val SCHEMA_VERSION: Int = 2
    }
}

/** The two export files of Settings → Your data (AC-F11-4). */
enum class ExportFileFormat { JSON, MARKDOWN }

/**
 * "Export everything" / "Export as text". Free forever (AC-F11-8). [invoke] builds the snapshot; [writeFile] hands it
 * to [ExportWriter] (`:data` DataExporter) and returns the written file's path for the share sheet / file picker.
 */
class ExportData(
    private val tasks: TaskRepository,
    private val dumps: BrainDumpRepository,
    private val templates: TemplateRepository,
    private val stats: StatsRepository,
    private val writer: ExportWriter,
    private val clock: Clock,
    private val routines: app.hopcrumb.core.domain.port.RoutineRepository,
) {
    suspend fun writeFile(format: ExportFileFormat): String {
        val snapshot = invoke()
        return when (format) {
            ExportFileFormat.JSON -> writer.writeJson(snapshot)
            ExportFileFormat.MARKDOWN -> writer.writeMarkdown(snapshot)
        }
    }

    suspend operator fun invoke(): ExportSnapshot {
        val allTasks = tasks.observeTasks().first().sortedBy { it.createdAt }
        return ExportSnapshot(
            schemaVersion = ExportSnapshot.SCHEMA_VERSION,
            exportedAt = clock.nowMs(),
            brainDumps = dumps.observeAll().first()
                .filter { it.status != BrainDumpStatus.DISCARDED }
                .sortedBy { it.createdAt },
            tasks = allTasks.map { ExportedTask(it, StepRules.sorted(tasks.getSteps(it.id))) },
            userTemplates = templates.observeAll().first().filter { it.origin == TemplateOrigin.USER },
            stats = stats.observe().first(),
            routines = routines.getAll(),
        )
    }
}
