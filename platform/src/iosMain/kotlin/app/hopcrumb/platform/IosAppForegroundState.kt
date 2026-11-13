package app.hopcrumb.platform

import app.hopcrumb.core.domain.port.AppForegroundState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSThread
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationState
import platform.UIKit.UIApplicationWillEnterForegroundNotification

/** `UIApplication` lifecycle notifications (plan §8.9). Foreground from WillEnterForeground/DidBecomeActive until DidEnterBackground. */
class IosAppForegroundState : AppForegroundState {
    private val state = MutableStateFlow(initial())
    override val isForeground: StateFlow<Boolean> = state.asStateFlow()

    // Observer tokens are retained for the process lifetime (Koin single).
    private val observers = listOf(
        observe(UIApplicationWillEnterForegroundNotification, true),
        observe(UIApplicationDidBecomeActiveNotification, true),
        observe(UIApplicationDidEnterBackgroundNotification, false),
    )

    private fun observe(name: String?, foreground: Boolean): Any =
        NSNotificationCenter.defaultCenter.addObserverForName(name, null, NSOperationQueue.mainQueue) { state.value = foreground }

    private companion object {
        /** UIApplication may only be read on the main thread; elsewhere assume foreground until the next notification. */
        fun initial(): Boolean = if (NSThread.isMainThread) {
            UIApplication.sharedApplication.applicationState != UIApplicationState.UIApplicationStateBackground
        } else {
            true
        }
    }
}
