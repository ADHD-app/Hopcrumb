package app.hopcrumb.feature.testing

import app.hopcrumb.core.testing.FakeAiStatusRepository
import app.hopcrumb.core.testing.FakeLocalModelController
import app.hopcrumb.core.testing.FakeDomain
import app.hopcrumb.feature.braindump.BrainDumpViewModel
import app.hopcrumb.feature.common.AppScope
import app.hopcrumb.feature.common.DoneLineRotation
import app.hopcrumb.feature.common.SupportSheetController
import app.hopcrumb.feature.common.UiMessageRelay
import app.hopcrumb.feature.done.DoneMomentViewModel
import app.hopcrumb.feature.focus.FocusCapabilities
import app.hopcrumb.feature.focus.FocusUseCases
import app.hopcrumb.feature.focus.FocusViewModel
import app.hopcrumb.feature.home.HomeViewModel
import app.hopcrumb.feature.navigation.AppViewModel
import app.hopcrumb.feature.navigation.DoneMoment
import app.hopcrumb.feature.navigation.Focus
import app.hopcrumb.feature.navigation.NavAction
import app.hopcrumb.feature.navigation.ReviewTasks
import app.hopcrumb.feature.navigation.TaskDetail
import app.hopcrumb.feature.onboarding.WelcomeViewModel
import app.hopcrumb.feature.review.ReviewViewModel
import app.hopcrumb.feature.settings.SettingsDataViewModel
import app.hopcrumb.feature.task.TaskDetailUseCases
import app.hopcrumb.feature.task.TaskDetailViewModel
import app.hopcrumb.platform.Clipboard
import app.hopcrumb.platform.ExportOutcome
import app.hopcrumb.platform.ExternalActions
import app.hopcrumb.platform.FileExporter
import app.hopcrumb.platform.FileImporter
import app.hopcrumb.platform.ImportPick
import app.hopcrumb.platform.Haptics
import app.hopcrumb.platform.KeepScreenOn
import app.hopcrumb.platform.PermissionRequester
import app.hopcrumb.platform.SoundPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlin.random.Random

/** Records UI capability calls. */
class RecordingCapabilities :
    Haptics, SoundPlayer, KeepScreenOn, FileExporter, FileImporter, ExternalActions, PermissionRequester, Clipboard,
    app.hopcrumb.platform.AmbientSoundPlayer {
    val calls = mutableListOf<String>()
    var keepScreenOn = false
        private set
    var grantNotifications = true
    var nextPick: ImportPick = ImportPick.Cancelled

    override fun stepDone() { calls += "haptic:stepDone" }
    override fun taskDone() { calls += "haptic:taskDone" }
    override fun tick() { calls += "haptic:tick" }
    override fun playTimerEnd() { calls += "sound:timerEnd" }
    override fun playCelebration() { calls += "sound:celebration" }
    override fun playCheckIn() { calls += "sound:checkIn" }
    override fun play(sound: app.hopcrumb.core.domain.model.AmbientSound, volume: Float) { calls += "ambient:play:${sound.name}:${(volume * 100).toInt()}" }
    override fun setVolume(volume: Float) { calls += "ambient:volume:${(volume * 100).toInt()}" }
    override fun stop() { calls += "ambient:stop" }
    override fun set(enabled: Boolean) { keepScreenOn = enabled }
    override suspend fun export(sourcePath: String, suggestedName: String, mimeType: String): ExportOutcome {
        calls += "export:$suggestedName"
        return ExportOutcome.SAVED
    }
    override suspend fun pickText(maxBytes: Long): ImportPick {
        calls += "pick:$maxBytes"
        return nextPick
    }
    override fun dial(number: String) = true.also { calls += "dial:$number" }
    override fun sms(number: String) = true.also { calls += "sms:$number" }
    override fun email(to: String, subject: String, body: String) = true.also { calls += "email:$to" }
    override fun openUrl(url: String) = true.also { calls += "url:$url" }
    override fun openNotificationSettings() = true
    override fun openExactAlarmSettings() = true
    override fun openBatterySettings() = true
    override fun openAppStoreListing() = true
    override suspend fun requestNotifications(): Boolean = grantNotifications.also { calls += "permission:notifications" }
    override fun copy(text: String) { calls += "clipboard" }
}

/**
 * Builds every ViewModel of the core loop over one [FakeDomain], the way `featureModule` wires them, and records the
 * navigation each one emits.
 */
