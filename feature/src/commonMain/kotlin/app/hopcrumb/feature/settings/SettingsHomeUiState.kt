package app.hopcrumb.feature.settings

import androidx.compose.runtime.Immutable
import app.hopcrumb.core.domain.model.AiTier

/** S1 Settings: entry to every settings screen (05 §3.1). */
@Immutable
data class SettingsHomeUiState(
    /** Shown in plain words under "AI and steps". */
    val activeTier: AiTier = AiTier.NONE,
    val plusUnlocked: Boolean = false,
)

sealed interface SettingsHomeEvent {
    data object Back : SettingsHomeEvent
    data object OpenAi : SettingsHomeEvent
    data object OpenNotifications : SettingsHomeEvent
    data object OpenAppearance : SettingsHomeEvent
    data object OpenData : SettingsHomeEvent

    /** Opens P1 (root-level sheet). */
    data object OpenPlus : SettingsHomeEvent

    /** Reopens O1 → O2 (AC-F1-9). */
    data object OpenHowItWorks : SettingsHomeEvent
    data object OpenAbout : SettingsHomeEvent
}
