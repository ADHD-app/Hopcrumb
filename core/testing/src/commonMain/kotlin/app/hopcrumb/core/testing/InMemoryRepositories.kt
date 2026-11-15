package app.hopcrumb.core.testing

import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.BrainDump
import app.hopcrumb.core.domain.model.BrainDumpId
import app.hopcrumb.core.domain.model.BrainDumpStatus
import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.model.FocusSession
import app.hopcrumb.core.domain.model.FocusSessionId
import app.hopcrumb.core.domain.model.FocusSessionState
import app.hopcrumb.core.domain.model.InputMethod
import app.hopcrumb.core.domain.model.LocalStats
import app.hopcrumb.core.domain.model.Reminder
import app.hopcrumb.core.domain.model.ReminderId
import app.hopcrumb.core.domain.model.ReminderKind
import app.hopcrumb.core.domain.model.ReminderStatus
import app.hopcrumb.core.domain.model.Settings
import app.hopcrumb.core.domain.model.Step
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.Task
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.model.Template
import app.hopcrumb.core.domain.model.TemplateId
import app.hopcrumb.core.domain.model.TemplateOrigin
import app.hopcrumb.core.domain.port.BrainDumpRepository
import app.hopcrumb.core.domain.port.DataEraser
import app.hopcrumb.core.domain.port.FocusSessionRepository
import app.hopcrumb.core.domain.port.IdGenerator
import app.hopcrumb.core.domain.port.ReminderRepository
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.port.StatCounter
import app.hopcrumb.core.domain.port.StatsRepository
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TemplateRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

private val OPEN_REMINDER = setOf(ReminderStatus.SCHEDULED, ReminderStatus.SNOOZED)

/** In-memory [TaskRepository] with the Room semantics of plan §5.2 (cascade delete, dense positions, archive memory). */
class InMemoryTaskRepository(val db: InMemoryDatabase = InMemoryDatabase()) : TaskRepository {
    override fun observeTasks(statuses: Set<TaskStatus>): Flow<List<Task>> = db.tasks.map { m ->
        m.values.filter { it.status in statuses }.sortedByDescending { it.lastTouchedAt }
    }.distinctUntilChanged()

    override fun observeTask(id: TaskId): Flow<Task?> = db.tasks.map { it[id] }.distinctUntilChanged()

    override fun observeSteps(taskId: TaskId): Flow<List<Step>> =
        db.steps.map { m -> m.values.filter { it.taskId == taskId }.sortedBy { it.position } }.distinctUntilChanged()

    override suspend fun getTask(id: TaskId): Task? = db.tasks.value[id]

    override suspend fun getSteps(taskId: TaskId): List<Step> = db.stepsOf(taskId)

    override suspend fun upsertTask(task: Task) {
        db.countWrite("task")
        db.tasks.update { it + (task.id to task) }
    }

    override suspend fun insertTasks(tasks: List<Task>) {
        db.countWrite("task")
        db.tasks.update { m -> m + tasks.associateBy { it.id } }
    }

    override suspend fun deleteTask(id: TaskId) {
        db.countWrite("task")
        db.tasks.update { it - id }
        db.statusBeforeArchive.update { it - id }
        db.steps.update { m -> m.filterValues { it.taskId != id } }
        db.sessions.update { m -> m.filterValues { it.taskId != id } }
        db.reminders.update { m -> m.filterValues { it.taskId != id } }
    }

    override suspend fun archiveTask(id: TaskId, at: EpochMs) {
        val task = db.tasks.value[id] ?: return
        if (task.status == TaskStatus.ARCHIVED) return
        db.statusBeforeArchive.update { it + (id to task.status) }
        upsertTask(task.copy(status = TaskStatus.ARCHIVED, archivedAt = at, updatedAt = at))
    }

    override suspend fun bringBackTask(id: TaskId, at: EpochMs) {
        val task = db.tasks.value[id] ?: return
        if (task.status != TaskStatus.ARCHIVED) return
        val previous = db.statusBeforeArchive.value[id] ?: TaskStatus.INBOX
        db.statusBeforeArchive.update { it - id }
        upsertTask(task.copy(status = previous, archivedAt = null, updatedAt = at, lastTouchedAt = at))
    }

    override suspend fun upsertStep(step: Step) {
        db.countWrite("step")
        db.steps.update { it + (step.id to step) }
    }

    override suspend fun replaceSteps(taskId: TaskId, steps: List<Step>) {
        db.countWrite("step")
        val dense = steps.mapIndexed { i, s -> s.copy(taskId = taskId, position = i) }
        db.steps.update { m -> m.filterValues { it.taskId != taskId } + dense.associateBy { it.id } }
    }

    override suspend fun findOccurrence(routineId: app.hopcrumb.core.domain.model.RoutineId, day: Long): Task? =
        db.tasks.value.values.firstOrNull { it.routineId == routineId && it.occurrenceDay == day }

