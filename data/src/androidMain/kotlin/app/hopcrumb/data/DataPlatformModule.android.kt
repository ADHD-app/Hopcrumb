package app.hopcrumb.data

import androidx.room3.Room
import app.hopcrumb.core.domain.port.AppPaths
import app.hopcrumb.data.db.AppDatabase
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
