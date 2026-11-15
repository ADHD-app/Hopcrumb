package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.logic.TaskRules
import app.hopcrumb.core.domain.logic.TaskRules.withStatus
import app.hopcrumb.core.domain.model.StepOutcome
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.FocusSessionRepository
import app.hopcrumb.core.domain.port.NotificationScheduler
import app.hopcrumb.core.domain.port.ReminderRepository
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.port.StatCounter
import app.hopcrumb.core.domain.port.StatsRepository
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TransactionRunner
import kotlinx.coroutines.flow.first

/**
 * **Done** in Focus (AC-F6-7): the current step `TODO/SKIPPED → DONE`, its run ends with outcome DONE, then the next
 * TODO step starts. When every step is DONE the task becomes DONE, the session ends (TASK_COMPLETED) and its reminder
 * is cancelled. When only skipped steps remain, [FocusAdvance.OnlySkippedLeft].
 */
class CompleteCurrentStep(
    private val tasks: TaskRepository,
    private val sessions: FocusSessionRepository,
    private val reminders: ReminderRepository,
    private val scheduler: NotificationScheduler,
    private val settings: SettingsRepository,
    private val stats: StatsRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
    private val timing: ObserveTiming,
) {
    suspend operator fun invoke(taskId: TaskId): FocusAdvance {
        val task = tasks.getTask(taskId) ?: return FocusAdvance.NoSession
        val session = sessions.getActive(taskId) ?: return FocusAdvance.NoSession
        val steps = StepRules.sorted(tasks.getSteps(taskId))
        val now = clock.nowMs()
        val autoStart = settings.settings.first().autoStartTimer
        val factors = timing.current()
        val current = steps.firstOrNull { it.id == session.currentStepId }
            ?: return tx.inTransaction { advanceTo(session, steps, autoStart, now, sessions, factors) }

        val done = current.copy(status = StepStatus.DONE, completedAt = now)
        val after = steps.map { if (it.id == done.id) done else it }
        val closed = session.closeCurrentRun(StepOutcome.DONE, now)
        val newStatus = TaskRules.afterStepToggled(task.status, after)
        val nudge = if (newStatus == TaskStatus.DONE) reminders.activeNudge(taskId) else null

        val result = tx.inTransaction {
            tasks.upsertStep(done)
            stats.increment(StatCounter.STEPS_COMPLETED)
            tasks.upsertTask(task.withStatus(newStatus, now))
            if (newStatus == TaskStatus.DONE) {
                sessions.upsert(closed)
                completeTaskInStore(taskId, sessions, reminders, stats, now)
                val ended = sessions.get(session.id) ?: closed
                FocusAdvance.TaskCompleted(
                    CompletionSummary(taskId, task.title, after.count { it.status == StepStatus.DONE }, ended.focusedSec()),
                )
            } else {
                advanceTo(closed, after, autoStart, now, sessions, factors)
            }
        }
        if (newStatus == TaskStatus.DONE) cancelWithSystem(nudge, scheduler)
        return result
    }
}
