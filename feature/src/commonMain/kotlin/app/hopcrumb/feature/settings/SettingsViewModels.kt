package app.hopcrumb.feature.settings

import app.hopcrumb.core.domain.usecase.ResetTiming
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hopcrumb.core.common.AppConfig
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.settings_numbers_fallbacks
import app.hopcrumb.core.designsystem.resources.settings_numbers_focus
import app.hopcrumb.core.designsystem.resources.settings_numbers_smaller
import app.hopcrumb.core.designsystem.resources.settings_numbers_steps_done
import app.hopcrumb.core.designsystem.resources.settings_numbers_stuck
import app.hopcrumb.core.designsystem.resources.settings_numbers_tasks_created
import app.hopcrumb.core.designsystem.resources.settings_numbers_tasks_done
import app.hopcrumb.core.designsystem.resources.settings_numbers_title
import app.hopcrumb.core.domain.model.AiPreference
import app.hopcrumb.core.domain.model.LocalModelStatus
import app.hopcrumb.core.domain.model.PlatformAiStatus
import app.hopcrumb.core.domain.port.AiStatusRepository
import app.hopcrumb.core.domain.port.ImportReader
import app.hopcrumb.core.domain.port.ImportResult
import app.hopcrumb.core.domain.port.LocalModelController
import app.hopcrumb.core.domain.port.LocalModelOffer
import app.hopcrumb.core.domain.port.NotEligibleReason
import app.hopcrumb.core.domain.port.NotificationPermission
import app.hopcrumb.core.domain.port.NotificationScheduler
import app.hopcrumb.core.domain.port.PurchaseRepository
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.port.StatsRepository
import app.hopcrumb.core.domain.port.TryItResult
import app.hopcrumb.core.domain.usecase.DeleteAllData
import app.hopcrumb.core.domain.usecase.ExportData
import app.hopcrumb.core.domain.usecase.ExportFileFormat
import app.hopcrumb.core.domain.usecase.PlanDailyCheckIn
import app.hopcrumb.feature.common.AppContact
import app.hopcrumb.feature.common.DownloadNotificationPrompt
import app.hopcrumb.feature.common.SupportSheetController
import app.hopcrumb.feature.navigation.About
import app.hopcrumb.feature.navigation.Licences
import app.hopcrumb.feature.navigation.NavAction
import app.hopcrumb.feature.navigation.NavEffects
import app.hopcrumb.feature.navigation.SettingsAi
import app.hopcrumb.feature.navigation.SettingsAppearance
import app.hopcrumb.feature.navigation.SettingsData
import app.hopcrumb.feature.navigation.SettingsNotifications
import app.hopcrumb.feature.navigation.Welcome
import app.hopcrumb.platform.Clipboard
import app.hopcrumb.platform.ExportOutcome
import app.hopcrumb.platform.ExternalActions
import app.hopcrumb.platform.FileExporter
import app.hopcrumb.platform.FileImporter
import app.hopcrumb.platform.ImportPick
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

/** S1 Settings. */
class SettingsHomeViewModel(
    aiStatus: AiStatusRepository,
    purchases: PurchaseRepository,
    private val externalActions: ExternalActions,
) : ViewModel() {
    val uiState: StateFlow<SettingsHomeUiState> = combine(aiStatus.activeTier, purchases.entitlement) { tier, e ->
        SettingsHomeUiState(activeTier = tier, plusUnlocked = e.plus, canOfferCaptureTile = externalActions.canOfferCaptureTile)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SettingsHomeUiState())
    private val nav = NavEffects()
    val navigation: Flow<NavAction> = nav.actions

    fun onEvent(event: SettingsHomeEvent) {
        when (event) {
            SettingsHomeEvent.Back -> nav.send(NavAction.Back)
            SettingsHomeEvent.OpenAi -> nav.send(NavAction.Push(SettingsAi))
            SettingsHomeEvent.OpenNotifications -> nav.send(NavAction.Push(SettingsNotifications))
            SettingsHomeEvent.OpenAppearance -> nav.send(NavAction.Push(SettingsAppearance))
            SettingsHomeEvent.OpenData -> nav.send(NavAction.Push(SettingsData))
            // P1 is not in this build.
            SettingsHomeEvent.OpenPlus -> Unit
            SettingsHomeEvent.OpenHowItWorks -> nav.send(NavAction.Push(Welcome))
            SettingsHomeEvent.OpenAbout -> nav.send(NavAction.Push(About))
            SettingsHomeEvent.OfferCaptureTile -> externalActions.offerCaptureTile()
        }
    }
}

