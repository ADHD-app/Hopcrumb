package app.hopcrumb.feature.done

import androidx.compose.runtime.Immutable
import app.hopcrumb.core.domain.model.CelebrationLevel
import app.hopcrumb.core.domain.model.TaskId

/**
 * C1 Done moment (F7). Facts only, no judgement and no comparison with the estimate (AC-F7-1).
 * With [CelebrationLevel.OFF] the ViewModel skips this screen and Home shows the snackbar (AC-F7-2).
 */
@Immutable
data class DoneMomentUiState(
    val taskId: TaskId,
    val taskTitle: String,
    /** Index into `done_lines`; the ViewModel rotates without repeats. */
    val lineIndex: Int,
    val stepsDone: Int,
    /** Real time taken in whole minutes (0 = under a minute). */
    val minutesTaken: Int,
    /** FULL animates (≤ 1.5 s); SUBTLE (and reduced motion) shows the bird's still frame and no confetti. */
    val celebration: CelebrationLevel = CelebrationLevel.FULL,
    /** False until the facts and the celebration setting are read, so a SUBTLE user never sees FULL start. */
    val loaded: Boolean = true,
)

sealed interface DoneMomentEvent {
    /** Primary "Back to my list" (AC-F7-4). */
    data object BackToList : DoneMomentEvent

    /** "What's next?" (AC-F7-4). */
    data object WhatsNext : DoneMomentEvent
}
