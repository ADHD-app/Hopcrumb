package app.hopcrumb.platform

import android.os.Handler
import android.os.Looper
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import app.hopcrumb.core.domain.port.AppForegroundState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** `ProcessLifecycleOwner` (plan §8.9): foreground = the process lifecycle is at least STARTED. */
class AndroidAppForegroundState : AppForegroundState {
    private val state = MutableStateFlow(false)
    override val isForeground: StateFlow<Boolean> = state.asStateFlow()

    init {
        val attach = Runnable {
            val lifecycle = ProcessLifecycleOwner.get().lifecycle
            state.value = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            lifecycle.addObserver(
                LifecycleEventObserver { _, _ -> state.value = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) },
            )
        }
        val main = Looper.getMainLooper()
        if (Looper.myLooper() == main) attach.run() else Handler(main).post(attach)
    }
}
