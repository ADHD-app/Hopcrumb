package app.hopcrumb.feature.home

import app.hopcrumb.core.domain.model.BrainWeatherCheckIn
import app.hopcrumb.core.domain.model.EnergyLevel
import app.hopcrumb.core.domain.model.MoodLevel
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.feature.common.HelperDownloadPhase
import app.hopcrumb.feature.common.HelperDownloadUi

internal object HomeSamples {
    private val room = HomeTaskItem(TaskId("t1"), "Clean my room", stepsDone = 2, stepsTotal = 7, minutesLeft = 22, hasReminder = true)
    private val email = HomeTaskItem(TaskId("t2"), "Reply to Sam about Saturday", stepsDone = 1, stepsTotal = 5, minutesLeft = 8, pausedAtStep = 2)
    private val bill = HomeTaskItem(TaskId("t3"), "Pay the phone bill", stepsDone = 0, stepsTotal = 5, minutesLeft = 9)
    private val dentist = HomeTaskItem(TaskId("t4"), "Book the dentist")
    private val laundry = HomeTaskItem(TaskId("t5"), "Laundry")
    private val garage = HomeTaskItem(TaskId("t6"), "Sort the garage", stepsDone = 1, stepsTotal = 6, minutesLeft = 40)
    private val dishes = HomeTaskItem(TaskId("t7"), "Dishes", stepsDone = 7, stepsTotal = 7)

    val populated = HomeUiState(
        hasUnfinishedDump = true,
        now = HomeNowItem(room, nextStepText = "Carry dishes and cups to the kitchen"),
        ready = listOf(email, bill),
        toBreakDown = listOf(dentist, laundry),
        resting = listOf(garage),
        done = listOf(dishes),
        doneTodayCount = 1,
        micAvailable = true,
    )
    val expanded = populated.copy(restingExpanded = true, doneExpanded = true)
    val empty = HomeUiState()
    val allClear = HomeUiState(done = listOf(dishes), doneTodayCount = 1)
    val loading = HomeUiState(showLoading = true)
    val error = HomeUiState(loadError = true)
    val withCheckInCard = populated.copy(card = HomeCard.DailyCheckInOffer)
    val withPlusCard = populated.copy(card = HomeCard.Plus(priceText = "US$4.99"))
    val withLetGoSnackbar = populated.copy(snackbar = HomeSnackbar.LetGo(id = 1, taskId = TaskId("t3")))
    val withDoneSnackbar = populated.copy(
        snackbar = HomeSnackbar.TaskDone(id = 2, taskId = TaskId("t7"), taskTitle = "Dishes", lineIndex = 0),
    )
    val downloading = empty.copy(helperDownload = HelperDownloadUi(HelperDownloadPhase.DOWNLOADING, 312_000_000L, 740_000_000L))
    val downloadPaused = populated.copy(helperDownload = HelperDownloadUi(HelperDownloadPhase.PAUSED, 312_000_000L, 740_000_000L))
    val downloadDone = populated.copy(helperDownload = HelperDownloadUi(HelperDownloadPhase.DONE, 740_000_000L, 740_000_000L))
    val downloadFailed = populated.copy(helperDownload = HelperDownloadUi(HelperDownloadPhase.FAILED, 100_000_000L, 740_000_000L))

    // --- Research-driven v2 samples ---------------------------------------------------------------------------
    private val fullRecommendation = WhatNowRecommendation(
        ideal = listOf(
            RecommendedTask(TaskId("t2"), "Reply to Sam about Saturday", WhatNowReason.NEXT_STEP_READY),
            RecommendedTask(TaskId("t1"), "Clean my room", WhatNowReason.RECENT_AND_READY),
            RecommendedTask(TaskId("t3"), "Pay the phone bill", WhatNowReason.SHORT_AND_EASY),
        ),
        baseline = RecommendedTask(TaskId("t3"), "Pay the phone bill", WhatNowReason.SHORT_AND_EASY),
        reason = WhatNowReason.NEXT_STEP_READY,
        ambition = WhatNowAmbition.FULL,
    )
    val withWhatNow = populated.copy(whatNow = fullRecommendation)
    val withWhatNowLowEnergy = withWhatNow.copy(
        whatNow = fullRecommendation.copy(
            ideal = emptyList(),
            reason = WhatNowReason.LOW_ENERGY_BASELINE,
            ambition = WhatNowAmbition.BASELINE_ONLY,
        ),
    )
    val brainWeatherSaved = withWhatNow.copy(
        brainWeather = BrainWeatherUi(
            optedIn = true,
            checkIn = BrainWeatherCheckIn(EnergyLevel.LOW, MoodLevel.HAZY),
        ),
    )
    val brainWeatherSheet = brainWeatherSaved.copy(
        brainWeather = brainWeatherSaved.brainWeather.copy(
            sheetOpen = true,
            draftEnergy = EnergyLevel.LOW,
            draftMood = MoodLevel.HAZY,
        ),
    )
}
