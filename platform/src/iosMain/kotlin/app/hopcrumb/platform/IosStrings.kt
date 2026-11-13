package app.hopcrumb.platform

import platform.Foundation.NSBundle

/**
 * Notification copy (plan §7.5), duplicated from the Compose resources like Android's `res/values` (system
 * notification content cannot use Compose resources). Looked up in the app bundle's `Localizable.strings` so it can
 * be translated later; English is the fallback value.
 */
internal object IosStrings {
    private fun s(key: String, english: String): String =
        NSBundle.mainBundle.localizedStringForKey(key, value = english, table = null)

    fun nudgeBody(taskTitle: String) = s("notif_nudge_body", "For: %@").replace("%@", taskTitle)
    val checkInTitle get() = s("notif_checkin_title", "What's in your head today?")
    val checkInBody get() = s("notif_checkin_body", "Dump it here. Sorting comes later.")
    val timerEndTitle get() = s("notif_timer_end_title", "Time's up on this step.")
    val timerEndBody get() = s("notif_timer_end_body", "Keep going or wrap up. Either works.")
    val actionStart get() = s("notif_action_start", "Start")
    val actionLater get() = s("notif_action_later", "Later")
}
