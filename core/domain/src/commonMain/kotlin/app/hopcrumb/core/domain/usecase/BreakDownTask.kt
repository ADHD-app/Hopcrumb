package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.ai.AiEvent
import app.hopcrumb.core.domain.ai.AiRequest
import app.hopcrumb.core.domain.ai.StageKind
import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.logic.TaskRules
import app.hopcrumb.core.domain.logic.TaskRules.withStatus
import app.hopcrumb.core.domain.model.AiAction
import app.hopcrumb.core.domain.model.AiFailure
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.DetailLevel
import app.hopcrumb.core.domain.model.Step
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.Task
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.FocusSessionRepository
import app.hopcrumb.core.domain.port.IdGenerator
import app.hopcrumb.core.domain.port.StatsRepository
import app.hopcrumb.core.domain.port.StepWriter
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TransactionRunner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Progress of [BreakDownTask]. The steps themselves are observed through `TaskRepository.observeSteps`. */
sealed interface BreakdownProgress {
    /** First emission: the list before this run, for the 10 s Undo of "Try again" (AC-F4-5). */
    data class Started(val previous: StepListSnapshot) : BreakdownProgress
    data class Stage(val kind: StageKind) : BreakdownProgress

    /** A validated step was saved; "Start step 1" is enabled from the first one (AC-F4-2). */
    data class StepSaved(val step: Step) : BreakdownProgress

    /** A failed attempt's steps were removed (the first one stays when [keptFirst]). */
    data class Restarted(val keptFirst: Boolean) : BreakdownProgress

    /** Done. [fellBack] = template fallback: show "Here's a starting template instead…" (AC-F4-10). */
    data class Finished(val tier: AiTier, val fellBack: Boolean, val templateName: String?) : BreakdownProgress

    /** CANCELLED or NOT_FOREGROUND: the steps so far are kept (AC-F4-11, AC-F4-12). */
    data class Stopped(val reason: AiFailure) : BreakdownProgress
}

/**
 * "Break it down", "Try again", a detail change (AC-F4-4) and "Finish writing steps" (AC-F4-12).
 *
 * Steps are saved one by one as [StepWriter] emits them, so they survive cancel and leaving the app. At the start the
 * current list is replaced, except that DONE steps are never replaced and, with [keepFirstStep], the existing first
 * step stays. Whenever a first step is kept, the next attempt's first step is discarded (plan §6.5.5). At most 30
 * steps. `INBOX → READY` with the first step.
 */
class BreakDownTask(
    private val tasks: TaskRepository,
    private val sessions: FocusSessionRepository,
    private val stepWriter: StepWriter,
    private val stats: StatsRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
    private val ids: IdGenerator,
) {
    operator fun invoke(
        taskId: TaskId,
        detail: DetailLevel? = null,
        keepFirstStep: Boolean = false,
    ): Flow<BreakdownProgress> = flow {
        var task = tasks.getTask(taskId) ?: return@flow
        val before = StepRules.sorted(tasks.getSteps(taskId))
        emit(BreakdownProgress.Started(snapshotOf(task, before)))

        val now = clock.nowMs()
        if (detail != null && detail != task.detailLevel) task = task.copy(detailLevel = detail)
        val first = before.firstOrNull()
        val kept = before.filter { it.status == StepStatus.DONE || (keepFirstStep && it == first) }
        task = tx.inTransaction { tasks.writeSteps(task, kept, now) }

        val current = kept.toMutableList()
        var attemptStart = current.size
        var discardNextFirst = keepFirstStep && first != null && first in kept
        var attemptCount = 0

        val request = AiRequest(
            action = AiAction.BREAKDOWN, taskTitle = task.title, taskNotes = task.notes, detail = task.detailLevel,
            stepText = null, prevStepText = null, nextStepText = null, dumpText = null, keepFirstStep = keepFirstStep,
        )
        stepWriter.run(request).collect { event ->
            when (event) {
                is AiEvent.Stage -> emit(BreakdownProgress.Stage(event.kind))
                is AiEvent.StepReady -> {
                    attemptCount++
                    if (discardNextFirst && attemptCount == 1) return@collect
                    val text = StepRules.cleanText(event.text) ?: return@collect
                    if (current.size >= TaskRules.MAX_STEPS) return@collect
                    val step = newStep(ids, taskId, current.size, text, event.estimateMin, event.source, clock.nowMs())
                    current += step
                    val prevTask = task
                    task = tx.inTransaction {
                        tasks.upsertStep(step)
                        if (current.size == 1) syncStatus(prevTask, current) else prevTask
                    }
                    emit(BreakdownProgress.StepSaved(step))
                }
                is AiEvent.Restarted -> {
                    val attempt = current.subList(attemptStart, current.size).toList()
                    val firstOfAttempt = attempt.firstOrNull()
                    val keepFirst = firstOfAttempt != null && (event.keepFirst || isStarted(taskId, firstOfAttempt))
                    val survivors = current.take(attemptStart) + listOfNotNull(firstOfAttempt.takeIf { keepFirst })
                    current.clear()
                    current += survivors
                    val prevTask = task
                    task = tx.inTransaction { tasks.writeSteps(prevTask, current.toList(), clock.nowMs()) }
                    attemptStart = current.size
                    attemptCount = 0
                    discardNextFirst = keepFirst
                    emit(BreakdownProgress.Restarted(keepFirst))
                }
                is AiEvent.Completed -> {
                    stats.recordBreakdown(event.tier, event.fellBack)
                    emit(BreakdownProgress.Finished(event.tier, event.fellBack, event.templateName))
                }
                is AiEvent.Failed -> emit(BreakdownProgress.Stopped(event.reason))
                is AiEvent.TaskTitleReady, is AiEvent.NudgeReady -> Unit
            }
        }
    }

    private suspend fun syncStatus(task: Task, steps: List<Step>): Task {
        val status = TaskRules.afterStepsEdited(task.status, steps)
        if (status == task.status) return task
        return task.withStatus(status, clock.nowMs()).also { tasks.upsertTask(it) }
    }

    /** The user tapped "Start step 1" on this step (a focus session is on it) or already ticked it. */
    private suspend fun isStarted(taskId: TaskId, step: Step): Boolean {
        val stored = tasks.getSteps(taskId).firstOrNull { it.id == step.id }
        if (stored?.status == StepStatus.DONE) return true
        return sessions.getActive(taskId)?.currentStepId == step.id
    }
}
