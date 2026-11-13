package app.hopcrumb.platform

import app.hopcrumb.core.domain.port.NotificationPermission

/**
 * Android: maps the system state to [NotificationPermission]. Notifications enabled → GRANTED. Otherwise NOT_ASKED
 * only on Android 13+ while the app has never shown the prompt (`DeviceState.notificationsAsked`); every other case
 * means the user turned them off → DENIED (AC-F9-5 then shows [Turn on]).
 */
fun androidNotificationPermission(enabled: Boolean, sdkInt: Int, asked: Boolean): NotificationPermission = when {
    enabled -> NotificationPermission.GRANTED
    sdkInt >= 33 && !asked -> NotificationPermission.NOT_ASKED
    else -> NotificationPermission.DENIED
}
