package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.DumpRules
import app.hopcrumb.core.domain.logic.StepRules
import app.hopcrumb.core.domain.model.FocusSessionState
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.BrainDumpRepository
import app.hopcrumb.core.domain.port.FocusSessionRepository
import app.hopcrumb.core.domain.port.TaskRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the next-step widget shows (docs/plans/WIDGETS.md W2). */
sealed interface NextStepWidgetState {
    /** "All clear. Tap to dump what's in your head." */
    data object Empty : NextStepWidgetState

    /**
     * The task's next step. [canComplete] is false when only skipped steps are left (Done would be ambiguous; Start
     * opens the skipped list). [upcoming] holds up to three later steps for the large size, never actionable.
     */
    data class Step(
        val taskId: TaskId,
        val taskTitle: String,
        val stepId: StepId,
        val stepText: String,
        val stepNumber: Int,
        val stepCount: Int,
        val canComplete: Boolean,
        val upcoming: List<String>,
    ) : NextStepWidgetState
}

/**
 * The widget's task: Home's "Now" task, else the first Ready task with a next step (docs/plans/WIDGETS.md W2), so the
 * widget and Home always agree (AC-V2-4-1).
 */
class ObserveNextStep(
    private val observeHome: ObserveHome,
    private val tasks: TaskRepository,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<NextStepWidgetState> = observeHome()
        .mapLatest { home ->
            val item = home.now?.takeIf { it.nextStep != null } ?: home.ready.firstOrNull { it.nextStep != null }
            val next = item?.nextStep ?: return@mapLatest NextStepWidgetState.Empty
            val steps = StepRules.sorted(tasks.getSteps(item.task.id))
            NextStepWidgetState.Step(
                taskId = item.task.id,
                taskTitle = item.task.title,
                stepId = next.id,
                stepText = next.text,
                stepNumber = item.nextStepNumber ?: (steps.indexOfFirst { it.id == next.id } + 1),
                stepCount = item.stepCount,
                canComplete = next.status == StepStatus.TODO,
                upcoming = steps.dropWhile { it.id != next.id }.drop(1).filter { it.status == StepStatus.TODO }.take(3).map { it.text },
            )
        }
        .distinctUntilChanged()
}

/**
 * Done from the widget (AC-V2-4-2): completes exactly one step. The tap carries the step it showed; a stale widget or
 * a second tap finds that step no longer next and changes nothing. A running Focus session on that step advances
 * through [FocusRemoteControl] (so the lock-screen timer follows); otherwise the step is ticked as on T1.
 */
class WidgetDone(
    private val tasks: TaskRepository,
    private val sessions: FocusSessionRepository,
    private val toggleStepDone: ToggleStepDone,
    private val focusRemote: FocusRemoteControl,
) {
    private val lock = Mutex()

    suspend operator fun invoke(taskId: TaskId, stepId: StepId): Boolean = lock.withLock {
        val next = StepRules.sorted(tasks.getSteps(taskId)).firstOrNull { it.status == StepStatus.TODO }
        if (next?.id != stepId) return@withLock false
        val session = sessions.getActive(taskId)
        if (session?.state == FocusSessionState.RUNNING && session.currentStepId == stepId) {
            focusRemote(taskId, stepId, FocusRemoteAction.DONE) != FocusRemoteResult.Ignored
        } else {
            toggleStepDone(taskId, stepId) != null
        }
    }
}

/**
 * Text shared to Hopcrumb, or typed nowhere yet (docs/plans/WIDGETS.md W5): added to the end of the brain-dump draft
 * so Brain dump opens with it, never processed on its own (AC-V2-4-3).
 */
class AddToDumpDraft(
    private val dumps: BrainDumpRepository,
    private val saveDumpDraft: SaveDumpDraft,
) {
    suspend operator fun invoke(text: String) {
        val incoming = text.trim()
        if (incoming.isEmpty()) return
        val existing = dumps.getDraft()?.rawText?.trimEnd().orEmpty()
        val joined = if (existing.isEmpty()) incoming else "$existing\n$incoming"
        saveDumpDraft(joined.take(DumpRules.MAX_DUMP_CHARS))
    }
}