class ViewModelHarness(
    private val scope: CoroutineScope,
    val domain: FakeDomain = FakeDomain(),
) {
    val aiStatus = FakeAiStatusRepository()
    val localModels = FakeLocalModelController()
    val caps = RecordingCapabilities()
    val relay = UiMessageRelay()
    val support = SupportSheetController()
    val doneLines = DoneLineRotation(random = Random(1))
    val appScope = AppScope(scope)
    val navigation = mutableListOf<NavAction>()

    private fun <T> T.recording(actions: Flow<NavAction>): T = also { scope.launch { actions.collect { navigation += it } } }

    fun app() = AppViewModel(domain.settings, aiStatus, domain.reconcileReminders, domain.planDailyCheckIn)

    fun welcome() = WelcomeViewModel(domain.settings, aiStatus, localModels).let { it.recording(it.navigation) }

    fun dumpPreview() = app.hopcrumb.feature.onboarding.DumpPreviewViewModel(domain.settings).let { it.recording(it.navigation) }

    fun howItWorks(key: app.hopcrumb.feature.navigation.HowItWorks) =
        app.hopcrumb.feature.onboarding.HowItWorksViewModel(key, domain.settings, aiStatus, localModels, appScope)
            .let { it.recording(it.navigation) }

    fun home() = with(domain) {
        HomeViewModel(
            observeHome, completeTask, reopenTask, letGoTask, bringBackTask, planDailyCheckIn, settings, stats, relay,
            doneLines, caps, aiStatus = aiStatus, localModels = localModels, localTime = localTime, clock = clock,
            spawnDueOccurrences = spawnDueOccurrences,
        )
    }.let { it.recording(it.navigation) }

    fun brainDump() = BrainDumpViewModel(
        domain.dumps, domain.saveDumpDraft, domain.processDump, support, appScope,
        aiStatus = aiStatus, localModels = localModels, templates = domain.templates, purchases = domain.purchases,
        startFromTemplate = domain.startFromTemplate,
    ).let { it.recording(it.navigation) }

    fun review(key: ReviewTasks) = with(domain) {
        ReviewViewModel(key, dumps, tasks, processDump, saveReviewedTasks, clock)
    }.let { it.recording(it.navigation) }

    fun taskDetail(key: TaskDetail) = with(domain) {
        TaskDetailViewModel(
            key = key, tasks = tasks, sessions = sessions, templates = templates, dumps = dumps, aiStatus = aiStatus,
            purchases = purchases, settings = settings, localTime = localTime, clock = clock,
            useCases = TaskDetailUseCases(
                matchTemplate, applyTemplate, writeOwnSteps, breakDownTask, editStep, addStep, deleteStep, reorderStep,
                mergeWithNext, splitStepAtCursor, makeStepSmaller, setEstimate, toggleStepDone, undoStepChange,
                completeTask, letGoTask, saveAsTemplate,
            ),
            relay = relay, doneLines = doneLines, externalActions = caps, haptics = caps, appScope = appScope,
            timing = observeTiming, routines = routines, saveRoutine = saveRoutine, stopRoutine = stopRoutine,
        )
    }.let { it.recording(it.navigation) }

    fun focus(key: Focus) = with(domain) {
        FocusViewModel(
            key = key, tasks = tasks, sessions = sessions, settings = settings, deviceState = deviceState, clock = clock,
            useCases = FocusUseCases(
                startOrResumeFocus, completeCurrentStep, skipCurrentStep, pauseFocus, adjustTimer, getStuckNudge, editStep,
                makeStepSmaller, completeTask,
            ),
            caps = FocusCapabilities(timerSurface, foreground, caps, caps, caps, scheduler, caps, caps),
            relay = relay, appScope = appScope, localTime = localTime, timing = observeTiming, routines = routines, ambient = caps,
        )
    }.let { it.recording(it.navigation) }

    fun doneMoment(key: DoneMoment) = with(domain) {
        DoneMomentViewModel(key, tasks, settings, observeHome, relay, doneLines, caps, caps, observeTiming)
    }.let { it.recording(it.navigation) }

    fun routines() = with(domain) {
        app.hopcrumb.feature.routines.RoutinesViewModel(routines, tasks, addStarterRoutine, stopRoutine, localTime)
    }.let { it.recording(it.navigation) }

    fun settingsData() = with(domain) {
        SettingsDataViewModel(stats, exportData, caps, caps, deleteAllData, caps, importReader)
    }.let { it.recording(it.navigation) }
}
