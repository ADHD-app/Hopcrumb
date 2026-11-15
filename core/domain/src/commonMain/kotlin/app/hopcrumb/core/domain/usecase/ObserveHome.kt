package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.EstimateAdjuster
import app.hopcrumb.core.domain.logic.RemainingTime
import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.logic.TaskRules
import app.hopcrumb.core.domain.model.BrainDump
import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.model.Step
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.Task
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.model.TimingFactors
import app.hopcrumb.core.domain.port.BrainDumpRepository
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.LocalTimeCalculator
import app.hopcrumb.core.domain.port.ReminderRepository
import app.hopcrumb.core.domain.port.TaskRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** One task row on Home (AC-F8-3). */
data class HomeTaskItem(
    val task: Task,
    val stepCount: Int,
    val doneCount: Int,
    /** The first step not done (TODO, then SKIPPED); null when there are no steps or all are done. */
    val nextStep: Step?,
    /** 1-based position of [nextStep] for "Paused at step {n}"; null without a next step. */
    val nextStepNumber: Int?,
    /** "about 15 min left"; `hasUnknown` adds "+". */
    val remaining: RemainingTime,
    /** Bell icon: an active task nudge exists. */
    val hasReminder: Boolean,
    /** Minutes for "done around …" (docs/plans/TIME_BLINDNESS.md D8); null without any estimate. */
    val finishMinutes: Int? = null,
    /** Share of the task's time done, for the time-left bar (0..1); null without any estimate. */
    val doneFraction: Float? = null,
)

/**
 * Home (05 F8, AC-F8-1): sections in this order, each hidden when empty; within a section the most recently touched
 * first (AC-F8-6).
 *
 * @property unfinishedDump the DRAFT dump with text: "Unfinished dump" as the first row (AC-F2-10).
 * @property now the most recently touched IN_PROGRESS task that is not resting, with its next step and [Continue].
 * @property ready other IN_PROGRESS tasks first ("Paused at step {n}"), then READY tasks.
 * @property toBreakDown INBOX tasks (no steps) with [Break it down].
 * @property resting open tasks not touched for more than 7 days (derived, collapsed).
 * @property done DONE tasks, most recently completed first (collapsed).
 * @property doneToday tasks completed since local midnight: "{n} done today" (AC-F7-5).
 * @property todaysRoutines today's routine occurrences not done (docs/plans/ROUTINES.md R7), above Ready; the one in
 *   progress may be [now] instead. Occurrences of earlier days that were not done simply rest (no "missed").
 * @property routinesDoneToday today's occurrences already done: the section collapses to "{n} done" once all are.
 */
data class HomeModel(
    val unfinishedDump: BrainDump?,
    val now: HomeTaskItem?,
    val ready: List<HomeTaskItem>,
    val toBreakDown: List<HomeTaskItem>,
    val resting: List<HomeTaskItem>,
    val done: List<HomeTaskItem>,
    val doneToday: Int,
    val todaysRoutines: List<HomeTaskItem> = emptyList(),
    val routinesDoneToday: Int = 0,
) {
    private val openCount: Int get() = (if (now != null) 1 else 0) + ready.size + toBreakDown.size + resting.size + todaysRoutines.size

    /** "Nothing here yet. Dump what's in your head." */
    val isEmpty: Boolean get() = openCount == 0 && done.isEmpty() && unfinishedDump == null

    /** "All clear. Nothing waiting." */
    val isAllClear: Boolean get() = openCount == 0 && done.isNotEmpty()
}

/**
 * Builds [HomeModel] from the repositories. `now` is read from [Clock] on every emission, so Resting and "done today"
 * follow the clock whenever the data changes (the screen also re-subscribes on resume).
 */
