package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.ai.AiEvent
import app.hopcrumb.core.domain.ai.AiRequest
import app.hopcrumb.core.domain.ai.StageKind
import app.hopcrumb.core.domain.logic.EstimateAdjuster
import app.hopcrumb.core.domain.logic.FocusTimerEngine
import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.logic.TaskRules
import app.hopcrumb.core.domain.model.AiAction
import app.hopcrumb.core.domain.model.AiFailure
import app.hopcrumb.core.domain.model.Step
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepOutcome
import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.TimingFactors
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.FocusSessionRepository
import app.hopcrumb.core.domain.port.IdGenerator
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.port.StatCounter
import app.hopcrumb.core.domain.port.StatsRepository
import app.hopcrumb.core.domain.port.StepWriter
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TransactionRunner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

sealed interface MakeSmallerProgress {
    data class Stage(val kind: StageKind) : MakeSmallerProgress

    /** A proposed smaller step, shown as it arrives (AC-F5-7). Nothing is saved until [Replaced]. */
    data class Proposed(val text: String, val estimateMin: Int?) : MakeSmallerProgress
    data object Restarted : MakeSmallerProgress

    /** The original step was replaced; [previous] restores it for the 10 s Undo. */
    data class Replaced(val newSteps: List<Step>, val previous: StepListSnapshot) : MakeSmallerProgress

    /** No usable result (NONE tier or any AI failure): open the manual split editor with no message (AC-F5-8). */
    data class Failed(val reason: AiFailure) : MakeSmallerProgress
}

/**
 * "Make this smaller" (AC-F5-7, AC-F5-8). [invoke] runs prompt B through [StepWriter] and, on completion, replaces the
 * step with 2–4 smaller ones (`parentStepId` = the original). [replaceWith] saves the manual split editor's rows.
 * When the step is the current Focus step, its run ends with MADE_SMALLER and Focus moves to the first new step.
 */
class MakeStepSmaller(
    private val tasks: TaskRepository,
    private val sessions: FocusSessionRepository,
    private val settings: SettingsRepository,
    private val stepWriter: StepWriter,
    private val stats: StatsRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
    private val ids: IdGenerator,
    private val timing: ObserveTiming,
) {
    operator fun invoke(taskId: TaskId, stepId: StepId): Flow<MakeSmallerProgress> = flow {
        val task = tasks.getTask(taskId) ?: return@flow emit(MakeSmallerProgress.Failed(AiFailure.UNKNOWN))
        val steps = StepRules.sorted(tasks.getSteps(taskId))
        val index = steps.indexOfFirst { it.id == stepId }
        if (index < 0) return@flow emit(MakeSmallerProgress.Failed(AiFailure.UNKNOWN))
        stats.increment(StatCounter.MAKE_SMALLER_USES)
        val request = AiRequest(
            action = AiAction.MAKE_SMALLER, taskTitle = task.title, taskNotes = task.notes, detail = null,
            stepText = steps[index].text, prevStepText = steps.getOrNull(index - 1)?.text,
            nextStepText = steps.getOrNull(index + 1)?.text, dumpText = null,
        )
        val proposals = mutableListOf<Pair<String, Int?>>()
        var source = StepSource.AI_PLATFORM
        var completed = false
        var failure: AiFailure? = null
        stepWriter.run(request).collect { event ->
            when (event) {
                is AiEvent.Stage -> emit(MakeSmallerProgress.Stage(event.kind))
                is AiEvent.StepReady -> StepRules.cleanText(event.text)?.let {
                    if (proposals.isEmpty()) source = event.source
                    proposals += it to event.estimateMin
                    emit(MakeSmallerProgress.Proposed(it, event.estimateMin))
                }
                is AiEvent.Restarted -> {
                    proposals.clear()
                    emit(MakeSmallerProgress.Restarted)
                }
                is AiEvent.Completed -> completed = true
                is AiEvent.Failed -> failure = event.reason
                is AiEvent.TaskTitleReady, is AiEvent.NudgeReady -> Unit
            }
        }
        val reason = failure
        if (reason != null || !completed || proposals.isEmpty()) {
            emit(MakeSmallerProgress.Failed(reason ?: AiFailure.INVALID_OUTPUT))
            return@flow
        }
        val result = replace(taskId, stepId, proposals, source)
        if (result == null) emit(MakeSmallerProgress.Failed(AiFailure.UNKNOWN)) else emit(result)
    }

    /** The manual split editor (AC-F5-8): replaces the step with the non-blank [texts] as MANUAL steps. */
    suspend fun replaceWith(taskId: TaskId, stepId: StepId, texts: List<String>): MakeSmallerProgress.Replaced? {
        val rows = texts.mapNotNull(StepRules::cleanText).map { it to null as Int? }
        if (rows.isEmpty()) return null
        return replace(taskId, stepId, rows, StepSource.MANUAL)
    }

    private suspend fun replace(
        taskId: TaskId,
        stepId: StepId,
        rows: List<Pair<String, Int?>>,
        source: StepSource,
    ): MakeSmallerProgress.Replaced? {
        val task = tasks.getTask(taskId) ?: return null
        val steps = StepRules.sorted(tasks.getSteps(taskId))
        val index = steps.indexOfFirst { it.id == stepId }
        if (index < 0) return null
        val room = TaskRules.MAX_STEPS - (steps.size - 1)
        val now = clock.nowMs()
        val autoStart = settings.settings.first().autoStartTimer
        val factors = timing.current()
        val created = rows.take(room.coerceAtLeast(1)).mapIndexed { i, (text, estimate) ->
            newStep(ids, taskId, index + i, text, estimate, source, now, parentStepId = stepId)
        }
        val updated = steps.toMutableList().apply {
            removeAt(index)
            addAll(index, created)
        }
        tx.inTransaction {
            tasks.writeSteps(task, updated, now)
            moveFocusIfCurrent(taskId, stepId, created.first(), autoStart, factors, now)
        }
        val createdIds = created.map { it.id }.toSet()
        return MakeSmallerProgress.Replaced(StepRules.dense(updated).filter { it.id in createdIds }, snapshotOf(task, steps))
    }

    private suspend fun moveFocusIfCurrent(taskId: TaskId, stepId: StepId, firstNew: Step, autoStart: Boolean, factors: TimingFactors, now: Long) {
        val session = sessions.getActive(taskId) ?: return
        if (session.currentStepId != stepId) return
        val timer = FocusTimerEngine.start(EstimateAdjuster.plannedSec(firstNew, factors), now, autoStart)
        sessions.upsert(session.closeCurrentRun(StepOutcome.MADE_SMALLER, now).openRun(firstNew, timer, now))
    }
}
