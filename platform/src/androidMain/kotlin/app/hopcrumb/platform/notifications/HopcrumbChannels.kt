package app.hopcrumb.platform.notifications

import android.content.ContentResolver
import android.content.Context
import android.media.AudioAttributes
import android.net.Uri
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationManagerCompat
import app.hopcrumb.platform.R

/**
 * The four notification channels of plan §8.1 / D-28. Created at app start ([ensure] is idempotent and also runs
 * before every post). The user can turn any of them off without breaking the app (AC-F9-9).
 */
object HopcrumbChannels {
    const val NUDGES = "nudges"
    /**
     * Default importance, still without sound or vibration: a low-importance (silent) channel is filtered off the lock
     * screen by Pixel's default "hide silent notifications", which would hide the Live Update exactly where it is
     * meant to show (docs/plans/FOCUS_LOCK_SCREEN.md §9, Pixel 6a 2026-11-15). Replaces [LEGACY_FOCUS_TIMER].
     */
    const val FOCUS_TIMER = "focus_live"

    /** The v1.0 low-importance focus channel; deleted at start (a channel's importance cannot be raised in place). */
    const val LEGACY_FOCUS_TIMER = "focus_timer"
    const val TIMER_FINISHED = "timer_finished"
    const val DOWNLOADS = "downloads"

    val ALL: List<String> = listOf(NUDGES, FOCUS_TIMER, TIMER_FINISHED, DOWNLOADS)

    fun chimeUri(context: Context): Uri = Uri.Builder()
        .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
        .authority(context.packageName)
        .appendPath("raw")
        .appendPath(context.resources.getResourceEntryName(R.raw.hopcrumb_chime))
        .build()

    fun ensure(context: Context) {
        val manager = NotificationManagerCompat.from(context)
        val res = context.resources
        val channels = listOf(
            NotificationChannelCompat.Builder(NUDGES, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(res.getString(R.string.hc_channel_nudges))
                .setDescription(res.getString(R.string.hc_channel_nudges_desc))
                .build(),
            // Default importance but silent (no sound, no vibration, never heads-up); never IMPORTANCE_MIN (Live Updates forbid it).
            NotificationChannelCompat.Builder(FOCUS_TIMER, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(res.getString(R.string.hc_channel_focus_timer))
                .setDescription(res.getString(R.string.hc_channel_focus_timer_desc))
                .setSound(null, null)
                .setVibrationEnabled(false)
                .setShowBadge(false)
                .build(),
            // The chime is the channel sound, so it plays even where background audio is restricted (Android 17).
            NotificationChannelCompat.Builder(TIMER_FINISHED, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(res.getString(R.string.hc_channel_timer_finished))
                .setDescription(res.getString(R.string.hc_channel_timer_finished_desc))
                .setSound(
                    chimeUri(context),
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .build(),
            // Low and silent: progress updates never buzz or peek; the finished line sits quietly in the shade.
            NotificationChannelCompat.Builder(DOWNLOADS, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(res.getString(R.string.hc_channel_downloads))
                .setDescription(res.getString(R.string.hc_channel_downloads_desc))
                .setSound(null, null)
                .setVibrationEnabled(false)
                .setShowBadge(false)
                .build(),
        )
        manager.createNotificationChannelsCompat(channels)
        manager.deleteNotificationChannel(LEGACY_FOCUS_TIMER)
    }
}
