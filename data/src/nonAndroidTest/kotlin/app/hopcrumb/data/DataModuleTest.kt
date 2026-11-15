package app.hopcrumb.data

import app.hopcrumb.core.common.AppConfig
import app.hopcrumb.core.common.AppDispatchers
import app.hopcrumb.core.common.ModelDelivery
import app.hopcrumb.core.domain.port.AppPaths
import app.hopcrumb.core.domain.port.IdGenerator
import app.hopcrumb.core.domain.port.ImportReader
import app.hopcrumb.core.domain.port.BrainDumpRepository
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.DataEraser
import app.hopcrumb.core.domain.port.ExportWriter
import app.hopcrumb.core.domain.port.FocusSessionRepository
import app.hopcrumb.core.domain.port.ReminderRepository
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.port.StatsRepository
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TemplateRepository
import app.hopcrumb.core.domain.port.TransactionRunner
import app.hopcrumb.core.domain.port.DeviceStateRepository as DeviceStatePort
import app.hopcrumb.data.datastore.DeviceStateRepository
import app.hopcrumb.data.db.AppDatabase
import app.hopcrumb.data.export.DataExporter
import app.hopcrumb.data.repository.RoomTransactionRunner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.Path.Companion.toPath
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Every binding of `dataModule` resolves, and the database file lands at `AppPaths.databasePath`. */
class DataModuleTest {
    private val root = tempDir()
    private val paths = TestPaths(root)
    private val app = koinApplication {
        modules(
            module {
                single<AppPaths> { paths }
                single<Clock> { FakeClock() }
                single<IdGenerator> { IdGenerator { "id" } }
                single { AppDispatchers(io = Dispatchers.Default, default = Dispatchers.Default, main = Dispatchers.Default) }
                single { AppConfig(isDebug = true, versionName = "1.0.0", includeNano = false, localTierEnabled = false, modelDelivery = ModelDelivery.HTTP) }
            },
            dataModule,
        )
    }

    @AfterTest
    fun tearDown() {
        app.koin.get<AppDatabase>().close()
        app.close()
        root.deleteTree()
    }

    @Test
    fun everyBindingResolves() = runTest {
        val k = app.koin
        FileSystem.SYSTEM.createDirectories(paths.databasePath.toPath().parent!!)
        k.get<TaskRepository>().upsertTask(task("a"))
        assertEquals(1, k.get<TaskRepository>().observeTasks().first().size)
        assertTrue(FileSystem.SYSTEM.exists(paths.databasePath.toPath()))
        k.get<BrainDumpRepository>()
        k.get<FocusSessionRepository>()
        k.get<ReminderRepository>()
        assertEquals(16, k.get<TemplateRepository>().observeAll().first().size)
        assertEquals(0, k.get<StatsRepository>().observe().first().tasksCreated)
        k.get<SettingsRepository>().update { it.copy(haptics = false) }
        assertEquals(false, k.get<SettingsRepository>().settings.first().haptics)
        assertEquals(1, k.get<DeviceStateRepository>().incrementSessionCount())
        assertEquals(2, k.get<DeviceStatePort>().incrementSessionCount())
        assertTrue(k.get<TransactionRunner>() === k.get<RoomTransactionRunner>())
        assertEquals(42, k.get<TransactionRunner>().inTransaction { 42 })
        assertTrue(k.get<ExportWriter>() === k.get<DataExporter>())
        k.get<ImportReader>()
        k.get<DataEraser>().deleteAll()
        assertTrue(k.get<TaskRepository>().observeTasks().first().isEmpty())
    }
}
