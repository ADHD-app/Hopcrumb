package app.hopcrumb.feature.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.feature.braindump.BrainDumpScreen
import app.hopcrumb.feature.braindump.BrainDumpViewModel
import app.hopcrumb.feature.debug.EvalRunnerScreen
import app.hopcrumb.feature.done.DoneMomentScreen
import app.hopcrumb.feature.done.DoneMomentViewModel
import app.hopcrumb.feature.focus.FocusScreen
import app.hopcrumb.feature.focus.FocusViewModel
import app.hopcrumb.feature.home.HomeScreen
import app.hopcrumb.feature.home.HomeViewModel
import app.hopcrumb.feature.onboarding.HowItWorksScreen
import app.hopcrumb.feature.onboarding.HowItWorksViewModel
import app.hopcrumb.feature.onboarding.WelcomeScreen
import app.hopcrumb.feature.onboarding.WelcomeViewModel
import app.hopcrumb.feature.reminder.ReminderSheet
import app.hopcrumb.feature.reminder.ReminderViewModel
import app.hopcrumb.feature.review.ReviewTasksScreen
import app.hopcrumb.feature.review.ReviewViewModel
import app.hopcrumb.feature.settings.AboutScreen
import app.hopcrumb.feature.settings.AboutViewModel
import app.hopcrumb.feature.settings.LicencesScreen
import app.hopcrumb.feature.settings.LicencesViewModel
import app.hopcrumb.feature.settings.SettingsAiScreen
import app.hopcrumb.feature.settings.SettingsAiViewModel
import app.hopcrumb.feature.settings.SettingsAppearanceScreen
import app.hopcrumb.feature.settings.SettingsAppearanceViewModel
import app.hopcrumb.feature.settings.SettingsDataScreen
import app.hopcrumb.feature.settings.SettingsDataViewModel
import app.hopcrumb.feature.settings.SettingsHomeScreen
import app.hopcrumb.feature.settings.SettingsHomeViewModel
import app.hopcrumb.feature.settings.SettingsNotificationsScreen
import app.hopcrumb.feature.settings.SettingsNotificationsViewModel
import app.hopcrumb.feature.support.SupportSheet
import app.hopcrumb.feature.support.SupportViewModel
import app.hopcrumb.feature.task.TaskDetailScreen
import app.hopcrumb.feature.task.TaskDetailViewModel
import kotlinx.coroutines.flow.Flow
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Every screen of plan §7.3 as a Navigation 3 entry. Each entry gets its own ViewModel from Koin (the
 * `rememberViewModelStoreNavEntryDecorator` in `App()` gives every back-stack entry its own store); keys carry ids.
 * ViewModels emit [NavAction]s, which [onNavigate] applies to the back stack.
 */
fun EntryProviderScope<NavKey>.featureEntries(onNavigate: (NavAction) -> Unit) {
    entry<Welcome> { WelcomeRoute(onNavigate) }
    entry<HowItWorks> { key -> HowItWorksRoute(key, onNavigate) }
    entry<Home> { HomeRoute(onNavigate) }
    entry<BrainDump> { BrainDumpRoute(onNavigate) }
    entry<ReviewTasks> { key -> ReviewRoute(key, onNavigate) }
    entry<TaskDetail> { key -> TaskDetailRoute(key, onNavigate) }
    entry<Focus> { key -> FocusRoute(key, onNavigate) }
    entry<DoneMoment> { key -> DoneMomentRoute(key, onNavigate) }
    entry<SettingsHome> { SettingsHomeRoute(onNavigate) }
    entry<SettingsAi> { SettingsAiRoute(onNavigate) }
    entry<SettingsNotifications> { SettingsNotificationsRoute(onNavigate) }
    entry<SettingsAppearance> { SettingsAppearanceRoute(onNavigate) }
    entry<SettingsData> { SettingsDataRoute(onNavigate) }
    entry<About> { AboutRoute(onNavigate) }
    entry<Licences> { LicencesRoute(onNavigate) }
    entry<Routines> { RoutinesRoute(onNavigate) }
    entry<DumpPreview> { DumpPreviewRoute(onNavigate) }
    entry<EvalRunner> { EvalRunnerScreen(onBack = { onNavigate(NavAction.Back) }) }
}

