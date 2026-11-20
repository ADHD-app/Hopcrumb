package app.hopcrumb.core.testing

import app.hopcrumb.core.domain.logic.ReminderPlanner
import app.hopcrumb.core.domain.usecase.AddStep
import app.hopcrumb.core.domain.usecase.AdjustTimer
import app.hopcrumb.core.domain.usecase.FocusRemoteControl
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
import app.hopcrumb.core.domain.usecase.GetStuckNudge
import app.hopcrumb.core.domain.usecase.HandleReminderEvent
import app.hopcrumb.core.domain.usecase.LetGoTask
import app.hopcrumb.core.domain.usecase.MakeStepSmaller
import app.hopcrumb.core.domain.usecase.MatchTemplate
import app.hopcrumb.core.domain.usecase.MergeWithNext
import app.hopcrumb.core.domain.usecase.ObserveHome
import app.hopcrumb.core.domain.usecase.ObserveTiming
import app.hopcrumb.core.domain.usecase.ResetTiming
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
import app.hopcrumb.core.domain.usecase.StartFromTemplate
import app.hopcrumb.core.domain.usecase.StartOrResumeFocus
import app.hopcrumb.core.domain.usecase.ToggleStepDone
import app.hopcrumb.core.domain.usecase.UndoStepChange
import app.hopcrumb.core.domain.usecase.WriteOwnSteps

/**
 * Every domain port as a fake over one [InMemoryDatabase], plus every use case wired to them. Use it in domain tests,
 * ViewModel / UI tests in `:feature` (pass `domain.addStep` etc. to the ViewModel) and as Koin overrides.
 */
