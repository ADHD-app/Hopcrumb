package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.StarterRoutine
import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.model.DetailLevel
import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.model.RecurrenceRule
import app.hopcrumb.core.domain.model.Reminder
import app.hopcrumb.core.domain.model.ReminderId
import app.hopcrumb.core.domain.model.ReminderKind
import app.hopcrumb.core.domain.model.ReminderStatus
import app.hopcrumb.core.domain.model.Routine
import app.hopcrumb.core.domain.model.RoutineId
import app.hopcrumb.core.domain.model.RoutineStep
import app.hopcrumb.core.domain.model.Step
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.Task
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.IdGenerator
import app.hopcrumb.core.domain.port.LocalTimeCalculator
import app.hopcrumb.core.domain.port.NotificationScheduler
import app.hopcrumb.core.domain.port.ReminderRepository
import app.hopcrumb.core.domain.port.RoutineRepository
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TransactionRunner
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the Repeat sheet saves (docs/plans/ROUTINES.md R3). */
data class RepeatChoice(
    val days: Int,
    val everyWeeks: Int = 1,
    val reminderMinute: Int? = null,
    val autoAdvance: Boolean = false,
)

/** Reminder ids of routines: one fixed row per routine (R5). */
object RoutineReminders {
    private const val PREFIX = "routine-"
    fun idFor(routine: RoutineId) = ReminderId(PREFIX + routine.value)
    fun routineOf(id: ReminderId): RoutineId? = id.value.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX)?.let(::RoutineId)
}

/**
 * Creates today's occurrence of every routine due today that has none yet (R2, AC-V2-5-2). Idempotent: one
 * occurrence per routine and local date, however often it runs (app open, Home, a routine reminder, after a reboot or a
 * time-zone change). Missed days leave **no backlog**: only today is ever created. One instance (Koin single), so
 * concurrent callers queue on its lock.
 */
class SpawnDueOccurrences(
    private val tasks: TaskRepository,
    private val routines: RoutineRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
    private val localTime: LocalTimeCalculator,
    private val ids: IdGenerator,
) {
    private val lock = Mutex()

    /** The occurrences created now (empty when every due one exists). [only] limits it to one routine. */
    suspend operator fun invoke(only: RoutineId? = null): List<TaskId> = lock.withLock {
        val now = clock.nowMs()
        val today = localTime.epochDay(now)
        routines.getActive()
            .filter { (only == null || it.id == only) && it.rule.isDue(today) }
            .mapNotNull { routine ->
                tx.inTransaction {
                    if (tasks.findOccurrence(routine.id, today) != null) return@inTransaction null
                    val task = occurrenceOf(routine, today, now)
                    tasks.upsertTask(task)
                    tasks.replaceSteps(task.id, stepsOf(routine, task.id, now))
                    task.id
                }
            }
    }

    private fun occurrenceOf(routine: Routine, day: Long, now: EpochMs) = Task(
        id = TaskId(ids.newId()), title = routine.title, notes = routine.notes,
        status = if (routine.steps.isEmpty()) TaskStatus.INBOX else TaskStatus.READY,
        brainDumpId = null, detailLevel = DetailLevel.REGULAR, templateId = null,
        createdAt = now, updatedAt = now, lastTouchedAt = now, completedAt = null, archivedAt = null,
        routineId = routine.id, occurrenceDay = day,
    )

    private fun stepsOf(routine: Routine, taskId: TaskId, now: EpochMs) = routine.steps.mapIndexed { i, s ->
        Step(
            id = StepId(ids.newId()), taskId = taskId, position = i, text = s.text, estimateMin = s.estimateMin,
            status = StepStatus.TODO, source = s.source, editedByUser = false, parentStepId = null, createdAt = now,
            completedAt = null,
        )
    }
}

/**
 * "Repeat…" on a task (R3): the first save makes the task a routine (its title and steps become the routine's, and
 * the task itself is today's occurrence, so nothing is duplicated today). Saving again from any occurrence updates the
 * rule and copies that task's title and steps into the routine: future occurrences only (R4).
 */
class SaveRoutine(
    private val tasks: TaskRepository,
    private val routines: RoutineRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
    private val localTime: LocalTimeCalculator,
    private val ids: IdGenerator,
    private val planReminders: PlanRoutineReminders,
) {
    suspend operator fun invoke(taskId: TaskId, choice: RepeatChoice): Routine? {
        val task = tasks.getTask(taskId) ?: return null
        val now = clock.nowMs()
        val today = localTime.epochDay(now)
        val steps = StepRules.sorted(tasks.getSteps(taskId)).map { RoutineStep(it.text, it.estimateMin, it.source) }
        val existing = task.routineId?.let { routines.get(it) }
        val routine = Routine(
            id = existing?.id ?: RoutineId(ids.newId()),
            title = task.title,
            notes = task.notes,
            steps = steps,
            rule = RecurrenceRule(choice.days, choice.everyWeeks, existing?.rule?.startDay ?: today),
            reminderMinute = choice.reminderMinute?.coerceIn(0, 24 * 60 - 1),
            autoAdvance = choice.autoAdvance,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            archivedAt = null,
        )
        tx.inTransaction {
            routines.upsert(routine)
            if (task.routineId == null) tasks.upsertTask(task.copy(routineId = routine.id, occurrenceDay = today, updatedAt = now))
        }
        planReminders()
        return routine
    }
}

