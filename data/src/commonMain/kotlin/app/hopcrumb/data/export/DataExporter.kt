package app.hopcrumb.data.export

import androidx.room3.withReadTransaction
import app.hopcrumb.core.domain.model.BrainDumpStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.AppPaths
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.ExportWriter
import app.hopcrumb.core.domain.usecase.ExportSnapshot
import app.hopcrumb.core.domain.usecase.ExportedTask
import app.hopcrumb.data.db.AppDatabase
import app.hopcrumb.data.db.LocalStatsEntity
import app.hopcrumb.data.db.toDomain
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import app.hopcrumb.data.systemFileSystem
import okio.FileSystem
import okio.Path.Companion.toPath

/**
 * Writes the JSON and Markdown exports (plan §5.5) into `appPaths.exportCacheDir` and returns the file path, which
 * the caller hands to the system file picker (no storage permission). An export replaces the same day's file.
 * The snapshot normally comes from the domain `ExportData` use case; [exportJson] / [exportMarkdown] read their own.
 */
class DataExporter internal constructor(
    private val db: AppDatabase,
    private val appPaths: AppPaths,
    private val appVersion: String,
    private val clock: Clock,
    private val io: CoroutineDispatcher,
    private val fileSystem: FileSystem = systemFileSystem,
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) : ExportWriter {
    /** "Export everything (JSON)". Returns the absolute path of the written `.json` file. */
    override suspend fun writeJson(snapshot: ExportSnapshot): String =
        write("json", ExportFormat.json(snapshot, appVersion), snapshot.exportedAt)

    /** "Export as text (Markdown)". Returns the absolute path of the written `.md` file. */
    override suspend fun writeMarkdown(snapshot: ExportSnapshot): String =
        write("md", ExportFormat.markdown(snapshot, timeZone()), snapshot.exportedAt)

    suspend fun exportJson(): String = writeJson(snapshot())

    suspend fun exportMarkdown(): String = writeMarkdown(snapshot())

    /**
     * Same content as the domain `ExportData` use case (every dump except discarded ones, every task with its steps,
     * user templates, counters), read consistently in one read transaction.
     */
    suspend fun snapshot(): ExportSnapshot = db.withReadTransaction {
        val stepsByTask = db.stepDao().getAll().map { it.toDomain() }.groupBy { it.taskId }
        ExportSnapshot(
            schemaVersion = ExportSnapshot.SCHEMA_VERSION,
            exportedAt = clock.nowMs(),
            brainDumps = db.brainDumpDao().getAll().map { it.toDomain() }.filter { it.status != BrainDumpStatus.DISCARDED },
            tasks = db.taskDao().getAll().map { row ->
                ExportedTask(row.toDomain(), stepsByTask[TaskId(row.id)].orEmpty().sortedBy { it.position })
            },
            userTemplates = db.userTemplateDao().getAll().map { it.toDomain() },
            stats = (db.localStatsDao().get() ?: LocalStatsEntity(firstUseAt = clock.nowMs())).toDomain(),
            routines = db.routineDao().getAll().map { it.toDomain() },
        )
    }

    private suspend fun write(extension: String, content: String, exportedAt: Long): String = withContext(io) {
        val dir = appPaths.exportCacheDir.toPath()
        fileSystem.createDirectories(dir)
        val file = dir / "hopcrumb-export-${ExportFormat.localDate(exportedAt, timeZone())}.$extension"
        fileSystem.write(file) { writeUtf8(content) }
        file.toString()
    }
}
