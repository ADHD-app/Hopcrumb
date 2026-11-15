package app.hopcrumb.data

import app.hopcrumb.core.domain.model.BrainDumpStatus
import app.hopcrumb.core.domain.model.InputMethod
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.model.Template
import app.hopcrumb.core.domain.model.TemplateId
import app.hopcrumb.core.domain.model.TemplateOrigin
import app.hopcrumb.core.domain.model.TemplateStep
import app.hopcrumb.core.domain.port.StatCounter
import app.hopcrumb.core.domain.usecase.ExportSnapshot
import app.hopcrumb.data.export.DataExporter
import app.hopcrumb.data.export.ExportFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import okio.FileSystem
import okio.Path.Companion.toPath
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Builds the fixed data set used by the export tests (and the JSON golden file in jvmTest). */
internal suspend fun TestDb.seedExportFixture() {
    // 2026-11-13T09:00:00Z and onwards.
    val base = 1_794_560_400_000L
    dumps.upsert(dump("d1", text = "clean my room\n# not a heading\n\ncall the dentist", at = base))
    tasks.upsertTask(task("t1", TaskStatus.IN_PROGRESS, touched = base + 60_000, dumpId = "d1").copy(title = "Clean my room", notes = "Bedroom only"))
    tasks.replaceSteps(
        TaskId("t1"),
        listOf(
            step("s1", "t1", 0, StepStatus.DONE, text = "Grab one trash bag", estimateMin = 1),
            step("s2", "t1", 1, text = "Put all visible trash in the bag", estimateMin = 5),
            step("s3", "t1", 2, StepStatus.SKIPPED, text = "Clear one surface", estimateMin = null),
        ),
    )
    tasks.upsertTask(
        task("t2", TaskStatus.DONE, touched = base + 120_000, completedAt = base + 180_000).copy(title = "Call the dentist"),
    )
    tasks.replaceSteps(TaskId("t2"), listOf(step("s4", "t2", 0, StepStatus.DONE, text = "Dial the number", estimateMin = 1)))
    templates.saveUserTemplate(
        Template(
            id = TemplateId("u1"), name = "Water plants", keywords = listOf("plants"),
            steps = listOf(TemplateStep("Fill the can", 2), TemplateStep("Water each plant", null)),
            origin = TemplateOrigin.USER, packId = null, createdAt = base, useCount = 0,
        ),
    )
    stats.increment(StatCounter.TASKS_COMPLETED)
    stats.increment(StatCounter.STEPS_COMPLETED, by = 2)
    clock.now = 1_794_564_000_000L // 2026-11-13T10:00:00Z, the export time
}

class ExportTest {
    private val t = TestDb()
    private val root = tempDir()

    @AfterTest
    fun tearDown() {
        t.close()
        root.deleteTree()
    }

    @Test
    fun markdown_hasOneHeadingPerTaskWithCheckboxesThenDatedBrainDumps() = runTest {
        t.seedExportFixture()
        val md = ExportFormat.markdown(exporter().snapshot(), timeZone = TimeZone.UTC)

        val expected = """
            |# Hopcrumb export
            |
            |Exported 2026-11-13 10:00
            |
            |## Clean my room
            |
            |Bedroom only
            |
            |- [x] Grab one trash bag (1 min)
            |- [ ] Put all visible trash in the bag (5 min)
            |- [ ] Clear one surface (skipped)
            |
            |## Call the dentist
            |
            |- [x] Dial the number (1 min)
            |
            |## Brain dumps
            |
            |### 2026-11-13 09:00
            |
            |> clean my room
            |> # not a heading
            |>
            |> call the dentist
            |
        """.trimMargin()
        assertEquals(expected, md)
    }

    @Test
    fun exportFiles_areWrittenToExportCacheDir() = runTest {
        t.seedExportFixture()
        val exporter = exporter()

        val jsonPath = exporter.exportJson()
        val mdPath = exporter.exportMarkdown()

        val dir = TestPaths(root).exportCacheDir
        assertEquals("$dir/hopcrumb-export-2026-11-13.json".toPath(), jsonPath.toPath())
        assertEquals("$dir/hopcrumb-export-2026-11-13.md".toPath(), mdPath.toPath())
        val json = FileSystem.SYSTEM.read(jsonPath.toPath()) { readUtf8() }
        assertTrue(json.contains("\"schemaVersion\": 2"))
        assertTrue(json.contains("\"exportedAt\": \"2026-11-13T10:00:00Z\""))
        assertTrue(FileSystem.SYSTEM.read(mdPath.toPath()) { readUtf8() }.startsWith("# Hopcrumb export"))
    }

    @Test
    fun snapshot_includesDraftsButNotDiscardedDumps_andEveryTaskStatus() = runTest {
        t.seedExportFixture()
        t.dumps.upsert(dump("gone", BrainDumpStatus.DISCARDED, at = 4))
        t.dumps.saveDraft("half a thought", InputMethod.TYPED, at = 5)
        t.tasks.archiveTask(TaskId("t2"), at = 6)
        val s = exporter().snapshot()
        assertEquals(ExportSnapshot.SCHEMA_VERSION, s.schemaVersion)
        assertEquals(1_794_564_000_000L, s.exportedAt)
        assertEquals(setOf("d1", "half a thought"), s.brainDumps.map { if (it.id.value == "d1") "d1" else it.rawText }.toSet())
        assertEquals(listOf(TaskStatus.IN_PROGRESS, TaskStatus.ARCHIVED), s.tasks.map { it.task.status })
        assertEquals(listOf(0, 1, 2), s.tasks.first().steps.map { it.position })
        assertEquals(listOf("Water plants"), s.userTemplates.map { it.name })
    }

    private fun exporter() = DataExporter(
        db = t.db, appPaths = TestPaths(root), appVersion = "1.0.0", clock = t.clock, io = Dispatchers.Default,
        timeZone = { TimeZone.UTC },
    )
}
