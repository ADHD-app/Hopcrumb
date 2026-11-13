package app.hopcrumb.platform.notifications

import android.content.Intent
import app.hopcrumb.platform.PendingNavigation
import app.hopcrumb.platform.PlatformScope
import app.hopcrumb.platform.ReminderEventHandler
import kotlinx.coroutines.launch

/**
 * Called by `MainActivity` with its launch Intent (onCreate) and every new Intent (onNewIntent). For an Intent built
 * by [NotificationIntents.openAppIntent] it posts the target to [PendingNavigation] at once, removes the notification
 * and marks the reminder ACTED in the background. Returns false for any other Intent.
 */
class NotificationLaunchHandler(
    private val pendingNavigation: PendingNavigation,
    private val notifier: HopcrumbNotifier,
    private val handler: Lazy<ReminderEventHandler>,
    private val scope: PlatformScope,
) {
    fun handle(intent: Intent?): Boolean {
        val (target, reminderId) = NotificationIntents.launchTargetOf(intent) ?: return false
        pendingNavigation.post(target)
        if (reminderId != null) {
            notifier.cancelReminder(reminderId)
            scope.scope.launch { handler.value.onStarted(reminderId) }
        }
        return true
    }
}
