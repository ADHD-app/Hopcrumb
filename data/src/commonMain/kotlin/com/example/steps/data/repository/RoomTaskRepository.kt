package com.example.steps.data.repository

import com.example.steps.core.domain.model.EpochMs
import com.example.steps.core.domain.model.Step
import com.example.steps.core.domain.model.StepId
import com.example.steps.core.domain.model.Task
import com.example.steps.core.domain.model.TaskId
import com.example.steps.core.domain.model.TaskStatus
import com.example.steps.core.domain.port.TaskRepository
import com.example.steps.data.db.TaskDao
import com.example.steps.data.db.toDomain
import com.example.steps.data.db.toEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * S0 skeleton: task rows are real; step methods wait for the `step` table (Phase 1 item 4, data agent).
 */
class RoomTaskRepository(private val dao: TaskDao) : TaskRepository {
    override fun observeTasks(statuses: Set<TaskStatus>): Flow<List<Task>> =
        dao.observeByStatus(statuses.map { it.name }).map { rows -> rows.map { it.toDomain() } }

    override fun observeTask(id: TaskId): Flow<Task?> = dao.observe(id.value).map { it?.toDomain() }

    override suspend fun getTask(id: TaskId): Task? = dao.get(id.value)?.toDomain()

    override suspend fun upsertTask(task: Task) {
        val previous = dao.get(task.id.value)
        dao.upsert(task.toEntity(statusBeforeArchive = previous?.statusBeforeArchive))
    }

    override suspend fun insertTasks(tasks: List<Task>) = dao.upsertAll(tasks.map { it.toEntity() })

    override suspend fun deleteTask(id: TaskId) = dao.delete(id.value)

    override suspend fun archiveTask(id: TaskId, at: EpochMs) {
        val row = dao.get(id.value) ?: return
        if (row.status == TaskStatus.ARCHIVED.name) return
        dao.upsert(row.copy(status = TaskStatus.ARCHIVED.name, statusBeforeArchive = row.status, archivedAt = at, updatedAt = at))
    }

    override suspend fun bringBackTask(id: TaskId, at: EpochMs) {
        val row = dao.get(id.value) ?: return
        val previous = row.statusBeforeArchive ?: return
        dao.upsert(row.copy(status = previous, statusBeforeArchive = null, archivedAt = null, updatedAt = at, lastTouchedAt = at))
    }

    override fun observeSteps(taskId: TaskId): Flow<List<Step>> = TODO("step table: Phase 1 item 4")
    override suspend fun getSteps(taskId: TaskId): List<Step> = TODO("step table: Phase 1 item 4")
    override suspend fun upsertStep(step: Step): Unit = TODO("step table: Phase 1 item 4")
    override suspend fun replaceSteps(taskId: TaskId, steps: List<Step>): Unit = TODO("step table: Phase 1 item 4")
    override suspend fun deleteStep(id: StepId): Unit = TODO("step table: Phase 1 item 4")
}
