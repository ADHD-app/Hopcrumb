package app.hopcrumb.data

import app.hopcrumb.core.common.AppConfig
import app.hopcrumb.core.common.AppDispatchers
import app.hopcrumb.core.domain.port.AppPaths
import app.hopcrumb.core.domain.port.BrainDumpRepository
import app.hopcrumb.core.domain.port.DataEraser
import app.hopcrumb.core.domain.port.ExportWriter
import app.hopcrumb.core.domain.port.FocusSessionRepository
import app.hopcrumb.core.domain.port.ImportReader
import app.hopcrumb.core.domain.port.ReminderRepository
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.port.StatsRepository
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TimingRepository
import app.hopcrumb.core.domain.port.TemplateRepository
import app.hopcrumb.core.domain.port.TransactionRunner
import app.hopcrumb.data.datastore.DataStoreDeviceStateRepository
import app.hopcrumb.data.datastore.DataStoreFiles
import app.hopcrumb.data.datastore.DataStoreSettingsRepository
import app.hopcrumb.data.datastore.DeviceStateRepository
import app.hopcrumb.data.datastore.SettingsVersionMigration
import app.hopcrumb.data.datastore.createPreferencesDataStore
import app.hopcrumb.data.db.AppDatabase
import app.hopcrumb.data.db.buildHopcrumb
import app.hopcrumb.data.export.DataExporter
import app.hopcrumb.data.export.DataImporter
import app.hopcrumb.data.repository.MergedTemplateRepository
import app.hopcrumb.data.repository.RoomBrainDumpRepository
import app.hopcrumb.data.repository.RoomFocusSessionRepository
import app.hopcrumb.data.repository.RoomTimingRepository
import app.hopcrumb.data.repository.RoomReminderRepository
import app.hopcrumb.data.repository.RoomStatsRepository
import app.hopcrumb.data.repository.RoomTaskRepository
import app.hopcrumb.data.repository.RoomTransactionRunner
import app.hopcrumb.data.repository.StatsWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.module

/** Koin qualifiers of the two Preferences DataStores (plan §5.3). */
object DataQualifiers {
    val settingsStore = named("settingsDataStore")
    val deviceStateStore = named("deviceStateDataStore")
}

/**
 * Koin bindings of :data; included by `commonModules()` in :shared.
 * Needs `AppPaths`, `Clock` and `IdGenerator` (from :platform), `AppDispatchers` and `AppConfig` (from :shared) in the graph.
 */
val dataModule: Module = module {
    includes(dataPlatformModule)

    // Database
    single<AppDatabase> { get<RoomBuilderFactory>().create().buildHopcrumb(get<AppDispatchers>().io) }
    single { RoomTransactionRunner(get()) } bind TransactionRunner::class
    single { StatsWriter(get<AppDatabase>().localStatsDao(), get()) }

    // DataStore files; one instance per file for the whole process.
    single(DataQualifiers.settingsStore) {
        createPreferencesDataStore(
            dir = get<AppPaths>().settingsDir,
            fileName = DataStoreFiles.SETTINGS,
            scope = CoroutineScope(get<AppDispatchers>().io + SupervisorJob()),
            fileSystem = systemFileSystem,
            migrations = listOf(SettingsVersionMigration),
        )
    }
    single(DataQualifiers.deviceStateStore) {
        createPreferencesDataStore(
            dir = get<AppPaths>().deviceStateDir,
            fileName = DataStoreFiles.DEVICE_STATE,
            scope = CoroutineScope(get<AppDispatchers>().io + SupervisorJob()),
            fileSystem = systemFileSystem,
        )
    }

    // Domain ports
    single<TaskRepository> { RoomTaskRepository(get()) }
    single<BrainDumpRepository> { RoomBrainDumpRepository(get()) }
    single<FocusSessionRepository> { RoomFocusSessionRepository(get()) }
    single<TimingRepository> { RoomTimingRepository(get()) }
    single<app.hopcrumb.core.domain.port.RoutineRepository> { app.hopcrumb.data.repository.RoomRoutineRepository(get()) }
    single<ReminderRepository> { RoomReminderRepository(get()) }
    single<TemplateRepository> { MergedTemplateRepository(get()) }
    single<StatsRepository> { RoomStatsRepository(get(), get(), get()) }
    single<SettingsRepository> { DataStoreSettingsRepository(get(DataQualifiers.settingsStore)) }
    single<DataEraser> {
        HopcrumbDataEraser(
            db = get(),
            settingsStore = get(DataQualifiers.settingsStore),
            deviceStateStore = get(DataQualifiers.deviceStateStore),
            appPaths = get(),
            io = get<AppDispatchers>().io,
        )
    }

    // Device state (domain port DeviceStateRepository; :data keeps a typealias of the same name)
    single<DeviceStateRepository> { DataStoreDeviceStateRepository(get(DataQualifiers.deviceStateStore)) }
    single {
        DataExporter(
            db = get(),
            appPaths = get(),
            appVersion = get<AppConfig>().versionName,
            clock = get(),
            io = get<AppDispatchers>().io,
        )
    } bind ExportWriter::class
    single<ImportReader> { DataImporter(db = get(), stats = get(), ids = get(), clock = get(), io = get<AppDispatchers>().io) }
}

/** Per-platform Room builder (Android needs a Context; iOS and JVM need only the path). */
internal expect val dataPlatformModule: Module
