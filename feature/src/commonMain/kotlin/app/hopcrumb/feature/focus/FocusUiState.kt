package app.hopcrumb.feature.focus

import app.hopcrumb.feature.common.FinishLine
import androidx.compose.runtime.Immutable
import app.hopcrumb.core.domain.model.CelebrationLevel
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.TaskId

/**
 * F1 Focus (F6). One step at a time. Timer values are computed by the ViewModel from `TimerState` once a second
 * (plan §8.2): [remainingSeconds] goes negative in overtime and the ring counts up.
 */
@Immutable
data class FocusUiState(
    val taskId: TaskId,
    val taskTitle: String,
    /** Current step; `null` while loading or when only skipped steps are left. */
    val stepId: StepId?,
    val stepText: String,
    /** 1-based position of the current step ("Step 2 of 6"). */
    val stepNumber: Int,
    val stepCount: Int,
    /** Timer length: the step estimate clamped to 2–60 min, 5 min without one, 2 min in "Do 2 minutes only". */
    val totalSeconds: Int,
    /** Seconds left; negative = overtime (counts up in the same colour). */
    val remainingSeconds: Int,
    val running: Boolean,
    /** Setting "Show timer digits" (AC-F6-5). */
    val showDigits: Boolean = true,
    /** "Do 2 minutes only" is active: the overtime line changes (AC-F6-9). */
    val twoMinuteMode: Boolean = false,
    /** Done was tapped: show the ≤ 600 ms acknowledgement, then the UI emits [FocusEvent.DoneAcknowledged]. */
    val acknowledging: Boolean = false,
    /** Settings "Celebrations": FULL plays the short step hop, SUBTLE shows its still frame, OFF shows nothing. */
    val celebration: CelebrationLevel = CelebrationLevel.FULL,
    /** Non-empty only when every remaining step was skipped (AC-F6-8): shows the short list instead of a step. */
    val skippedLeft: List<SkippedStepItem> = emptyList(),
    /** One inline permission card at a time (plan §8.2 item 7), or none. */
    val permissionCard: FocusPermissionCard? = null,
    /** Text of the "Edit this step" dialog while it is open (AC-F6-14: the timer keeps running). */
    val editingText: String? = null,
    /** The "I'm stuck" sheet while it is open. */
    val stuckSheet: StuckSheetUiState? = null,
    val loading: Boolean = false,
    /** "Done around 4:35" for the whole task, live timer included (docs/plans/TIME_BLINDNESS.md §4.3). */
    val finish: FinishLine? = null,
    /** The focus companion; null when "Work with me" is off (docs/plans/FOCUS_COMPANION.md §4.2). */
    val companion: CompanionUi? = null,
    /** Routine mode with auto-advance on: seconds until the next step starts ("Next step in 3…"), else null (R10). */
    val autoAdvanceIn: Int? = null,
    /** Room sound (C7): the chosen loop or null, its volume 0..100, and whether the picker is open. */
    val roomSound: app.hopcrumb.core.domain.model.AmbientSound? = null,
    val roomVolume: Int = 50,
    val roomSoundOpen: Boolean = false,
    /** Ambient co-presence panel while "Focus together" is on; null when off. Local-only and simulated. */
    val presence: PresenceUi? = null,
    /** The "Focus together" setup sheet while it is open. */
    val presenceSheet: PresenceSheetUiState? = null,
) {
    val overtime: Boolean get() = remainingSeconds < 0
    val onlySkippedLeft: Boolean get() = skippedLeft.isNotEmpty()
}

/**
 * The bird beside the step (docs/plans/FOCUS_COMPANION.md). One [bubble] at a time; a due check-in waits while the
 * edit dialog, the stuck sheet or the Done acknowledgement is up (C2).
 */
@Immutable
data class CompanionUi(
    val bubble: CompanionBubble? = null,
    val mascot: CompanionMascot = CompanionMascot.WORKING,
)

@Immutable
sealed interface CompanionBubble {
    /** One line when Focus starts or the companion is switched on; index into the start lines. */
    data class Start(val line: Int) : CompanionBubble

