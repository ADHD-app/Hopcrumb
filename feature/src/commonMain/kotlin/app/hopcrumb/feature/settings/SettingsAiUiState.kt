package app.hopcrumb.feature.settings

import androidx.compose.runtime.Immutable
import app.hopcrumb.core.domain.model.AiPreference
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.LocalModelStatus
import app.hopcrumb.core.domain.model.ModelFailure
import app.hopcrumb.core.domain.model.PlatformAiStatus

/** S2 AI and steps (F10). Default sample: NONE, built-in unsupported, helper not eligible (current app state). */
@Immutable
data class SettingsAiUiState(
    val preference: AiPreference = AiPreference.AUTO,
    /** What actually writes steps right now (shown in plain words). */
    val activeTier: AiTier = AiTier.NONE,
    /** The four choices in order Auto, Built-in AI, Downloaded helper, Off (AC-F10-1). */
    val modes: List<AiModeOption> = AiPreference.entries.map { AiModeOption(it) },
    val builtIn: BuiltInAiCard = BuiltInAiCard(),
    val helper: HelperCard = HelperCard(),
    val tryIt: TryItState = TryItState(),
    /** Non-null while asking to download on mobile data; the size in bytes (AC-F10-4). */
    val mobileDataConfirmBytes: Long? = null,
)

/** One mode choice; disabled ones show a one-line [disabledReason]. */
@Immutable
data class AiModeOption(
    val preference: AiPreference,
    val enabled: Boolean = true,
    val disabledReason: AiModeDisabledReason? = null,
)

enum class AiModeDisabledReason { NO_BUILT_IN, BUILT_IN_NOT_ALLOWED, BUILT_IN_NEEDS_SETUP, HELPER_NOT_ELIGIBLE, HELPER_NOT_INSTALLED }

/** Built-in AI card (AC-F10-2). [onAllowList] false = "Not yet supported in this version". */
@Immutable
data class BuiltInAiCard(
    val status: PlatformAiStatus = PlatformAiStatus.UNSUPPORTED,
    val onAllowList: Boolean = true,
)

/** Downloaded helper card (AC-F10-3..11). */
@Immutable
data class HelperCard(
    val status: LocalModelStatus = LocalModelStatus.NOT_ELIGIBLE,
    val name: String? = null,
    val version: String? = null,
    val sizeBytes: Long? = null,
    val downloadedBytes: Long = 0,
    val failure: ModelFailure? = null,
    /** Free space needed when [failure] is NO_SPACE. */
    val spaceNeededBytes: Long? = null,
    val ineligibleReason: HelperIneligibleReason? = HelperIneligibleReason.NOT_IN_THIS_BUILD,
    val wifiOnly: Boolean = true,
    /** Speed check under 4 tokens/s (AC-F10-9). */
    val slowPhone: Boolean = false,
    /** Switched off by the crash-loop guard (plan §6.6.5). */
    val crashGuardOff: Boolean = false,
)

enum class HelperIneligibleReason { NOT_ARM64, NOT_ENOUGH_RAM, NOT_ENOUGH_SPACE, NOT_IN_THIS_BUILD }

/** [Try it] (AC-F10-8): one sample breakdown with the time taken. */
@Immutable
data class TryItState(
    val available: Boolean = false,
    val running: Boolean = false,
    val resultSteps: List<String> = emptyList(),
    val seconds: Int? = null,
)

sealed interface SettingsAiEvent {
    data object Back : SettingsAiEvent
    data class SelectMode(val preference: AiPreference) : SettingsAiEvent
    data object SetUpBuiltIn : SettingsAiEvent

    /** Download, and retry after a failed download. */
    data object DownloadHelper : SettingsAiEvent
    data object PauseHelper : SettingsAiEvent
    data object ResumeHelper : SettingsAiEvent

    /** Stops a queued, running or paused download. */
    data object CancelHelper : SettingsAiEvent
    data object DeleteHelper : SettingsAiEvent
    data class SetWifiOnly(val wifiOnly: Boolean) : SettingsAiEvent
    data object ConfirmMobileDataDownload : SettingsAiEvent
    data object DismissMobileDataDownload : SettingsAiEvent
    data object OpenHelperLicence : SettingsAiEvent
    data object TryIt : SettingsAiEvent
}
