package app.hopcrumb.feature.settings

import app.hopcrumb.core.domain.model.AiPreference
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.LocalModelStatus
import app.hopcrumb.core.domain.model.PlatformAiStatus
import app.hopcrumb.core.domain.model.ThemeMode

/** Sample states of S1–S6 and Licences for previews, tests and the temporary nav entries. */
internal object SettingsSamples {
    val home = SettingsHomeUiState()
    val homePlus = SettingsHomeUiState(activeTier = AiTier.PLATFORM, plusUnlocked = true)

    /** NONE, built-in unsupported, helper not in this build: the current app state. */
    val aiNone = SettingsAiUiState(
        modes = listOf(
            AiModeOption(AiPreference.AUTO),
            AiModeOption(AiPreference.PLATFORM, enabled = false, disabledReason = AiModeDisabledReason.NO_BUILT_IN),
            AiModeOption(AiPreference.LOCAL, enabled = false, disabledReason = AiModeDisabledReason.HELPER_NOT_ELIGIBLE),
            AiModeOption(AiPreference.OFF),
        ),
    )

    val aiDownloading = aiNone.copy(
        builtIn = BuiltInAiCard(status = PlatformAiStatus.AVAILABLE, onAllowList = false),
        helper = HelperCard(
            status = LocalModelStatus.DOWNLOADING,
            name = "Qwen3 0.6B",
            version = "1",
            sizeBytes = 480_000_000,
            downloadedBytes = 120_000_000,
            ineligibleReason = null,
        ),
    )

    val notifications = SettingsNotificationsUiState()
    val notificationsOff = SettingsNotificationsUiState(notificationsAllowed = false, dailyCheckInEnabled = true)

    val appearance = SettingsAppearanceUiState()
    val appearanceDark = SettingsAppearanceUiState(themeMode = ThemeMode.DARK, showTimerDigits = false)

    val data = SettingsDataUiState(
        tasksStorageBytes = 2_400_000,
        modelStorageBytes = null,
        numbers = YourNumbers(
            tasksCreated = 14,
            tasksCompleted = 9,
            stepsCompleted = 61,
            focusSessions = 12,
            fallbacksToTemplate = 0,
            makeSmallerUses = 3,
            stuckUses = 2,
        ),
    )
    val dataConfirmFirst = data.copy(deleteStep = DeleteAllStep.CONFIRM_FIRST)
    val dataConfirmSecond = data.copy(deleteStep = DeleteAllStep.CONFIRM_SECOND)

    val about = AboutUiState(appVersion = "0.1.0 (1)")

    val licences = LicencesUiState(
        entries = listOf(
            LicenceEntry("compose", "Compose Multiplatform", "Apache License 2.0", "Licensed under the Apache License, Version 2.0."),
            LicenceEntry("koin", "Koin", "Apache License 2.0", "Licensed under the Apache License, Version 2.0."),
            LicenceEntry("room", "Room", "Apache License 2.0", "Licensed under the Apache License, Version 2.0."),
        ),
    )
    val licencesExpanded = licences.copy(expandedIds = setOf("koin"))
}
