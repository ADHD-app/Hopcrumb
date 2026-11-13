package app.hopcrumb.feature.focus

import app.hopcrumb.core.domain.model.CelebrationLevel
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.TaskId

internal object FocusSamples {
    val running = FocusUiState(
        taskId = TaskId("t1"),
        taskTitle = "Clean my room",
        stepId = StepId("s2"),
        stepText = "Put all visible trash in the bag",
        stepNumber = 2,
        stepCount = 7,
        totalSeconds = 300,
        remainingSeconds = 184,
        running = true,
    )

    val paused = running.copy(running = false, permissionCard = FocusPermissionCard.SHOW_TIMER_OUTSIDE)

    val overtime = running.copy(remainingSeconds = -75)

    val twoMinutesOver = running.copy(totalSeconds = 120, remainingSeconds = -5, twoMinuteMode = true)

    /** Done was just tapped: the short step hop plays over the step area. */
    val celebrating = running.copy(acknowledging = true)

    /** Celebrations "Subtle": the bird's still frame instead of the hop. */
    val celebratingSubtle = celebrating.copy(celebration = CelebrationLevel.SUBTLE)

    val stuck = running.copy(stuckSheet = StuckSheetUiState(cannedNudgeIndex = 3))

    val editing = running.copy(editingText = "Put all visible trash in the bag")

    val onlySkipped = running.copy(
        stepId = null,
        stepText = "",
        stepNumber = 7,
        skippedLeft = listOf(
            SkippedStepItem(StepId("s5"), "Clear one surface", 5),
            SkippedStepItem(StepId("s6"), "Put loose items back where they live", 10),
        ),
    )
}
