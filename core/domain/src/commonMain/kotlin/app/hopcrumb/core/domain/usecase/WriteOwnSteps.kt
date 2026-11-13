package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.logic.TaskRules
import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.IdGenerator
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TransactionRunner

/**
 * "Write my own steps" (AC-F4-7): clears the list and writes [texts] (usually empty: the UI then focuses an empty
 * step 1 and adds steps with [AddStep]) as MANUAL steps, at most 30, each ≤ 140 characters. Returns the previous list
 * for Undo, or null when the task does not exist.
 */
class WriteOwnSteps(
    private val tasks: TaskRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
    private val ids: IdGenerator,
) {
    suspend operator fun invoke(taskId: TaskId, texts: List<String> = emptyList()): StepListSnapshot? {
        val task = tasks.getTask(taskId) ?: return null
        val before = tasks.getSteps(taskId)
        val now = clock.nowMs()
        val steps = texts.mapNotNull(StepRules::cleanText).take(TaskRules.MAX_STEPS).mapIndexed { i, text ->
            newStep(ids, taskId, i, text, null, StepSource.MANUAL, now)
        }
        tx.inTransaction { tasks.writeSteps(task, steps, now) }
        return snapshotOf(task, before)
    }
}
