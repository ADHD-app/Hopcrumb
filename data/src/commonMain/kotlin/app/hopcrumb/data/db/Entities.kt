package app.hopcrumb.data.db

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

// Room schema v1, plan §5.2. Enums are stored as their `name` (TEXT); booleans as INTEGER 0/1.
// Column, key and index set match the plan table exactly; change only with a version bump (plan §5.4).

@Entity(
    tableName = "brain_dump",
    indices = [Index(value = ["status"])],
)
data class BrainDumpEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "raw_text") val rawText: String,
    @ColumnInfo(name = "input_method") val inputMethod: String,
    val status: String,
    @ColumnInfo(name = "split_method") val splitMethod: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "processed_at") val processedAt: Long?,
)

@Entity(
    tableName = "task",
    foreignKeys = [
        ForeignKey(
            entity = BrainDumpEntity::class,
            parentColumns = ["id"],
            childColumns = ["brain_dump_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["status", "last_touched_at"]),
        // v2: one occurrence per routine and local date (docs/plans/ROUTINES.md R2). NULLs never collide.
        Index(value = ["routine_id", "occurrence_day"], unique = true),
    ],
)
data class TaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val notes: String?,
    val status: String,
    @ColumnInfo(name = "status_before_archive") val statusBeforeArchive: String?,
    @ColumnInfo(name = "brain_dump_id") val brainDumpId: String?,
    @ColumnInfo(name = "detail_level") val detailLevel: String,
    @ColumnInfo(name = "template_id") val templateId: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "last_touched_at") val lastTouchedAt: Long,
    @ColumnInfo(name = "completed_at") val completedAt: Long?,
    @ColumnInfo(name = "archived_at") val archivedAt: Long?,
    /** v2 (docs/plans/ROUTINES.md R1): the routine this task is an occurrence of. No foreign key: routines are never deleted, only stopped. */
    @ColumnInfo(name = "routine_id") val routineId: String? = null,
    /** v2: the occurrence's local date, days since 1970-01-01. */
    @ColumnInfo(name = "occurrence_day") val occurrenceDay: Long? = null,
)

/** Index (`task_id`, `position`) is not unique: reorders run in one transaction and rewrite positions densely. */
@Entity(
    tableName = "step",
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["task_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["task_id", "position"])],
)
data class StepEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "task_id") val taskId: String,
    val position: Int,
    val text: String,
    @ColumnInfo(name = "estimate_min") val estimateMin: Int?,
    val status: String,
    val source: String,
    @ColumnInfo(name = "edited_by_user") val editedByUser: Boolean,
    @ColumnInfo(name = "parent_step_id") val parentStepId: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "completed_at") val completedAt: Long?,
)

@Entity(
    tableName = "focus_session",
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["task_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["task_id", "state"])],
)
data class FocusSessionEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "task_id") val taskId: String,
    val state: String,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    @ColumnInfo(name = "ended_at") val endedAt: Long?,
    @ColumnInfo(name = "end_reason") val endReason: String?,
    @ColumnInfo(name = "current_step_id") val currentStepId: String?,
    @ColumnInfo(name = "timer_planned_sec") val timerPlannedSec: Int?,
    @ColumnInfo(name = "timer_running") val timerRunning: Boolean?,
    @ColumnInfo(name = "timer_last_started_at") val timerLastStartedAt: Long?,
    @ColumnInfo(name = "timer_accumulated_sec") val timerAccumulatedSec: Int?,
)

@Entity(
    tableName = "step_run",
    foreignKeys = [
        ForeignKey(
            entity = FocusSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["session_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["session_id"])],
)
data class StepRunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "session_id") val sessionId: String,
    @ColumnInfo(name = "step_id") val stepId: String,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    @ColumnInfo(name = "ended_at") val endedAt: Long?,
    @ColumnInfo(name = "planned_sec") val plannedSec: Int,
    @ColumnInfo(name = "active_sec") val activeSec: Int,
    val outcome: String?,
)

@Entity(
    tableName = "reminder",
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["task_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["status", "fire_at"])],
)
data class ReminderEntity(
    @PrimaryKey val id: String,
    val kind: String,
    @ColumnInfo(name = "task_id") val taskId: String?,
    @ColumnInfo(name = "fire_at") val fireAt: Long,
    val status: String,
    @ColumnInfo(name = "snooze_count") val snoozeCount: Int,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/** Only user templates are rows; built-ins are Kotlin constants ([app.hopcrumb.data.templates.BuiltInTemplates]). */
@Entity(tableName = "user_template")
data class UserTemplateEntity(
    @PrimaryKey val id: String,
    val name: String,
    @ColumnInfo(name = "keywords_json") val keywordsJson: String,
    @ColumnInfo(name = "steps_json") val stepsJson: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "use_count") val useCount: Int,
)

/** Single row, `id` always [ID]. On-device counters only; never sent. */
@Entity(tableName = "local_stats")
data class LocalStatsEntity(
    @PrimaryKey val id: Int = ID,
    @ColumnInfo(name = "tasks_created") val tasksCreated: Int = 0,
    @ColumnInfo(name = "tasks_completed") val tasksCompleted: Int = 0,
    @ColumnInfo(name = "steps_completed") val stepsCompleted: Int = 0,
    @ColumnInfo(name = "breakdowns_platform") val breakdownsPlatform: Int = 0,
    @ColumnInfo(name = "breakdowns_local") val breakdownsLocal: Int = 0,
    @ColumnInfo(name = "breakdowns_none") val breakdownsNone: Int = 0,
    @ColumnInfo(name = "fallbacks_to_template") val fallbacksToTemplate: Int = 0,
    @ColumnInfo(name = "make_smaller_uses") val makeSmallerUses: Int = 0,
    @ColumnInfo(name = "stuck_uses") val stuckUses: Int = 0,
    @ColumnInfo(name = "focus_sessions") val focusSessions: Int = 0,
    @ColumnInfo(name = "first_use_at") val firstUseAt: Long,
) {
    companion object {
        const val ID = 1
    }
}

/** v2 (docs/plans/ROUTINES.md R1): a repeating task. Its own copy of the title and steps builds each occurrence. */
@Entity(tableName = "routine")
data class RoutineEntity(
    @PrimaryKey val id: String,
    val title: String,
    val notes: String?,
    @ColumnInfo(name = "steps_json") val stepsJson: String,
    /** Monday = bit 0 … Sunday = bit 6. */
    val days: Int,
    @ColumnInfo(name = "every_weeks") val everyWeeks: Int,
    @ColumnInfo(name = "start_day") val startDay: Long,
    @ColumnInfo(name = "reminder_minute") val reminderMinute: Int?,
    @ColumnInfo(name = "auto_advance") val autoAdvance: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "archived_at") val archivedAt: Long?,
)
