package app.hopcrumb.core.domain.port

import app.hopcrumb.core.domain.model.AiGuards
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.BrainDump
import app.hopcrumb.core.domain.model.BrainDumpId
import app.hopcrumb.core.domain.model.DeviceState
import app.hopcrumb.core.domain.model.Entitlement
import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.model.LocalModel
import app.hopcrumb.core.domain.model.FocusSession
import app.hopcrumb.core.domain.model.FocusSessionId
import app.hopcrumb.core.domain.model.InputMethod
import app.hopcrumb.core.domain.model.LocalStats
import app.hopcrumb.core.domain.model.Reminder
import app.hopcrumb.core.domain.model.Routine
import app.hopcrumb.core.domain.model.RoutineId
import app.hopcrumb.core.domain.model.ReminderId
import app.hopcrumb.core.domain.model.ReminderStatus
import app.hopcrumb.core.domain.model.Settings
import app.hopcrumb.core.domain.model.Step
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.Task
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.model.Template
import app.hopcrumb.core.domain.model.TemplateId
import app.hopcrumb.core.domain.model.TimingSample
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

    /** The occurrence of [routineId] for local date [day] (docs/plans/ROUTINES.md R2), or null. */
    suspend fun findOccurrence(routineId: RoutineId, day: Long): Task?
}

/** Routines (docs/plans/ROUTINES.md R1). Occurrences are ordinary tasks in [TaskRepository]. */
interface RoutineRepository {
    /** Routines not stopped, oldest first. */
    fun observeActive(): Flow<List<Routine>>
    suspend fun getActive(): List<Routine>
    suspend fun get(id: RoutineId): Routine?
    suspend fun upsert(routine: Routine)

    /** Every routine, stopped ones included (export). */
    suspend fun getAll(): List<Routine>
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

/**
 * Finished steps with a guess, for learning estimates (docs/plans/TIME_BLINDNESS.md D1, D4). [:data] reads them from
 * `step_run` joined with `step`, newest first, at most 200.
 */
interface TimingRepository {
    /** Samples whose last run ended after [since] (0 = all). Re-emits when a run or step changes. */
    fun observeSamples(since: EpochMs): Flow<List<TimingSample>>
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

/**
 * Deletes every row and file the app owns ("Delete all my data", AC-F11-5). Keeps the Plus purchase cache, the
 * downloaded-model record and the AI crash guards of [DeviceState]. [:data]
 */
fun interface DataEraser {
    suspend fun deleteAll()
}

/**
 * Device-local state (`device_state.preferences_pb`, plan §5.3): entitlement cache, local model record, AI guards,
 * permission-prompt flags and the session count. Lets `:ai:core` and `:platform` use it without depending on `:data`.
 * [:data DataStoreDeviceStateRepository]
 */
interface DeviceStateRepository {
    val state: Flow<DeviceState>

    /** Atomic read-modify-write of the device-state file. */
    suspend fun update(transform: (DeviceState) -> DeviceState)

    suspend fun setEntitlement(entitlement: Entitlement) = update { it.copy(entitlement = entitlement) }
    suspend fun setLocalModel(localModel: LocalModel) = update { it.copy(localModel = localModel) }
    suspend fun updateAiGuards(transform: (AiGuards) -> AiGuards) = update { it.copy(aiGuards = transform(it.aiGuards)) }

    /** Increments [DeviceState.sessionCount] and returns the new value. */
    suspend fun incrementSessionCount(): Int
}
