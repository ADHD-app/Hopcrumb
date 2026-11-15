package app.hopcrumb.data

import androidx.room3.Room
import app.hopcrumb.core.domain.model.BrainDump
import app.hopcrumb.core.domain.model.BrainDumpId
import app.hopcrumb.core.domain.model.BrainDumpStatus
import app.hopcrumb.core.domain.model.DetailLevel
import app.hopcrumb.core.domain.model.InputMethod
import app.hopcrumb.core.domain.model.SplitMethod
import app.hopcrumb.core.domain.model.Step
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.Task
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.port.AppPaths
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.data.db.AppDatabase
import app.hopcrumb.data.db.buildHopcrumb
import app.hopcrumb.data.repository.MergedTemplateRepository
import app.hopcrumb.data.repository.RoomBrainDumpRepository
import app.hopcrumb.data.repository.RoomFocusSessionRepository
import app.hopcrumb.data.repository.RoomReminderRepository
import app.hopcrumb.data.repository.RoomStatsRepository
import app.hopcrumb.data.repository.RoomTaskRepository
import app.hopcrumb.data.repository.RoomTransactionRunner
import app.hopcrumb.data.repository.StatsWriter
import kotlinx.coroutines.Dispatchers
import okio.FileSystem
import okio.Path
import kotlin.random.Random

class FakeClock(var now: Long = 1_000L) : Clock {
    override fun nowMs(): Long = now
}

/** In-memory bundled SQLite (same driver as the app) with every repository wired. */
internal class TestDb(val clock: FakeClock = FakeClock()) {
    val db: AppDatabase = Room.inMemoryDatabaseBuilder<AppDatabase>().buildHopcrumb(Dispatchers.Default)
    val statsWriter = StatsWriter(db.localStatsDao(), clock)
    val tasks = RoomTaskRepository(db)
    val dumps = RoomBrainDumpRepository(db)
    val sessions = RoomFocusSessionRepository(db)
    val reminders = RoomReminderRepository(db)
    val templates = MergedTemplateRepository(db)
    val stats = RoomStatsRepository(db, statsWriter, clock)
    val tx = RoomTransactionRunner(db)
    val routines = app.hopcrumb.data.repository.RoomRoutineRepository(db)

    fun close() = db.close()
}

/** A fresh directory under the system temp dir; delete with [deleteTree]. */
fun tempDir(): Path {
    val dir = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "hopcrumb-test-${Random.nextLong().toULong()}"
    FileSystem.SYSTEM.createDirectories(dir)
    return dir
}

fun Path.deleteTree() = FileSystem.SYSTEM.deleteRecursively(this, mustExist = false)

class TestPaths(root: Path) : AppPaths {
    override val databasePath = (root / "db" / "hopcrumb.db").toString()
    override val settingsDir = (root / "datastore" / "settings").toString()
    override val deviceStateDir = (root / "datastore" / "device").toString()
    override val modelsDir = (root / "models").toString()
    override val exportCacheDir = (root / "export").toString()
}

fun task(
    id: String,
    status: TaskStatus = TaskStatus.INBOX,
    touched: Long = 0,
    dumpId: String? = null,
    completedAt: Long? = null,
) = Task(
    id = TaskId(id), title = "Task $id", notes = null, status = status, brainDumpId = dumpId?.let(::BrainDumpId),
    detailLevel = DetailLevel.REGULAR, templateId = null, createdAt = touched, updatedAt = touched,
    lastTouchedAt = touched, completedAt = completedAt, archivedAt = null,
)

fun step(
    id: String,
    taskId: String,
    position: Int,
    status: StepStatus = StepStatus.TODO,
    text: String = "Step $id",
    estimateMin: Int? = 2,
) = Step(
    id = StepId(id), taskId = TaskId(taskId), position = position, text = text, estimateMin = estimateMin,
    status = status, source = StepSource.TEMPLATE, editedByUser = false, parentStepId = null, createdAt = position.toLong(),
    completedAt = null,
)

fun dump(id: String, status: BrainDumpStatus = BrainDumpStatus.PROCESSED, text: String = "dump $id", at: Long = 0) = BrainDump(
    id = BrainDumpId(id), rawText = text, inputMethod = InputMethod.TYPED, status = status,
    splitMethod = SplitMethod.RULES, createdAt = at, processedAt = at,
)
