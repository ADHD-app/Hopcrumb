package app.hopcrumb.feature.home

import app.hopcrumb.feature.common.FinishLine
import androidx.compose.runtime.Immutable
import app.hopcrumb.core.domain.model.BrainWeatherCheckIn
import app.hopcrumb.core.domain.model.EnergyLevel
import app.hopcrumb.core.domain.model.MoodLevel
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.feature.common.HelperDownloadUi

/** Section a task row is in (AC-F8-1). Within a section: most recently touched first (AC-F8-6), sorted by the VM. */
enum class HomeSection { ROUTINES, READY, TO_BREAK_DOWN, RESTING, DONE }

/**
 * One task row (AC-F8-3): title, progress "2 of 6", remaining time "about 15 min left", a bell if a reminder is set.
 * No due dates, priorities, tags or red states (AC-F8-5).
 */
@Immutable
data class HomeTaskItem(
    val id: TaskId,
    val title: String,
    val stepsDone: Int = 0,
    val stepsTotal: Int = 0,
    /** Sum of the estimates of steps not done; null when unknown. */
    val minutesLeft: Int? = null,
    val hasReminder: Boolean = false,
    /** Ready section: in-progress tasks show "Paused at step {n}" (1-based). */
    val pausedAtStep: Int? = null,
    /** Share of the task's time done (0..1) for the thin time-left bar; null hides it (docs/plans/TIME_BLINDNESS.md). */
    val doneFraction: Float? = null,
)

/** The Now card: most recently touched in-progress task and its next step, with [Continue] (AC-F8-1). */
@Immutable
data class HomeNowItem(val task: HomeTaskItem, val nextStepText: String?, val finish: FinishLine? = null)

/** One-off Home cards (at most one at a time). */
sealed interface HomeCard {
    /** Daily check-in offer after the first completed task (AC-F9-6). */
    data object DailyCheckInOffer : HomeCard

    /** Plus card after the 3rd completed task (plan §7.6 rule 2); [priceText] is the store-formatted price. */
    data class Plus(val priceText: String) : HomeCard
}

/** Snackbars on Home. [id] keys each showing. */
sealed interface HomeSnackbar {
    val id: Long

    /** "Let go. Good call." + Undo (AC-F8-4: archive with Undo 5 s). */
    data class LetGo(override val id: Long, val taskId: TaskId) : HomeSnackbar

    /**
     * F7 snackbar variant (AC-F7-6) and celebration "Off" (AC-F7-2, "Done: {task}"). [lineIndex] picks the done line;
     * null shows only "Done: {task}". Has Undo.
     */
    data class TaskDone(override val id: Long, val taskId: TaskId, val taskTitle: String, val lineIndex: Int?) : HomeSnackbar
}

/**
 * UI state of the optional, local-only Brain Weather check-in. [optedIn] is off by default; nothing is shown as a
 * stored mood until the user explicitly saves. [draft*] fields back the sheet and are never persisted.
 */
@Immutable
data class BrainWeatherUi(
    val optedIn: Boolean = false,
    val checkIn: BrainWeatherCheckIn? = null,
    val sheetOpen: Boolean = false,
    val draftEnergy: EnergyLevel? = null,
    val draftMood: MoodLevel? = null,
    val draftPauseDay: Boolean = false,
) {
    /** True once the user has chosen both halves of the metaphor. */
    val draftComplete: Boolean get() = draftEnergy != null && draftMood != null
}

/** H1 Home (F8). */
@Immutable
data class HomeUiState(
    /** Show the loading line; the VM sets it only after 300 ms without data. */
    val showLoading: Boolean = false,
    /** Read error: "Something went wrong opening your tasks…" [Try again] [Export what can be read]. */
    val loadError: Boolean = false,
    /** "Unfinished dump" first row (AC-F2-10). */
    val hasUnfinishedDump: Boolean = false,
    val now: HomeNowItem? = null,
    /** "Today's routines" above Ready (docs/plans/ROUTINES.md R7); shown only on days a routine is due. */
    val todaysRoutines: List<HomeTaskItem> = emptyList(),
    /** Today's occurrences done; with none left open the section shows one quiet line. */
    val routinesDoneToday: Int = 0,
    /** Other in-progress tasks first (with [HomeTaskItem.pausedAtStep]), then tasks with steps. */
    val ready: List<HomeTaskItem> = emptyList(),
    /** Each row has [Break it down]; new tasks from a dump come first (AC-F3-8). */
    val toBreakDown: List<HomeTaskItem> = emptyList(),
    /** Untouched 7 days; collapsed by default; [Bring back] [Let go]. */
    val resting: List<HomeTaskItem> = emptyList(),
    val restingExpanded: Boolean = false,
    /** Done section (collapsed by default) and its "{n} done today" count (AC-F7-5). */
    val done: List<HomeTaskItem> = emptyList(),
    val doneTodayCount: Int = 0,
    val doneExpanded: Boolean = false,
    /** Mic next to the Brain dump button only when on-device recognition is available (AC-F8-2). */
    val micAvailable: Boolean = false,
    val card: HomeCard? = null,
    val snackbar: HomeSnackbar? = null,
    /**
     * The helper download card, on phones without built-in AI only: progress while it runs or is paused, then "ready"
     * or "stopped" after a download seen in this session, until dismissed.
     */
    val helperDownload: HelperDownloadUi? = null,
    /** The deterministic "What now?" shortlist; null hides the card (empty / error / loading states). */
    val whatNow: WhatNowRecommendation? = null,
    /** Local-only, opt-in mood/energy check-in and its sheet state. */
    val brainWeather: BrainWeatherUi = BrainWeatherUi(),
) {
    private val hasOpenTasks: Boolean get() =
        now != null || ready.isNotEmpty() || toBreakDown.isNotEmpty() || resting.isNotEmpty() || todaysRoutines.isNotEmpty()

    /** Nothing at all yet: the empty state (never a dead end). */
    val isEmpty: Boolean get() = !showLoading && !loadError && !hasUnfinishedDump && !hasOpenTasks && done.isEmpty()

    /** Everything done: "All clear. Nothing waiting." */
    val isAllClear: Boolean get() = !showLoading && !loadError && !hasOpenTasks && done.isNotEmpty()
}