/** Applies a ViewModel's navigation effects while the entry is composed. */
@Composable
private fun CollectNavigation(actions: Flow<NavAction>, onNavigate: (NavAction) -> Unit) {
    val navigate by rememberUpdatedState(onNavigate)
    LaunchedEffect(actions) { actions.collect { navigate(it) } }
}

@Composable
internal fun WelcomeRoute(onNavigate: (NavAction) -> Unit, vm: WelcomeViewModel = koinViewModel()) {
    CollectNavigation(vm.navigation, onNavigate)
    val state by vm.uiState.collectAsStateWithLifecycle()
    WelcomeScreen(state, vm::onEvent)
}

@Composable
internal fun HowItWorksRoute(
    key: HowItWorks,
    onNavigate: (NavAction) -> Unit,
    vm: HowItWorksViewModel = koinViewModel { parametersOf(key) },
) {
    CollectNavigation(vm.navigation, onNavigate)
    val state by vm.uiState.collectAsStateWithLifecycle()
    HowItWorksScreen(state, vm::onEvent)
}

@Composable
internal fun HomeRoute(onNavigate: (NavAction) -> Unit, vm: HomeViewModel = koinViewModel()) {
    CollectNavigation(vm.navigation, onNavigate)
    LifecycleStartEffect(vm) {
        vm.onStart()
        onStopOrDispose { vm.onStop() }
    }
    val state by vm.uiState.collectAsStateWithLifecycle()
    val reminderTask by vm.reminderTaskId.collectAsStateWithLifecycle()
    HomeScreen(state, vm::onEvent)
    reminderTask?.let { ReminderHost(it, onClose = vm::dismissReminder) }
}

@Composable
internal fun BrainDumpRoute(onNavigate: (NavAction) -> Unit, vm: BrainDumpViewModel = koinViewModel()) {
    CollectNavigation(vm.navigation, onNavigate)
    LifecycleStartEffect(vm) { onStopOrDispose { vm.flush() } }
    val state by vm.uiState.collectAsStateWithLifecycle()
    BrainDumpScreen(state, vm::onEvent)
}

@Composable
internal fun ReviewRoute(
    key: ReviewTasks,
    onNavigate: (NavAction) -> Unit,
    vm: ReviewViewModel = koinViewModel { parametersOf(key) },
) {
    CollectNavigation(vm.navigation, onNavigate)
    val state by vm.uiState.collectAsStateWithLifecycle()
    ReviewTasksScreen(state, vm::onEvent)
}

@Composable
internal fun TaskDetailRoute(
    key: TaskDetail,
    onNavigate: (NavAction) -> Unit,
    vm: TaskDetailViewModel = koinViewModel { parametersOf(key) },
) {
    CollectNavigation(vm.navigation, onNavigate)
    LifecycleStartEffect(vm) {
        vm.onStart()
        onStopOrDispose { vm.onStop() }
    }
    val state by vm.uiState.collectAsStateWithLifecycle()
    val reminderOpen by vm.reminderOpen.collectAsStateWithLifecycle()
    TaskDetailScreen(state, vm::onEvent)
    if (reminderOpen) ReminderHost(TaskId(key.taskId), onClose = vm::dismissReminder)
}

@Composable
internal fun FocusRoute(
    key: Focus,
    onNavigate: (NavAction) -> Unit,
    vm: FocusViewModel = koinViewModel { parametersOf(key) },
) {
    CollectNavigation(vm.navigation, onNavigate)
    LifecycleStartEffect(vm) {
        vm.onStart()
        onStopOrDispose { vm.onStop() }
    }
    val state by vm.uiState.collectAsStateWithLifecycle()
    FocusScreen(state, vm::onEvent)
}

@Composable
internal fun DoneMomentRoute(
    key: DoneMoment,
    onNavigate: (NavAction) -> Unit,
    vm: DoneMomentViewModel = koinViewModel { parametersOf(key) },
) {
    CollectNavigation(vm.navigation, onNavigate)
    val state by vm.uiState.collectAsStateWithLifecycle()
    DoneMomentScreen(state, vm::onEvent)
}