    override suspend fun deleteStep(id: StepId) {
        db.countWrite("step")
        val removed = db.steps.value[id] ?: return
        db.steps.update { m ->
            val rest = (m - id).values.filter { it.taskId == removed.taskId }.sortedBy { it.position }
                .mapIndexed { i, s -> s.copy(position = i) }
            (m - id) + rest.associateBy { it.id }
        }
    }
}

class InMemoryBrainDumpRepository(
    val db: InMemoryDatabase = InMemoryDatabase(),
    private val ids: IdGenerator = FakeIdGenerator("dump"),
) : BrainDumpRepository {
    override fun observeDraft(): Flow<BrainDump?> = db.dumps.map { m -> m.values.firstOrNull { it.status == BrainDumpStatus.DRAFT } }
        .distinctUntilChanged()

    override suspend fun getDraft(): BrainDump? = db.dumps.value.values.firstOrNull { it.status == BrainDumpStatus.DRAFT }

    override suspend fun saveDraft(rawText: String, inputMethod: InputMethod, at: EpochMs): BrainDump {
        val dump = getDraft()?.copy(rawText = rawText, inputMethod = inputMethod)
            ?: BrainDump(BrainDumpId(ids.newId()), rawText, inputMethod, BrainDumpStatus.DRAFT, null, at, null)
        upsert(dump)
        return dump
    }

    override suspend fun upsert(dump: BrainDump) {
        db.countWrite("brain_dump")
        db.dumps.update { it + (dump.id to dump) }
    }

    override suspend fun get(id: BrainDumpId): BrainDump? = db.dumps.value[id]

    override fun observeAll(): Flow<List<BrainDump>> = db.dumps.map { it.values.sortedByDescending { d -> d.createdAt } }

    override suspend fun delete(id: BrainDumpId) {
        db.countWrite("brain_dump")
        db.dumps.update { it - id }
        db.tasks.update { m -> m.mapValues { (_, t) -> if (t.brainDumpId == id) t.copy(brainDumpId = null) else t } }
    }
}

class InMemoryFocusSessionRepository(val db: InMemoryDatabase = InMemoryDatabase()) : FocusSessionRepository {
    override fun observeActive(): Flow<FocusSession?> =
        db.sessions.map { m -> m.values.lastOrNull { it.state != FocusSessionState.ENDED } }.distinctUntilChanged()

    override fun observeActive(taskId: TaskId): Flow<FocusSession?> =
        db.sessions.map { m -> m.values.lastOrNull { it.taskId == taskId && it.state != FocusSessionState.ENDED } }
            .distinctUntilChanged()

    override suspend fun getActive(taskId: TaskId): FocusSession? =
        db.sessions.value.values.lastOrNull { it.taskId == taskId && it.state != FocusSessionState.ENDED }

    override suspend fun get(id: FocusSessionId): FocusSession? = db.sessions.value[id]

    override suspend fun upsert(session: FocusSession) {
        db.countWrite("focus_session")
        db.sessions.update { it + (session.id to session) }
    }

    /** Test helper: every non-ENDED session, to assert the one-per-task rule. */
    fun activeSessions(): List<FocusSession> = db.sessions.value.values.filter { it.state != FocusSessionState.ENDED }
}

class InMemoryReminderRepository(val db: InMemoryDatabase = InMemoryDatabase()) : ReminderRepository {
    override fun observeScheduled(): Flow<List<Reminder>> =
        db.reminders.map { m -> m.values.filter { it.status in OPEN_REMINDER }.sortedBy { it.fireAt } }.distinctUntilChanged()

    override fun observeForTask(taskId: TaskId): Flow<Reminder?> = db.reminders.map { m ->
        m.values.lastOrNull { it.taskId == taskId && it.kind == ReminderKind.TASK_NUDGE && it.status in OPEN_REMINDER }
    }.distinctUntilChanged()

    override suspend fun get(id: ReminderId): Reminder? = db.reminders.value[id]

    override suspend fun upsert(reminder: Reminder) {
        db.countWrite("reminder")
        db.reminders.update { it + (reminder.id to reminder) }
    }

    override suspend fun updateStatus(id: ReminderId, status: ReminderStatus) {
        db.countWrite("reminder")
        db.reminders.update { m -> m[id]?.let { m + (id to it.copy(status = status)) } ?: m }
    }

    override suspend fun cancelForTask(taskId: TaskId) {
        db.countWrite("reminder")
        db.reminders.update { m ->
            m.mapValues { (_, r) -> if (r.taskId == taskId && r.status in OPEN_REMINDER) r.copy(status = ReminderStatus.CANCELLED) else r }
        }
    }

    override suspend fun delete(id: ReminderId) {
        db.countWrite("reminder")
        db.reminders.update { it - id }
    }
}