    /** Check-in [number] of the session (1-based), with Yes · Make it smaller · Break; [line] indexes the check-in lines. */
    data class CheckIn(val number: Int, val line: Int) : CompanionBubble

    /** The 5-minute break (C3): the step timer is paused and the bird naps. */
    data class Break(val remainingSec: Int) : CompanionBubble
}

/** What the bird is doing: its own task while the timer runs, resting while paused, napping on a break. */
enum class CompanionMascot { WORKING, RESTING, NAPPING }

/**
 * How noticeable the simulated co-presence is. This is a salience knob for a local animation, never a measure of any
 * real person's activity: there is no camera, microphone, network, account or other user anywhere in this feature.
 */
enum class PresenceSalience { QUIET, GENTLE, NOTICEABLE }

/**
 * The "Focus together" panel (research: ambient co-presence / body doubling). [intention] is the one-line declaration
 * made at the start; [checkInLine] indexes `presence_checkin_1..4` while a gentle, self-reflective line is showing.
 */
@Immutable
data class PresenceUi(
    val intention: String,
    val salience: PresenceSalience,
    /** 2 for Quiet, 3 for Gentle, 4 for Noticeable. Decorative local crumbs, no semantics. */
    val crumbCount: Int,
    val checkInLine: Int? = null,
    val checkInNumber: Int = 0,
)

/** State of the opt-in sheet. [running] reflects whether presence is active while the sheet is open. */
@Immutable
data class PresenceSheetUiState(
    val intention: String = "",
    val salience: PresenceSalience = PresenceSalience.GENTLE,
    val running: Boolean = false,
)

/** Line counts of the gentle check-in set in `strings_focus_v2.xml`. */
object PresenceLines {
    const val CHECK_IN = 4
}

/** Line counts of the companion sets in `strings_companion.xml`; the screen maps an index to its resource. */
object CompanionLines {
    const val START = 4
    const val CHECK_IN = 4
    const val END_FOR_NOW = 3
}

@Immutable
data class SkippedStepItem(val stepId: StepId, val text: String, val estimateMin: Int?)

/** Inline cards of plan §8.2 item 7, each shown once and dismissible. */
enum class FocusPermissionCard {
    /** "Show your timer outside the app? [Allow]" → POST_NOTIFICATIONS. */
    SHOW_TIMER_OUTSIDE,

    /** "Ring right on time? [Allow in Settings]" → ACTION_REQUEST_SCHEDULE_EXACT_ALARM. */
    EXACT_ALARM,
}

/**
 * F2 "I'm stuck" sheet (AC-F6-9). The nudge is [nudgeText] when the built-in AI wrote one, otherwise the canned line
 * at [cannedNudgeIndex] of `canned_nudges` (the ViewModel owns the no-repeat rotation and the 3 s timeout).
 */
@Immutable
data class StuckSheetUiState(
    val nudgeText: String? = null,
    val cannedNudgeIndex: Int = 0,
    val nudgeLoading: Boolean = false,
    /** AI-written single trivial first action when available; the deterministic canned line is the fallback. */
    val tinyStepText: String? = null,
    /** Index into `canned_nudges` used as the deterministic first-step fallback. */
    val tinyStepCannedIndex: Int? = null,
    val tinyStepLoading: Boolean = false,
    /** Seconds left on the optional starter, or null while it is not running. */
    val starterSecondsLeft: Int? = null,
    /** The starter ended: offer a gentle "Ready for the next tiny step?" instead of a harsh ring. */
    val starterDone: Boolean = false,
    /** Selected starter length in seconds, clamped to 10..30. */
    val starterSeconds: Int = 20,
)

sealed interface FocusEvent {
    /** Primary: the step is done (AC-F6-7). */
    data object Done : FocusEvent

    /** The acknowledgement finished (immediately with reduced motion); advance to the next step or C1. */
    data object DoneAcknowledged : FocusEvent

