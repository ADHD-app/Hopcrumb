package app.hopcrumb.data.repository

import androidx.room3.withWriteTransaction
import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.model.Step
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.Task
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.data.db.AppDatabase
import app.hopcrumb.data.db.toDomain
import app.hopcrumb.data.db.toEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Tasks and steps. Multi-row writes run in one transaction; step positions are rewritten densely from 0 by
 * [replaceSteps] and [deleteStep]. Counters are not touched here: use cases call `StatsRepository.increment`, inside
 * [RoomTransactionRunner.inTransaction] when the counter must commit together with the change.
 */
internal class RoomTaskRepository(private val db: AppDatabase) : TaskRepository {
    private val tasks = db.taskDao()
    private val steps = db.stepDao()

    override fun observeTasks(statuses: Set<TaskStatus>): Flow<List<Task>> =
        tasks.observeByStatus(statuses.map { it.name }).map { rows -> rows.map { it.toDomain() } }

    override fun observeTask(id: TaskId): Flow<Task?> = tasks.observe(id.value).map { it?.toDomain() }

    override fun observeSteps(taskId: TaskId): Flow<List<Step>> =
        steps.observeForTask(taskId.value).map { rows -> rows.map { it.toDomain() } }

    override suspend fun getTask(id: TaskId): Task? = tasks.get(id.value)?.toDomain()

    override suspend fun findOccurrence(routineId: app.hopcrumb.core.domain.model.RoutineId, day: Long): Task? =
        tasks.findOccurrence(routineId.value, day)?.toDomain()

    override suspend fun getSteps(taskId: TaskId): List<Step> = steps.getForTask(taskId.value).map { it.toDomain() }

    override suspend fun upsertTask(task: Task) = db.withWriteTransaction { writeTask(task) }

    override suspend fun insertTasks(tasks: List<Task>) = db.withWriteTransaction { tasks.forEach { writeTask(it) } }

    /** Must run inside a write transaction. */
    private suspend fun writeTask(task: Task) {
        val previous = tasks.get(task.id.value)
        val before = when {
            task.status != TaskStatus.ARCHIVED -> null
            previous == null -> null
            previous.status == TaskStatus.ARCHIVED.name -> previous.statusBeforeArchive
            else -> previous.status
        }
        tasks.upsert(task.toEntity(statusBeforeArchive = before))
    }

    override suspend fun deleteTask(id: TaskId) = tasks.delete(id.value)

    override suspend fun archiveTask(id: TaskId, at: EpochMs) = db.withWriteTransaction {
        val row = tasks.get(id.value) ?: return@withWriteTransaction
        if (row.status == TaskStatus.ARCHIVED.name) return@withWriteTransaction
        tasks.upsert(
            row.copy(status = TaskStatus.ARCHIVED.name, statusBeforeArchive = row.status, archivedAt = at, updatedAt = at),
        )
    }

    override suspend fun bringBackTask(id: TaskId, at: EpochMs) = db.withWriteTransaction {
        val row = tasks.get(id.value) ?: return@withWriteTransaction
        if (row.status != TaskStatus.ARCHIVED.name) return@withWriteTransaction
        val previous = row.statusBeforeArchive ?: TaskStatus.INBOX.name
        tasks.upsert(
            row.copy(status = previous, statusBeforeArchive = null, archivedAt = null, updatedAt = at, lastTouchedAt = at),
        )
    }

    override suspend fun upsertStep(step: Step) = steps.upsert(step.toEntity())

    override suspend fun replaceSteps(taskId: TaskId, steps: List<Step>) = db.withWriteTransaction {
        val rows = steps.mapIndexed { index, step -> step.toEntity().copy(taskId = taskId.value, position = index) }
        if (rows.isEmpty()) {
            this@RoomTaskRepository.steps.deleteForTask(taskId.value)
        } else {
            this@RoomTaskRepository.steps.deleteForTaskExcept(taskId.value, rows.map { it.id })
        }
        rows.forEach { this@RoomTaskRepository.steps.upsert(it) }
    }

    override suspend fun deleteStep(id: StepId) = db.withWriteTransaction {
        val row = steps.get(id.value) ?: return@withWriteTransaction
        steps.delete(id.value)
        renumber(row.taskId)
    }

    /** Rewrites the task's positions densely from 0, keeping their order. Must run inside a write transaction. */
    private suspend fun renumber(taskId: String) {
        steps.getForTask(taskId).forEachIndexed { index, row ->
            if (row.position != index) steps.setPosition(row.id, index)
        }
    }
}
