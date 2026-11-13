package app.hopcrumb.feature.navigation

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * A change of the single back stack (plan §7.3). ViewModels emit these as one-shot effects; `App()` in `:shared`
 * applies them to the `NavBackStack`, so no ViewModel holds a reference to UI objects.
 */
sealed interface NavAction {
    /** Opens [key] on top. */
    data class Push(val key: Screen) : NavAction

    /** Replaces the top entry with [key] (D1 fast path → T1, so Back from T1 goes to H1). */
    data class ReplaceTop(val key: Screen) : NavAction

    /** Removes the top entry (never the last one). */
    data object Back : NavAction

    /** Drops everything above Home ("Save n tasks → H1", "C1 → H1"); adds Home when it is not in the stack. */
    data object PopToHome : NavAction

    /** Replaces the whole stack (onboarding end → [Home, BrainDump]; delete all → [Welcome]). */
    data class ResetTo(val keys: List<Screen>) : NavAction
}

/** One-shot navigation effects of a ViewModel; buffered so an action sent before collection is not lost. */
class NavEffects {
    private val channel = Channel<NavAction>(Channel.BUFFERED)
    val actions: Flow<NavAction> = channel.receiveAsFlow()

    fun send(action: NavAction) {
        channel.trySend(action)
    }
}
