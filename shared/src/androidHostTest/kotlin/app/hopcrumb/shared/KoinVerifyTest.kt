package app.hopcrumb.shared

import app.hopcrumb.core.common.AppConfig
import app.hopcrumb.core.common.AppDispatchers
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.AiStatusRepository
import app.hopcrumb.core.domain.port.BrainDumpRepository
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.DataEraser
import app.hopcrumb.core.domain.port.DeviceStateRepository
import app.hopcrumb.core.domain.port.DumpSplitter
import app.hopcrumb.core.domain.port.ExportWriter
import app.hopcrumb.core.domain.port.ImportReader
import app.hopcrumb.core.domain.port.TimingRepository
import app.hopcrumb.core.domain.port.FocusSessionRepository
import app.hopcrumb.core.domain.port.LocalModelController
import app.hopcrumb.core.domain.port.ReminderRepository
import app.hopcrumb.core.domain.port.SafetyCheck
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.port.StatsRepository
import app.hopcrumb.core.domain.port.StepWriter
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.core.domain.port.TemplateRepository
import app.hopcrumb.core.domain.port.TransactionRunner
import app.hopcrumb.feature.done.DoneMomentViewModel
import app.hopcrumb.feature.featureModule
import app.hopcrumb.feature.focus.FocusViewModel
import app.hopcrumb.feature.navigation.DoneMoment
import app.hopcrumb.feature.navigation.Focus
import app.hopcrumb.feature.navigation.HowItWorks
import app.hopcrumb.feature.navigation.ReviewTasks
import app.hopcrumb.feature.navigation.TaskDetail
import app.hopcrumb.feature.onboarding.HowItWorksViewModel
import app.hopcrumb.feature.reminder.ReminderViewModel
import app.hopcrumb.feature.review.ReviewViewModel
import app.hopcrumb.feature.task.TaskDetailViewModel
import app.hopcrumb.shared.di.useCaseModule
import kotlinx.coroutines.CoroutineScope
import org.junit.Test
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.dsl.module
import org.koin.test.verify.definition
import org.koin.test.verify.injectedParameters
import org.koin.test.verify.verify

/**
 * Plan §10.1: `verify()` on the JVM. Covers the modules `:shared` and `:feature` own (use cases, ViewModels, UI
 * singletons) plus no-op stand-ins for the `:platform` bindings: every constructor parameter must be bound there or be one of the ports the
 * other modules contribute ([portsFromOtherModules] is that contract: `dataModule`, `aiCoreModule`, `platformModule`,
 * the app module). The nav keys are the ViewModels' injected parameters. The other modules build their internals in
 * lambdas `verify()` cannot see through; the whole graph is resolved for real in `KoinGraphTest` and on the device.
 */
@OptIn(KoinExperimentalAPI::class)
class KoinVerifyTest {
    private val portsFromOtherModules = listOf(
        // app module
        AppConfig::class, AppDispatchers::class,
        // :data
        TaskRepository::class, BrainDumpRepository::class, FocusSessionRepository::class, ReminderRepository::class,
        TemplateRepository::class, SettingsRepository::class, StatsRepository::class, TransactionRunner::class,
        DeviceStateRepository::class, ExportWriter::class, ImportReader::class, TimingRepository::class, DataEraser::class,
        app.hopcrumb.core.domain.port.RoutineRepository::class,
        // :ai:core (and the optional LOCAL tier)
        StepWriter::class, AiStatusRepository::class, SafetyCheck::class, DumpSplitter::class, LocalModelController::class,
        // :platform
        Clock::class,
    )

    @Test
    fun ownedModulesVerifyAgainstThePortContract() {
        module { includes(noOpCapabilitiesModule, useCaseModule, featureModule) }.verify(
            extraTypes = portsFromOtherModules + listOf(CoroutineScope::class, String::class),
            injections = injectedParameters(
                definition<HowItWorksViewModel>(HowItWorks::class),
                definition<ReviewViewModel>(ReviewTasks::class),
                definition<TaskDetailViewModel>(TaskDetail::class),
                definition<FocusViewModel>(Focus::class),
                definition<DoneMomentViewModel>(DoneMoment::class),
                definition<ReminderViewModel>(TaskId::class),
            ),
        )
    }
}
