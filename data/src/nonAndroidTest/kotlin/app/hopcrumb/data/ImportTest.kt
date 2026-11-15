package app.hopcrumb.data

import app.hopcrumb.core.domain.model.BrainDumpStatus
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.model.TemplateOrigin
import app.hopcrumb.core.domain.port.IdGenerator
import app.hopcrumb.core.domain.port.ImportResult
import app.hopcrumb.data.export.DataExporter
import app.hopcrumb.data.export.DataImporter
import app.hopcrumb.data.export.ExportFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ImportTest {
    private val source = TestDb()
    private val target = TestDb(FakeClock(now = 1_800_000_000_000L))
    private val root = tempDir()

    @AfterTest
    fun tearDown() {
        source.close()
        target.close()
        root.deleteTree()
    }

    @Test
    fun exportThenImportOnANewPhone_bringsBackTasksStepsDumpsTemplatesAndCounters() = runTest {
        val json = exportedFixture()

        val result = importer().import(json)

        assertEquals(ImportResult.Imported(tasks = 2, brainDumps = 1, templates = 1), result)
        val tasks = target.tasks.observeTasks().first().sortedBy { it.createdAt }
        assertEquals(listOf("Clean my room", "Call the dentist"), tasks.map { it.title })
        assertEquals(listOf(TaskStatus.IN_PROGRESS, TaskStatus.DONE), tasks.map { it.status })
        assertEquals("Bedroom only", tasks[0].notes)
        assertEquals("d1", tasks[0].brainDumpId?.value)
        val steps = target.tasks.getSteps(TaskId("t1")).sortedBy { it.position }
        assertEquals(listOf("Grab one trash bag", "Put all visible trash in the bag", "Clear one surface"), steps.map { it.text })
        assertEquals(listOf(StepStatus.DONE, StepStatus.TODO, StepStatus.SKIPPED), steps.map { it.status })
        assertEquals(listOf(1, 5, null), steps.map { it.estimateMin })
        val dump = target.dumps.observeAll().first().single()
        assertEquals("clean my room\n# not a heading\n\ncall the dentist", dump.rawText)
        assertEquals(BrainDumpStatus.PROCESSED, dump.status)
        val own = target.templates.observeAll().first().filter { it.origin == TemplateOrigin.USER }
        assertEquals(listOf("Water plants"), own.map { it.name })
        assertEquals(listOf("water", "plants"), own.single().keywords)
        val stats = target.stats.observe().first()
        assertEquals(2, stats.tasksCreated)
        assertEquals(1, stats.tasksCompleted)
        assertEquals(2, stats.stepsCompleted)

        // The same export again changes nothing.
        assertEquals(ImportResult.Imported(0, 0, 0), importer().import(json))
        assertEquals(2, target.tasks.observeTasks().first().size)
        assertEquals(2, target.stats.observe().first().tasksCreated)
    }

    @Test
    fun importNeverReplacesWhatIsAlreadyOnThePhone() = runTest {
        val json = exportedFixture()
        target.tasks.upsertTask(task("t1", TaskStatus.READY).copy(title = "My newer title"))

        val result = importer().import(json) as ImportResult.Imported

        assertEquals(1, result.tasks)
        assertEquals("My newer title", target.tasks.getTask(TaskId("t1"))?.title)
        // Not a new phone, so the export's own counters are not copied; only the imported done task counts.
        assertEquals(1, target.stats.observe().first().tasksCompleted)
        assertEquals(1, target.stats.observe().first().stepsCompleted)
    }

    @Test
    fun refusesFilesThatAreNotHopcrumbExports_andNewerVersions() = runTest {
        val json = exportedFixture()
        assertEquals(ImportResult.NotAnExport, importer().import("hello"))
        assertEquals(ImportResult.NotAnExport, importer().import("[1, 2]"))
        assertEquals(ImportResult.NotAnExport, importer().import("""{"schemaVersion": 1}"""))
        assertEquals(ImportResult.NotAnExport, importer().import(json.replace("\"name\": \"Hopcrumb\"", "\"name\": \"Other\"")))
        assertEquals(ImportResult.NewerVersion, importer().import(json.replace("\"schemaVersion\": 2", "\"schemaVersion\": 3")))
        assertTrue(target.tasks.observeTasks().first().isEmpty())
    }

    @Test
    fun handEditedValuesAreCleanedNotTrusted() = runTest {
        val long = "x".repeat(300)
        val json = """
            {"schemaVersion": 1, "exportedAt": "2026-11-13T10:00:00Z", "app": {"name": "Hopcrumb", "version": "9"},
             "brainDumps": [],
             "tasks": [
               {"id": "a", "title": "  $long  ", "notes": null, "status": "WEIRD", "brainDumpId": "missing",
                "createdAt": "not a date", "completedAt": null,
                "steps": [{"position": 3, "text": "  ", "estimateMin": 0, "status": "TODO", "source": "MANUAL"},
                          {"position": 1, "text": "Real step", "estimateMin": 999, "status": "NOPE", "source": "?"}]},
               {"id": "b", "title": "   ", "notes": null, "status": "INBOX", "brainDumpId": null,
                "createdAt": "2026-11-13T10:00:00Z", "completedAt": null, "steps": []}
             ],
             "userTemplates": [{"name": "Empty", "steps": []}],
             "stats": {"tasksCompleted": 0, "stepsCompleted": 0}, "extra": "ignored"}
        """.trimIndent()

        assertEquals(ImportResult.Imported(tasks = 1, brainDumps = 0, templates = 0), importer().import(json))
        val t = target.tasks.getTask(TaskId("a"))!!
        assertEquals(120, t.title.length)
        assertEquals(TaskStatus.INBOX, t.status)
        assertNull(t.brainDumpId)
        assertEquals(target.clock.now, t.createdAt)
        val step = target.tasks.getSteps(TaskId("a")).single()
        assertEquals("Real step", step.text)
        assertEquals(0, step.position)
        assertEquals(180, step.estimateMin)
        assertEquals(StepStatus.TODO, step.status)
    }

    private suspend fun exportedFixture(): String {
        source.seedExportFixture()
        val exporter = DataExporter(
            db = source.db, appPaths = TestPaths(root), appVersion = "1.0.0", clock = source.clock, io = Dispatchers.Default,
            timeZone = { TimeZone.UTC },
        )
        return ExportFormat.json(exporter.snapshot(), appVersion = "1.0.0")
    }

    private var nextId = 0

    private fun importer() = DataImporter(
        db = target.db, stats = target.statsWriter, ids = IdGenerator { "gen-${nextId++}" }, clock = target.clock,
        io = Dispatchers.Default,
    )
}
