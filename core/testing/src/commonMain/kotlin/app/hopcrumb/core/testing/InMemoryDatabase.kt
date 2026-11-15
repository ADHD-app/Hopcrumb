package app.hopcrumb.core.testing

import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.BrainDump
import app.hopcrumb.core.domain.model.BrainDumpId
import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.model.FocusSession
import app.hopcrumb.core.domain.model.FocusSessionId
import app.hopcrumb.core.domain.model.LocalStats
import app.hopcrumb.core.domain.model.Reminder
import app.hopcrumb.core.domain.model.ReminderId
import app.hopcrumb.core.domain.model.Settings
import app.hopcrumb.core.domain.model.Step
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.Task
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.model.Template
import app.hopcrumb.core.domain.model.TemplateId
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Shared state behind the in-memory repositories, so cascades behave like the Room schema (plan §5.2): deleting a
 * task deletes its steps, sessions and reminders; deleting a dump keeps its tasks (their `brainDumpId` becomes null).
 * Every table is a [MutableStateFlow] of an insertion-ordered map, so tests can seed and inspect state directly.
 */
class InMemoryDatabase(firstUseAt: EpochMs = 0L) {
    val tasks = MutableStateFlow<Map<TaskId, Task>>(emptyMap())
    val statusBeforeArchive = MutableStateFlow<Map<TaskId, TaskStatus>>(emptyMap())
    val steps = MutableStateFlow<Map<StepId, Step>>(emptyMap())
    val dumps = MutableStateFlow<Map<BrainDumpId, BrainDump>>(emptyMap())
    val sessions = MutableStateFlow<Map<FocusSessionId, FocusSession>>(emptyMap())
    val reminders = MutableStateFlow<Map<ReminderId, Reminder>>(emptyMap())
    val userTemplates = MutableStateFlow<Map<TemplateId, Template>>(emptyMap())
    val routines = MutableStateFlow<Map<app.hopcrumb.core.domain.model.RoutineId, app.hopcrumb.core.domain.model.Routine>>(emptyMap())
    val settings = MutableStateFlow(Settings())
    val stats = MutableStateFlow(emptyStats(firstUseAt))

    /** Number of writes per table name, for "nothing was written" assertions. */
    val writes = MutableStateFlow<Map<String, Int>>(emptyMap())

    internal fun countWrite(table: String) {
        writes.value = writes.value + (table to (writes.value[table] ?: 0) + 1)
    }

    /** Seeds a task with its steps (positions are taken as given). */
    fun seed(task: Task, steps: List<Step> = emptyList()) {
        tasks.value = tasks.value + (task.id to task)
        this.steps.value = this.steps.value + steps.associateBy { it.id }
    }

    fun stepsOf(taskId: TaskId): List<Step> = steps.value.values.filter { it.taskId == taskId }.sortedBy { it.position }

    fun task(id: TaskId): Task = tasks.value.getValue(id)

    /** Wipes everything except what "Delete all my data" keeps (nothing here: purchases and models live elsewhere). */
    fun clear(firstUseAt: EpochMs = 0L) {
        tasks.value = emptyMap()
        routines.value = emptyMap()
        statusBeforeArchive.value = emptyMap()
        steps.value = emptyMap()
        dumps.value = emptyMap()
        sessions.value = emptyMap()
        reminders.value = emptyMap()
        userTemplates.value = emptyMap()
        settings.value = Settings()
        stats.value = emptyStats(firstUseAt)
    }

    /** Every table's contents at one instant; see [snapshot] / [restore] (used by [FakeTransactionRunner] rollback). */
    data class Snapshot(
        val tasks: Map<TaskId, Task>,
        val statusBeforeArchive: Map<TaskId, TaskStatus>,
        val steps: Map<StepId, Step>,
        val dumps: Map<BrainDumpId, BrainDump>,
        val sessions: Map<FocusSessionId, FocusSession>,
        val reminders: Map<ReminderId, Reminder>,
        val userTemplates: Map<TemplateId, Template>,
        val settings: Settings,
        val stats: LocalStats,
    )

    fun snapshot(): Snapshot = Snapshot(
        tasks.value, statusBeforeArchive.value, steps.value, dumps.value, sessions.value, reminders.value,
        userTemplates.value, settings.value, stats.value,
    )

    fun restore(snapshot: Snapshot) {
        tasks.value = snapshot.tasks
        statusBeforeArchive.value = snapshot.statusBeforeArchive
        steps.value = snapshot.steps
        dumps.value = snapshot.dumps
        sessions.value = snapshot.sessions
        reminders.value = snapshot.reminders
        userTemplates.value = snapshot.userTemplates
        settings.value = snapshot.settings
        stats.value = snapshot.stats
    }

    companion object {
        fun emptyStats(firstUseAt: EpochMs) = LocalStats(
            tasksCreated = 0, tasksCompleted = 0, stepsCompleted = 0,
            breakdownsByTier = AiTier.entries.associateWith { 0 }, fallbacksToTemplate = 0, makeSmallerUses = 0,
            stuckUses = 0, focusSessions = 0, firstUseAt = firstUseAt,
        )
    }
}
