package app.hopcrumb.data

import androidx.room3.Room
import app.hopcrumb.core.domain.port.AppPaths
import app.hopcrumb.data.db.AppDatabase
import org.koin.core.module.Module
import org.koin.dsl.module

/** iOS needs only the database path. */
internal actual val dataPlatformModule: Module = module {
    single<RoomBuilderFactory> {
        val path = get<AppPaths>().databasePath
        RoomBuilderFactory { Room.databaseBuilder<AppDatabase>(name = path) }
    }
}