@Composable
internal fun SettingsHomeRoute(onNavigate: (NavAction) -> Unit, vm: SettingsHomeViewModel = koinViewModel()) {
    CollectNavigation(vm.navigation, onNavigate)
    val state by vm.uiState.collectAsStateWithLifecycle()
    SettingsHomeScreen(state, vm::onEvent)
}

@Composable
internal fun SettingsAiRoute(onNavigate: (NavAction) -> Unit, vm: SettingsAiViewModel = koinViewModel()) {
    CollectNavigation(vm.navigation, onNavigate)
    val state by vm.uiState.collectAsStateWithLifecycle()
    SettingsAiScreen(state, vm::onEvent)
}

@Composable
internal fun SettingsNotificationsRoute(onNavigate: (NavAction) -> Unit, vm: SettingsNotificationsViewModel = koinViewModel()) {
    CollectNavigation(vm.navigation, onNavigate)
    val state by vm.uiState.collectAsStateWithLifecycle()
    SettingsNotificationsScreen(state, vm::onEvent)
}

@Composable
internal fun SettingsAppearanceRoute(onNavigate: (NavAction) -> Unit, vm: SettingsAppearanceViewModel = koinViewModel()) {
    CollectNavigation(vm.navigation, onNavigate)
    val state by vm.uiState.collectAsStateWithLifecycle()
    SettingsAppearanceScreen(state, vm::onEvent)
}

@Composable
internal fun SettingsDataRoute(onNavigate: (NavAction) -> Unit, vm: SettingsDataViewModel = koinViewModel()) {
    CollectNavigation(vm.navigation, onNavigate)
    val state by vm.uiState.collectAsStateWithLifecycle()
    SettingsDataScreen(state, vm::onEvent)
}

@Composable
internal fun AboutRoute(onNavigate: (NavAction) -> Unit, vm: AboutViewModel = koinViewModel()) {
    CollectNavigation(vm.navigation, onNavigate)
    val state by vm.uiState.collectAsStateWithLifecycle()
    AboutScreen(state, vm::onEvent)
}

@Composable
internal fun LicencesRoute(onNavigate: (NavAction) -> Unit, vm: LicencesViewModel = koinViewModel()) {
    CollectNavigation(vm.navigation, onNavigate)
    val state by vm.uiState.collectAsStateWithLifecycle()
    LicencesScreen(state, vm::onEvent)
}

@Composable
internal fun DumpPreviewRoute(onNavigate: (NavAction) -> Unit, vm: app.hopcrumb.feature.onboarding.DumpPreviewViewModel = koinViewModel()) {
    CollectNavigation(vm.navigation, onNavigate)
    app.hopcrumb.feature.onboarding.DumpPreviewScreen(vm::onEvent)
}

@Composable
internal fun RoutinesRoute(onNavigate: (NavAction) -> Unit, vm: app.hopcrumb.feature.routines.RoutinesViewModel = koinViewModel()) {
    CollectNavigation(vm.navigation, onNavigate)
    val state by vm.uiState.collectAsStateWithLifecycle()
    app.hopcrumb.feature.routines.RoutinesScreen(state, vm::onEvent)
}

/** R1, hosted by H1 and T1 (plan §7.3). One ViewModel per task inside the host entry's store. */
@Composable
private fun ReminderHost(
    taskId: TaskId,
    onClose: () -> Unit,
    vm: ReminderViewModel = koinViewModel(key = "reminder-${taskId.value}") { parametersOf(taskId.value) },
) {
    val close by rememberUpdatedState(onClose)
    LaunchedEffect(vm) { vm.closeRequests.collect { close() } }
    val state by vm.uiState.collectAsStateWithLifecycle()
    ReminderSheet(state, vm::onEvent)
}

/** X1, hosted once at the root of `App()` above the back stack (plan §7.3). */
@Composable
fun SupportSheetHost(vm: SupportViewModel = koinViewModel()) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    state?.let { SupportSheet(it, vm::onEvent) }
}
