package app.hopcrumb.data.db

import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlin.coroutines.CoroutineContext

/** Schema v1 (plan §5.2). Exported to `data/schemas/`; every change bumps the version (plan §5.4). */
@Database(
    entities = [
        BrainDumpEntity::class,
        TaskEntity::class,
        StepEntity::class,
        FocusSessionEntity::class,
        StepRunEntity::class,
        ReminderEntity::class,
        UserTemplateEntity::class,
        LocalStatsEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@ConstructedBy(AppDatabaseConstructor::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun brainDumpDao(): BrainDumpDao
    abstract fun taskDao(): TaskDao
    abstract fun stepDao(): StepDao
    abstract fun focusSessionDao(): FocusSessionDao
    abstract fun reminderDao(): ReminderDao
    abstract fun userTemplateDao(): UserTemplateDao
    abstract fun localStatsDao(): LocalStatsDao

    companion object {
        const val FILE_NAME = "hopcrumb.db"
    }
}

/** Room generates the `actual` for every target (Android, JVM, iOS). */
@Suppress("KotlinNoActualForExpect")
expect object AppDatabaseConstructor : RoomDatabaseConstructor<AppDatabase> {
    override fun initialize(): AppDatabase
}

/** Same driver on every platform so SQLite behaves identically (plan §5.2). */
fun RoomDatabase.Builder<AppDatabase>.buildHopcrumb(queryContext: CoroutineContext): AppDatabase =
    setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(queryContext)
        .build()