/** "Stop repeating" (R3): no new occurrences and no reminder; the tasks already made stay as they are. */
class StopRoutine(
    private val routines: RoutineRepository,
    private val clock: Clock,
    private val planReminders: PlanRoutineReminders,
) {
    suspend operator fun invoke(id: RoutineId) {
        val routine = routines.get(id) ?: return
        if (routine.archivedAt == null) routines.upsert(routine.copy(archivedAt = clock.nowMs(), updatedAt = clock.nowMs()))
        planReminders()
    }
}

/** Adds a starter routine (R6) and today's occurrence when it is due today. Returns the new routine's id. */
class AddStarterRoutine(
    private val routines: RoutineRepository,
    private val spawn: SpawnDueOccurrences,
    private val clock: Clock,
    private val localTime: LocalTimeCalculator,
    private val ids: IdGenerator,
    private val planReminders: PlanRoutineReminders,
) {
    suspend operator fun invoke(starter: StarterRoutine): RoutineId {
        val now = clock.nowMs()
        val routine = Routine(
            id = RoutineId(ids.newId()), title = starter.title, notes = null, steps = starter.steps,
            rule = RecurrenceRule(starter.days, 1, localTime.epochDay(now)), reminderMinute = null, autoAdvance = false,
            createdAt = now, updatedAt = now, archivedAt = null,
        )
        routines.upsert(routine)
        spawn(only = routine.id)
        planReminders()
        return routine.id
    }
}

/**
 * Plans each routine's reminder (R5): one row `routine-<id>` at the next due day's chosen time, skipping today when
 * the time has passed or today's occurrence is already done. Routines without a time, or stopped, lose theirs. Run on
 * every routine change, on app open, after boot, and after a routine reminder fires or is acted on. The time is
 * hand-picked, so quiet hours do not move it (like the daily check-in).
 */
class PlanRoutineReminders(
    private val routines: RoutineRepository,
    private val tasks: TaskRepository,
    private val reminders: ReminderRepository,
    private val scheduler: NotificationScheduler,
    private val clock: Clock,
    private val localTime: LocalTimeCalculator,
) {
    suspend operator fun invoke() {
        val now = clock.nowMs()
        val today = localTime.epochDay(now)
        val wanted = routines.getActive().filter { it.reminderMinute != null }
        val wantedIds = wanted.map { RoutineReminders.idFor(it.id) }.toSet()
        reminders.observeScheduled().first()
            .filter { it.kind == ReminderKind.ROUTINE && it.id !in wantedIds }
            .forEach { cancel(it.id) }
        for (routine in wanted) {
            val id = RoutineReminders.idFor(routine.id)
            val existing = reminders.get(id)
            val fireAt = nextFire(routine, now, today)
            if (fireAt == null) {
                existing?.let { cancel(it.id) }
                continue
            }
            if (existing != null && existing.fireAt == fireAt && existing.status == ReminderStatus.SCHEDULED) continue
            val reminder = Reminder(
                id = id, kind = ReminderKind.ROUTINE, taskId = null, fireAt = fireAt, status = ReminderStatus.SCHEDULED,
                snoozeCount = 0, createdAt = existing?.createdAt ?: now,
            )
            reminders.upsert(reminder)
            scheduler.schedule(reminder, title = routine.title, body = routine.steps.firstOrNull()?.text.orEmpty())
        }
    }

    private suspend fun nextFire(routine: Routine, now: EpochMs, today: Long): EpochMs? {
        val minute = routine.reminderMinute ?: return null
        for (offset in 0..(7 * routine.rule.everyWeeks + 7)) {
            val day = today + offset
            if (!routine.rule.isDue(day)) continue
            val at = localTime.atMinuteOfDay(now, minute, offset)
            if (at <= now) continue
            if (offset == 0 && tasks.findOccurrence(routine.id, day)?.status == TaskStatus.DONE) continue
            return at
        }
        return null
    }

    private suspend fun cancel(id: ReminderId) {
        reminders.updateStatus(id, ReminderStatus.CANCELLED)
        scheduler.cancel(id)
    }
}
