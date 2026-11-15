package app.hopcrumb.core.domain.model

/**
 * INBOX = no steps yet ("To break down") · READY = has steps, none done · IN_PROGRESS = a step done or a session started
 * DONE = all steps done or marked done · ARCHIVED = "Let go". Never shown as failed.
 * "Resting" is derived, not stored: status in {INBOX, READY, IN_PROGRESS} and now - lastTouchedAt > 7 days.
 */
enum class TaskStatus { INBOX, READY, IN_PROGRESS, DONE, ARCHIVED }
enum class StepStatus { TODO, DONE, SKIPPED }
enum class StepSource { AI_PLATFORM, AI_LOCAL, TEMPLATE, MANUAL }
enum class DetailLevel(val minSteps: Int, val maxSteps: Int) { FEWER(3, 5), REGULAR(4, 7), TINIER(6, 10) }
enum class InputMethod { TYPED, VOICE, MIXED }
enum class BrainDumpStatus { DRAFT, PROCESSED, DISCARDED }
enum class SplitMethod { SINGLE, RULES, AI_PLATFORM, AI_LOCAL }
enum class FocusSessionState { RUNNING, PAUSED, ENDED }
enum class FocusEndReason { TASK_COMPLETED, USER_ENDED, TASK_REMOVED }
enum class StepOutcome { DONE, SKIPPED, MADE_SMALLER, LEFT }
enum class ReminderKind {
    TASK_NUDGE,
    DAILY_CHECK_IN,

    /** "Start my morning at 7:30" (docs/plans/ROUTINES.md R5): one row per routine, id `routine-<routineId>`. */
    ROUTINE,
}

/** No MISSED or OVERDUE, by design. */
enum class ReminderStatus { SCHEDULED, FIRED, SNOOZED, ACTED, ENDED, CANCELLED }
enum class AiTier { PLATFORM, LOCAL, NONE }
enum class AiPreference { AUTO, PLATFORM, LOCAL, OFF }
enum class PlatformAiStatus { UNKNOWN, UNSUPPORTED, NEEDS_SETUP, SETTING_UP, AVAILABLE }
enum class LocalModelStatus { NOT_ELIGIBLE, NOT_INSTALLED, QUEUED, DOWNLOADING, PAUSED, VERIFYING, INSTALLED, FAILED }
enum class ModelFailure { NO_NETWORK, NO_SPACE, CHECKSUM_MISMATCH, LOAD_FAILED, UNKNOWN }
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Bundled CC0 room sounds (docs/plans/FOCUS_COMPANION.md C7); [file] is the resource name on both platforms. */
enum class AmbientSound(val file: String) {
    RAIN("hc_ambient_rain"),
    CAFE("hc_ambient_cafe"),
    BROWN_NOISE("hc_ambient_brown"),
    LIBRARY("hc_ambient_library"),
}
enum class CelebrationLevel { FULL, SUBTLE, OFF }
enum class TemplateOrigin { BUILT_IN_FREE, BUILT_IN_PLUS, USER }
enum class AiAction { BREAKDOWN, MAKE_SMALLER, STUCK_NUDGE, SPLIT_DUMP }
enum class AiFailure {
    UNAVAILABLE, BUSY_OR_QUOTA, NOT_FOREGROUND, TIMEOUT, STALLED,
    INVALID_OUTPUT,
    /** Safety filter or guardrail; never retried on the same tier (D-29). */
    BLOCKED,
    CANCELLED, UNKNOWN,
}
