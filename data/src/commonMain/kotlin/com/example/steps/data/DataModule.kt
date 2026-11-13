package com.example.steps.data

import com.example.steps.core.common.AppDispatchers
import com.example.steps.core.domain.port.TaskRepository
import com.example.steps.data.db.AppDatabase
import com.example.steps.data.db.buildSteps
import com.example.steps.data.repository.RoomTaskRepository
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Koin bindings of :data; included by `commonModules()` in :shared.
 * Needs `AppPaths` (from :platform) and `AppDispatchers` (from :shared) in the graph.
 */
val dataModule: Module = module {
    includes(dataPlatformModule)
    single<AppDatabase> { get<RoomBuilderFactory>().create().buildSteps(get<AppDispatchers>().io) }
    single { get<AppDatabase>().taskDao() }
    single<TaskRepository> { RoomTaskRepository(get()) }
}

/** Per-platform Room builder (Android needs a Context; iOS and JVM need only the path). */
internal expect val dataPlatformModule: Module
