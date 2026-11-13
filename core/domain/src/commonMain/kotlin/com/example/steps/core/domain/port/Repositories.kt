package com.example.steps.core.domain.port

import com.example.steps.core.domain.model.AiTier
import com.example.steps.core.domain.model.BrainDump
import com.example.steps.core.domain.model.BrainDumpId
import com.example.steps.core.domain.model.EpochMs
import com.example.steps.core.domain.model.FocusSession
import com.example.steps.core.domain.model.FocusSessionId
import com.example.steps.core.domain.model.InputMethod
import com.example.steps.core.domain.model.LocalStats
import com.example.steps.core.domain.model.Reminder
import com.example.steps.core.domain.model.ReminderId
import com.example.steps.core.domain.model.ReminderStatus
import com.example.steps.core.domain.model.Settings
import com.example.steps.core.domain.model.Step
import com.example.steps.core.domain.model.StepId
import com.example.steps.core.domain.model.Task
import com.example.steps.core.domain.model.TaskId
import com.example.steps.core.domain.model.TaskStatus
import com.example.steps.core.domain.model.Template
import com.example.steps.core.domain.model.TemplateId
import kotlinx.coroutines.flow.Flow

// Repository ports, implemented in :data. Observation is a cold Flow (Room / DataStore backed);
// writes are suspend functions. Multi-row writes are one transaction.

interface TaskRepository {
    /** Tasks with the given statuses, most recently touched first. */
    fun observeTasks(statuses: Set<TaskStatus> = TaskStatus.entries.toSet()): Flow<List<Task>>
    fun observeTask(id: TaskId): Flow<Task?>

    /** Steps of a task ordered by position. */
    fun observeSteps(taskId: TaskId): Flow<List<Step>>
    suspend fun getTask(id: TaskId): Task?
    suspend fun getSteps(taskId: TaskId): List<Step>

    suspend fun upsertTask(task: Task)

    /** Inserts all tasks in one transaction (D2 "Save n tasks"). */
    suspend fun insertTasks(tasks: List<Task>)

    /** Deletes the task and, by cascade, its steps, sessions and reminders. */
    suspend fun deleteTask(id: TaskId)

    /** "Let go": remembers the current status so [bringBackTask] can restore it. */
    suspend fun archiveTask(id: TaskId, at: EpochMs)

    /** Undo / "Bring back": restores the status the task had before [archiveTask]. */
    suspend fun bringBackTask(id: TaskId, at: EpochMs)

    suspend fun upsertStep(step: Step)

    /** Writes the task's whole step list in one transaction, rewriting positions densely from 0. */
    suspend fun replaceSteps(taskId: TaskId, steps: List<Step>)
    suspend fun deleteStep(id: StepId)
}

interface BrainDumpRepository {
    /** The single DRAFT dump (AC-F2-3), or null. */
    fun observeDraft(): Flow<BrainDump?>
    suspend fun getDraft(): BrainDump?

    /** Creates or updates the single DRAFT row. Callers debounce (300 ms). */
    suspend fun saveDraft(rawText: String, inputMethod: InputMethod, at: EpochMs): BrainDump
    suspend fun upsert(dump: BrainDump)
    suspend fun get(id: BrainDumpId): BrainDump?
    fun observeAll(): Flow<List<BrainDump>>

    /** Deleting a dump keeps its tasks (their brainDumpId becomes null). */
    suspend fun delete(id: BrainDumpId)
}

interface FocusSessionRepository {
    /** The session with state != ENDED, if any (at most one per task, one app-wide in practice). */
    fun observeActive(): Flow<FocusSession?>
    fun observeActive(taskId: TaskId): Flow<FocusSession?>
    suspend fun getActive(taskId: TaskId): FocusSession?
    suspend fun get(id: FocusSessionId): FocusSession?

    /** Writes the session and its step runs in one transaction. */
    suspend fun upsert(session: FocusSession)
}

interface ReminderRepository {
    fun observeScheduled(): Flow<List<Reminder>>

    /** The active TASK_NUDGE of a task (at most one). */
    fun observeForTask(taskId: TaskId): Flow<Reminder?>
    suspend fun get(id: ReminderId): Reminder?
    suspend fun upsert(reminder: Reminder)
    suspend fun updateStatus(id: ReminderId, status: ReminderStatus)

    /** Marks every open reminder of the task CANCELLED (task done, let go, or reminder replaced). */
    suspend fun cancelForTask(taskId: TaskId)
    suspend fun delete(id: ReminderId)
}

interface TemplateRepository {
    /** Built-in templates (Kotlin constants) merged with user templates (rows). */
    fun observeAll(): Flow<List<Template>>
    suspend fun get(id: TemplateId): Template?
    suspend fun saveUserTemplate(template: Template)
    suspend fun deleteUserTemplate(id: TemplateId)
    suspend fun incrementUseCount(id: TemplateId)
}

interface SettingsRepository {
    val settings: Flow<Settings>

    /** Atomic read-modify-write of the settings file. */
    suspend fun update(transform: (Settings) -> Settings)
}

interface StatsRepository {
    fun observe(): Flow<LocalStats>
    suspend fun increment(counter: StatCounter, by: Int = 1)
    suspend fun recordBreakdown(tier: AiTier, fellBackToTemplate: Boolean)
}

enum class StatCounter {
    TASKS_CREATED, TASKS_COMPLETED, STEPS_COMPLETED, MAKE_SMALLER_USES, STUCK_USES, FOCUS_SESSIONS,
}

/** Deletes every row and file the app owns ("Delete all my data"). [:data] */
fun interface DataEraser {
    suspend fun deleteAll()
}
