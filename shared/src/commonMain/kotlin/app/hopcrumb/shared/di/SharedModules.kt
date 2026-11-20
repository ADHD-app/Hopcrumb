package app.hopcrumb.shared.di

import app.hopcrumb.ai.core.aiCoreModule
import app.hopcrumb.core.common.AppConfig
import app.hopcrumb.core.common.AppDispatchers
import app.hopcrumb.core.domain.logic.ReminderPlanner
import app.hopcrumb.core.domain.usecase.AddStep
import app.hopcrumb.core.domain.usecase.AdjustTimer
import app.hopcrumb.core.domain.usecase.ApplyTemplate
import app.hopcrumb.core.domain.usecase.BreakDownTask
import app.hopcrumb.core.domain.usecase.BringBackTask
import app.hopcrumb.core.domain.usecase.CancelReminder
import app.hopcrumb.core.domain.usecase.CompleteCurrentStep
import app.hopcrumb.core.domain.usecase.CompleteTask
import app.hopcrumb.core.domain.usecase.DeleteAllData
import app.hopcrumb.core.domain.usecase.DeleteStep
import app.hopcrumb.core.domain.usecase.EditStep
import app.hopcrumb.core.domain.usecase.ExportData
import app.hopcrumb.core.domain.usecase.FocusRemoteControl
import app.hopcrumb.core.domain.usecase.AddToDumpDraft
import app.hopcrumb.core.domain.usecase.ObserveNextStep
import app.hopcrumb.core.domain.usecase.WidgetDone
import app.hopcrumb.core.domain.usecase.AddStarterRoutine
import app.hopcrumb.core.domain.usecase.PlanRoutineReminders
import app.hopcrumb.core.domain.usecase.SaveRoutine
import app.hopcrumb.core.domain.usecase.SpawnDueOccurrences
import app.hopcrumb.core.domain.usecase.StopRoutine
import app.hopcrumb.core.domain.usecase.GetStuckNudge
import app.hopcrumb.core.domain.usecase.HandleReminderEvent
import app.hopcrumb.core.domain.usecase.LetGoTask
import app.hopcrumb.core.domain.usecase.MakeStepSmaller
import app.hopcrumb.core.domain.usecase.MatchTemplate
import app.hopcrumb.core.domain.usecase.MergeWithNext
import app.hopcrumb.core.domain.usecase.ObserveHome
import app.hopcrumb.core.domain.usecase.PauseFocus
import app.hopcrumb.core.domain.usecase.PlanDailyCheckIn
import app.hopcrumb.core.domain.usecase.ProcessDump
import app.hopcrumb.core.domain.usecase.ReconcileReminders
import app.hopcrumb.core.domain.usecase.ReopenTask
import app.hopcrumb.core.domain.usecase.ReorderStep
import app.hopcrumb.core.domain.usecase.SaveAsTemplate
import app.hopcrumb.core.domain.usecase.SaveDumpDraft
import app.hopcrumb.core.domain.usecase.SaveReviewedTasks
import app.hopcrumb.core.domain.usecase.SetEstimate
import app.hopcrumb.core.domain.usecase.SetReminder
import app.hopcrumb.core.domain.usecase.SkipCurrentStep
import app.hopcrumb.core.domain.usecase.SnoozeReminder
import app.hopcrumb.core.domain.usecase.SplitStepAtCursor
import app.hopcrumb.core.domain.usecase.ObserveTiming
import app.hopcrumb.core.domain.usecase.ResetTiming
import app.hopcrumb.core.domain.usecase.StartFromTemplate
import app.hopcrumb.core.domain.usecase.StartOrResumeFocus
import app.hopcrumb.core.domain.usecase.ToggleStepDone
import app.hopcrumb.core.domain.usecase.UndoStepChange
import app.hopcrumb.core.domain.usecase.WriteOwnSteps
import app.hopcrumb.data.dataModule
import app.hopcrumb.feature.featureModule
import app.hopcrumb.platform.platformModule
import org.koin.core.module.Module
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module

/**
 * The Koin graph shared by both platforms. Platform entry points add their own modules:
 * Android `androidAppModule` + `platformAiModule` (androidApp), iOS `iosModule(bridges)` (shared/iosMain).
 */
fun commonModules(config: AppConfig): List<Module> = listOf(
    appModule(config),
    platformModule,
    dataModule,
    aiCoreModule,
    localTierModule,
    useCaseModule,
    featureModule,
)

private fun appModule(config: AppConfig): Module = module {
    single { config }
    single { AppDispatchers() }
}

/** Every domain use case (plan §5.1); stateless, so a new instance per injection. */
val useCaseModule: Module = module {
    singleOf(::ReminderPlanner)

    factoryOf(::SaveDumpDraft)
    factoryOf(::ProcessDump)
    factoryOf(::SaveReviewedTasks)
    factoryOf(::BreakDownTask)
    factoryOf(::ApplyTemplate)
    factoryOf(::StartFromTemplate)
    factoryOf(::WriteOwnSteps)
    factoryOf(::EditStep)
    factoryOf(::AddStep)
    factoryOf(::DeleteStep)
    factoryOf(::ReorderStep)
    factoryOf(::MergeWithNext)
    factoryOf(::SplitStepAtCursor)
    factoryOf(::MakeStepSmaller)
    factoryOf(::SetEstimate)
    factoryOf(::ToggleStepDone)
    factoryOf(::UndoStepChange)
    factoryOf(::StartOrResumeFocus)
    factoryOf(::CompleteCurrentStep)
    factoryOf(::SkipCurrentStep)
    factoryOf(::PauseFocus)
    factoryOf(::AdjustTimer)
    factoryOf(::FocusRemoteControl)
    factoryOf(::GetStuckNudge)
    factoryOf(::CompleteTask)
    factoryOf(::LetGoTask)
    factoryOf(::BringBackTask)
    factoryOf(::ReopenTask)
    factoryOf(::SetReminder)
    factoryOf(::SnoozeReminder)
    factoryOf(::CancelReminder)
    factoryOf(::HandleReminderEvent)
    factoryOf(::ReconcileReminders)
    factoryOf(::PlanDailyCheckIn)
    factoryOf(::ObserveHome)
    factoryOf(::ExportData)
    factoryOf(::DeleteAllData)
    factoryOf(::SaveAsTemplate)
    factoryOf(::MatchTemplate)
    factoryOf(::ObserveTiming)
    factoryOf(::ResetTiming)
    factoryOf(::ObserveNextStep)
    // One instance: its lock makes a double tap on a widget complete one step (AC-V2-4-2).
    singleOf(::WidgetDone)
    factoryOf(::AddToDumpDraft)
    // Routines (docs/plans/ROUTINES.md). One spawner: its lock keeps one occurrence per routine and day.
    singleOf(::SpawnDueOccurrences)
    factoryOf(::PlanRoutineReminders)
    factoryOf(::SaveRoutine)
    factoryOf(::StopRoutine)
    factoryOf(::AddStarterRoutine)
}
