package com.example.steps.data.db

import androidx.room3.Room
import com.example.steps.core.domain.model.DetailLevel
import com.example.steps.core.domain.model.Task
import com.example.steps.core.domain.model.TaskId
import com.example.steps.core.domain.model.TaskStatus
import com.example.steps.data.repository.RoomTaskRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class TaskDaoTest {
    private val db = Room.inMemoryDatabaseBuilder<AppDatabase>().buildSteps(Dispatchers.IO)
    private val repo = RoomTaskRepository(db.taskDao())

    @AfterTest
    fun close() = db.close()

    @Test
    fun upsertAndObserve_roundTripsTask() = runTest {
        repo.upsertTask(task("a", TaskStatus.INBOX, touched = 1))
        repo.upsertTask(task("b", TaskStatus.READY, touched = 2))

        val open = repo.observeTasks(setOf(TaskStatus.INBOX, TaskStatus.READY)).first()
        assertEquals(listOf("b", "a"), open.map { it.id.value })
        assertEquals(task("a", TaskStatus.INBOX, touched = 1), repo.getTask(TaskId("a")))
    }

    @Test
    fun archiveThenBringBack_restoresPreviousStatus() = runTest {
        repo.upsertTask(task("a", TaskStatus.IN_PROGRESS, touched = 1))
        repo.archiveTask(TaskId("a"), at = 5)
        assertEquals(TaskStatus.ARCHIVED, repo.getTask(TaskId("a"))?.status)
        repo.bringBackTask(TaskId("a"), at = 6)
        assertEquals(TaskStatus.IN_PROGRESS, repo.getTask(TaskId("a"))?.status)
    }

    private fun task(id: String, status: TaskStatus, touched: Long) = Task(
        id = TaskId(id), title = "Task $id", notes = null, status = status, brainDumpId = null,
        detailLevel = DetailLevel.REGULAR, templateId = null, createdAt = 0, updatedAt = 0,
        lastTouchedAt = touched, completedAt = null, archivedAt = null,
    )
}
