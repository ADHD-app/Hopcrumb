package app.hopcrumb.platform.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import app.hopcrumb.core.domain.model.ModelFailure
import app.hopcrumb.core.domain.port.FocusSurfaceState
import app.hopcrumb.core.domain.port.ModelDownloadNotice
import app.hopcrumb.core.domain.port.ModelDownloadNotice.Phase
import app.hopcrumb.platform.LaunchTarget
import app.hopcrumb.platform.R
import app.hopcrumb.platform.ReminderContent

/** Builds and posts every notification (plan §8.1, §8.2, copy from §7.5). Never throws when posting is not allowed. */
class HopcrumbNotifier(context: Context) {
    private val context = context.applicationContext
    private val manager = NotificationManagerCompat.from(this.context)

    fun canPost(): Boolean = manager.areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    fun postReminder(content: ReminderContent) {
        val id = content.reminder.id
        val builder = NotificationCompat.Builder(context, HopcrumbChannels.NUDGES)
            .setSmallIcon(R.drawable.hc_ic_notification)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setDeleteIntent(NotificationIntents.dismissed(context, id))
        when (content) {
            is ReminderContent.Nudge -> {
                val start = NotificationIntents.openApp(context, LaunchTarget.Focus(content.taskId), id)
                builder.setContentTitle(content.stepText)
                    .setContentText(context.getString(R.string.hc_notif_nudge_body, content.taskTitle))
                    .setContentIntent(start)
                    .addAction(0, context.getString(R.string.hc_notif_action_start), start)
                    .addAction(0, context.getString(R.string.hc_notif_action_later), NotificationIntents.later(context, id))
            }
            is ReminderContent.Routine -> {
                val start = NotificationIntents.openApp(context, LaunchTarget.Focus(content.taskId), id)
                builder.setContentTitle(content.title)
                    .setContentText(
                        content.firstStep?.let { context.getString(R.string.hc_notif_routine_first, it) }
                            ?: context.getString(R.string.hc_notif_routine_body),
                    )
                    .setContentIntent(start)
                    .addAction(0, context.getString(R.string.hc_notif_action_start), start)
            }
            is ReminderContent.CheckIn -> {
                builder.setContentTitle(context.getString(R.string.hc_notif_checkin_title))
                    .setContentText(context.getString(R.string.hc_notif_checkin_body))
                    .setContentIntent(NotificationIntents.openApp(context, LaunchTarget.BrainDump, id))
            }
        }
        post(NotificationIntents.TAG_REMINDER, NotificationIntents.notificationId(id), builder.build())
    }

    fun cancelReminder(id: app.hopcrumb.core.domain.model.ReminderId) {
        manager.cancel(NotificationIntents.TAG_REMINDER, NotificationIntents.notificationId(id))
    }

    /** Cancels every posted reminder notification (Delete all my data). */
    fun cancelAllReminders() {
        manager.activeNotifications
            .filter { it.tag == NotificationIntents.TAG_REMINDER }
            .forEach { manager.cancel(it.tag, it.id) }
    }

