package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.ai.AiEvent
import app.hopcrumb.core.domain.ai.AiRequest
import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.model.AiAction
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.FocusSessionRepository
import app.hopcrumb.core.domain.port.StatCounter
import app.hopcrumb.core.domain.port.StatsRepository
import app.hopcrumb.core.domain.port.StepWriter
import app.hopcrumb.core.domain.port.TaskRepository
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.firstOrNull

/**
 * "I'm stuck" (AC-F6-9): one starter nudge for the current Focus step from prompt C through [StepWriter]. The tiered
 * writer guarantees a `NudgeReady` within 3 s (model line or a rotated canned line), so this returns the first one.
 * Null when there is no current step or the writer produced nothing (the sheet then shows its buttons only).
 */
class GetStuckNudge(
    private val tasks: TaskRepository,
    private val sessions: FocusSessionRepository,
    private val stepWriter: StepWriter,
    private val stats: StatsRepository,
) {
    suspend operator fun invoke(taskId: TaskId): String? {
        val task = tasks.getTask(taskId) ?: return null
        val session = sessions.getActive(taskId) ?: return null
        val steps = StepRules.sorted(tasks.getSteps(taskId))
        val index = steps.indexOfFirst { it.id == session.currentStepId }
        if (index < 0) return null
        stats.increment(StatCounter.STUCK_USES)
        val request = AiRequest(
            action = AiAction.STUCK_NUDGE, taskTitle = task.title, taskNotes = task.notes, detail = null,
            stepText = steps[index].text, prevStepText = steps.getOrNull(index - 1)?.text,
            nextStepText = steps.getOrNull(index + 1)?.text, dumpText = null,
        )
        return stepWriter.run(request).filterIsInstance<AiEvent.NudgeReady>().firstOrNull()?.text?.trim()?.ifEmpty { null }
    }
}
