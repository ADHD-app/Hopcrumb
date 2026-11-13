package app.hopcrumb.feature.task

import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.model.StepStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TemplateId

/** Sample states of T1, T2 and the estimate sheet for previews, tests and the temporary nav entry. */
internal object TaskDetailSamples {
    private val taskId = TaskId("sample-task")

    private val tidySteps = listOf(
        "Grab one trash bag" to 1,
        "Put all visible trash in the bag" to 5,
        "Carry dishes and cups to the kitchen" to 3,
        "Put dirty clothes in the hamper" to 4,
        "Clear one surface" to 5,
        "Put loose items back where they live" to 10,
        "Take the trash bag out" to 2,
    )

    val steps: List<StepItem> = tidySteps.mapIndexed { i, (text, min) ->
        StepItem(id = StepId("s$i"), text = text, estimateMin = min, status = StepStatus.TODO)
    }

    val suggestion = TemplateSuggestion(
        templateId = TemplateId("tidy_room"),
        name = "Tidy a room",
        previewSteps = tidySteps.take(3).map { it.first },
        stepCount = tidySteps.size,
    )

    val loading = TaskDetailUiState(taskId = taskId)

    val noStepsNone = TaskDetailUiState(
        taskId = taskId,
        mode = TaskDetailMode.NO_STEPS,
        title = "Clean my room",
        dumpDateLabel = "12 Nov",
        tier = AiTier.NONE,
        templateSuggestion = suggestion,
    )

    val noStepsAi = noStepsNone.copy(tier = AiTier.PLATFORM, templateSuggestion = null)

    val generatingFirst = noStepsAi.copy(mode = TaskDetailMode.GENERATING, generationStage = GenerationStage.FIRST_STEP)

    val generatingStreaming = generatingFirst.copy(
        steps = steps.take(2),
        generationStage = GenerationStage.MORE_STEPS,
    )

    val generatingStillWriting = generatingStreaming.copy(generationStage = GenerationStage.STILL_WRITING)

    val paused = generatingStreaming.copy(mode = TaskDetailMode.PAUSED, source = StepSource.AI_PLATFORM)

    val hasStepsTemplate = noStepsNone.copy(
        mode = TaskDetailMode.HAS_STEPS,
        templateSuggestion = null,
        steps = steps.mapIndexed { i, s -> if (i == 0) s.copy(status = StepStatus.DONE) else s }
            .map { if (it.id == StepId("s4")) it.copy(estimateMin = null) else it },
        source = StepSource.TEMPLATE,
        templateName = "Tidy a room",
        hasProgress = true,
    )

    val hasStepsAi = noStepsAi.copy(
        mode = TaskDetailMode.HAS_STEPS,
        steps = steps.take(5),
        source = StepSource.AI_PLATFORM,
        readyAnnouncementCount = 5,
    )

    val hasStepsFallback = hasStepsAi.copy(
        source = StepSource.TEMPLATE,
        templateName = "Tidy a room",
        showFallbackNotice = true,
        readyAnnouncementCount = null,
    )

    val editing = hasStepsTemplate.copy(editingStepId = StepId("s2"))

    val writeOwn = noStepsNone.copy(
        mode = TaskDetailMode.HAS_STEPS,
        templateSuggestion = null,
        steps = listOf(StepItem(StepId("own0"), "", null, StepStatus.TODO, editedByUser = true)),
        source = StepSource.MANUAL,
        editingStepId = StepId("own0"),
        writingOwnSteps = true,
    )

    val makeSmallerNone = hasStepsTemplate.copy(
        steps = listOf(steps[0], StepItem(StepId("m1"), "", null, StepStatus.TODO, true), StepItem(StepId("m2"), "", null, StepStatus.TODO, true)) +
            steps.drop(2),
        makeSmaller = MakeSmallerUi(newStepIds = listOf(StepId("m1"), StepId("m2")), writing = false, showStarterChips = true),
    )

    val allDone = hasStepsTemplate.copy(steps = steps.map { it.copy(status = StepStatus.DONE) })

    val templatePicker = TemplatePickerUiState(
        freeTemplates = listOf(
            TemplateItem(TemplateId("generic"), "Generic starter", 6, 27),
            TemplateItem(TemplateId("tidy_room"), "Tidy a room", 7, 30),
            TemplateItem(TemplateId("laundry"), "Laundry", 7, 25),
            TemplateItem(TemplateId("email_one"), "Send one email", 5, 9),
        ),
        ownTemplates = listOf(TemplateItem(TemplateId("own-1"), "Sunday reset", 4, null)),
        lockedPacks = listOf(LockedPackItem("home_reset", "Home reset", listOf("Kitchen reset", "Bathroom quick clean"))),
    )

    val templatePickerNoResults = TemplatePickerUiState(query = "zebra")

    val estimatePicker = EstimatePickerUiState(stepId = StepId("s1"), currentMinutes = 5)

    /** Tiny reducer for the temporary nav entry; the ViewModel replaces it. */
    fun reduceLocally(state: TaskDetailUiState, event: TaskDetailEvent): TaskDetailUiState = when (event) {
        TaskDetailEvent.UseSuggestedTemplate -> hasStepsTemplate.copy(hasProgress = false, title = state.title)
        TaskDetailEvent.WriteOwnSteps -> writeOwn.copy(title = state.title)
        TaskDetailEvent.BreakItDown -> hasStepsTemplate.copy(hasProgress = false, title = state.title)
        is TaskDetailEvent.TitleChanged -> state.copy(title = event.title)
        is TaskDetailEvent.NotesChanged -> state.copy(notes = event.notes)
        is TaskDetailEvent.ToggleStepDone -> state.copy(
            steps = state.steps.map {
                if (it.id != event.stepId) it
                else it.copy(status = if (it.status == StepStatus.DONE) StepStatus.TODO else StepStatus.DONE)
            },
        )
        is TaskDetailEvent.EditStep -> state.copy(editingStepId = event.stepId)
        is TaskDetailEvent.StepEditDone -> if (state.editingStepId == event.stepId) state.copy(editingStepId = null) else state
        is TaskDetailEvent.StepTextChanged -> state.copy(
            steps = state.steps.map { if (it.id == event.stepId) it.copy(text = event.text, editedByUser = true) else it },
        )
        TaskDetailEvent.OpenTemplatePicker -> state.copy(templatePicker = templatePicker)
        is TaskDetailEvent.TemplatePicker -> when (event.event) {
            is TemplatePickerEvent.TemplateChosen -> hasStepsTemplate.copy(hasProgress = false, title = state.title)
            TemplatePickerEvent.Dismiss -> state.copy(templatePicker = null)
            else -> state
        }
        is TaskDetailEvent.OpenEstimatePicker -> state.copy(
            estimatePicker = EstimatePickerUiState(event.stepId, state.steps.firstOrNull { it.id == event.stepId }?.estimateMin),
        )
        is TaskDetailEvent.EstimatePicker -> when (val e = event.event) {
            is EstimatePickerEvent.MinutesChosen -> state.copy(
                estimatePicker = null,
                steps = state.steps.map { if (it.id == e.stepId) it.copy(estimateMin = e.minutes) else it },
            )
            EstimatePickerEvent.Dismiss -> state.copy(estimatePicker = null)
        }
        else -> state
    }
}
