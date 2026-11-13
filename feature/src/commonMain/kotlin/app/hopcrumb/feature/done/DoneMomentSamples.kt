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
    val subtle = full.copy(celebration = CelebrationLevel.SUBTLE, lineIndex = 4, stepsDone = 1, minutesTaken = 0)
}
