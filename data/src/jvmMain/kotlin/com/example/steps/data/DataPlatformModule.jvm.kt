package com.example.steps.data

import androidx.room3.Room
import com.example.steps.core.domain.port.AppPaths
import com.example.steps.data.db.AppDatabase
import org.koin.core.module.Module
import org.koin.dsl.module

/** JVM target exists for host tests and tools; the app never runs on it. */
internal actual val dataPlatformModule: Module = module {
    single<RoomBuilderFactory> {
        val path = get<AppPaths>().databasePath
        RoomBuilderFactory { Room.databaseBuilder<AppDatabase>(name = path) }
    }
}
