package app.hopcrumb.feature.settings

import androidx.compose.runtime.Immutable
import app.hopcrumb.core.domain.model.CelebrationLevel
import app.hopcrumb.core.domain.model.DetailLevel
import app.hopcrumb.core.domain.model.ThemeMode

/** S4 Appearance and focus (AC-F11-2, AC-F11-3). */
@Immutable
data class SettingsAppearanceUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val celebration: CelebrationLevel = CelebrationLevel.FULL,
    val showTimerDigits: Boolean = true,
    val autoStartTimer: Boolean = true,
    val keepScreenOn: Boolean = true,
    val lockScreenShowsStep: Boolean = true,
    /** "Use my real times for estimates" (docs/plans/TIME_BLINDNESS.md). */
    val useRealTimes: Boolean = true,
    /** "Time cues": halfway and 2-minutes-left haptics in Focus. */
    val timeCues: Boolean = false,
    /** "Reset my timing" was tapped on this visit: show "Done. Learning from scratch." */
    val timingReset: Boolean = false,
    /** Companion section (docs/plans/FOCUS_COMPANION.md C5). */
    val companionDefault: Boolean = false,
    /** Minutes between check-ins; 0 = off. */
    val checkInMinutes: Int = 10,
    val companionSounds: Boolean = false,
    val defaultDetail: DetailLevel = DetailLevel.REGULAR,
    /** Plus themes, timer faces and celebration styles are shown locked until Plus is unlocked. */
    val plusUnlocked: Boolean = false,
)

/** Locked Plus items on S4; tapping one opens P1 (AC-F12-3). */
enum class LockedAppearanceItem { THEMES, TIMER_FACES, CELEBRATION_STYLES }

sealed interface SettingsAppearanceEvent {
    data object Back : SettingsAppearanceEvent
    data class SetTheme(val mode: ThemeMode) : SettingsAppearanceEvent
    data class SetCelebration(val level: CelebrationLevel) : SettingsAppearanceEvent
    data class SetShowTimerDigits(val show: Boolean) : SettingsAppearanceEvent
    data class SetAutoStartTimer(val enabled: Boolean) : SettingsAppearanceEvent
    data class SetKeepScreenOn(val enabled: Boolean) : SettingsAppearanceEvent
    data class SetLockScreenShowsStep(val enabled: Boolean) : SettingsAppearanceEvent
    data class SetUseRealTimes(val enabled: Boolean) : SettingsAppearanceEvent
    data class SetTimeCues(val enabled: Boolean) : SettingsAppearanceEvent
    data object ResetTiming : SettingsAppearanceEvent
    data class SetCompanionDefault(val enabled: Boolean) : SettingsAppearanceEvent
    data class SetCheckInMinutes(val minutes: Int) : SettingsAppearanceEvent
    data class SetCompanionSounds(val enabled: Boolean) : SettingsAppearanceEvent
    data class SetDefaultDetail(val level: DetailLevel) : SettingsAppearanceEvent
    data class OpenLocked(val item: LockedAppearanceItem) : SettingsAppearanceEvent
}
