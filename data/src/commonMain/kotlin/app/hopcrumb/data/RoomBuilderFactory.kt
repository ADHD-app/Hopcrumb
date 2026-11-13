package app.hopcrumb.data

import androidx.room3.RoomDatabase
import app.hopcrumb.data.db.AppDatabase

/** Creates the platform's Room builder for `AppPaths.databasePath`. */
internal fun interface RoomBuilderFactory {
    fun create(): RoomDatabase.Builder<AppDatabase>
}
