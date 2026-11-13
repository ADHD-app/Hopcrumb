package app.hopcrumb.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.savedstate.serialization.SavedStateConfiguration
import app.hopcrumb.core.common.AppConfig
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.TaskRepository
import app.hopcrumb.feature.braindump.BrainDumpScreen
import app.hopcrumb.feature.debug.EvalRunnerScreen
import app.hopcrumb.feature.done.DoneMomentScreen
import app.hopcrumb.feature.focus.FocusScreen
import app.hopcrumb.feature.home.HomeScreen
import app.hopcrumb.feature.navigation.About
import app.hopcrumb.feature.navigation.BrainDump
import app.hopcrumb.feature.navigation.DoneMoment
import app.hopcrumb.feature.navigation.EvalRunner
import app.hopcrumb.feature.navigation.Focus
import app.hopcrumb.feature.navigation.Home
import app.hopcrumb.feature.navigation.HowItWorks
import app.hopcrumb.feature.navigation.Licences
import app.hopcrumb.feature.navigation.ReviewTasks
import app.hopcrumb.feature.navigation.SettingsAi
import app.hopcrumb.feature.navigation.SettingsAppearance
import app.hopcrumb.feature.navigation.SettingsData
import app.hopcrumb.feature.navigation.SettingsHome
import app.hopcrumb.feature.navigation.SettingsNotifications
import app.hopcrumb.feature.navigation.TaskDetail
import app.hopcrumb.feature.navigation.Welcome
import app.hopcrumb.feature.navigation.screenSerializersModule
import app.hopcrumb.feature.onboarding.HowItWorksScreen
import app.hopcrumb.feature.onboarding.WelcomeScreen
import app.hopcrumb.feature.review.ReviewTasksScreen
import app.hopcrumb.feature.settings.AboutScreen
import app.hopcrumb.feature.settings.LicencesScreen
import app.hopcrumb.feature.settings.SettingsAiScreen
import app.hopcrumb.feature.settings.SettingsAppearanceScreen
import app.hopcrumb.feature.settings.SettingsDataScreen
import app.hopcrumb.feature.settings.SettingsHomeScreen
import app.hopcrumb.feature.settings.SettingsNotificationsScreen
import app.hopcrumb.feature.task.TaskDetailScreen
import org.koin.compose.koinInject

private val navConfig = SavedStateConfiguration { serializersModule = screenSerializersModule }

/** Root composable for both platforms: theme + one back stack (plan §7.3). */
@Composable
fun App(modifier: Modifier = Modifier) {
    val config = koinInject<AppConfig>()
    if (config.isDebug) {
        val tasks = koinInject<TaskRepository>()
        val clock = koinInject<Clock>()
        LaunchedEffect(Unit) { seedSkeletonRow(tasks, clock) }
    }
    HopcrumbTheme {
        val backStack = rememberNavBackStack(navConfig, Home)
        NavDisplay(
            backStack = backStack,
            modifier = modifier,
            onBack = { backStack.removeLastOrNull() },
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
            entryProvider = entryProvider {
                entry<Welcome> { WelcomeScreen(onStart = { backStack.add(HowItWorks()) }) }
                entry<HowItWorks> {
                    HowItWorksScreen(onBack = backStack::pop, onContinue = { backStack.add(BrainDump) })
                }
                entry<Home> {
                    HomeScreen(
                        onOpenTask = { backStack.add(TaskDetail(it)) },
                        onBrainDump = { backStack.add(BrainDump) },
                        onSettings = { backStack.add(SettingsHome) },
                    )
                }
                entry<BrainDump> { BrainDumpScreen(onBack = backStack::pop, onSortItOut = { backStack.add(ReviewTasks()) }) }
                entry<ReviewTasks> { ReviewTasksScreen(onBack = backStack::pop, onSaved = { backStack.popToHome() }) }
                entry<TaskDetail> { key ->
                    TaskDetailScreen(key.taskId, onBack = backStack::pop, onStart = { backStack.add(Focus(key.taskId)) })
                }
                entry<Focus> { key ->
                    FocusScreen(key.taskId, onBack = backStack::pop, onTaskDone = { backStack.add(DoneMoment(key.taskId)) })
                }
                entry<DoneMoment> { key ->
                    DoneMomentScreen(key.taskId, onBack = backStack::popToHome, onFinish = backStack::popToHome)
                }
                entry<SettingsHome> { SettingsHomeScreen(onBack = backStack::pop, onNext = { backStack.add(SettingsAi) }) }
                entry<SettingsAi> { SettingsAiScreen(backStack::pop) { backStack.add(SettingsNotifications) } }
                entry<SettingsNotifications> { SettingsNotificationsScreen(backStack::pop) { backStack.add(SettingsAppearance) } }
                entry<SettingsAppearance> { SettingsAppearanceScreen(backStack::pop) { backStack.add(SettingsData) } }
                entry<SettingsData> { SettingsDataScreen(backStack::pop) { backStack.add(About) } }
                entry<About> { AboutScreen(backStack::pop) { backStack.add(Licences) } }
                entry<Licences> { LicencesScreen(backStack::pop) }
                entry<EvalRunner> { EvalRunnerScreen(backStack::pop) }
            },
        )
    }
}

private fun NavBackStack<NavKey>.pop() {
    if (size > 1) removeAt(lastIndex)
}

/** "Save n tasks → H1", "C1 → H1": drop everything above Home. */
private fun NavBackStack<NavKey>.popToHome() {
    while (size > 1 && last() != Home) removeAt(lastIndex)
    if (last() != Home) add(Home)
}
