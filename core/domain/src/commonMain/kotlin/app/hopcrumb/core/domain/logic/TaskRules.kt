package app.hopcrumb.core.domain.logic

import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.model.Step
import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TimingFactors
import app.hopcrumb.core.domain.model.Task
import app.hopcrumb.core.domain.model.TaskStatus

/**
 * Task status rules of 05 §4.2 (normative, plan §5.1):
 * ```
 * INBOX ─steps added─► READY ─first step done or session started─► IN_PROGRESS ─all steps DONE─► DONE
 * {INBOX, READY, IN_PROGRESS} ─"Let go"─► ARCHIVED ─Undo / "Bring back"─► previous status
 * {INBOX, READY, IN_PROGRESS} ─"Mark done" / "Finish without them"─► DONE (remaining steps keep their status)
 * READY or IN_PROGRESS ─all steps deleted─► INBOX
 * DONE ─"Reopen"─► IN_PROGRESS if any step is not DONE, else READY with steps reset to TODO
 * ```
 */
object TaskRules {
    const val MAX_STEPS: Int = 30
    const val MAX_TITLE_CHARS: Int = 120
    const val MAX_NOTES_CHARS: Int = 500
    const val RESTING_AFTER_MS: Long = 7L * 24L * 60L * 60L * 1000L

    val OPEN: Set<TaskStatus> = setOf(TaskStatus.INBOX, TaskStatus.READY, TaskStatus.IN_PROGRESS)

    fun isOpen(status: TaskStatus): Boolean = status in OPEN

    /** "Resting" is derived, never stored: open and not touched for more than 7 days. */
    fun isResting(task: Task, now: EpochMs): Boolean = isOpen(task.status) && now - task.lastTouchedAt > RESTING_AFTER_MS

    /**
     * Status after the step list was edited (added, deleted, replaced, reordered) without a step being ticked:
     * `INBOX → READY` when steps exist, `READY/IN_PROGRESS → INBOX` when none are left. DONE and ARCHIVED are kept.
     */
    fun afterStepsEdited(current: TaskStatus, steps: List<Step>): TaskStatus = when {
        current == TaskStatus.INBOX && steps.isNotEmpty() -> TaskStatus.READY
        (current == TaskStatus.READY || current == TaskStatus.IN_PROGRESS) && steps.isEmpty() -> TaskStatus.INBOX
        else -> current
    }

    /**
     * Status after a step was ticked or unticked: every step DONE → DONE; some DONE → IN_PROGRESS; none DONE →
     * READY (a reopened or in-progress task whose only done step was unticked). ARCHIVED is kept.
     */
    fun afterStepToggled(current: TaskStatus, steps: List<Step>): TaskStatus {
        if (current == TaskStatus.ARCHIVED) return current
        val done = steps.count { it.status == StepStatus.DONE }
        return when {
            steps.isEmpty() -> afterStepsEdited(current, steps)
            done == steps.size -> TaskStatus.DONE
            done > 0 -> TaskStatus.IN_PROGRESS
            current == TaskStatus.INBOX -> TaskStatus.READY
            current == TaskStatus.DONE || current == TaskStatus.IN_PROGRESS -> TaskStatus.READY
            else -> current
        }
    }

    /** A focus session started: `INBOX/READY → IN_PROGRESS`. */
    fun afterSessionStarted(current: TaskStatus): TaskStatus =
        if (current == TaskStatus.INBOX || current == TaskStatus.READY) TaskStatus.IN_PROGRESS else current

    /** "Reopen" from the Done section. */
    fun reopenedStatus(steps: List<Step>): TaskStatus = when {
        steps.isEmpty() -> TaskStatus.INBOX
        steps.any { it.status != StepStatus.DONE } -> TaskStatus.IN_PROGRESS
        else -> TaskStatus.READY
    }

    /** Applies [status] with the matching `completedAt` and touches the task. */
    fun Task.withStatus(status: TaskStatus, now: EpochMs): Task = copy(
        status = status,
        completedAt = when (status) {
            TaskStatus.DONE -> completedAt ?: now
            else -> null
        },
        updatedAt = now,
        lastTouchedAt = now,
    )

