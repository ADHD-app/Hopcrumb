package com.example.steps.shared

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
import com.example.steps.core.common.AppConfig
import com.example.steps.core.designsystem.theme.StepsTheme
import com.example.steps.core.domain.port.Clock
import com.example.steps.core.domain.port.TaskRepository
import com.example.steps.feature.braindump.BrainDumpScreen
import com.example.steps.feature.debug.EvalRunnerScreen
import com.example.steps.feature.done.DoneMomentScreen
import com.example.steps.feature.focus.FocusScreen
import com.example.steps.feature.home.HomeScreen
import com.example.steps.feature.navigation.About
import com.example.steps.feature.navigation.BrainDump
import com.example.steps.feature.navigation.DoneMoment
import com.example.steps.feature.navigation.EvalRunner
import com.example.steps.feature.navigation.Focus
import com.example.steps.feature.navigation.Home
import com.example.steps.feature.navigation.HowItWorks
import com.example.steps.feature.navigation.Licences
import com.example.steps.feature.navigation.ReviewTasks
import com.example.steps.feature.navigation.SettingsAi
import com.example.steps.feature.navigation.SettingsAppearance
import com.example.steps.feature.navigation.SettingsData
import com.example.steps.feature.navigation.SettingsHome
import com.example.steps.feature.navigation.SettingsNotifications
import com.example.steps.feature.navigation.TaskDetail
import com.example.steps.feature.navigation.Welcome
import com.example.steps.feature.navigation.screenSerializersModule
import com.example.steps.feature.onboarding.HowItWorksScreen
import com.example.steps.feature.onboarding.WelcomeScreen
import com.example.steps.feature.review.ReviewTasksScreen
import com.example.steps.feature.settings.AboutScreen
import com.example.steps.feature.settings.LicencesScreen
import com.example.steps.feature.settings.SettingsAiScreen
import com.example.steps.feature.settings.SettingsAppearanceScreen
import com.example.steps.feature.settings.SettingsDataScreen
import com.example.steps.feature.settings.SettingsHomeScreen
import com.example.steps.feature.settings.SettingsNotificationsScreen
import com.example.steps.feature.task.TaskDetailScreen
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
    StepsTheme {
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
