package app.hopcrumb.platform

import app.hopcrumb.core.domain.model.TimingFactors
import app.hopcrumb.core.domain.usecase.ObserveTiming
import app.hopcrumb.core.domain.logic.FocusSurfaceMapper
import app.hopcrumb.core.domain.logic.ReminderPlanner
import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.logic.TaskRules
import app.hopcrumb.core.domain.model.Reminder
import app.hopcrumb.core.domain.model.ReminderId
import app.hopcrumb.core.domain.model.ReminderKind
import app.hopcrumb.core.domain.model.ReminderStatus
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.FocusSessionRepository
import app.hopcrumb.core.domain.port.FocusSurfaceState
import app.hopcrumb.core.domain.port.LocalTimeCalculator
import app.hopcrumb.core.domain.port.NotificationScheduler
import app.hopcrumb.core.domain.port.ReminderRepository
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.usecase.HandleReminderEvent
import app.hopcrumb.core.domain.usecase.PlanDailyCheckIn
import app.hopcrumb.core.domain.usecase.ReconcileReminders
import app.hopcrumb.core.domain.usecase.ReminderEvent
import app.hopcrumb.core.domain.usecase.SnoozeReminder
import kotlinx.coroutines.flow.first

/** What a due reminder's notification shows. Strings for the check-in are the platform's fixed copy. */
sealed interface ReminderContent {
    val reminder: Reminder

    /** Title = the next step (or the task title when no step is left), body = "For: {taskTitle}" (plan §7.5). */
    data class Nudge(override val reminder: Reminder, val taskId: String, val stepText: String, val taskTitle: String) : ReminderContent

    data class CheckIn(override val reminder: Reminder) : ReminderContent

    /**
     * A routine's reminder (docs/plans/ROUTINES.md R5): title = the routine, body = its first step. [taskId] is today's
     * occurrence, made when the reminder fires; **Start** opens Focus on it.
     */
    data class Routine(override val reminder: Reminder, val taskId: String, val title: String, val firstStep: String?) : ReminderContent
}

/**
 * The system-driven side of reminders, shared by the Android receivers and the iOS notification delegate (plan §8.1).
 * Built from domain ports only, so it works in a receiver with no UI. Every method is safe to call for an id that no
 * longer exists.
 */