    /** Tap on the ring or the Pause/Resume button (AC-F6-4). */
    data object TogglePause : FocusEvent

    /** Chips "+2" and "+5" (AC-F6-4). */
    data class AddMinutes(val minutes: Int) : FocusEvent

    data object OpenStuck : FocusEvent

    /** Overflow → Skip (AC-F6-8): marked skipped, moves to the end. */
    data object Skip : FocusEvent

    data object EditStep : FocusEvent
    data class EditTextChanged(val text: String) : FocusEvent
    data object EditSave : FocusEvent
    data object EditDismiss : FocusEvent

    /** Overflow → See all steps: session paused, back to T1. */
    data object SeeAllSteps : FocusEvent

    /** Overflow → End for now, and system/top-bar Back (AC-F6-10): pause, back to T1, no dialog. */
    data object EndForNow : FocusEvent

    /** Only-skipped list: [Do this one]. */
    data class DoSkippedStep(val stepId: StepId) : FocusEvent

    /** Only-skipped list: [Finish without them]. */
    data object FinishWithoutSkipped : FocusEvent

    /** "Wait" on the routine-mode countdown: stay on this step (docs/plans/ROUTINES.md R10). */
    data object CancelAutoAdvance : FocusEvent

    data class PermissionAllow(val card: FocusPermissionCard) : FocusEvent
    data class PermissionDismiss(val card: FocusPermissionCard) : FocusEvent
}

/** Room sound picker (docs/plans/FOCUS_COMPANION.md C7). Choices are remembered in Settings. */
sealed interface RoomSoundEvent : FocusEvent {
    data object Open : RoomSoundEvent
    data class Select(val sound: app.hopcrumb.core.domain.model.AmbientSound?) : RoomSoundEvent
    data class Volume(val percent: Int) : RoomSoundEvent
    data object Close : RoomSoundEvent
}

/** Focus companion actions (docs/plans/FOCUS_COMPANION.md §4.2). */
sealed interface CompanionEvent : FocusEvent {
    /** Overflow → "Work with me": switches the remembered setting. */
    data object Toggle : CompanionEvent
    data object CheckInYes : CompanionEvent
    data object CheckInSmaller : CompanionEvent
    data object CheckInBreak : CompanionEvent

    /** "Back to it" during the break, or the break ran out. */
    data object EndBreak : CompanionEvent

    /** Hides the start line. */
    data object DismissBubble : CompanionEvent
}

/** Actions of the "I'm stuck" sheet; also [FocusEvent]s so the sheet shares the Focus handler. */
sealed interface StuckSheetEvent : FocusEvent {
    data object MakeSmaller : StuckSheetEvent

    /** Sets the timer to 2:00 (AC-F6-9). */
    data object TwoMinutesOnly : StuckSheetEvent
    data object SkipForNow : StuckSheetEvent
    data object Dismiss : StuckSheetEvent

    /** (Re)generate the single trivial first action; falls back to a deterministic canned line. */
    data object RequestTinyStep : StuckSheetEvent

    /** Choose a 10..30 second starter length. */
    data class SelectStarterSeconds(val seconds: Int) : StuckSheetEvent

    /** Start the optional micro-timer; it ends with a gentle nudge, never a harsh ring. */
    data object StartStarter : StuckSheetEvent
    data object DismissStarterNudge : StuckSheetEvent
}

/**
 * Ambient co-presence (research: body doubling). Opt-in, local-only and simulated: no camera, no microphone, no
 * network, no account, no real other users. All copies say so plainly.
 */
sealed interface PresenceEvent : FocusEvent {
    /** Overflow → "Focus together": opens the setup sheet. */
    data object Open : PresenceEvent
    data object Close : PresenceEvent
    data class IntentionChanged(val text: String) : PresenceEvent
    data class SetSalience(val salience: PresenceSalience) : PresenceEvent
    data object Start : PresenceEvent
    data object Stop : PresenceEvent
    /** Marks the current gentle check-in as seen. */
    data object DismissCheckIn : PresenceEvent
}