sealed interface HomeEvent {
    /** Bottom bar "Brain dump" → D1 with the field focused (AC-F2-5). */
    data object BrainDump : HomeEvent

    /** Mic next to "Brain dump" → D1 listening. */
    data object BrainDumpByVoice : HomeEvent

    data object OpenSettings : HomeEvent

    /** Top bar → R1 Routines (docs/plans/ROUTINES.md R6). */
    data object OpenRoutines : HomeEvent

    /** Tap a row or the Now card → T1. */
    data class OpenTask(val taskId: TaskId) : HomeEvent

    /** [Continue] on the Now card → F1 on the first step not done (AC-F6-1). */
    data class Continue(val taskId: TaskId) : HomeEvent

    /** [Break it down] → T1 with the breakdown starting. */
    data class BreakDown(val taskId: TaskId) : HomeEvent

    /** Row menu "Done" (snackbar version of the Done moment, AC-F7-6). */
    data class MarkDone(val taskId: TaskId) : HomeEvent

    /** Row menu "Remind me" → R1 sheet. */
    data class RemindMe(val taskId: TaskId) : HomeEvent

    /** Row menu or Resting "Let go" (archive with Undo). */
    data class LetGo(val taskId: TaskId) : HomeEvent

    /** Resting [Bring back]. */
    data class BringBack(val taskId: TaskId) : HomeEvent

    data object ToggleResting : HomeEvent
    data object ToggleDone : HomeEvent

    /** "Unfinished dump" row → D1 with the draft. */
    data object OpenUnfinishedDump : HomeEvent

    /** Empty state "Try an example" → D1 with sample text. */
    data object TryExample : HomeEvent

    /** Read error [Try again]. */
    data object Retry : HomeEvent

    /** Read error [Export what can be read]. */
    data object ExportReadable : HomeEvent

    /** Daily check-in offer: [Turn it on] / [No thanks]. */
    data object AcceptDailyCheckIn : HomeEvent
    data object DismissDailyCheckIn : HomeEvent

    /** Plus card: [See what's in it] (opens P1) / dismiss. */
    data object OpenPlus : HomeEvent
    data object DismissPlusCard : HomeEvent

    /** Helper download card: tap → Settings → AI and steps; Pause / Resume / Try again; Nice / Not now. */
    data object OpenHelperSettings : HomeEvent
    data object PauseHelperDownload : HomeEvent
    data object ResumeHelperDownload : HomeEvent

    /** Cancel on the card: the partial download is dropped; Settings, onboarding and the notification follow. */
    data object CancelHelperDownload : HomeEvent
    data object RetryHelperDownload : HomeEvent
    data object DismissHelperDownload : HomeEvent

    /** Snackbar Undo. */
    data class SnackbarUndo(val snackbarId: Long) : HomeEvent

    /** Snackbar timed out or was dismissed. */
    data class SnackbarDismissed(val snackbarId: Long) : HomeEvent

    // --- Research-driven v2: "What now?" + Brain Weather -------------------------------------------------------

    /** Recompute the shortlist from current local data (and refresh the optional AI rationale). */
    data object RefreshWhatNow : HomeEvent

    /** One-tap entry on Home → the Brain Weather sheet. */
    data object OpenBrainWeather : HomeEvent
    data object DismissBrainWeather : HomeEvent

    /** Sheet selections; [SaveBrainWeather] is the only thing that stores a check-in. */
    data class SetBrainWeatherEnergy(val energy: EnergyLevel) : HomeEvent
    data class SetBrainWeatherMood(val mood: MoodLevel) : HomeEvent

    /** Explicit opt-in. Off hides the check-in and keeps the default (ideal-first) ambition. */
    data class SetBrainWeatherOptIn(val enabled: Boolean) : HomeEvent

    /** Save the drafted check-in; also an explicit opt-in. */
    data object SaveBrainWeather : HomeEvent

    /** "Forget this": deletes the check-in from memory immediately. */
    data object ClearBrainWeather : HomeEvent

    /** Guilt-free pause day: nothing expected, no streak to break. Can be toggled from the sheet or the card. */
    data class SetPauseDay(val enabled: Boolean) : HomeEvent

    /** Open one of the recommended tasks. */
    data class OpenRecommended(val taskId: TaskId) : HomeEvent
}
