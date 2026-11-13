package app.hopcrumb.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.SavedStateConfiguration
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.feature.navigation.AppViewModel
import app.hopcrumb.feature.navigation.BrainDump
import app.hopcrumb.feature.navigation.Focus
import app.hopcrumb.feature.navigation.Home
import app.hopcrumb.feature.navigation.TaskDetail
import app.hopcrumb.feature.navigation.NavAction
import app.hopcrumb.feature.navigation.Screen
import app.hopcrumb.feature.navigation.SupportSheetHost
import app.hopcrumb.feature.navigation.featureEntries
import app.hopcrumb.feature.navigation.screenSerializersModule
import app.hopcrumb.platform.LaunchTarget
import app.hopcrumb.platform.PendingNavigation
import kotlinx.coroutines.flow.filterNotNull
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

private val navConfig = SavedStateConfiguration { serializersModule = screenSerializersModule }

/**
 * Root composable for both platforms (plan §7.3): the theme from Settings, one back stack that starts at O1 until
 * onboarding is complete and at H1 afterwards, and the root-level X1 sheet.
 */
@Composable
fun App(modifier: Modifier = Modifier, appViewModel: AppViewModel = koinViewModel()) {
    val themeMode by appViewModel.themeMode.collectAsStateWithLifecycle()
    val startKey by appViewModel.startKey.collectAsStateWithLifecycle()
    HopcrumbTheme(themeMode = themeMode) {
        val start = startKey
        if (start == null) {
            // Settings are read in a few ms; nothing to show yet, never a spinner without text.
            Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface))
        } else {
            AppNavigation(start, modifier)
            SupportSheetHost()
        }
    }
}

@Composable
private fun AppNavigation(start: Screen, modifier: Modifier) {
    val backStack = rememberNavBackStack(navConfig, start)
    val navigate: (NavAction) -> Unit = { backStack.apply(it) }
    // Notification taps and actions (plan §7.3): F1 sits on T1 on H1; the daily check-in opens D1 on H1.
    val pending = koinInject<PendingNavigation>()
    LaunchedEffect(pending, backStack) {
        pending.target.filterNotNull().collect { target ->
            val keys = when (target) {
                is LaunchTarget.Focus -> listOf(Home, TaskDetail(target.taskId), Focus(target.taskId))
                LaunchTarget.BrainDump -> listOf(Home, BrainDump)
            }
            backStack.apply(NavAction.ResetTo(keys))
            pending.consume(target)
        }
    }
    NavDisplay(
        backStack = backStack,
        modifier = modifier,
        onBack = { backStack.apply(NavAction.Back) },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        entryProvider = entryProvider { featureEntries(navigate) },
    )
}

/** Applies one [NavAction] to the single back stack. The stack is never left empty (no dead ends). */
internal fun NavBackStack<NavKey>.apply(action: NavAction) = applyNavAction(this, action)

internal fun applyNavAction(stack: MutableList<NavKey>, action: NavAction) {
    when (action) {
        is NavAction.Push -> if (stack.lastOrNull() != action.key) stack.add(action.key)
        is NavAction.ReplaceTop -> {
            if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
            stack.add(action.key)
        }
        NavAction.Back -> if (stack.size > 1) stack.removeAt(stack.lastIndex)
        NavAction.PopToHome -> {
            val home = stack.indexOfLast { it == Home }
            if (home >= 0) {
                while (stack.size > home + 1) stack.removeAt(stack.lastIndex)
            } else {
                stack.clear()
                stack.add(Home)
            }
        }
        is NavAction.ResetTo -> {
            if (action.keys.isEmpty()) return
            // Add the new keys first so the stack is never empty in between.
            val old = stack.size
            stack.addAll(action.keys)
            repeat(old) { stack.removeAt(0) }
        }
    }
}
