package com.example.steps.data.db

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

/** DAOs are `suspend` or `Flow` only (plan §5.2). */
@Dao
interface TaskDao {
    @Query("SELECT * FROM task WHERE status IN (:statuses) ORDER BY last_touched_at DESC")
    fun observeByStatus(statuses: List<String>): Flow<List<TaskEntity>>

    @Query("SELECT * FROM task WHERE id = :id")
    fun observe(id: String): Flow<TaskEntity?>

    @Query("SELECT * FROM task WHERE id = :id")
    suspend fun get(id: String): TaskEntity?

    @Query("SELECT COUNT(*) FROM task")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(task: TaskEntity)

    @Upsert
    suspend fun upsertAll(tasks: List<TaskEntity>)

    @Query("DELETE FROM task WHERE id = :id")
    suspend fun delete(id: String)
}
