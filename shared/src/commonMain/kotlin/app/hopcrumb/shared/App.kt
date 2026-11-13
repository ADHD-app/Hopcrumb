package app.hopcrumb.shared

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.Scene
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.SavedStateConfiguration
import app.hopcrumb.core.designsystem.brand.HopcrumbMark
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Motion
import app.hopcrumb.core.designsystem.theme.Palette
import app.hopcrumb.feature.navigation.AppViewModel
import app.hopcrumb.feature.navigation.BrainDump
import app.hopcrumb.feature.navigation.DoneMoment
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
            // Settings are read in a few ms: the static brand mark on the system splash colours (Cream / Ink), so
            // the first frame is branded and the hand-off from the splash is seamless. Never a spinner without text.
            val splash = if (HopcrumbTheme.extendedColors.isDark) Palette.InkDeep else Palette.Cream
            Box(modifier.fillMaxSize().background(splash), contentAlignment = Alignment.Center) {
                HopcrumbMark(Modifier.width(148.dp))
            }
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
    val reduced = HopcrumbTheme.reducedMotion
    val provider = entryProvider { featureEntries(navigate) }
    NavDisplay(
        backStack = backStack,
        // Opaque behind the transition, so the cross-fade never shows the window through.
        modifier = modifier.background(MaterialTheme.colorScheme.background),
        onBack = { backStack.apply(NavAction.Back) },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        transitionSpec = { if (reduced) NoTransition else if (targetState.zooms) zoomIn() else sharedAxis(forward = true) },
        popTransitionSpec = { if (reduced) NoTransition else if (initialState.zooms) zoomOut() else sharedAxis(forward = false) },
        predictivePopTransitionSpec = {
            if (reduced) NoTransition else if (initialState.zooms) zoomOut() else sharedAxis(forward = false)
        },
        entryProvider = { key -> provider(key).withTransitionMetadata(key) },
    )
}

/* Screen transitions (brand brief: shared-axis, emphasized easing, ~350 ms; instant under reduced motion). */

private const val NAV_MS = 350
private const val ZOOM_KEY = "hopcrumb.transition.zoom"
private val NoTransition = ContentTransform(EnterTransition.None, ExitTransition.None)

/** Focus and the Done moment "zoom" in and out instead of sliding: they are a step into the task, not sideways. */
private fun NavEntry<NavKey>.withTransitionMetadata(key: NavKey): NavEntry<NavKey> =
    if (key is Focus || key is DoneMoment) {
        val entry = this
        NavEntry(key = key, contentKey = entry.contentKey, metadata = entry.metadata + (ZOOM_KEY to true)) { entry.Content() }
    } else {
        this
    }

private val Scene<*>.zooms: Boolean get() = entries.lastOrNull()?.metadata?.get(ZOOM_KEY) == true

/**
 * Material shared axis X: the new screen slides in from a quarter width and fades in as the old one slides the
 * other way and fades out quickly. Pops are the mirror. Slide directions follow the layout direction.
 */
private fun <S> AnimatedContentTransitionScope<S>.sharedAxis(forward: Boolean): ContentTransform {
    val slide = tween<IntOffset>(NAV_MS, easing = Motion.EmphasizedDecelerate)
    val towards = if (forward) SlideDirection.Start else SlideDirection.End
    val enter = slideIntoContainer(towards, slide, initialOffset = { it / 4 }) +
        fadeIn(tween(NAV_MS - 100, delayMillis = 70, easing = Motion.Standard))
    val exit = slideOutOfContainer(towards, slide, targetOffset = { it / 4 }) +
        fadeOut(tween(140, easing = Motion.Standard))
    return enter togetherWith exit
}

/** Into Focus / Done: the new screen grows in from 92 %, the old one swells a little and fades. */
private fun zoomIn(): ContentTransform {
    val scale = tween<Float>(NAV_MS, easing = Motion.EmphasizedDecelerate)
    return (scaleIn(scale, initialScale = 0.92f) + fadeIn(tween(NAV_MS - 120, delayMillis = 60))) togetherWith
        (scaleOut(scale, targetScale = 1.05f) + fadeOut(tween(160)))
}

/** Back out of Focus / Done: the mirror of [zoomIn]. */
private fun zoomOut(): ContentTransform {
    val scale = tween<Float>(NAV_MS, easing = Motion.EmphasizedDecelerate)
    return (scaleIn(scale, initialScale = 1.05f) + fadeIn(tween(NAV_MS - 120, delayMillis = 60))) togetherWith
        (scaleOut(scale, targetScale = 0.92f) + fadeOut(tween(160)))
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
