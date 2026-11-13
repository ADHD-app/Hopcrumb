package app.hopcrumb.platform

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Where a tap on a notification (or its **Start** action) should take the user. */
sealed interface LaunchTarget {
    /** F1 on the task's current step (nudge Start, ongoing timer, "Time's up"). */
    data class Focus(val taskId: String) : LaunchTarget

    /** D1 (daily check-in). */
    data object BrainDump : LaunchTarget
}

/**
 * Hand-off from the platform entry points (Android `MainActivity` intent, iOS notification delegate) to navigation.
 * The navigation owner collects [target], navigates, then calls [consume] with the value it handled. Holds only the
 * latest target, so a cold start delivers it once the UI is up.
 */
class PendingNavigation {
    private val state = MutableStateFlow<LaunchTarget?>(null)
    val target: StateFlow<LaunchTarget?> = state.asStateFlow()

    fun post(target: LaunchTarget) {
        state.value = target
    }

    /** Clears [handled] if it is still the pending target (a newer one is kept). */
    fun consume(handled: LaunchTarget) {
        state.update { if (it == handled) null else it }
    }
}
