package app.hopcrumb.core.domain.model

data class BrainDump(
    val id: BrainDumpId,
    /** Never rewritten. */
    val rawText: String,
    val inputMethod: InputMethod,
    val status: BrainDumpStatus,
    val splitMethod: SplitMethod?,
    val createdAt: EpochMs,
    val processedAt: EpochMs?,
)

data class Task(
    val id: TaskId,
    /** 1..120 characters. */
    val title: String,
    /** 0..500 characters; sent to the model. */
    val notes: String?,
    val status: TaskStatus,
    val brainDumpId: BrainDumpId?,
    val detailLevel: DetailLevel,
    val templateId: TemplateId?,
    val createdAt: EpochMs,
    val updatedAt: EpochMs,
    val lastTouchedAt: EpochMs,
    val completedAt: EpochMs?,
    val archivedAt: EpochMs?,
    /** Set on a routine's occurrence (docs/plans/ROUTINES.md R1); null for a one-off task. */
    val routineId: RoutineId? = null,
    /** Local date the occurrence is for, as days since 1970-01-01; exactly one per routine and day (R2). */
    val occurrenceDay: Long? = null,
)

data class Step(
    val id: StepId,
    val taskId: TaskId,
    /** 0-based, dense. */
    val position: Int,
    /** 1..140 characters; model output ≤ 90. */
    val text: String,
    /** 1..180. */
    val estimateMin: Int?,
    val status: StepStatus,
    val source: StepSource,
    val editedByUser: Boolean,
    /** Step replaced by "Make this smaller". */
    val parentStepId: StepId?,
    val createdAt: EpochMs,
    val completedAt: EpochMs?,
)

data class FocusSession(
    val id: FocusSessionId,
    val taskId: TaskId,
    val state: FocusSessionState,
    val startedAt: EpochMs,
    val endedAt: EpochMs?,
    val endReason: FocusEndReason?,
    val currentStepId: StepId?,
    val timer: TimerState?,
    val stepRuns: List<StepRun>,
)

data class StepRun(
    val stepId: StepId,
    val startedAt: EpochMs,
    val endedAt: EpochMs?,
    val plannedSec: Int,
    val activeSec: Int,
    val outcome: StepOutcome?,
)

/**
 * remainingSec = plannedSec - accumulatedSec - (if running: (now - lastStartedAt) / 1000). Negative = overtime, shown counting up.
 * endAt (for alarms and notifications) = lastStartedAt + (plannedSec - accumulatedSec) * 1000, defined only while running.
 */
data class TimerState(
    val plannedSec: Int,
    val running: Boolean,
    val lastStartedAt: EpochMs?,
    val accumulatedSec: Int,
)

data class Reminder(
    val id: ReminderId,
    val kind: ReminderKind,
    val taskId: TaskId?,
    val fireAt: EpochMs,
    val status: ReminderStatus,
    /** 0..3. */
    val snoozeCount: Int,
    val createdAt: EpochMs,
)

data class Template(
    val id: TemplateId,
    val name: String,
    val keywords: List<String>,
    val steps: List<TemplateStep>,
    val origin: TemplateOrigin,
    val packId: String?,
    val createdAt: EpochMs,
    val useCount: Int,
)

data class TemplateStep(val text: String, val estimateMin: Int?)

data class Settings(
    val onboardingCompleted: Boolean = false,
    val aiPreference: AiPreference = AiPreference.AUTO,
    val defaultDetail: DetailLevel = DetailLevel.REGULAR,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val plusThemeId: String? = null,
    val timerFaceId: String = "ring",
    val showTimerDigits: Boolean = true,
    val autoStartTimer: Boolean = true,
    val keepScreenOnInFocus: Boolean = true,
    /** The Focus timer on the lock screen shows the step and task text; off shows only "Focus timer" and the time. */
    val lockScreenShowsStep: Boolean = true,
    /** "Use my real times for estimates" (docs/plans/TIME_BLINDNESS.md): off shows estimates as typed or generated. */
    val useRealTimes: Boolean = true,
    /** "Reset my timing": samples that ended at or before this are ignored. */
    val timingResetAt: EpochMs? = null,
    /** "Time cues": a soft haptic at halfway and at 2 minutes left in Focus (D9). */
    val timeCues: Boolean = false,
    /** "Work with me" is on when Focus opens (docs/plans/FOCUS_COMPANION.md C5). */
    val companionDefault: Boolean = false,
    /** Companion check-ins every this many focused minutes: 5, 10 or 15; 0 = off. */
    val checkInMinutes: Int = 10,
    /** "Companion sounds": a soft chime with a check-in. */
    val companionSounds: Boolean = false,
    /** Room sound in Focus (docs/plans/FOCUS_COMPANION.md C7): null = off. Foreground only. */
    val ambientSound: AmbientSound? = null,
    /** Room sound volume, 0..100. */
    val ambientVolume: Int = 50,
    val timerSound: Boolean = true,
    val haptics: Boolean = true,
    val celebration: CelebrationLevel = CelebrationLevel.FULL,
    val celebrationSound: Boolean = true,
    val dailyCheckInEnabled: Boolean = false,
    val dailyCheckInMinuteOfDay: Int = 9 * 60,
    val dailyCheckInIgnoredDays: Int = 0,
    val quietStartMinuteOfDay: Int = 21 * 60,
    val quietEndMinuteOfDay: Int = 8 * 60,
    val modelWifiOnly: Boolean = true,
    val plusCardShownCount: Int = 0,
    val plusCardDismissedAt: EpochMs? = null,
    val reviewPromptRequestedAt: EpochMs? = null,
    val dailyCheckInOfferShown: Boolean = false,
    val nudgeRotationIndex: Int = 0,
)

data class LocalModel(
    val status: LocalModelStatus,
    val modelId: String?,
    val version: String?,
    val sizeBytes: Long?,
    val downloadedBytes: Long,
    val sha256: String?,
    val failure: ModelFailure?,
    val installedAt: EpochMs?,
    val measuredTokensPerSec: Float?,
)

data class ModelState(val platform: PlatformAiStatus, val platformModelName: String?, val local: LocalModel)

data class Entitlement(val plus: Boolean, val purchasedAt: EpochMs?, val lastVerifiedAt: EpochMs?, val pending: Boolean)

/** On-device counters only; shown in Settings → Your data; in the export; never sent. */
data class LocalStats(
    val tasksCreated: Int,
    val tasksCompleted: Int,
    val stepsCompleted: Int,
    val breakdownsByTier: Map<AiTier, Int>,
    val fallbacksToTemplate: Int,
    val makeSmallerUses: Int,
    val stuckUses: Int,
    val focusSessions: Int,
    val firstUseAt: EpochMs,
)
