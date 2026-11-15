package app.hopcrumb.feature.common

import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.usecase.CompletionSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.random.Random

/**
 * Process-lifetime scope for the few writes that must finish after a screen's ViewModel is cleared (flushing the
 * dump draft, pausing a Focus session when its entry is popped). Nothing long-running is launched here.
 */
class AppScope(val scope: CoroutineScope = CoroutineScope(SupervisorJob()))

/** A message a screen shows once when it is next on top (cross-screen results, plan §7.3 "no dead ends"). */
sealed interface UiMessage {
    /** H1: F7 snackbar variant after "Mark done" from T1, or celebration Off (AC-F7-2, AC-F7-6). */
    data class TaskDone(val taskId: TaskId, val taskTitle: String, val lineIndex: Int?) : UiMessage

    /** H1: "Let go" from T1, with Undo. */
    data class LetGo(val taskId: TaskId) : UiMessage

    /**
     * T1: "{n} steps done. That counts." after Focus "End for now" (AC-F6-10). With the focus companion on,
     * [companionLine] indexes its end-for-now lines ("Good stopping point. I'll be here.") and [count] may be 0.
     */
    data class StepsDone(val taskId: TaskId, val count: Int, val companionLine: Int? = null) : UiMessage

    /** T1: open the manual "Make this smaller" editor for [stepId] (from F2 on NONE, AC-F5-8). */
    data class MakeSmaller(val taskId: TaskId, val stepId: StepId) : UiMessage
}

/**
 * Hands results from one screen to another without keeping UI references (Koin single). Each message is taken once.
 * Facts for C1 are kept by task id until replaced.
 */
class UiMessageRelay {
    private val pending = MutableStateFlow<List<UiMessage>>(emptyList())
    val messages: StateFlow<List<UiMessage>> = pending.asStateFlow()

    private val completions = mutableMapOf<TaskId, CompletionSummary>()

    fun post(message: UiMessage) = pending.update { it + message }

    /** Removes and returns the first message matching [predicate]. */
    fun take(predicate: (UiMessage) -> Boolean): UiMessage? {
        var taken: UiMessage? = null
        pending.update { list ->
            val found = list.firstOrNull(predicate)
            taken = found
            if (found == null) list else list - found
        }
        return taken
    }

    fun putCompletion(summary: CompletionSummary) {
        completions[summary.taskId] = summary
    }

    fun completion(taskId: TaskId): CompletionSummary? = completions[taskId]
}

/** No-repeat rotation of the 12 done-moment lines of plan §7.5 (AC-F7-1). */
class DoneLineRotation(private val count: Int = DONE_LINE_COUNT, random: Random = Random.Default) {
    private val order = (0 until count).shuffled(random)
    private var next = 0

    fun nextIndex(): Int {
        val index = order[next % count]
        next++
        return index
    }

    companion object {
        const val DONE_LINE_COUNT = 12
    }
}

/** Picks the next line of a set of [count] so that the same line never shows twice in a row. */
class LineRotation(private val count: Int, random: Random = Random.Default) {
    private var last = random.nextInt(count)

    fun next(): Int {
        last = (last + 1) % count
        return last
    }
}

/** What X1 shows (plan §6.5.7). */
data class SupportRequest(val nothingLeftToSort: Boolean = false, val id: Long = 0)

/**
 * Opens the X1 support card hosted once at the root of `App()` (plan §7.3). Any ViewModel may call [show]; closing
 * returns the user exactly where they were.
 */
class SupportSheetController {
    private val state = MutableStateFlow<SupportRequest?>(null)
    val request: StateFlow<SupportRequest?> = state.asStateFlow()
    private var nextId = 0L

    fun show(nothingLeftToSort: Boolean = false) {
        state.value = SupportRequest(nothingLeftToSort, ++nextId)
    }

    fun dismiss() {
        state.value = null
    }
}

/** Contact and store constants. OD: the owner confirms the feedback address before release. */
object AppContact {
    const val FEEDBACK_EMAIL = "feedback@hopcrumb.app"
}
