package app.hopcrumb.data.db

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Embedded
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Relation
import androidx.room3.Transaction
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

// DAOs are `suspend` or `Flow` only (plan §5.2). Multi-statement writes are composed into one transaction by the
// repositories (RoomDatabase.withWriteTransaction), never here.

@Dao
interface BrainDumpDao {
    @Query("SELECT * FROM brain_dump WHERE status = 'DRAFT' ORDER BY created_at DESC LIMIT 1")
    fun observeDraft(): Flow<BrainDumpEntity?>

    @Query("SELECT * FROM brain_dump WHERE status = 'DRAFT' ORDER BY created_at DESC LIMIT 1")
    suspend fun getDraft(): BrainDumpEntity?

    @Query("DELETE FROM brain_dump WHERE status = 'DRAFT' AND id != :keepId")
    suspend fun deleteOtherDrafts(keepId: String)

    @Query("SELECT * FROM brain_dump ORDER BY created_at DESC")
    fun observeAll(): Flow<List<BrainDumpEntity>>

    @Query("SELECT * FROM brain_dump ORDER BY created_at ASC")
    suspend fun getAll(): List<BrainDumpEntity>

    @Query("SELECT * FROM brain_dump WHERE id = :id")
    suspend fun get(id: String): BrainDumpEntity?

    @Upsert
    suspend fun upsert(dump: BrainDumpEntity)

    @Query("DELETE FROM brain_dump WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM task WHERE status IN (:statuses) ORDER BY last_touched_at DESC")
    fun observeByStatus(statuses: List<String>): Flow<List<TaskEntity>>

    @Query("SELECT * FROM task WHERE id = :id")
    fun observe(id: String): Flow<TaskEntity?>

    @Query("SELECT * FROM task WHERE id = :id")
    suspend fun get(id: String): TaskEntity?

    @Query("SELECT * FROM task ORDER BY created_at ASC")
    suspend fun getAll(): List<TaskEntity>

    @Query("SELECT COUNT(*) FROM task")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(task: TaskEntity)

    @Query("DELETE FROM task WHERE id = :id")
    suspend fun delete(id: String)

    /** Plain insert (no upsert fallback), for constraint tests. */
    @androidx.room3.Insert
    suspend fun insertForTest(task: TaskEntity)

    @Query("SELECT * FROM task WHERE routine_id = :routineId AND occurrence_day = :day LIMIT 1")
    suspend fun findOccurrence(routineId: String, day: Long): TaskEntity?
}

@Dao
interface RoutineDao {
    @Query("SELECT * FROM routine WHERE archived_at IS NULL ORDER BY created_at ASC")
    fun observeActive(): Flow<List<RoutineEntity>>

    @Query("SELECT * FROM routine WHERE archived_at IS NULL ORDER BY created_at ASC")
    suspend fun getActive(): List<RoutineEntity>

    @Query("SELECT * FROM routine ORDER BY created_at ASC")
    suspend fun getAll(): List<RoutineEntity>

    @Query("SELECT * FROM routine WHERE id = :id")
    suspend fun get(id: String): RoutineEntity?

    @Upsert
    suspend fun upsert(routine: RoutineEntity)
}

@Dao
interface StepDao {
    @Query("SELECT * FROM step WHERE task_id = :taskId ORDER BY position ASC, created_at ASC")
    fun observeForTask(taskId: String): Flow<List<StepEntity>>

    @Query("SELECT * FROM step WHERE task_id = :taskId ORDER BY position ASC, created_at ASC")
    suspend fun getForTask(taskId: String): List<StepEntity>

    @Query("SELECT * FROM step ORDER BY task_id ASC, position ASC")
    suspend fun getAll(): List<StepEntity>

    @Query("SELECT * FROM step WHERE id = :id")
    suspend fun get(id: String): StepEntity?

    @Upsert
    suspend fun upsert(step: StepEntity)

    @Query("UPDATE step SET position = :position WHERE id = :id")
    suspend fun setPosition(id: String, position: Int)

    @Query("DELETE FROM step WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM step WHERE task_id = :taskId AND id NOT IN (:keepIds)")
    suspend fun deleteForTaskExcept(taskId: String, keepIds: List<String>)

    @Query("DELETE FROM step WHERE task_id = :taskId")
    suspend fun deleteForTask(taskId: String)
}

/** A focus session row with its step runs (Room observes both tables). */
data class FocusSessionWithRuns(
    @Embedded val session: FocusSessionEntity,
    @Relation(parentColumns = ["id"], entityColumns = ["session_id"])
    val runs: List<StepRunEntity>,
)

@Dao
interface FocusSessionDao {
    @Transaction
    @Query("SELECT * FROM focus_session WHERE state != 'ENDED' ORDER BY started_at DESC LIMIT 1")
    fun observeActive(): Flow<FocusSessionWithRuns?>

    @Transaction
    @Query("SELECT * FROM focus_session WHERE task_id = :taskId AND state != 'ENDED' ORDER BY started_at DESC LIMIT 1")
    fun observeActiveForTask(taskId: String): Flow<FocusSessionWithRuns?>

    @Transaction
    @Query("SELECT * FROM focus_session WHERE task_id = :taskId AND state != 'ENDED' ORDER BY started_at DESC LIMIT 1")
    suspend fun getActiveForTask(taskId: String): FocusSessionWithRuns?

    @Transaction
    @Query("SELECT * FROM focus_session WHERE id = :id")
    suspend fun get(id: String): FocusSessionWithRuns?

    @Upsert
    suspend fun upsert(session: FocusSessionEntity)