/** Built-ins (constructor, list order = table order) merged with user templates (rows), like `:data`. */
class InMemoryTemplateRepository(
    val db: InMemoryDatabase = InMemoryDatabase(),
    builtIns: List<Template> = Fixtures.builtInTemplates(),
) : TemplateRepository {
    private val builtIns = MutableStateFlow(builtIns)

    override fun observeAll(): Flow<List<Template>> =
        combine(builtIns, db.userTemplates) { b, u -> b + u.values.sortedBy { it.createdAt } }

    override suspend fun get(id: TemplateId): Template? =
        builtIns.value.firstOrNull { it.id == id } ?: db.userTemplates.value[id]

    override suspend fun saveUserTemplate(template: Template) {
        db.countWrite("user_template")
        db.userTemplates.update { it + (template.id to template.copy(origin = TemplateOrigin.USER)) }
    }

    override suspend fun deleteUserTemplate(id: TemplateId) {
        db.countWrite("user_template")
        db.userTemplates.update { it - id }
    }

    override suspend fun incrementUseCount(id: TemplateId) {
        builtIns.update { list -> list.map { if (it.id == id) it.copy(useCount = it.useCount + 1) else it } }
        db.userTemplates.update { m -> m[id]?.let { m + (id to it.copy(useCount = it.useCount + 1)) } ?: m }
    }
}

class InMemorySettingsRepository(val db: InMemoryDatabase = InMemoryDatabase()) : SettingsRepository {
    override val settings: Flow<Settings> = db.settings

    override suspend fun update(transform: (Settings) -> Settings) {
        db.settings.update(transform)
    }

    /** Test helper: the current value without collecting. */
    val current: Settings get() = db.settings.value
}

/**
 * In-memory [StatsRepository]. With a [tx] runner, every increment made outside a transaction is recorded in
 * [incrementsOutsideTransaction], so tests can assert "row change + counter" commit together.
 */
class InMemoryStatsRepository(
    val db: InMemoryDatabase = InMemoryDatabase(),
    private val tx: FakeTransactionRunner? = null,
) : StatsRepository {
    val incrementsOutsideTransaction = mutableListOf<StatCounter>()

    override fun observe(): Flow<LocalStats> = db.stats

    override suspend fun increment(counter: StatCounter, by: Int) {
        if (tx != null && !tx.inTransaction) incrementsOutsideTransaction += counter
        db.stats.update { s ->
            when (counter) {
                StatCounter.TASKS_CREATED -> s.copy(tasksCreated = s.tasksCreated + by)
                StatCounter.TASKS_COMPLETED -> s.copy(tasksCompleted = s.tasksCompleted + by)
                StatCounter.STEPS_COMPLETED -> s.copy(stepsCompleted = s.stepsCompleted + by)
                StatCounter.MAKE_SMALLER_USES -> s.copy(makeSmallerUses = s.makeSmallerUses + by)
                StatCounter.STUCK_USES -> s.copy(stuckUses = s.stuckUses + by)
                StatCounter.FOCUS_SESSIONS -> s.copy(focusSessions = s.focusSessions + by)
            }
        }
    }

    override suspend fun recordBreakdown(tier: AiTier, fellBackToTemplate: Boolean) {
        db.stats.update { s ->
            s.copy(
                breakdownsByTier = s.breakdownsByTier + (tier to (s.breakdownsByTier[tier] ?: 0) + 1),
                fallbacksToTemplate = s.fallbacksToTemplate + if (fellBackToTemplate) 1 else 0,
            )
        }
    }

    val current: LocalStats get() = db.stats.value
}

/**
 * Clears the whole [InMemoryDatabase] and records the call. With a [deviceState] it also resets the device state except
 * the Plus purchase cache, the model record and the AI crash guards (the approved `DeleteAllData` semantics).
 */
class FakeDataEraser(
    private val db: InMemoryDatabase,
    private val deviceState: InMemoryDeviceStateRepository? = null,
) : DataEraser {
    var calls: Int = 0
        private set

    override suspend fun deleteAll() {
        calls++
        db.clear(db.stats.value.firstUseAt)
        deviceState?.resetKeepingDeviceFacts()
    }
}

/** In-memory [app.hopcrumb.core.domain.port.RoutineRepository] (docs/plans/ROUTINES.md). */
class InMemoryRoutineRepository(val db: InMemoryDatabase = InMemoryDatabase()) : app.hopcrumb.core.domain.port.RoutineRepository {
    override fun observeActive(): Flow<List<app.hopcrumb.core.domain.model.Routine>> =
        db.routines.map { m -> m.values.filter { it.archivedAt == null }.sortedBy { it.createdAt } }.distinctUntilChanged()

    override suspend fun getActive() = db.routines.value.values.filter { it.archivedAt == null }.sortedBy { it.createdAt }
    override suspend fun get(id: app.hopcrumb.core.domain.model.RoutineId) = db.routines.value[id]
    override suspend fun getAll() = db.routines.value.values.sortedBy { it.createdAt }

    override suspend fun upsert(routine: app.hopcrumb.core.domain.model.Routine) {
        db.countWrite("routine")
        db.routines.update { it + (routine.id to routine) }
    }
}
