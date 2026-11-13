package com.example.steps.data

import androidx.room3.RoomDatabase
import com.example.steps.data.db.AppDatabase

/** Creates the platform's Room builder for `AppPaths.databasePath`. */
internal fun interface RoomBuilderFactory {
    fun create(): RoomDatabase.Builder<AppDatabase>
}