    @Query("DELETE FROM step_run WHERE session_id = :sessionId")
    suspend fun deleteRuns(sessionId: String)

    @Insert
    suspend fun insertRuns(runs: List<StepRunEntity>)

    /**
     * Finished steps with a guess (docs/plans/TIME_BLINDNESS.md D1, §4.2): one row per DONE step with an estimate and
     * at least one DONE run, real time summed over all its runs, newest first.
     */
    @Query(
        """
        SELECT s.source AS source, s.estimate_min AS estimate_min, SUM(r.active_sec) AS active_sec,
               MAX(r.ended_at) AS ended_at
        FROM step_run r JOIN step s ON s.id = r.step_id
        WHERE s.status = 'DONE' AND s.estimate_min IS NOT NULL AND r.ended_at IS NOT NULL
        GROUP BY r.step_id
        HAVING SUM(CASE WHEN r.outcome = 'DONE' THEN 1 ELSE 0 END) > 0 AND MAX(r.ended_at) > :since
        ORDER BY ended_at DESC
        LIMIT 200
        """,
    )
    fun observeTimingRows(since: Long): Flow<List<TimingRow>>
}

/** A row of [FocusSessionDao.observeTimingRows]. */
data class TimingRow(
    val source: String,
    @ColumnInfo(name = "estimate_min") val estimateMin: Int,
    @ColumnInfo(name = "active_sec") val activeSec: Int,
    @ColumnInfo(name = "ended_at") val endedAt: Long,
)

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminder WHERE status IN ('SCHEDULED', 'SNOOZED') ORDER BY fire_at ASC")
    fun observeScheduled(): Flow<List<ReminderEntity>>

    @Query(
        "SELECT * FROM reminder WHERE task_id = :taskId AND kind = 'TASK_NUDGE' " +
            "AND status IN ('SCHEDULED', 'SNOOZED', 'FIRED') ORDER BY fire_at DESC LIMIT 1",
    )
    fun observeActiveForTask(taskId: String): Flow<ReminderEntity?>

    @Query("SELECT * FROM reminder WHERE id = :id")
    suspend fun get(id: String): ReminderEntity?

    @Upsert
    suspend fun upsert(reminder: ReminderEntity)

    @Query("UPDATE reminder SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: String, status: String)

    @Query("UPDATE reminder SET status = 'CANCELLED' WHERE task_id = :taskId AND status IN ('SCHEDULED', 'SNOOZED', 'FIRED')")
    suspend fun cancelOpenForTask(taskId: String)

    @Query("DELETE FROM reminder WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface UserTemplateDao {
    @Query("SELECT * FROM user_template ORDER BY created_at ASC")
    fun observeAll(): Flow<List<UserTemplateEntity>>

    @Query("SELECT * FROM user_template ORDER BY created_at ASC")
    suspend fun getAll(): List<UserTemplateEntity>

    @Query("SELECT * FROM user_template WHERE id = :id")
    suspend fun get(id: String): UserTemplateEntity?

    @Upsert
    suspend fun upsert(template: UserTemplateEntity)

    @Query("DELETE FROM user_template WHERE id = :id")
    suspend fun delete(id: String)

    @Query("UPDATE user_template SET use_count = use_count + 1 WHERE id = :id")
    suspend fun incrementUseCount(id: String)
}

@Dao
interface LocalStatsDao {
    @Query("SELECT * FROM local_stats WHERE id = 1")
    fun observe(): Flow<LocalStatsEntity?>

    @Query("SELECT * FROM local_stats WHERE id = 1")
    suspend fun get(): LocalStatsEntity?

    /** Creates the single row if it does not exist yet. */
    @Query("INSERT OR IGNORE INTO local_stats (id, tasks_created, tasks_completed, steps_completed, breakdowns_platform, breakdowns_local, breakdowns_none, fallbacks_to_template, make_smaller_uses, stuck_uses, focus_sessions, first_use_at) VALUES (1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, :firstUseAt)")
    suspend fun ensureRow(firstUseAt: Long)

    @Query("UPDATE local_stats SET tasks_created = tasks_created + :by WHERE id = 1")
    suspend fun addTasksCreated(by: Int)

    @Query("UPDATE local_stats SET tasks_completed = tasks_completed + :by WHERE id = 1")
    suspend fun addTasksCompleted(by: Int)

    @Query("UPDATE local_stats SET steps_completed = steps_completed + :by WHERE id = 1")
    suspend fun addStepsCompleted(by: Int)

    @Query("UPDATE local_stats SET breakdowns_platform = breakdowns_platform + :by WHERE id = 1")
    suspend fun addBreakdownsPlatform(by: Int)

    @Query("UPDATE local_stats SET breakdowns_local = breakdowns_local + :by WHERE id = 1")
    suspend fun addBreakdownsLocal(by: Int)

    @Query("UPDATE local_stats SET breakdowns_none = breakdowns_none + :by WHERE id = 1")
    suspend fun addBreakdownsNone(by: Int)

    @Query("UPDATE local_stats SET fallbacks_to_template = fallbacks_to_template + :by WHERE id = 1")
    suspend fun addFallbacksToTemplate(by: Int)

    @Query("UPDATE local_stats SET make_smaller_uses = make_smaller_uses + :by WHERE id = 1")
    suspend fun addMakeSmallerUses(by: Int)

    @Query("UPDATE local_stats SET stuck_uses = stuck_uses + :by WHERE id = 1")
    suspend fun addStuckUses(by: Int)

    @Query("UPDATE local_stats SET focus_sessions = focus_sessions + :by WHERE id = 1")
    suspend fun addFocusSessions(by: Int)
}
