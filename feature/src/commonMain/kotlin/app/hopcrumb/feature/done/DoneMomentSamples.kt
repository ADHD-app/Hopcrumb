package app.hopcrumb.feature.done

import app.hopcrumb.core.domain.model.CelebrationLevel
import app.hopcrumb.core.domain.model.TaskId

internal object DoneMomentSamples {
    val full = DoneMomentUiState(
        taskId = TaskId("t1"),
        taskTitle = "Clean my room",
        lineIndex = 0,
        stepsDone = 6,
        minutesTaken = 23,
    )
    /** Before the setting is read: no bird and no confetti yet. */
    val loading = full.copy(loaded = false, taskTitle = "", stepsDone = 0, minutesTaken = 0)
    val subtle = full.copy(celebration = CelebrationLevel.SUBTLE, lineIndex = 4, stepsDone = 1, minutesTaken = 0)
}
