package app.hopcrumb.data.db

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/** Every schema migration, in order (plan §5.4). Each is tested against a seeded database of the version before. */
object HopcrumbMigrations {
    /**
     * v1 → v2 (docs/plans/ROUTINES.md R8): the `routine` table, and `task.routine_id` / `task.occurrence_day` with a
     * unique index so a routine has at most one occurrence per local date. Every v1 row is kept as it is (AC-V2-5-5).
     * The SQL matches `data/schemas/…/2.json`.
     */
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override suspend fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `routine` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `notes` TEXT, " +
                    "`steps_json` TEXT NOT NULL, `days` INTEGER NOT NULL, `every_weeks` INTEGER NOT NULL, " +
                    "`start_day` INTEGER NOT NULL, `reminder_minute` INTEGER, `auto_advance` INTEGER NOT NULL, " +
                    "`created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `archived_at` INTEGER, PRIMARY KEY(`id`))",
            )
            connection.execSQL("ALTER TABLE `task` ADD COLUMN `routine_id` TEXT")
            connection.execSQL("ALTER TABLE `task` ADD COLUMN `occurrence_day` INTEGER")
            connection.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_task_routine_id_occurrence_day` ON `task` (`routine_id`, `occurrence_day`)",
            )
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2)
}
