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
    val routineBody get() = s("notif_routine_body", "Ready when you are.")
    fun routineFirst(step: String) = s("notif_routine_first", "First: %@").replace("%@", step)

    // Helper download progress, shown by the system while the continued processing task runs (Android: hc_notif_download_*).
    val downloadQueued get() = s("notif_download_queued", "Getting ready to download the helper…")
    val downloadQueuedBody get() = s("notif_download_queued_body", "It starts in a moment.")
    val downloadDownloading get() = s("notif_download_downloading", "Downloading the helper")
    val downloadVerifying get() = s("notif_download_verifying", "Checking the helper…")
    val downloadVerifyingBody get() = s("notif_download_verifying_body", "Almost there.")
    fun downloadProgress(doneMb: String, totalMb: String) =
        s("notif_download_progress", "%1\$@ of %2\$@ MB").replace("%1\$@", doneMb).replace("%2\$@", totalMb)
}