/** S2 AI and steps (F10). Shows the resolved tier (NONE today) in plain words and what each choice needs. */
class SettingsAiViewModel(
    private val settings: SettingsRepository,
    private val aiStatus: AiStatusRepository,
    private val config: AppConfig,
    private val localModels: LocalModelController?,
    private val notificationPrompt: DownloadNotificationPrompt? = null,
) : ViewModel() {
    private val local = MutableStateFlow(Local())
    private val nav = NavEffects()
    val navigation: Flow<NavAction> = nav.actions

    // The live download state (every progress tick); aiStatus.modelState only changes when the tier re-resolves.
    val uiState: StateFlow<SettingsAiUiState> = combine(
        settings.settings, aiStatus.modelState, aiStatus.activeTier, local, localModels?.state ?: flowOf(null),
    ) { s, resolved, tier, l, live ->
        val model = if (live != null) resolved.copy(local = live) else resolved
        val helperEligible = config.localTierEnabled && localModels?.offer() is LocalModelOffer.Offer
        val helperInstalled = model.local.status == LocalModelStatus.INSTALLED
        val ineligible = when {
            !config.localTierEnabled || localModels == null -> HelperIneligibleReason.NOT_IN_THIS_BUILD
            else -> when ((localModels.offer() as? LocalModelOffer.NotEligible)?.reason) {
                NotEligibleReason.NOT_ARM64 -> HelperIneligibleReason.NOT_ARM64
                NotEligibleReason.LOW_RAM, NotEligibleReason.LOW_RAM_DEVICE -> HelperIneligibleReason.NOT_ENOUGH_RAM
                NotEligibleReason.NOT_ENOUGH_SPACE -> HelperIneligibleReason.NOT_ENOUGH_SPACE
                NotEligibleReason.TIER_NOT_BUILT -> HelperIneligibleReason.NOT_IN_THIS_BUILD
                NotEligibleReason.DISABLED_BY_GUARD, null -> null
            }
        }
        SettingsAiUiState(
            preference = s.aiPreference,
            activeTier = tier,
            modes = AiPreference.entries.map { p ->
                when (p) {
                    AiPreference.PLATFORM -> when (model.platform) {
                        PlatformAiStatus.AVAILABLE -> AiModeOption(p)
                        PlatformAiStatus.NEEDS_SETUP, PlatformAiStatus.SETTING_UP ->
                            AiModeOption(p, enabled = false, disabledReason = AiModeDisabledReason.BUILT_IN_NEEDS_SETUP)
                        else -> AiModeOption(p, enabled = false, disabledReason = AiModeDisabledReason.NO_BUILT_IN)
                    }
                    AiPreference.LOCAL -> when {
                        helperInstalled -> AiModeOption(p)
                        helperEligible -> AiModeOption(p, enabled = false, disabledReason = AiModeDisabledReason.HELPER_NOT_INSTALLED)
                        else -> AiModeOption(p, enabled = false, disabledReason = AiModeDisabledReason.HELPER_NOT_ELIGIBLE)
                    }
                    else -> AiModeOption(p)
                }
            },
            builtIn = BuiltInAiCard(status = model.platform),
            helper = HelperCard(
                status = if (!helperEligible && !helperInstalled) LocalModelStatus.NOT_ELIGIBLE else model.local.status,
                name = model.local.modelId,
                version = model.local.version,
                sizeBytes = model.local.sizeBytes,
                downloadedBytes = model.local.downloadedBytes,
                failure = model.local.failure,
                ineligibleReason = if (helperEligible || helperInstalled) null else ineligible,
                wifiOnly = s.modelWifiOnly,
                slowPhone = (model.local.measuredTokensPerSec ?: Float.MAX_VALUE) < 4f,
            ),
            tryIt = l.tryIt.copy(available = helperInstalled),
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SettingsAiUiState())

    fun onEvent(event: SettingsAiEvent) {
        when (event) {
            SettingsAiEvent.Back -> nav.send(NavAction.Back)
            is SettingsAiEvent.SelectMode -> viewModelScope.launch {
                settings.update { it.copy(aiPreference = event.preference) }
                runCatching { aiStatus.refresh() }
            }
            SettingsAiEvent.SetUpBuiltIn -> viewModelScope.launch { aiStatus.setUpPlatformModel().catch { }.collect { } }
            SettingsAiEvent.DownloadHelper, SettingsAiEvent.ConfirmMobileDataDownload -> viewModelScope.launch {
                val offer = localModels?.offer() as? LocalModelOffer.Offer ?: return@launch
                runCatching { localModels.download(offer.modelId, settings.settings.first().modelWifiOnly) }
                // After the download has started, so the prompt never delays it (progress also shows in the shade).
                notificationPrompt?.askOnce()
            }
            SettingsAiEvent.PauseHelper -> viewModelScope.launch { runCatching { localModels?.pause() } }
            SettingsAiEvent.CancelHelper -> viewModelScope.launch { runCatching { localModels?.cancel() } }
            SettingsAiEvent.ResumeHelper -> viewModelScope.launch { runCatching { localModels?.resume() } }
            SettingsAiEvent.DeleteHelper -> viewModelScope.launch {
                runCatching { localModels?.delete() }
                runCatching { aiStatus.refresh() }
            }
            is SettingsAiEvent.SetWifiOnly -> viewModelScope.launch { settings.update { it.copy(modelWifiOnly = event.wifiOnly) } }
            SettingsAiEvent.DismissMobileDataDownload -> Unit
            // In-app copy of the licence (AC-F10-11): works offline and opens no third-party site.
            SettingsAiEvent.OpenHelperLicence -> nav.send(NavAction.Push(Licences))
            SettingsAiEvent.TryIt -> viewModelScope.launch {
                val controller = localModels ?: return@launch
                local.update { it.copy(tryIt = it.tryIt.copy(running = true)) }
                val result = runCatching { controller.tryIt() }.getOrNull()
                local.update {
                    it.copy(
                        tryIt = when (result) {
                            is TryItResult.Success -> TryItState(running = false, resultSteps = listOf(result.firstStepText), seconds = (result.totalMs / 1000).toInt())
                            else -> TryItState(running = false)
                        },
                    )
                }
            }
        }
    }

    private data class Local(val tryIt: TryItState = TryItState())
}

/** S3 Notifications (AC-F11-1, AC-F9-6/8). */
class SettingsNotificationsViewModel(
    private val settings: SettingsRepository,
    private val planDailyCheckIn: PlanDailyCheckIn,
    scheduler: NotificationScheduler,
    private val externalActions: ExternalActions,
) : ViewModel() {
    private val editing = MutableStateFlow<NotificationTimeField?>(null)
    private val nav = NavEffects()
    val navigation: Flow<NavAction> = nav.actions

    val uiState: StateFlow<SettingsNotificationsUiState> = combine(settings.settings, scheduler.permission, editing) { s, p, e ->
        SettingsNotificationsUiState(
            notificationsAllowed = p != NotificationPermission.DENIED,
            dailyCheckInEnabled = s.dailyCheckInEnabled,
            dailyCheckInMinuteOfDay = s.dailyCheckInMinuteOfDay,
            quietStartMinuteOfDay = s.quietStartMinuteOfDay,
            quietEndMinuteOfDay = s.quietEndMinuteOfDay,
            timerSound = s.timerSound,
            vibration = s.haptics,
            celebrationSound = s.celebrationSound,
            editingTime = e,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SettingsNotificationsUiState())

    fun onEvent(event: SettingsNotificationsEvent) {
        when (event) {
            SettingsNotificationsEvent.Back -> nav.send(NavAction.Back)
            is SettingsNotificationsEvent.SetDailyCheckIn -> viewModelScope.launch { planDailyCheckIn.setEnabled(event.enabled) }
            is SettingsNotificationsEvent.EditTime -> editing.value = event.field
            SettingsNotificationsEvent.DismissTimePicker -> editing.value = null
            is SettingsNotificationsEvent.SetTime -> {
                editing.value = null
                viewModelScope.launch {
                    when (event.field) {
                        NotificationTimeField.DAILY_CHECK_IN ->
                            planDailyCheckIn.setEnabled(settings.settings.first().dailyCheckInEnabled, event.minuteOfDay)
                        NotificationTimeField.QUIET_START -> settings.update { it.copy(quietStartMinuteOfDay = event.minuteOfDay) }
                        NotificationTimeField.QUIET_END -> settings.update { it.copy(quietEndMinuteOfDay = event.minuteOfDay) }
                    }
                }
            }
            is SettingsNotificationsEvent.SetTimerSound -> viewModelScope.launch { settings.update { it.copy(timerSound = event.enabled) } }
            is SettingsNotificationsEvent.SetVibration -> viewModelScope.launch { settings.update { it.copy(haptics = event.enabled) } }
            is SettingsNotificationsEvent.SetCelebrationSound -> viewModelScope.launch {
                settings.update { it.copy(celebrationSound = event.enabled) }
            }
            SettingsNotificationsEvent.OpenSystemNotificationSettings -> externalActions.openNotificationSettings()
            SettingsNotificationsEvent.OpenBatterySettings -> externalActions.openBatterySettings()
        }
    }
}

/** S4 Appearance and focus (AC-F11-2, AC-F11-3). The theme applies app-wide through `AppViewModel`. */
class SettingsAppearanceViewModel(
    private val settings: SettingsRepository,
    purchases: PurchaseRepository,
    private val resetTiming: ResetTiming,
) : ViewModel() {
    private val nav = NavEffects()
    val navigation: Flow<NavAction> = nav.actions
    private val timingReset = MutableStateFlow(false)

    val uiState: StateFlow<SettingsAppearanceUiState> = combine(settings.settings, purchases.entitlement, timingReset) { s, e, reset ->
        SettingsAppearanceUiState(
            themeMode = s.themeMode,
            celebration = s.celebration,
            showTimerDigits = s.showTimerDigits,
            autoStartTimer = s.autoStartTimer,
            keepScreenOn = s.keepScreenOnInFocus,
            lockScreenShowsStep = s.lockScreenShowsStep,
            useRealTimes = s.useRealTimes,
            timeCues = s.timeCues,
            timingReset = reset,
            companionDefault = s.companionDefault,
            checkInMinutes = s.checkInMinutes,
            companionSounds = s.companionSounds,
            defaultDetail = s.defaultDetail,
            plusUnlocked = e.plus,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SettingsAppearanceUiState())

    fun onEvent(event: SettingsAppearanceEvent) {
        when (event) {
            SettingsAppearanceEvent.Back -> nav.send(NavAction.Back)
            is SettingsAppearanceEvent.SetTheme -> update { it.copy(themeMode = event.mode) }
            is SettingsAppearanceEvent.SetCelebration -> update { it.copy(celebration = event.level) }
            is SettingsAppearanceEvent.SetShowTimerDigits -> update { it.copy(showTimerDigits = event.show) }
            is SettingsAppearanceEvent.SetAutoStartTimer -> update { it.copy(autoStartTimer = event.enabled) }
            is SettingsAppearanceEvent.SetKeepScreenOn -> update { it.copy(keepScreenOnInFocus = event.enabled) }
            is SettingsAppearanceEvent.SetLockScreenShowsStep -> update { it.copy(lockScreenShowsStep = event.enabled) }
            is SettingsAppearanceEvent.SetUseRealTimes -> update { it.copy(useRealTimes = event.enabled) }
            is SettingsAppearanceEvent.SetTimeCues -> update { it.copy(timeCues = event.enabled) }
            SettingsAppearanceEvent.ResetTiming -> viewModelScope.launch {
                resetTiming()
                timingReset.value = true
            }
            is SettingsAppearanceEvent.SetCompanionDefault -> update { it.copy(companionDefault = event.enabled) }
            is SettingsAppearanceEvent.SetCheckInMinutes -> update { it.copy(checkInMinutes = event.minutes) }
            is SettingsAppearanceEvent.SetCompanionSounds -> update { it.copy(companionSounds = event.enabled) }
            is SettingsAppearanceEvent.SetDefaultDetail -> update { it.copy(defaultDetail = event.level) }
            // Plus items open P1, which is not in this build.
            is SettingsAppearanceEvent.OpenLocked -> Unit
        }
    }

    private fun update(transform: (app.hopcrumb.core.domain.model.Settings) -> app.hopcrumb.core.domain.model.Settings) {
        viewModelScope.launch { settings.update(transform) }
    }
}

/**
 * S5 Your data (AC-F11-4..6): exports through the system file picker, "Your numbers" with Copy summary (clipboard
 * only), and "Delete all my data" after two confirmations, which returns to O1 (AC-F11-5).
 */
class SettingsDataViewModel(
    stats: StatsRepository,
    private val exportData: ExportData,
    private val fileExporter: FileExporter,
    private val clipboard: Clipboard,
    private val deleteAllData: DeleteAllData,
    private val fileImporter: FileImporter,
    private val importReader: ImportReader,
) : ViewModel() {
    private val local = MutableStateFlow(SettingsDataUiState())
    private val nav = NavEffects()
    val navigation: Flow<NavAction> = nav.actions

    val uiState: StateFlow<SettingsDataUiState> = combine(local, stats.observe().map { it.toNumbers() }) { l, n -> l.copy(numbers = n) }
        .catch { emit(local.value) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsDataUiState())

    fun onEvent(event: SettingsDataEvent) {
        when (event) {
            SettingsDataEvent.Back -> nav.send(NavAction.Back)
            SettingsDataEvent.ExportJson -> export(ExportFileFormat.JSON)
            SettingsDataEvent.ExportMarkdown -> export(ExportFileFormat.MARKDOWN)
            SettingsDataEvent.Import -> import()
            SettingsDataEvent.CopySummary -> viewModelScope.launch {
                val n = uiState.value.numbers ?: return@launch
                clipboard.copy(summaryText(n))
                local.update { it.copy(summaryCopied = true) }
            }
            SettingsDataEvent.DeleteAll -> local.update { it.copy(deleteStep = DeleteAllStep.CONFIRM_FIRST) }
            SettingsDataEvent.ConfirmDeleteFirst -> local.update { it.copy(deleteStep = DeleteAllStep.CONFIRM_SECOND) }
            SettingsDataEvent.ConfirmDeleteSecond -> viewModelScope.launch {
                local.update { it.copy(deleteStep = DeleteAllStep.NONE, deleting = true) }
                deleteAllData()
                nav.send(NavAction.ResetTo(listOf(Welcome)))
            }
            SettingsDataEvent.CancelDelete -> local.update { it.copy(deleteStep = DeleteAllStep.NONE) }
        }
    }

    private fun export(format: ExportFileFormat) {
        fun set(status: ExportStatus) = local.update {
            if (format == ExportFileFormat.JSON) it.copy(exportJson = status) else it.copy(exportMarkdown = status)
        }
        viewModelScope.launch {
            set(ExportStatus.EXPORTING)
            val status = try {
                val path = exportData.writeFile(format)
                val name = path.substringAfterLast('/')
                val mime = if (format == ExportFileFormat.JSON) "application/json" else "text/markdown"
                when (fileExporter.export(path, name, mime)) {
                    ExportOutcome.SAVED -> ExportStatus.DONE
                    ExportOutcome.CANCELLED -> ExportStatus.IDLE
                    ExportOutcome.FAILED -> ExportStatus.PROBLEM
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ExportStatus.PROBLEM
            }
            set(status)
        }
    }

    private fun import() {
        if (local.value.import == ImportStatus.Importing) return
        viewModelScope.launch {
            local.update { it.copy(import = ImportStatus.Importing) }
            val status = try {
                when (val pick = fileImporter.pickText(MAX_IMPORT_BYTES)) {
                    ImportPick.Cancelled -> ImportStatus.Idle
                    ImportPick.TooLarge -> ImportStatus.TooLarge
                    ImportPick.Failed -> ImportStatus.Problem
                    is ImportPick.Picked -> when (val result = importReader.import(pick.text)) {
                        ImportResult.NotAnExport -> ImportStatus.NotAnExport
                        ImportResult.NewerVersion -> ImportStatus.NewerVersion
                        is ImportResult.Imported ->
                            if (result.nothingNew) ImportStatus.NothingNew
                            else ImportStatus.Done(result.tasks, result.brainDumps, result.templates)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ImportStatus.Problem
            }
            local.update { it.copy(import = status) }
        }
    }

    private suspend fun summaryText(n: YourNumbers): String = runCatching {
        listOf(
            getString(Res.string.settings_numbers_title),
            getString(Res.string.settings_numbers_tasks_created, n.tasksCreated.toString()),
            getString(Res.string.settings_numbers_tasks_done, n.tasksCompleted.toString()),
            getString(Res.string.settings_numbers_steps_done, n.stepsCompleted.toString()),
            getString(Res.string.settings_numbers_focus, n.focusSessions.toString()),
            getString(Res.string.settings_numbers_fallbacks, n.fallbacksToTemplate.toString()),
            getString(Res.string.settings_numbers_smaller, n.makeSmallerUses.toString()),
            getString(Res.string.settings_numbers_stuck, n.stuckUses.toString()),
        ).joinToString("\n")
    }.getOrElse {
        "Tasks: ${n.tasksCreated} / ${n.tasksCompleted} · Steps: ${n.stepsCompleted} · Focus: ${n.focusSessions}"
    }
}

/** An export of years of tasks is a few MB; anything far bigger is not one (and would not fit in memory well). */
internal const val MAX_IMPORT_BYTES: Long = 20L * 1024 * 1024

private fun app.hopcrumb.core.domain.model.LocalStats.toNumbers() = YourNumbers(
    tasksCreated = tasksCreated,
    tasksCompleted = tasksCompleted,
    stepsCompleted = stepsCompleted,
    focusSessions = focusSessions,
    fallbacksToTemplate = fallbacksToTemplate,
    makeSmallerUses = makeSmallerUses,
    stuckUses = stuckUses,
)

/** S6 About (AC-F11-7). */
class AboutViewModel(
    config: AppConfig,
    private val support: SupportSheetController,
    private val externalActions: ExternalActions,
) : ViewModel() {
    val uiState: StateFlow<AboutUiState> = MutableStateFlow(AboutUiState(appVersion = config.versionName)).asStateFlow()
    private val nav = NavEffects()
    val navigation: Flow<NavAction> = nav.actions

    fun onEvent(event: AboutEvent) {
        when (event) {
            AboutEvent.Back -> nav.send(NavAction.Back)
            AboutEvent.OpenCrisisResources -> support.show()
            AboutEvent.OpenLicences -> nav.send(NavAction.Push(Licences))
            AboutEvent.SendFeedback -> externalActions.email(AppContact.FEEDBACK_EMAIL, "Hopcrumb feedback", "")
            AboutEvent.RateApp -> externalActions.openAppStoreListing()
            AboutEvent.OpenHowItWorks -> nav.send(NavAction.Push(Welcome))
        }
    }
}

/** Licences: library and model licence texts (plan §7.3). The model licence text is a bundled file (AC-F10-11). */
class LicencesViewModel : ViewModel() {
    private val state = MutableStateFlow(LicencesUiState(entries = LicenceCatalog.entries))
    val uiState: StateFlow<LicencesUiState> = state.asStateFlow()
    private val nav = NavEffects()
    val navigation: Flow<NavAction> = nav.actions

    init {
        viewModelScope.launch {
            // A ~10 KB resource (readBytes suspends for the I/O). On failure the entry keeps its fallback with the URL.
            val text = runCatching { LicenceCatalog.forDisplay(Res.readBytes(LicenceCatalog.LFM_TEXT_FILE).decodeToString()) }
                .getOrNull()?.takeIf { it.isNotEmpty() } ?: return@launch
            state.update { s ->
                s.copy(entries = s.entries.map { if (it.id == LicenceCatalog.HELPER_MODEL_ID) it.copy(text = text) else it })
            }
        }
    }

    fun onEvent(event: LicencesEvent) {
        when (event) {
            LicencesEvent.Back -> nav.send(NavAction.Back)
            is LicencesEvent.ToggleEntry -> state.update {
                it.copy(expandedIds = if (event.id in it.expandedIds) it.expandedIds - event.id else it.expandedIds + event.id)
            }
        }
    }
}

/**
 * Open-source components and the helper model (licence texts are data, not UI copy). MIT entries carry the full
 * notice, as MIT requires. Keep in step with the dependencies: Llamatik bundles llama.cpp, ggml, whisper.cpp and
 * LLVM's libomp in its native libraries.
 */
object LicenceCatalog {
    const val HELPER_MODEL_ID = "helper-model"

    /**
     * Compose resource in :core:designsystem, verbatim from the model repos at the pinned commits (the 1.2B and 350M
     * repos ship the same file). It is also the `LICENSE` uploaded beside the model files (scripts/fetch-models.sh).
     */
    const val LFM_TEXT_FILE = "files/licences/lfm-open-license-v1.0.txt"

    private const val APACHE_2 = "Licensed under the Apache License, Version 2.0 (the \"License\"); you may not use this " +
        "file except in compliance with the License. You may obtain a copy of the License at " +
        "https://www.apache.org/licenses/LICENSE-2.0. Unless required by applicable law or agreed to in writing, " +
        "software distributed under the License is distributed on an \"AS IS\" BASIS, WITHOUT WARRANTIES OR CONDITIONS " +
        "OF ANY KIND, either express or implied."

    private const val APACHE_2_LLVM = "$APACHE_2 With the LLVM Exceptions: " +
        "https://llvm.org/LICENSE.txt"

    private fun mit(copyright: String) = "MIT License\n\n$copyright\n\n" +
        "Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated " +
        "documentation files (the \"Software\"), to deal in the Software without restriction, including without " +
        "limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the " +
        "Software, and to permit persons to whom the Software is furnished to do so, subject to the following " +
        "conditions:\n\nThe above copyright notice and this permission notice shall be included in all copies or " +
        "substantial portions of the Software.\n\nTHE SOFTWARE IS PROVIDED \"AS IS\", WITHOUT WARRANTY OF ANY KIND, " +
        "EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR " +
        "PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, " +
        "DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN " +
        "CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE."

    private fun cc0(work: String, source: String) = "$work\n\nSource: $source\n\nThe author dedicated this work to the " +
        "public domain under Creative Commons CC0 1.0 Universal: no rights reserved; it may be copied, modified and " +
        "distributed, even commercially, without asking permission. Full text: " +
        "https://creativecommons.org/publicdomain/zero/1.0/legalcode. Hopcrumb trimmed it to a 60-second loop and " +
        "evened its volume (docs/licences/AMBIENT_SOUNDS.md)."

    /** The file verbatim, minus its blank-line padding (it opens with "LICENSE TEXT" and four empty lines). */
    fun forDisplay(raw: String): String = raw.replace("\r\n", "\n").trim().replace(Regex("\n{3,}"), "\n\n")

    /** Shown until the bundled text has loaded (or if it cannot be read). */
    private const val LFM_FALLBACK = "LFM Open License v1.0, Liquid AI, Inc. Full text: " +
        "https://huggingface.co/LiquidAI/LFM2.5-1.2B-Instruct-GGUF/blob/8ed288026e23958ad9dfa92d53ed773a8eee7125/LICENSE"

    val entries: List<LicenceEntry> = listOf(
        // First, so the helper card's licence link lands on it.
        LicenceEntry(HELPER_MODEL_ID, "Helper model: LFM2.5 by Liquid AI", "LFM Open License v1.0", LFM_FALLBACK),
        LicenceEntry("kotlin", "Kotlin and kotlinx libraries", "Apache License 2.0", APACHE_2),
        LicenceEntry("compose", "Compose Multiplatform", "Apache License 2.0", APACHE_2),
        LicenceEntry("androidx", "AndroidX (Room, DataStore, Lifecycle, Navigation 3)", "Apache License 2.0", APACHE_2),
        LicenceEntry("koin", "Koin", "Apache License 2.0", APACHE_2),
        LicenceEntry("okio", "Okio", "Apache License 2.0", APACHE_2),
        LicenceEntry("kermit", "Kermit", "Apache License 2.0", APACHE_2),
        LicenceEntry("ktor", "Ktor and OkHttp", "Apache License 2.0", APACHE_2),
        LicenceEntry("llamatik", "Llamatik", "MIT License", mit("Copyright (c) 2025 Ferran Pons")),
        LicenceEntry("llama-cpp", "llama.cpp, ggml and whisper.cpp", "MIT License", mit("Copyright (c) 2023-2026 The ggml authors")),
        LicenceEntry("libomp", "LLVM OpenMP runtime (libomp)", "Apache License 2.0 with LLVM Exceptions", APACHE_2_LLVM),
        // Room sounds (docs/plans/FOCUS_COMPANION.md C7).
        LicenceEntry(
            "sound-rain", "Room sound: Rain", "CC0 1.0",
            cc0("\"Rain Falling On The Greenhouse\" by WhiteNoiseSleeper", "https://freesound.org/s/725603/"),
        ),
        LicenceEntry(
            "sound-cafe", "Room sound: Café", "CC0 1.0",
            cc0("\"140812_Vienna_CafeZentral_R.wav\" by blaukreuz", "https://freesound.org/s/252704/"),
        ),
        LicenceEntry(
            "sound-library", "Room sound: Quiet library", "CC0 1.0",
            cc0("\"Quiet library ambience\" by xkeril", "https://freesound.org/s/620683/"),
        ),
        LicenceEntry(
            "sound-brown", "Room sound: Brown noise", "CC0 1.0",
            "Generated for Hopcrumb (FFmpeg brown-noise source, filtered) and dedicated to the public domain under CC0 1.0. " +
                "Full text: https://creativecommons.org/publicdomain/zero/1.0/legalcode",
        ),
    )
}