    /**
     * The ongoing focus notification (plan §8.2 steps 2, 3 and 5): the system draws the countdown from `when` =
     * end time; after the end it counts up. Paused shows no clock. Promoted to a Live Update on Android 16+ when the
     * user allows it; nothing else changes when promotion is refused.
     */
    fun buildFocusOngoing(state: FocusSurfaceState, nowMs: Long): Notification {
        val endAt = state.endAtMs
        val running = !state.paused && endAt != null
        val overtime = running && endAt!! <= nowMs
        val title = if (state.showStepText) state.stepText.ifBlank { state.taskTitle } else context.getString(R.string.hc_focus_generic_title)
        val text = when {
            !running -> if (state.showStepText) {
                context.getString(R.string.hc_notif_focus_paused, state.taskTitle)
            } else {
                context.getString(R.string.hc_focus_paused_generic)
            }
            overtime -> context.getString(R.string.hc_focus_overtime)
            // "Clean my room · Done around 4:35 PM" (docs/plans/TIME_BLINDNESS.md §4.4); the phone's 12/24 h format.
            state.showStepText && state.finishAtMs != null -> context.getString(
                R.string.hc_focus_task_and_finish,
                state.taskTitle,
                android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(state.finishAtMs!!)),
            )
            state.showStepText -> state.taskTitle
            else -> null
        }
        val builder = focusBase(state, endAt, running, overtime)
            .setContentTitle(title)
            .setContentText(text)
            // Setting on: the system's "hide sensitive content" still swaps in the generic public version. Setting
            // off: the notification itself carries no step or task text, so it may show as is.
            .setVisibility(if (state.showStepText) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC)
            .setPublicVersion(
                focusBase(state, endAt, running, overtime)
                    .setContentTitle(context.getString(R.string.hc_focus_generic_title))
                    .build(),
            )
            .setDeleteIntent(NotificationIntents.focusAction(context, NotificationIntents.ACTION_FOCUS_DISMISSED, state))
        if (state.stepCount > 0) {
            builder.setProgress(state.stepCount, state.stepsDone, false)
                .setStyle(
                    NotificationCompat.ProgressStyle()
                        .setStyledByProgress(false)
                        .setProgressSegments(
                            List(state.stepCount) { i ->
                                NotificationCompat.ProgressStyle.Segment(1).setColor(if (i < state.stepsDone) BRAND_CORAL else BRAND_PEACH)
                            },
                        )
                        .setProgressTrackerIcon(IconCompat.createWithResource(context, R.drawable.hc_ic_notification))
                        .setProgress(state.stepsDone),
                )
        }
        // At most three actions (plan §4.1): running Done · +5 min · Pause; paused Resume · Done; overtime Done · +5 min.
        fun action(label: Int, action: String) =
            builder.addAction(0, context.getString(label), NotificationIntents.focusAction(context, action, state))
        when {
            !running -> {
                action(R.string.hc_notif_action_resume, NotificationIntents.ACTION_FOCUS_RESUME)
                action(R.string.hc_focus_action_done, NotificationIntents.ACTION_FOCUS_DONE)
            }
            overtime -> {
                action(R.string.hc_focus_action_done, NotificationIntents.ACTION_FOCUS_DONE)
                action(R.string.hc_focus_action_plus5, NotificationIntents.ACTION_FOCUS_PLUS_FIVE)
            }
            else -> {
                action(R.string.hc_focus_action_done, NotificationIntents.ACTION_FOCUS_DONE)
                action(R.string.hc_focus_action_plus5, NotificationIntents.ACTION_FOCUS_PLUS_FIVE)
                action(R.string.hc_notif_action_pause, NotificationIntents.ACTION_FOCUS_PAUSE)
            }
        }
        return builder.build()
    }

    /** What both the full and the public (lock-screen) versions share: channel, clock, step count and the tap target. */
    private fun focusBase(state: FocusSurfaceState, endAt: Long?, running: Boolean, overtime: Boolean): NotificationCompat.Builder {
        val builder = NotificationCompat.Builder(context, HopcrumbChannels.FOCUS_TIMER)
            .setSmallIcon(R.drawable.hc_ic_notification)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(NotificationIntents.openApp(context, LaunchTarget.Focus(state.taskId), null))
        if (state.stepCount > 0) {
            builder.setSubText(context.getString(R.string.hc_notif_focus_step, state.stepIndex + 1, state.stepCount))
        }
        if (running) {
            // Counts down to the end; after it, the same clock counts up (AC-F6-6), in the same colours.
            builder.setWhen(endAt!!).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(!overtime)
        } else {
            builder.setShowWhen(false)
        }
        if (manager.canPostPromotedNotifications()) builder.setRequestPromotedOngoing(true)
        return builder
    }

    fun postFocusOngoing(state: FocusSurfaceState, nowMs: Long) {
        post(NotificationIntents.TAG_FOCUS, NotificationIntents.ID_FOCUS_ONGOING, buildFocusOngoing(state, nowMs))
    }

    /** "Time's up on this step." on the chime channel; silent when `Settings.timerSound` is off (plan §8.2 step 5). */
    fun postTimerFinished(taskId: String, silent: Boolean) {
        val notification = NotificationCompat.Builder(context, HopcrumbChannels.TIMER_FINISHED)
            .setSmallIcon(R.drawable.hc_ic_notification)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentTitle(context.getString(R.string.hc_notif_timer_end_title))
            .setContentText(context.getString(R.string.hc_notif_timer_end_body))
            .setAutoCancel(true)
            .setSilent(silent)
            .setContentIntent(NotificationIntents.openApp(context, LaunchTarget.Focus(taskId), null))
            .build()
        post(NotificationIntents.TAG_FOCUS, NotificationIntents.ID_TIMER_FINISHED, notification)
    }

    fun cancelFocus() {
        manager.cancel(NotificationIntents.TAG_FOCUS, NotificationIntents.ID_FOCUS_ONGOING)
        manager.cancel(NotificationIntents.TAG_FOCUS, NotificationIntents.ID_TIMER_FINISHED)
    }

    /**
     * The helper download on the Downloads channel (low, silent): an ongoing progress notification with Pause / Cancel
     * while it runs, Resume / Cancel while paused, then a tap-to-dismiss "ready" or "stopped" line. On Android 16+ the
     * bar is a [NotificationCompat.ProgressStyle] in brand Coral with the Hopcrumb bird riding its head; older
     * versions get the classic progress bar. Returns null for [ModelDownloadNotice.Hidden].
     */
    fun buildModelDownload(notice: ModelDownloadNotice): Notification? {
        val builder = NotificationCompat.Builder(context, HopcrumbChannels.DOWNLOADS)
            .setSmallIcon(R.drawable.hc_ic_notification)
            .setColor(BRAND_CORAL)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setLocalOnly(true)
        NotificationIntents.openAppAsIs(context)?.let(builder::setContentIntent)
        when (notice) {
            is ModelDownloadNotice.Active -> {
                val percent = notice.percent
                val indeterminate = percent == null
                builder.setCategory(NotificationCompat.CATEGORY_PROGRESS)
                    .setOngoing(notice.phase != Phase.PAUSED)
                    .setContentTitle(
                        context.getString(
                            when (notice.phase) {
                                Phase.QUEUED -> R.string.hc_notif_download_queued
                                Phase.DOWNLOADING -> R.string.hc_notif_download_downloading
                                Phase.PAUSED -> R.string.hc_notif_download_paused
                                Phase.VERIFYING -> R.string.hc_notif_download_verifying
                            },
                        ),
                    )
                    .setProgress(PROGRESS_MAX, percent ?: 0, indeterminate)
                    .setStyle(
                        NotificationCompat.ProgressStyle()
                            .setStyledByProgress(false)
                            .setProgressSegments(listOf(NotificationCompat.ProgressStyle.Segment(PROGRESS_MAX).setColor(BRAND_CORAL)))
                            .setProgressTrackerIcon(IconCompat.createWithResource(context, R.drawable.hc_ic_notification))
                            .setProgress(percent ?: 0)
                            .setProgressIndeterminate(indeterminate),
                    )
                when (notice.phase) {
                    Phase.DOWNLOADING -> builder
                        .setContentText(context.getString(R.string.hc_notif_download_progress, mb(notice.downloadedBytes), mb(notice.totalBytes)))
                        .setSubText(percent?.let { "$it%" })
                    Phase.PAUSED -> builder.setContentText(context.getString(R.string.hc_notif_download_paused_body, percent ?: 0))
                    Phase.VERIFYING -> builder.setContentText(context.getString(R.string.hc_notif_download_verifying_body))
                    Phase.QUEUED -> Unit
                }
                when (notice.phase) {
                    Phase.QUEUED, Phase.DOWNLOADING -> builder.addAction(
                        0, context.getString(R.string.hc_notif_action_pause),
                        NotificationIntents.downloadAction(context, NotificationIntents.ACTION_DOWNLOAD_PAUSE),
                    )
                    Phase.PAUSED -> builder.addAction(
                        0, context.getString(R.string.hc_notif_action_resume),
                        NotificationIntents.downloadAction(context, NotificationIntents.ACTION_DOWNLOAD_RESUME),
                    )
                    Phase.VERIFYING -> Unit
                }
                if (notice.phase != Phase.VERIFYING) {
                    builder.addAction(
                        0, context.getString(R.string.hc_notif_action_cancel),
                        NotificationIntents.downloadAction(context, NotificationIntents.ACTION_DOWNLOAD_CANCEL),
                    )
                }
            }
            ModelDownloadNotice.Finished -> builder.setCategory(NotificationCompat.CATEGORY_STATUS)
                .setContentTitle(context.getString(R.string.hc_notif_download_title))
                .setContentText(context.getString(R.string.hc_notif_download_body))
                .setAutoCancel(true)
            is ModelDownloadNotice.Failed -> builder.setCategory(NotificationCompat.CATEGORY_ERROR)
                .setContentTitle(context.getString(R.string.hc_notif_download_failed_title))
                .setContentText(
                    context.getString(
                        when (notice.failure) {
                            ModelFailure.NO_NETWORK -> R.string.hc_notif_download_failed_no_network
                            ModelFailure.NO_SPACE -> R.string.hc_notif_download_failed_no_space
                            else -> R.string.hc_notif_download_failed_body
                        },
                    ),
                )
                .setAutoCancel(true)
            ModelDownloadNotice.Hidden -> return null
        }
        return builder.build()
    }

    fun postModelDownload(notice: ModelDownloadNotice) = postModelDownload(buildModelDownload(notice))

    /**
     * "Helper download cancelled": no buttons, not ongoing, and it removes itself after [CANCELLED_TIMEOUT_MS], so even a
     * copy the download job detached after its end cannot stay in the shade (see [AndroidModelDownloadSurface]).
     */
    fun buildModelDownloadCancelled(): Notification = NotificationCompat.Builder(context, HopcrumbChannels.DOWNLOADS)
        .setSmallIcon(R.drawable.hc_ic_notification)
        .setColor(BRAND_CORAL)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setShowWhen(false)
        .setLocalOnly(true)
        .setCategory(NotificationCompat.CATEGORY_STATUS)
        .setContentTitle(context.getString(R.string.hc_notif_download_cancelled))
        .setOngoing(false)
        .setAutoCancel(true)
        .setTimeoutAfter(CANCELLED_TIMEOUT_MS)
        .build()

    /** Posts [notification] as the download notification, or cancels it when null. */
    fun postModelDownload(notification: Notification?) {
        if (notification == null) {
            cancelModelDownload()
        } else {
            post(null, NotificationIntents.ID_MODEL_DOWNLOAD, notification)
        }
    }

    fun cancelModelDownload() {
        manager.cancel(NotificationIntents.ID_MODEL_DOWNLOAD)
    }

    private fun mb(bytes: Long): String = ((bytes + 500_000L) / 1_000_000L).toString()

    @SuppressLint("MissingPermission") // canPost() checks POST_NOTIFICATIONS on API 33+.
    private fun post(tag: String?, id: Int, notification: Notification) {
        if (!canPost()) return
        HopcrumbChannels.ensure(context)
        try {
            manager.notify(tag, id, notification)
        } catch (_: SecurityException) {
            // Revoked between the check and the call.
        }
    }
}

private const val PROGRESS_MAX = 100

/** The "cancelled" line removes itself after this long ([HopcrumbNotifier.buildModelDownloadCancelled]). */
private const val CANCELLED_TIMEOUT_MS = 4_000L

/** Brand Coral (`HopcrumbPalette.Coral`), the accent of the notification and its progress bar. */
private const val BRAND_CORAL = 0xFFFF7A50.toInt()

/** Brand Peach: the Focus step track's steps still to do. */
private const val BRAND_PEACH = 0xFFFFB08A.toInt()
