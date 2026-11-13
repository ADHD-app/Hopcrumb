package com.example.steps.core.domain.usecase

import com.example.steps.core.domain.model.DetailLevel
import com.example.steps.core.domain.model.EpochMs
import com.example.steps.core.domain.model.Step
import com.example.steps.core.domain.model.StepId
import com.example.steps.core.domain.model.StepSource
import com.example.steps.core.domain.model.StepStatus
import com.example.steps.core.domain.model.Task
import com.example.steps.core.domain.model.TaskId
import com.example.steps.core.domain.model.TaskStatus
import com.example.steps.core.domain.port.TaskRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ToggleStepDoneTest {
    private val taskId = TaskId("t1")
    private val repo = InMemoryTasks()
    private val toggle = ToggleStepDone(repo) { NOW }

    private fun seed(status: TaskStatus, vararg stepStatuses: StepStatus) {
        repo.tasks.value = mapOf(taskId to task(status))
        repo.steps.value = stepStatuses.mapIndexed { i, s -> step(i, s) }.associateBy { it.id }
    }

    @Test
    fun firstStepDone_movesReadyTaskToInProgress() = runTest {
        seed(TaskStatus.READY, StepStatus.TODO, StepStatus.TODO)
        toggle(taskId, StepId("s0"))
        assertEquals(StepStatus.DONE, repo.steps.value.getValue(StepId("s0")).status)
        assertEquals(NOW, repo.steps.value.getValue(StepId("s0")).completedAt)
        assertEquals(TaskStatus.IN_PROGRESS, repo.tasks.value.getValue(taskId).status)
        assertEquals(NOW, repo.tasks.value.getValue(taskId).lastTouchedAt)
    }

    @Test
    fun lastStepDone_completesTask() = runTest {
        seed(TaskStatus.IN_PROGRESS, StepStatus.DONE, StepStatus.SKIPPED)
        toggle(taskId, StepId("s1"))
        val task = repo.tasks.value.getValue(taskId)
        assertEquals(TaskStatus.DONE, task.status)
        assertEquals(NOW, task.completedAt)
    }

    @Test
    fun untickOnDoneTask_reopensAsInProgress() = runTest {
        seed(TaskStatus.DONE, StepStatus.DONE, StepStatus.DONE)
        toggle(taskId, StepId("s1"))
        assertEquals(StepStatus.TODO, repo.steps.value.getValue(StepId("s1")).status)
        val task = repo.tasks.value.getValue(taskId)
        assertEquals(TaskStatus.IN_PROGRESS, task.status)
        assertNull(task.completedAt)
    }

    @Test
    fun untickOnlyDoneStep_movesTaskBackToReady() = runTest {
        seed(TaskStatus.IN_PROGRESS, StepStatus.DONE, StepStatus.TODO)
        toggle(taskId, StepId("s0"))
        assertEquals(TaskStatus.READY, repo.tasks.value.getValue(taskId).status)
    }

    private fun task(status: TaskStatus) = Task(
        id = taskId, title = "Pay rent", notes = null, status = status, brainDumpId = null,
        detailLevel = DetailLevel.REGULAR, templateId = null, createdAt = 0, updatedAt = 0, lastTouchedAt = 0,
        completedAt = if (status == TaskStatus.DONE) 1 else null, archivedAt = null,
    )

    private fun step(position: Int, status: StepStatus) = Step(
        id = StepId("s$position"), taskId = taskId, position = position, text = "Step $position", estimateMin = 2,
        status = status, source = StepSource.MANUAL, editedByUser = false, parentStepId = null, createdAt = 0,
        completedAt = if (status == StepStatus.DONE) 1 else null,
    )

    private companion object {
        const val NOW: EpochMs = 1_000L
    }
}

/** Minimal in-memory TaskRepository for use-case tests. `:core:testing` will hold the shared fakes. */
private class InMemoryTasks : TaskRepository {
    val tasks = MutableStateFlow<Map<TaskId, Task>>(emptyMap())
    val steps = MutableStateFlow<Map<StepId, Step>>(emptyMap())

    override fun observeTasks(statuses: Set<TaskStatus>): Flow<List<Task>> =
        tasks.map { m -> m.values.filter { it.status in statuses } }
    override fun observeTask(id: TaskId): Flow<Task?> = tasks.map { it[id] }
    override fun observeSteps(taskId: TaskId): Flow<List<Step>> =
        steps.map { m -> m.values.filter { it.taskId == taskId }.sortedBy { it.position } }
    override suspend fun getTask(id: TaskId): Task? = tasks.value[id]
    override suspend fun getSteps(taskId: TaskId): List<Step> =
        steps.value.values.filter { it.taskId == taskId }.sortedBy { it.position }
    override suspend fun upsertTask(task: Task) { tasks.value += task.id to task }
    override suspend fun insertTasks(tasks: List<Task>) = tasks.forEach { upsertTask(it) }
    override suspend fun deleteTask(id: TaskId) { tasks.value -= id }
    override suspend fun archiveTask(id: TaskId, at: EpochMs) = error("not used")
    override suspend fun bringBackTask(id: TaskId, at: EpochMs) = error("not used")
    override suspend fun upsertStep(step: Step) { steps.value += step.id to step }
    override suspend fun replaceSteps(taskId: TaskId, steps: List<Step>) = error("not used")
    override suspend fun deleteStep(id: StepId) { steps.value -= id }
}
