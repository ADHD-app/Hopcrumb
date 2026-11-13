package com.example.steps.data

import androidx.room3.Room
import com.example.steps.core.domain.port.AppPaths
import com.example.steps.data.db.AppDatabase
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual val dataPlatformModule: Module = module {
    single<RoomBuilderFactory> {
        val context = androidContext()
        val path = get<AppPaths>().databasePath
        RoomBuilderFactory { Room.databaseBuilder<AppDatabase>(context, path) }
    }
}
