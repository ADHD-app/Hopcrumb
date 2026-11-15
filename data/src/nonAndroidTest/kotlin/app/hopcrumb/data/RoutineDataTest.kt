package app.hopcrumb.data

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import app.hopcrumb.core.domain.model.RecurrenceRule
import app.hopcrumb.core.domain.model.Routine
import app.hopcrumb.core.domain.model.RoutineId
import app.hopcrumb.core.domain.model.RoutineStep
import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.port.IdGenerator
import app.hopcrumb.core.domain.port.ImportResult
import app.hopcrumb.data.db.AppDatabase
import app.hopcrumb.data.db.buildHopcrumb
import app.hopcrumb.data.export.DataExporter
import app.hopcrumb.data.export.DataImporter
import app.hopcrumb.data.export.ExportFormat
import app.hopcrumb.data.repository.RoomTaskRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okio.FileSystem
import okio.Path.Companion.toPath
import app.hopcrumb.data.db.toEntity
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Routines in Room (docs/plans/ROUTINES.md R1, R8, R9): the v1 → v2 migration, the repository, export and import. */
class RoutineDataTest {
    private val root = tempDir()

    @AfterTest
    fun tearDown() = root.deleteTree()

    private fun routine(id: String = "r1") = Routine(
        id = RoutineId(id), title = "Morning", notes = null,
        steps = listOf(RoutineStep("Water", 1, StepSource.TEMPLATE), RoutineStep("Teeth", 5, StepSource.MANUAL)),
        rule = RecurrenceRule(RecurrenceRule.WEEKDAYS, 2, 20405), reminderMinute = 450, autoAdvance = true,
        createdAt = 10, updatedAt = 10, archivedAt = null,
    )

    /**
     * AC-V2-5-5: a database built with the v1 schema (the exported `1.json` statements) and seeded with a task, a step,
     * a session and a reminder opens as v2 with every row intact and the new columns empty.
     */
    @Test
    fun migration1To2_keepsEveryV1Row() = runTest {
        val path = (root / "hopcrumb.db").toString()
        val schema = Json.parseToJsonElement(
            FileSystem.SYSTEM.read("schemas/app.hopcrumb.data.db.AppDatabase/1.json".toPath()) { readUtf8() },
        ).jsonObject["database"]!!.jsonObject
        BundledSQLiteDriver().open(path).use { c ->
            for (e in schema["entities"]!!.jsonArray) {
                val entity = e.jsonObject
                val table = entity["tableName"]!!.jsonPrimitive.content
                c.execSQL(entity["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                (entity["indices"]?.jsonArray ?: emptyList()).forEach {
                    c.execSQL((it as JsonObject)["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                }
            }
            schema["setupQueries"]!!.jsonArray.forEach { c.execSQL(it.jsonPrimitive.content) }
            c.execSQL(
                "INSERT INTO task (id, title, notes, status, status_before_archive, brain_dump_id, detail_level, template_id, " +
                    "created_at, updated_at, last_touched_at, completed_at, archived_at) " +
                    "VALUES ('t1', 'Pay rent', NULL, 'READY', NULL, NULL, 'REGULAR', NULL, 1, 2, 3, NULL, NULL)",
            )
            c.execSQL(
                "INSERT INTO step (id, task_id, position, text, estimate_min, status, source, edited_by_user, parent_step_id, " +
                    "created_at, completed_at) VALUES ('s1', 't1', 0, 'Open the bank app', 2, 'TODO', 'MANUAL', 0, NULL, 1, NULL)",
            )
            c.execSQL(
                "INSERT INTO reminder (id, kind, task_id, fire_at, status, snooze_count, created_at) " +
                    "VALUES ('n1', 'TASK_NUDGE', 't1', 99, 'SCHEDULED', 0, 1)",
            )
            c.execSQL("PRAGMA user_version = 1")
        }

        val db = Room.databaseBuilder<AppDatabase>(name = path).buildHopcrumb(Dispatchers.Default)
        try {
            val tasks = RoomTaskRepository(db)
            val task = assertNotNull(tasks.getTask(TaskId("t1")))
            assertEquals("Pay rent", task.title)
            assertEquals(TaskStatus.READY, task.status)
            assertNull(task.routineId)
            assertNull(task.occurrenceDay)
            assertEquals(listOf("Open the bank app"), tasks.getSteps(task.id).map { it.text })
            assertNotNull(db.reminderDao().get("n1"))
            assertEquals(emptyList(), db.routineDao().getAll())
        } finally {
            db.close()
        }
    }

    @Test
    fun routines_roundTripThroughTheRepository() = runTest {
        val t = TestDb()
        try {
            t.routines.upsert(routine())
            assertEquals(routine(), t.routines.get(RoutineId("r1")))
            assertEquals(listOf(routine()), t.routines.observeActive().first())
            t.routines.upsert(routine().copy(archivedAt = 50))
            assertEquals(emptyList(), t.routines.getActive())
            assertEquals(1, t.routines.getAll().size)
        } finally {
            t.close()
        }
    }

    @Test
    fun oneOccurrencePerRoutineAndDay_isEnforcedByTheDatabase() = runTest {
        val t = TestDb()
        try {
            t.routines.upsert(routine())
            t.tasks.upsertTask(task("a").copy(routineId = RoutineId("r1"), occurrenceDay = 20405))
            assertEquals(TaskId("a"), t.tasks.findOccurrence(RoutineId("r1"), 20405)?.id)
            assertNull(t.tasks.findOccurrence(RoutineId("r1"), 20406))
            assertFailsWith<Throwable> {
                t.db.taskDao().insertForTest(task("b").copy(routineId = RoutineId("r1"), occurrenceDay = 20405).toEntity())
            }
        } finally {
            t.close()
        }
    }

    @Test
    fun exportAndImport_carryRoutinesAndTheirOccurrences() = runTest {
        val source = TestDb()
        val target = TestDb(FakeClock(now = 1_800_000_000_000L))
        try {
            source.routines.upsert(routine())
            source.tasks.upsertTask(task("a").copy(routineId = RoutineId("r1"), occurrenceDay = 20405))
            val exporter = DataExporter(source.db, TestPaths(root), "2.0.0", source.clock, Dispatchers.Default, timeZone = { TimeZone.UTC })
            val json = ExportFormat.json(exporter.snapshot(), appVersion = "2.0.0")
            assert("\"schemaVersion\": 2" in json)
            var n = 0
            val result = DataImporter(target.db, target.statsWriter, IdGenerator { "g${n++}" }, target.clock, Dispatchers.Default).import(json)
            assertEquals(1, (result as ImportResult.Imported).tasks)
            assertEquals(routine(), target.routines.get(RoutineId("r1"))?.copy(createdAt = 10, updatedAt = 10))
            assertEquals(RoutineId("r1"), target.tasks.getTask(TaskId("a"))?.routineId)
            assertEquals(20405L, target.tasks.getTask(TaskId("a"))?.occurrenceDay)
        } finally {
            source.close()
            target.close()
        }
    }
}