    fun Task.touched(now: EpochMs): Task = copy(updatedAt = now, lastTouchedAt = now)

    /** Title rule: trimmed, whitespace collapsed, at most 120 characters. */
    fun cleanTitle(raw: String): String = raw.trim().replace(WHITESPACE, " ").take(MAX_TITLE_CHARS).trim()

    private val WHITESPACE = Regex("\\s+")
}

/** Step list rules (05 §4.2, AC-F5-*). Lists are always handled sorted by position and rewritten densely from 0. */
object StepRules {
    const val MAX_STEP_CHARS: Int = 140
    const val MIN_ESTIMATE_MIN: Int = 1
    const val MAX_ESTIMATE_MIN: Int = 180

    /** Positions 0..n-1 in list order. */
    fun dense(steps: List<Step>): List<Step> = steps.mapIndexed { i, s -> if (s.position == i) s else s.copy(position = i) }

    fun sorted(steps: List<Step>): List<Step> = steps.sortedBy { it.position }

    /** Typed step text: trimmed, single line, at most 140 characters. Null when blank. */
    fun cleanText(raw: String): String? {
        val text = raw.replace('\n', ' ').trim().take(MAX_STEP_CHARS).trim()
        return text.ifEmpty { null }
    }

    fun clampEstimate(minutes: Int?): Int? = minutes?.coerceIn(MIN_ESTIMATE_MIN, MAX_ESTIMATE_MIN)

    /** `TODO → SKIPPED`, moved to the end (AC-F6-8). */
    fun skipToEnd(steps: List<Step>, skipped: Step): List<Step> {
        val rest = sorted(steps).filter { it.id != skipped.id }
        return dense(rest + skipped.copy(status = StepStatus.SKIPPED, completedAt = null))
    }

    /** Moves a step to [toIndex] (clamped) and rewrites positions. */
    fun move(steps: List<Step>, step: Step, toIndex: Int): List<Step> {
        val rest = sorted(steps).filter { it.id != step.id }.toMutableList()
        rest.add(toIndex.coerceIn(0, rest.size), step)
        return dense(rest)
    }

    /** The step Focus opens on (AC-F6-1): the first TODO, else the first SKIPPED; null when every step is DONE. */
    fun firstNotDone(steps: List<Step>): Step? =
        sorted(steps).firstOrNull { it.status == StepStatus.TODO } ?: sorted(steps).firstOrNull { it.status == StepStatus.SKIPPED }

    /**
     * Total minutes of the steps not done, and whether any of them has no estimate ("About 25 min+"). With [factors]
     * the minutes are the learned ones (docs/plans/TIME_BLINDNESS.md).
     */
    fun remainingMinutes(steps: List<Step>, factors: TimingFactors = TimingFactors.NONE): RemainingTime =
        sumOf(steps.filter { it.status != StepStatus.DONE }, factors)

    /** Total minutes of all steps (header "About 25 min"). */
    fun totalMinutes(steps: List<Step>, factors: TimingFactors = TimingFactors.NONE): RemainingTime = sumOf(steps, factors)

    private fun sumOf(steps: List<Step>, factors: TimingFactors): RemainingTime {
        val estimates = steps.map { EstimateAdjuster.adjust(it, factors) }
        return RemainingTime(
            minutes = estimates.sumOf { it?.minutes ?: 0 },
            hasUnknown = estimates.any { it == null },
            learned = estimates.any { it?.learned == true },
        )
    }

    /**
     * Source label for a step list (2.0, AC-F5-12): MANUAL ("Your own steps") once every step was added or edited by
     * the user, otherwise the source of the first step that is not the user's. Null for an empty list.
     */
    fun sourceLabel(steps: List<Step>): StepSource? {
        if (steps.isEmpty()) return null
        val generated = sorted(steps).firstOrNull { it.source != StepSource.MANUAL && !it.editedByUser }
        return generated?.source ?: StepSource.MANUAL
    }
}

/** [learned]: at least one estimate in the sum was adjusted by the user's real times. */
data class RemainingTime(val minutes: Int, val hasUnknown: Boolean, val learned: Boolean = false)
