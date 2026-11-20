package app.hopcrumb.feature

import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.LocalModelController
import app.hopcrumb.feature.braindump.BrainDumpViewModel
import app.hopcrumb.feature.common.AppScope
import app.hopcrumb.feature.common.DownloadNotificationPrompt
import app.hopcrumb.feature.common.DoneLineRotation
import app.hopcrumb.feature.common.SupportSheetController
import app.hopcrumb.feature.common.UiMessageRelay
import app.hopcrumb.feature.done.DoneMomentViewModel
import app.hopcrumb.feature.focus.FocusCapabilities
import app.hopcrumb.feature.focus.FocusUseCases
import app.hopcrumb.feature.focus.FocusViewModel
import app.hopcrumb.feature.home.HomeViewModel
import app.hopcrumb.feature.routines.RoutinesViewModel
import app.hopcrumb.feature.navigation.AppViewModel
import app.hopcrumb.feature.onboarding.HowItWorksViewModel
import app.hopcrumb.feature.onboarding.WelcomeViewModel
import app.hopcrumb.feature.onboarding.DumpPreviewViewModel
import app.hopcrumb.feature.reminder.ReminderViewModel
import app.hopcrumb.feature.review.ReviewViewModel
import app.hopcrumb.feature.settings.AboutViewModel
import app.hopcrumb.feature.settings.LicencesViewModel
import app.hopcrumb.feature.settings.SettingsAiViewModel
import app.hopcrumb.feature.settings.SettingsAppearanceViewModel
import app.hopcrumb.feature.settings.SettingsDataViewModel
import app.hopcrumb.feature.settings.SettingsHomeViewModel
import app.hopcrumb.feature.settings.SettingsNotificationsViewModel
import app.hopcrumb.feature.support.SupportViewModel
import app.hopcrumb.feature.task.TaskDetailUseCases
import app.hopcrumb.feature.task.TaskDetailViewModel
import org.koin.core.module.Module
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/**
 * Koin bindings of :feature: one ViewModel per screen and sheet, plus the small UI singletons they share. Included by
 * `commonModules()` in :shared, which also provides the use cases (`useCaseModule`) and every port.
 *
 * ViewModels whose screen key carries an id take it as an injected parameter: `koinViewModel { parametersOf(key) }`.
 */
val featureModule: Module = module {
    // Shared UI state
    single { AppScope() }
    singleOf(::UiMessageRelay)
    single { DoneLineRotation() }
    factory { DownloadNotificationPrompt(get(), get(), get(), getOrNull()) }
    singleOf(::SupportSheetController)
    factoryOf(::TaskDetailUseCases)
    factoryOf(::FocusUseCases)
    factoryOf(::FocusCapabilities)

    // Root and onboarding
    viewModel { AppViewModel(get(), get(), get(), get(), get(), get()) }
    viewModel { WelcomeViewModel(get(), get(), getOrNull<LocalModelController>()) }
    viewModelOf(::DumpPreviewViewModel)
    viewModel { p -> HowItWorksViewModel(p.get(), get(), get(), getOrNull<LocalModelController>(), get(), get()) }

    // Core loop
    viewModel {
        HomeViewModel(
            get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(),
            aiStatus = get(), localModels = getOrNull<LocalModelController>(), localTime = get(), clock = get(),
            spawnDueOccurrences = get(),
        )
    }
    // Voice brain dump: inject the platform SpeechToText (real implementation on Android/iOS,
    // UnavailableSpeechToText fallback elsewhere). The constructor default keeps other callers compiling.
    viewModel {
        BrainDumpViewModel(
            dumps = get(), saveDumpDraft = get(), processDump = get(),
            support = get(), appScope = get(), voiceInput = get(),
            // Gate D1 while the helper downloads and no AI is active (LocalModelController is absent in some builds).
            aiStatus = get(), localModels = getOrNull<LocalModelController>(), templates = get(), purchases = get(),
            startFromTemplate = get(),
        )
    }
    viewModel { p -> ReviewViewModel(p.get(), get(), get(), get(), get(), get()) }
    viewModel { p ->
        TaskDetailViewModel(
            key = p.get(), tasks = get(), sessions = get(), templates = get(), dumps = get(), aiStatus = get(),
            purchases = get(), settings = get(), localTime = get(), clock = get(), useCases = get(), relay = get(),
            doneLines = get(), externalActions = get(), haptics = get(), appScope = get(), timing = get(),
            routines = get(), saveRoutine = get(), stopRoutine = get(),
        )
    }
    viewModel { p ->
        FocusViewModel(
            key = p.get(), tasks = get(), sessions = get(), settings = get(), deviceState = get(), clock = get(),
            useCases = get(), caps = get(), relay = get(), appScope = get(), localTime = get(), timing = get(),
            routines = get(), ambient = getOrNull(),
        )
    }
    viewModel { p -> DoneMomentViewModel(p.get(), get(), get(), get(), get(), get(), get(), get(), timing = get()) }

    // Sheets
    viewModel { p ->
        ReminderViewModel(
            taskId = TaskId(p.get<String>()), tasks = get(), reminders = get(), setReminder = get(), cancelReminder = get(),
            scheduler = get(), permissions = get(), deviceState = get(), externalActions = get(), localTime = get(),
            clock = get(),
        )
    }
    viewModelOf(::SupportViewModel)

    // Settings
    viewModelOf(::SettingsHomeViewModel)
    viewModel { SettingsAiViewModel(get(), get(), get(), getOrNull<LocalModelController>(), get()) }
    viewModelOf(::SettingsNotificationsViewModel)
    viewModelOf(::SettingsAppearanceViewModel)
    viewModelOf(::SettingsDataViewModel)
    viewModelOf(::AboutViewModel)
    viewModelOf(::LicencesViewModel)
    viewModelOf(::RoutinesViewModel)
}