class ReminderEventHandler(
    private val reminders: ReminderRepository,
    private val tasks: TaskRepository,
    private val sessions: FocusSessionRepository,
    private val settings: SettingsRepository,
    private val scheduler: NotificationScheduler,
    private val pendingNavigation: PendingNavigation,
    localTime: LocalTimeCalculator,
    private val clock: Clock,
    /** Learned estimates for the lock-screen "done around" line; null in tests that do not need it. */
    private val timing: ObserveTiming? = null,
    /** Routines (docs/plans/ROUTINES.md R5); null leaves routine reminders out (tests that do not need them). */
    private val routines: app.hopcrumb.core.domain.port.RoutineRepository? = null,
    private val spawn: app.hopcrumb.core.domain.usecase.SpawnDueOccurrences? = null,
) {
    private val localTime = localTime
    private val planRoutines = routines?.let {
        app.hopcrumb.core.domain.usecase.PlanRoutineReminders(it, tasks, reminders, scheduler, clock, localTime)
    }

    /** Today's occurrence of the routine behind [reminder], made now if it is due and missing; null otherwise. */
    private suspend fun routineOccurrence(reminder: Reminder): app.hopcrumb.core.domain.model.Task? {
        val routineId = app.hopcrumb.core.domain.usecase.RoutineReminders.routineOf(reminder.id) ?: return null
        spawn?.invoke(only = routineId)
        return tasks.findOccurrence(routineId, localTime.epochDay(clock.nowMs()))
    }
    private val planner = ReminderPlanner(localTime)
    private val handleEvent = HandleReminderEvent(reminders, settings, planner)
    private val snooze = SnoozeReminder(reminders, tasks, scheduler, settings, planner, clock)
    private val reconcile = ReconcileReminders(reminders, planner, clock)
    private val planCheckIn = PlanDailyCheckIn(settings, reminders, scheduler, planner, clock)

    /**
     * Content for a reminder that is due now, or null when it should not be shown: unknown id, no longer
     * `SCHEDULED`/`SNOOZED` (cancelled, replaced, acted on), or its task is gone or no longer open.
     */
    suspend fun dueContent(id: ReminderId): ReminderContent? {
        val reminder = reminders.get(id) ?: return null
        if (reminder.status != ReminderStatus.SCHEDULED && reminder.status != ReminderStatus.SNOOZED) return null
        return when (reminder.kind) {
            ReminderKind.DAILY_CHECK_IN -> ReminderContent.CheckIn(reminder)
            ReminderKind.ROUTINE -> {
                val routine = app.hopcrumb.core.domain.usecase.RoutineReminders.routineOf(reminder.id)?.let { routines?.get(it) }
                val task = routineOccurrence(reminder)
                if (routine == null || routine.archivedAt != null || task == null || !TaskRules.isOpen(task.status)) {
                    // Stopped, not due, or already done today: nothing to show; the next one is planned.
                    reminders.updateStatus(reminder.id, ReminderStatus.ENDED)
                    planRoutines?.invoke()
                    return null
                }
                ReminderContent.Routine(reminder, task.id.value, routine.title, StepRules.firstNotDone(tasks.getSteps(task.id))?.text)
            }
            ReminderKind.TASK_NUDGE -> {
                val task = reminder.taskId?.let { tasks.getTask(it) } ?: return null
                if (!TaskRules.isOpen(task.status)) return null
                val step = StepRules.firstNotDone(tasks.getSteps(task.id))
                ReminderContent.Nudge(reminder, task.id.value, step?.text ?: task.title, task.title)
            }
        }
    }

    /** The notification was posted (`SCHEDULED/SNOOZED → FIRED`); a fired check-in plans the next day. */
    suspend fun onFired(id: ReminderId) {
        val after = handleEvent(id, ReminderEvent.FIRED) ?: return
        if (after.kind == ReminderKind.DAILY_CHECK_IN) planCheckIn()
        if (after.kind == ReminderKind.ROUTINE) planRoutines?.invoke()
    }

    /**
     * **Start** or a tap on the notification (`→ ACTED`). Posts the matching [LaunchTarget] to [PendingNavigation]
     * and returns it (null for an unknown id).
     */
    suspend fun onStarted(id: ReminderId): LaunchTarget? {
        val after = handleEvent(id, ReminderEvent.STARTED) ?: return null
        val target = when (after.kind) {
            ReminderKind.TASK_NUDGE -> after.taskId?.let { LaunchTarget.Focus(it.value) }
            ReminderKind.DAILY_CHECK_IN -> LaunchTarget.BrainDump
            // iOS cannot run code when it fires, so today's occurrence may first be made here.
            ReminderKind.ROUTINE -> routineOccurrence(after)?.let { LaunchTarget.Focus(it.id.value) }
        }
        if (after.kind == ReminderKind.DAILY_CHECK_IN) planCheckIn()
        if (after.kind == ReminderKind.ROUTINE) planRoutines?.invoke()
        target?.let(pendingNavigation::post)
        return target
    }

    /** **Later**: snooze one hour out of quiet hours, or end quietly after the third snooze (AC-F9-2, AC-F9-3). */
    suspend fun onLater(id: ReminderId): Reminder? {
        val reminder = reminders.get(id) ?: return null
        // Routine reminders have no Later (R5): treat it like a swipe, and plan the next one.
        if (reminder.kind == ReminderKind.ROUTINE) {
            onDismissed(id)
            return reminders.get(id)
        }
        // iOS cannot record delivery while the app is in the background, so an action can arrive before FIRED.
        if (reminder.status == ReminderStatus.SCHEDULED || reminder.status == ReminderStatus.SNOOZED) {
            handleEvent(id, ReminderEvent.FIRED)
        }
        return snooze(id)
    }

    /** Swiped away (`FIRED → ENDED`); a dismissed check-in still plans the next day. */
    suspend fun onDismissed(id: ReminderId) {
        val after = handleEvent(id, ReminderEvent.DISMISSED) ?: return
        if (after.kind == ReminderKind.DAILY_CHECK_IN) planCheckIn()
        if (after.kind == ReminderKind.ROUTINE) planRoutines?.invoke()
    }

    /**
     * After boot, app update, a time or time-zone change (Android) or on app open (iOS refill): nudges that passed
     * more than the delivery window ago end quietly, every other open nudge is handed to the system again, and the
     * daily check-in is re-planned. Returns the number of nudges scheduled.
     */
    suspend fun rescheduleAll(): Int {
        reconcile()
        val open = reminders.observeScheduled().first().filter {
            it.kind == ReminderKind.TASK_NUDGE &&
                (it.status == ReminderStatus.SCHEDULED || it.status == ReminderStatus.SNOOZED)
        }
        var scheduled = 0
        for (reminder in open) {
            val content = dueContent(reminder.id) as? ReminderContent.Nudge ?: continue
            scheduler.schedule(reminder, title = content.stepText, body = content.taskTitle)
            scheduled++
        }
        planCheckIn()
        planRoutines?.invoke()
        return scheduled
    }

    /** The surface state of a running or paused focus session, or null when none is active (boot re-registration). */
    suspend fun activeFocusState(): FocusSurfaceState? {
        val session = sessions.observeActive().first() ?: return null
        return FocusSurfaceMapper.from(
            task = tasks.getTask(session.taskId),
            steps = tasks.getSteps(session.taskId),
            session = session,
            settings = settings.settings.first(),
            now = clock.nowMs(),
            factors = timing?.current() ?: TimingFactors.NONE,
        )
    }

    /** `Settings.timerSound`: the "Time's up" notification is silent when off (plan §8.2 step 5). */
    suspend fun timerSoundOn(): Boolean = settings.settings.first().timerSound
}