class FakeDomain(
    val clock: FakeClock = FakeClock(),
    val db: InMemoryDatabase = InMemoryDatabase(firstUseAt = clock.now),
) {
    val ids = FakeIdGenerator()
    val localTime = FakeLocalTimeCalculator()
    val tasks = InMemoryTaskRepository(db)
    val dumps = InMemoryBrainDumpRepository(db, FakeIdGenerator("dump"))
    val sessions = InMemoryFocusSessionRepository(db)
    val reminders = InMemoryReminderRepository(db)
    val templates = InMemoryTemplateRepository(db)
    val settings = InMemorySettingsRepository(db)
    val tx = FakeTransactionRunner(db)
    val stats = InMemoryStatsRepository(db, tx)
    val deviceState = InMemoryDeviceStateRepository()
    val exportWriter = FakeExportWriter()
    val importReader = FakeImportReader()
    val eraser = FakeDataEraser(db, deviceState)
    val scheduler = FakeNotificationScheduler()
    val timerSurface = FakeFocusTimerSurface()
    val purchases = FakePurchaseRepository(nowMs = clock::nowMs)
    val foreground = FakeAppForegroundState()
    val deviceInfo = FakeDeviceInfo()
    val stepWriter = FakeStepWriter()
    val safety = FakeSafetyCheck()
    val splitter = FakeDumpSplitter()
    val planner = ReminderPlanner(localTime)
    val timing = InMemoryTimingRepository(db)

    // ── Use cases ──
    val observeTiming by lazy { ObserveTiming(timing, settings) }
    val resetTiming by lazy { ResetTiming(settings, clock) }
    val saveDumpDraft by lazy { SaveDumpDraft(dumps, clock) }
    val processDump by lazy { ProcessDump(dumps, tasks, settings, stats, safety, splitter, stepWriter, tx, clock, ids) }
    val saveReviewedTasks by lazy { SaveReviewedTasks(tasks, dumps, settings, stats, tx, clock, ids) }
    val breakDownTask by lazy { BreakDownTask(tasks, sessions, stepWriter, stats, tx, clock, ids) }
    val applyTemplate by lazy { ApplyTemplate(tasks, templates, tx, clock, ids) }
    val startFromTemplate by lazy { StartFromTemplate(tasks, templates, applyTemplate, stats, tx, clock, ids) }
    val writeOwnSteps by lazy { WriteOwnSteps(tasks, tx, clock, ids) }
    val editStep by lazy { EditStep(tasks, tx, clock) }
    val addStep by lazy { AddStep(tasks, tx, clock, ids) }
    val deleteStep by lazy { DeleteStep(tasks, tx, clock) }
    val reorderStep by lazy { ReorderStep(tasks, tx, clock) }
    val mergeWithNext by lazy { MergeWithNext(tasks, tx, clock) }
    val splitStepAtCursor by lazy { SplitStepAtCursor(tasks, tx, clock, ids) }
    val makeStepSmaller by lazy { MakeStepSmaller(tasks, sessions, settings, stepWriter, stats, tx, clock, ids, observeTiming) }
    val setEstimate by lazy { SetEstimate(tasks, tx, clock) }
    val toggleStepDone by lazy { ToggleStepDone(tasks, sessions, reminders, scheduler, stats, tx, clock) }
    val undoStepChange by lazy { UndoStepChange(tasks, tx, clock) }
    val startOrResumeFocus by lazy { StartOrResumeFocus(tasks, sessions, settings, stats, tx, clock, ids, observeTiming) }
    val completeCurrentStep by lazy { CompleteCurrentStep(tasks, sessions, reminders, scheduler, settings, stats, tx, clock, observeTiming) }
    val skipCurrentStep by lazy { SkipCurrentStep(tasks, sessions, settings, tx, clock, observeTiming) }
    val pauseFocus by lazy { PauseFocus(tasks, sessions, tx, clock) }
    val adjustTimer by lazy { AdjustTimer(sessions, clock) }
    val focusRemoteControl by lazy {
        FocusRemoteControl(tasks, sessions, settings, completeCurrentStep, adjustTimer, timerSurface, clock, observeTiming)
    }
    val getStuckNudge by lazy { GetStuckNudge(tasks, sessions, stepWriter, stats) }
    val completeTask by lazy { CompleteTask(tasks, sessions, reminders, scheduler, stats, tx, clock) }
    val letGoTask by lazy { LetGoTask(tasks, sessions, reminders, scheduler, tx, clock) }
    val bringBackTask by lazy { BringBackTask(tasks, tx, clock) }
    val reopenTask by lazy { ReopenTask(tasks, tx, clock) }
    val setReminder by lazy { SetReminder(tasks, reminders, scheduler, settings, planner, tx, clock, ids) }
    val snoozeReminder by lazy { SnoozeReminder(reminders, tasks, scheduler, settings, planner, clock) }
    val cancelReminder by lazy { CancelReminder(reminders, scheduler) }
    val handleReminderEvent by lazy { HandleReminderEvent(reminders, settings, planner) }
    val reconcileReminders by lazy { ReconcileReminders(reminders, planner, clock) }
    val planDailyCheckIn by lazy { PlanDailyCheckIn(settings, reminders, scheduler, planner, clock) }
    val observeHome by lazy { ObserveHome(tasks, dumps, reminders, localTime, clock, observeTiming) }
    val routines = InMemoryRoutineRepository(db)
    val planRoutineReminders by lazy { app.hopcrumb.core.domain.usecase.PlanRoutineReminders(routines, tasks, reminders, scheduler, clock, localTime) }
    val spawnDueOccurrences by lazy { app.hopcrumb.core.domain.usecase.SpawnDueOccurrences(tasks, routines, tx, clock, localTime, ids) }
    val saveRoutine by lazy { app.hopcrumb.core.domain.usecase.SaveRoutine(tasks, routines, tx, clock, localTime, ids, planRoutineReminders) }
    val stopRoutine by lazy { app.hopcrumb.core.domain.usecase.StopRoutine(routines, clock, planRoutineReminders) }
    val addStarterRoutine by lazy {
        app.hopcrumb.core.domain.usecase.AddStarterRoutine(routines, spawnDueOccurrences, clock, localTime, ids, planRoutineReminders)
    }
    val observeNextStep by lazy { app.hopcrumb.core.domain.usecase.ObserveNextStep(observeHome, tasks) }
    val widgetDone by lazy { app.hopcrumb.core.domain.usecase.WidgetDone(tasks, sessions, toggleStepDone, focusRemoteControl) }
    val addToDumpDraft by lazy { app.hopcrumb.core.domain.usecase.AddToDumpDraft(dumps, saveDumpDraft) }
    val exportData by lazy { ExportData(tasks, dumps, templates, stats, exportWriter, clock, routines) }
    val deleteAllData by lazy { DeleteAllData(eraser, scheduler, timerSurface) }
    val saveAsTemplate by lazy { SaveAsTemplate(tasks, templates, purchases, clock, ids) }
    val matchTemplate by lazy { MatchTemplate(templates, purchases) }
}