class ObserveHome(
    private val tasks: TaskRepository,
    private val dumps: BrainDumpRepository,
    private val reminders: ReminderRepository,
    private val localTime: LocalTimeCalculator,
    private val clock: Clock,
    private val timing: ObserveTiming,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<HomeModel> {
        val visible = TaskRules.OPEN + TaskStatus.DONE
        val tasksWithSteps: Flow<List<Pair<Task, List<Step>>>> = tasks.observeTasks(visible).flatMapLatest { list ->
            if (list.isEmpty()) {
                flowOf(emptyList())
            } else {
                combine(list.map { task -> tasks.observeSteps(task.id).map { task to it } }) { it.toList() }
            }
        }
        val remindedTaskIds = reminders.observeScheduled().map { r -> r.mapNotNull { it.taskId }.toSet() }.distinctUntilChanged()
        val draft = dumps.observeDraft().map { d -> d?.takeIf { it.rawText.isNotBlank() } }.distinctUntilChanged()
        return combine(tasksWithSteps, remindedTaskIds, draft, timing()) { rows, reminded, dump, factors ->
            build(rows, reminded, dump, factors, clock.nowMs())
        }.distinctUntilChanged()
    }

    private fun build(
        rows: List<Pair<Task, List<Step>>>,
        reminded: Set<TaskId>,
        dump: BrainDump?,
        factors: TimingFactors,
        now: EpochMs,
    ): HomeModel {
        val items = rows.map { (task, steps) -> item(task, steps, task.id in reminded, factors) }
        val byTouch = compareByDescending<HomeTaskItem> { it.task.lastTouchedAt }.thenByDescending { it.task.createdAt }
        val today = localTime.epochDay(now)
        val open = items.filter { TaskRules.isOpen(it.task.status) }
        // An occurrence of an earlier day that was not done rests at once (R7: forgiving, never "missed").
        val (resting, active) = open.partition {
            TaskRules.isResting(it.task, now) || (it.task.occurrenceDay != null && it.task.occurrenceDay < today)
        }
        val inProgress = active.filter { it.task.status == TaskStatus.IN_PROGRESS }.sortedWith(byTouch)
        val nowItem = inProgress.firstOrNull()
        val isTodaysRoutine = { i: HomeTaskItem -> i.task.occurrenceDay == today && i !== nowItem }
        val routinesToday = active.filter(isTodaysRoutine).sortedBy { it.task.createdAt }
        val readyOnly = active.filter { it.task.status == TaskStatus.READY && !isTodaysRoutine(it) }.sortedWith(byTouch)
        val startOfToday = localTime.startOfDay(now)
        val done = items.filter { it.task.status == TaskStatus.DONE }
            .sortedWith(compareByDescending<HomeTaskItem> { it.task.completedAt ?: it.task.updatedAt }.thenByDescending { it.task.lastTouchedAt })
        return HomeModel(
            unfinishedDump = dump,
            now = nowItem,
            ready = inProgress.drop(1).filterNot(isTodaysRoutine) + readyOnly,
            toBreakDown = active.filter { it.task.status == TaskStatus.INBOX && !isTodaysRoutine(it) }.sortedWith(byTouch),
            resting = resting.sortedWith(byTouch),
            done = done,
            doneToday = done.count { (it.task.completedAt ?: Long.MIN_VALUE) >= startOfToday },
            todaysRoutines = routinesToday,
            routinesDoneToday = done.count { it.task.occurrenceDay == today },
        )
    }

    private fun item(task: Task, steps: List<Step>, hasReminder: Boolean, factors: TimingFactors): HomeTaskItem {
        val sorted = StepRules.sorted(steps)
        val next = StepRules.firstNotDone(sorted)
        return HomeTaskItem(
            task = task,
            stepCount = sorted.size,
            doneCount = sorted.count { it.status == StepStatus.DONE },
            nextStep = next,
            nextStepNumber = next?.let { sorted.indexOf(it) + 1 },
            remaining = StepRules.remainingMinutes(sorted, factors),
            finishMinutes = EstimateAdjuster.remainingMinutes(sorted, factors),
            doneFraction = EstimateAdjuster.doneFraction(sorted, factors),
            hasReminder = hasReminder,
        )
    }
}
