package app.hopcrumb.data

import app.hopcrumb.core.common.AppDispatchers
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.data.db.AppDatabase
import app.hopcrumb.data.db.buildHopcrumb
import app.hopcrumb.data.repository.RoomTaskRepository
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Koin bindings of :data; included by `commonModules()` in :shared.
 * Needs `AppPaths` (from :platform) and `AppDispatchers` (from :shared) in the graph.
 */
val dataModule: Module = module {
    includes(dataPlatformModule)
    single<AppDatabase> { get<RoomBuilderFactory>().create().buildHopcrumb(get<AppDispatchers>().io) }
    single { get<AppDatabase>().taskDao() }
    single<TaskRepository> { RoomTaskRepository(get()) }
}

/** Per-platform Room builder (Android needs a Context; iOS and JVM need only the path). */
internal expect val dataPlatformModule: Module
