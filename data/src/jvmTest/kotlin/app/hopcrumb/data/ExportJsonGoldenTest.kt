package app.hopcrumb.data

import app.hopcrumb.data.export.DataExporter
import app.hopcrumb.data.export.ExportFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The JSON export (plan §5.5, `schemaVersion: 2`) must match `resources/export/golden-export.json` byte for byte. */
class ExportJsonGoldenTest {
    private val t = TestDb()
    private val root = tempDir()

    @AfterTest
    fun tearDown() {
        t.close()
        root.deleteTree()
    }

    @Test
    fun json_matchesGoldenFile() = runTest {
        t.seedExportFixture()
        val exporter = DataExporter(
            db = t.db, appPaths = TestPaths(root), appVersion = "1.0.0", clock = t.clock, io = Dispatchers.Default,
            timeZone = { TimeZone.UTC },
        )
        val json = ExportFormat.json(exporter.snapshot(), appVersion = "1.0.0")
        val golden = requireNotNull(javaClass.getResource("/export/golden-export.json")).readText()
        assertEquals(golden.trimEnd(), json)
    }
}
