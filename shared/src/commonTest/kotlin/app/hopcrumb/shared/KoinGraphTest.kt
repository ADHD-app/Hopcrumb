package app.hopcrumb.shared

import app.hopcrumb.core.common.AppConfig
import app.hopcrumb.core.common.AppDispatchers
import app.hopcrumb.core.common.ModelDelivery
import app.hopcrumb.core.domain.port.AiStatusRepository
import app.hopcrumb.core.domain.port.AppForegroundState
import app.hopcrumb.core.domain.port.BrainDumpRepository
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.DataEraser
import app.hopcrumb.core.domain.port.DeviceInfo
import app.hopcrumb.core.domain.port.DeviceStateRepository
import app.hopcrumb.core.domain.port.DumpSplitter
import app.hopcrumb.core.domain.port.ExportWriter
import app.hopcrumb.core.domain.port.FocusSessionRepository
import app.hopcrumb.core.domain.port.FocusTimerSurface
import app.hopcrumb.core.domain.port.IdGenerator
import app.hopcrumb.core.domain.port.LocalTimeCalculator
import app.hopcrumb.core.domain.port.NotificationScheduler
import app.hopcrumb.core.domain.port.PurchaseRepository
import app.hopcrumb.core.domain.port.ReminderRepository
import app.hopcrumb.core.domain.port.SafetyCheck
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.port.StatsRepository
import app.hopcrumb.core.domain.port.StepWriter
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TemplateRepository
import app.hopcrumb.core.domain.port.TransactionRunner
import app.hopcrumb.core.testing.FakeAiStatusRepository
import app.hopcrumb.core.testing.FakeDomain
import app.hopcrumb.feature.braindump.BrainDumpViewModel
import app.hopcrumb.feature.done.DoneMomentViewModel
import app.hopcrumb.feature.featureModule
import app.hopcrumb.feature.focus.FocusViewModel
import app.hopcrumb.feature.home.HomeViewModel
import app.hopcrumb.feature.navigation.AppViewModel
import app.hopcrumb.feature.navigation.DoneMoment
import app.hopcrumb.feature.navigation.Focus
import app.hopcrumb.feature.navigation.HowItWorks
import app.hopcrumb.feature.navigation.ReviewTasks
import app.hopcrumb.feature.navigation.TaskDetail
import app.hopcrumb.feature.onboarding.HowItWorksViewModel
import app.hopcrumb.feature.onboarding.WelcomeViewModel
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
import app.hopcrumb.feature.task.TaskDetailViewModel
import app.hopcrumb.platform.Clipboard
import app.hopcrumb.platform.ExternalActions
import app.hopcrumb.platform.FileExporter
import app.hopcrumb.platform.FileImporter
import app.hopcrumb.core.domain.port.ImportReader
import app.hopcrumb.core.domain.port.TimingRepository
import app.hopcrumb.platform.Haptics
import app.hopcrumb.platform.KeepScreenOn
import app.hopcrumb.platform.PermissionRequester
import app.hopcrumb.platform.ReviewPrompter
import app.hopcrumb.platform.SoundPlayer
import app.hopcrumb.platform.SpeechToText
import app.hopcrumb.shared.di.useCaseModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.koin.core.Koin
import org.koin.core.module.Module
import org.koin.core.parameter.parametersOf
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertNotNull

/**
 * Plan §10.1 `:shared` Koin graph check on every target: the feature and use-case modules, no-op `:platform` stand-ins and the
 * in-memory fakes for the ports that `:data`, `:ai:core` and `:platform` provide; every ViewModel (with its key) and
 * every port must resolve. (The JVM-only `verify()` of the real assembly lives in `androidHostTest`.)
 */
@OptIn(ExperimentalCoroutinesApi::class)
class KoinGraphTest {
    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun fakePorts(domain: FakeDomain): Module = module {
        single { AppConfig(isDebug = true, versionName = "test", includeNano = false, localTierEnabled = false, modelDelivery = ModelDelivery.HTTP) }
        single { AppDispatchers() }
        single<Clock> { domain.clock }
        single<TaskRepository> { domain.tasks }
        single<BrainDumpRepository> { domain.dumps }
        single<FocusSessionRepository> { domain.sessions }
        single<ReminderRepository> { domain.reminders }
        single<TemplateRepository> { domain.templates }
        single<SettingsRepository> { domain.settings }
        single<StatsRepository> { domain.stats }
        single<TransactionRunner> { domain.tx }
        single<DeviceStateRepository> { domain.deviceState }
        single<ExportWriter> { domain.exportWriter }
        single<ImportReader> { domain.importReader }
        single<TimingRepository> { domain.timing }
        single<app.hopcrumb.core.domain.port.RoutineRepository> { domain.routines }
        single<DataEraser> { domain.eraser }
        single<StepWriter> { domain.stepWriter }
        single<SafetyCheck> { domain.safety }
        single<DumpSplitter> { domain.splitter }
        single<AiStatusRepository> { FakeAiStatusRepository() }
    }

    private fun withGraph(block: (Koin) -> Unit) {
        val app = koinApplication { modules(noOpCapabilitiesModule, fakePorts(FakeDomain()), useCaseModule, featureModule) }
        try {
            block(app.koin)
        } finally {
            app.close()
        }
    }

    @Test
    fun everyPortResolves() = withGraph { koin ->
        listOf(
            koin.get<IdGenerator>(), koin.get<LocalTimeCalculator>(), koin.get<NotificationScheduler>(),
            koin.get<FocusTimerSurface>(), koin.get<DeviceInfo>(), koin.get<AppForegroundState>(),
            koin.get<PurchaseRepository>(), koin.get<Haptics>(), koin.get<SoundPlayer>(), koin.get<KeepScreenOn>(),
            koin.get<FileExporter>(), koin.get<FileImporter>(), koin.get<ImportReader>(), koin.get<ExternalActions>(), koin.get<PermissionRequester>(),
            koin.get<ReviewPrompter>(), koin.get<SpeechToText>(), koin.get<Clipboard>(),
        ).forEach { assertNotNull(it) }
    }

    @Test
    fun everyViewModelResolvesWithItsKey() = withGraph { koin ->
        listOf(
            koin.get<AppViewModel>(),
            koin.get<WelcomeViewModel>(),
            koin.get<HowItWorksViewModel> { parametersOf(HowItWorks()) },
            koin.get<HomeViewModel>(),
            koin.get<BrainDumpViewModel>(),
            koin.get<ReviewViewModel> { parametersOf(ReviewTasks(dumpId = "d1")) },
            koin.get<TaskDetailViewModel> { parametersOf(TaskDetail("t1")) },
            koin.get<FocusViewModel> { parametersOf(Focus("t1")) },
            koin.get<DoneMomentViewModel> { parametersOf(DoneMoment("t1")) },
            koin.get<ReminderViewModel> { parametersOf("t1") },
            koin.get<SupportViewModel>(),
            koin.get<SettingsHomeViewModel>(),
            koin.get<SettingsAiViewModel>(),
            koin.get<SettingsNotificationsViewModel>(),
            koin.get<SettingsAppearanceViewModel>(),
            koin.get<SettingsDataViewModel>(),
            koin.get<AboutViewModel>(),
            koin.get<LicencesViewModel>(),
        ).forEach { assertNotNull(it) }
    }
}
