package app.hopcrumb.platform

import app.hopcrumb.core.common.Log
import app.hopcrumb.core.domain.model.ReminderId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationDefaultActionIdentifier
import platform.UserNotifications.UNNotificationDismissActionIdentifier
import platform.UserNotifications.UNNotificationPresentationOptionBanner
import platform.UserNotifications.UNNotificationPresentationOptionList
import platform.UserNotifications.UNNotificationPresentationOptionSound
import platform.UserNotifications.UNNotificationPresentationOptions
import platform.UserNotifications.UNNotificationResponse
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject

/**
 * Owns the [IosNotificationDelegate] and installs it. A plain Kotlin class because Koin cannot key a definition on a
 * Kotlin subclass of an Objective-C class (no KClass support); this holder keeps the delegate alive (the center holds
 * it weakly).
 */
class IosNotificationDelegateHolder(handler: Lazy<ReminderEventHandler>, pendingNavigation: PendingNavigation, scope: CoroutineScope) {
    private val delegate = IosNotificationDelegate(handler, pendingNavigation, scope)

    fun install() {
        UNUserNotificationCenter.currentNotificationCenter().delegate = delegate
    }
}

/**
 * `UNUserNotificationCenterDelegate` in Kotlin (plan §8.1): taps and **Start** become [LaunchTarget]s on
 * [PendingNavigation], **Later** snoozes, a dismissal ends the reminder. Installed when Koin starts (eager single),
 * which happens in `iOSApp.init()`, before the app finishes launching (see [IosNotificationDelegateHolder]).
 */
class IosNotificationDelegate(
    private val handler: Lazy<ReminderEventHandler>,
    private val pendingNavigation: PendingNavigation,
    private val scope: CoroutineScope,
) : NSObject(), UNUserNotificationCenterDelegateProtocol {
    private val log = Log.tag("NotificationDelegate")

    /** In the foreground: nudges show as usual (and count as fired); the timer end is left to the Focus screen's chime. */
    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        willPresentNotification: UNNotification,
        withCompletionHandler: (UNNotificationPresentationOptions) -> Unit,
    ) {
        val content = willPresentNotification.request.content
        if (content.categoryIdentifier == IosNotificationIds.CATEGORY_TIMER_END) {
            withCompletionHandler(0u)
            return
        }
        reminderId(content.userInfo)?.let { id -> scope.launch { safely { handler.value.onFired(id) } } }
        withCompletionHandler(UNNotificationPresentationOptionBanner or UNNotificationPresentationOptionList or UNNotificationPresentationOptionSound)
    }

    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        didReceiveNotificationResponse: UNNotificationResponse,
        withCompletionHandler: () -> Unit,
    ) {
        val content = didReceiveNotificationResponse.notification.request.content
        val action = didReceiveNotificationResponse.actionIdentifier
        val reminderId = reminderId(content.userInfo)
        val taskId = content.userInfo[IosNotificationIds.KEY_TASK_ID] as? String
        val opens = action == UNNotificationDefaultActionIdentifier || action == IosNotificationIds.ACTION_START
        // Navigate at once; the database update follows.
        if (opens) {
            when (content.categoryIdentifier) {
                IosNotificationIds.CATEGORY_CHECK_IN -> pendingNavigation.post(LaunchTarget.BrainDump)
                else -> taskId?.let { pendingNavigation.post(LaunchTarget.Focus(it)) }
            }
        }
        scope.launch {
            try {
                if (reminderId != null) {
                    safely {
                        when {
                            opens -> handler.value.onStarted(reminderId)
                            action == IosNotificationIds.ACTION_LATER -> handler.value.onLater(reminderId)
                            action == UNNotificationDismissActionIdentifier -> {
                                handler.value.onFired(reminderId)
                                handler.value.onDismissed(reminderId)
                            }
                        }
                    }
                }
            } finally {
                // UNUserNotificationCenter requires the completion handler on the main thread; calling it from the
                // background coroutine aborted the app ("Call must be made on main thread", iPhone 11, 2026-11-15).
                onMain { withCompletionHandler() }
            }
        }
    }

    private fun reminderId(userInfo: Map<Any?, *>): ReminderId? =
        (userInfo[IosNotificationIds.KEY_REMINDER_ID] as? String)?.takeIf { it.isNotBlank() }?.let(::ReminderId)

    private suspend fun safely(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.w(e) { "notification response failed" }
        }
    }
}
