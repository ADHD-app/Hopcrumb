package app.hopcrumb.platform.notifications

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import app.hopcrumb.core.domain.model.ReminderId
import app.hopcrumb.core.domain.port.FocusSurfaceState
import app.hopcrumb.platform.LaunchTarget

/**
 * Every Intent and PendingIntent the notifications use. All PendingIntents are immutable and explicit; the data URI
 * makes them unique per reminder (extras do not count for PendingIntent identity).
 */
object NotificationIntents {
    const val ACTION_FIRE_REMINDER = "app.hopcrumb.platform.action.FIRE_REMINDER"
    const val ACTION_TIMER_END = "app.hopcrumb.platform.action.TIMER_END"
    const val ACTION_LATER = "app.hopcrumb.platform.action.LATER"
    const val ACTION_DISMISSED = "app.hopcrumb.platform.action.DISMISSED"
    const val ACTION_DOWNLOAD_PAUSE = "app.hopcrumb.platform.action.DOWNLOAD_PAUSE"
    const val ACTION_DOWNLOAD_RESUME = "app.hopcrumb.platform.action.DOWNLOAD_RESUME"
    const val ACTION_DOWNLOAD_CANCEL = "app.hopcrumb.platform.action.DOWNLOAD_CANCEL"
    const val ACTION_FOCUS_DONE = "app.hopcrumb.platform.action.FOCUS_DONE"
    const val ACTION_FOCUS_PLUS_FIVE = "app.hopcrumb.platform.action.FOCUS_PLUS_FIVE"
    const val ACTION_FOCUS_PAUSE = "app.hopcrumb.platform.action.FOCUS_PAUSE"
    const val ACTION_FOCUS_RESUME = "app.hopcrumb.platform.action.FOCUS_RESUME"
    const val ACTION_FOCUS_DISMISSED = "app.hopcrumb.platform.action.FOCUS_DISMISSED"

    /** Action of the activity Intent built by [openApp]; `MainActivity` hands it to `NotificationLaunchHandler`. */
    const val ACTION_OPEN = "app.hopcrumb.action.OPEN_FROM_NOTIFICATION"
    const val EXTRA_TARGET = "app.hopcrumb.extra.TARGET"
    const val EXTRA_TASK_ID = "app.hopcrumb.extra.TASK_ID"
    const val EXTRA_REMINDER_ID = "app.hopcrumb.extra.REMINDER_ID"
    internal const val TARGET_FOCUS = "focus"
    internal const val TARGET_BRAIN_DUMP = "brain_dump"

    internal const val EXTRA_STEP_TEXT = "app.hopcrumb.extra.STEP_TEXT"
    internal const val EXTRA_TASK_TITLE = "app.hopcrumb.extra.TASK_TITLE"
    internal const val EXTRA_STEP_INDEX = "app.hopcrumb.extra.STEP_INDEX"
    internal const val EXTRA_STEP_COUNT = "app.hopcrumb.extra.STEP_COUNT"
    internal const val EXTRA_END_AT = "app.hopcrumb.extra.END_AT"
    internal const val EXTRA_STEP_ID = "app.hopcrumb.extra.STEP_ID"
    internal const val EXTRA_SESSION_ID = "app.hopcrumb.extra.SESSION_ID"

    /** Notification tags; ids are the reminder id's hash, or the fixed focus ids below. */
    const val TAG_REMINDER = "hopcrumb.reminder"
    const val TAG_FOCUS = "hopcrumb.focus"
    const val ID_FOCUS_ONGOING = 1
    const val ID_TIMER_FINISHED = 2
    /**
     * The helper download notification has no tag: it doubles as the user-initiated job's notification, and
     * `JobService.setNotification` addresses notifications by id only.
     */
    const val ID_MODEL_DOWNLOAD = 4101

    private const val SCHEME = "hopcrumb"
    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    fun notificationId(id: ReminderId): Int = id.value.hashCode()

    fun reminderIdOf(intent: Intent): ReminderId? =
        (intent.getStringExtra(EXTRA_REMINDER_ID) ?: intent.data?.lastPathSegment)?.takeIf { it.isNotBlank() }?.let(::ReminderId)

    private fun reminderUri(kind: String, id: ReminderId): Uri =
        Uri.Builder().scheme(SCHEME).authority(kind).appendPath(id.value).build()

    fun fireReminder(context: Context, id: ReminderId): PendingIntent = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, ReminderAlarmReceiver::class.java)
            .setAction(ACTION_FIRE_REMINDER)
            .setData(reminderUri("reminder", id))
            .putExtra(EXTRA_REMINDER_ID, id.value),
        FLAGS,
    )

    fun later(context: Context, id: ReminderId): PendingIntent = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, NotificationActionReceiver::class.java)
            .setAction(ACTION_LATER)
            .setData(reminderUri("later", id))
            .putExtra(EXTRA_REMINDER_ID, id.value),
        FLAGS,
    )

    fun dismissed(context: Context, id: ReminderId): PendingIntent = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, NotificationActionReceiver::class.java)
            .setAction(ACTION_DISMISSED)
            .setData(reminderUri("dismissed", id))
            .putExtra(EXTRA_REMINDER_ID, id.value),
        FLAGS,
    )

    /** The timer end alarm. One per app: the fixed data URI means a new state replaces the old alarm's extras. */
    fun timerEnd(context: Context, state: FocusSurfaceState?): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java)
            .setAction(ACTION_TIMER_END)
            .setData(Uri.Builder().scheme(SCHEME).authority("timer").appendPath("end").build())
        if (state != null) {
            intent.putExtra(EXTRA_TASK_ID, state.taskId)
                .putExtra(EXTRA_TASK_TITLE, state.taskTitle)
                .putExtra(EXTRA_STEP_TEXT, state.stepText)
                .putExtra(EXTRA_STEP_INDEX, state.stepIndex)
                .putExtra(EXTRA_STEP_COUNT, state.stepCount)
                .putExtra(EXTRA_END_AT, state.endAtMs ?: 0L)
        }
        return PendingIntent.getBroadcast(context, 0, intent, FLAGS)
    }

    /** The running state carried by a [timerEnd] Intent, or null when the extras are missing. */
    fun timerStateOf(intent: Intent): FocusSurfaceState? {
        val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: return null
        val endAt = intent.getLongExtra(EXTRA_END_AT, 0L).takeIf { it > 0L } ?: return null
        return FocusSurfaceState(
            taskId = taskId,
            taskTitle = intent.getStringExtra(EXTRA_TASK_TITLE).orEmpty(),
            stepText = intent.getStringExtra(EXTRA_STEP_TEXT).orEmpty(),
            stepIndex = intent.getIntExtra(EXTRA_STEP_INDEX, 0),
            stepCount = intent.getIntExtra(EXTRA_STEP_COUNT, 0),
            endAtMs = endAt,
            paused = false,
            remainingSec = 0,
        )
    }

    /** Pause / Resume / Cancel on the helper download notification; the data URI keeps the three apart. */
    fun downloadAction(context: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, ModelDownloadActionReceiver::class.java)
            .setAction(action)
            .setData(Uri.Builder().scheme(SCHEME).authority("download").appendPath(action.substringAfterLast('.')).build()),
        FLAGS,
    )

    /**
     * A lock-screen button on the Focus timer (Done, +5 min, Pause, Resume) or its delete intent. The tap carries the
     * step it was drawn for, so [FocusActionReceiver] ignores it once the session has moved on. One request code per
     * action keeps the PendingIntents distinct.
     */
    fun focusAction(context: Context, action: String, state: FocusSurfaceState): PendingIntent = PendingIntent.getBroadcast(
        context, action.hashCode(),
        Intent(context, FocusActionReceiver::class.java)
            .setAction(action)
            .setData(Uri.Builder().scheme(SCHEME).authority("focus").appendPath(action.substringAfterLast('.')).build())
            .putExtra(EXTRA_TASK_ID, state.taskId)
            .putExtra(EXTRA_STEP_ID, state.stepId)
            .putExtra(EXTRA_SESSION_ID, state.sessionId),
        FLAGS,
    )

    /** Brings the app to the front where it was (the download card on Home and Settings shows the same progress). */
    fun openAppAsIs(context: Context): PendingIntent? {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return PendingIntent.getActivity(context, 0, launch, FLAGS)
    }

    /** Activity Intent that opens the app at [target]; [reminderId] marks the reminder ACTED on arrival. */
    fun openAppIntent(context: Context, target: LaunchTarget, reminderId: ReminderId?): Intent {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val intent = Intent(ACTION_OPEN)
            .setPackage(context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        launch?.component?.let(intent::setComponent)
        val path = Uri.Builder().scheme(SCHEME).authority("open")
        when (target) {
            is LaunchTarget.Focus -> {
                intent.putExtra(EXTRA_TARGET, TARGET_FOCUS).putExtra(EXTRA_TASK_ID, target.taskId)
                path.appendPath(TARGET_FOCUS).appendPath(target.taskId)
            }
            LaunchTarget.BrainDump -> {
                intent.putExtra(EXTRA_TARGET, TARGET_BRAIN_DUMP)
                path.appendPath(TARGET_BRAIN_DUMP)
            }
        }
        if (reminderId != null) {
            intent.putExtra(EXTRA_REMINDER_ID, reminderId.value)
            path.appendQueryParameter("reminder", reminderId.value)
        }
        return intent.setData(path.build())
    }

    fun openApp(context: Context, target: LaunchTarget, reminderId: ReminderId?): PendingIntent =
        PendingIntent.getActivity(context, 0, openAppIntent(context, target, reminderId), FLAGS)

    /** Parses an Intent built by [openAppIntent]; null for any other Intent. */
    fun launchTargetOf(intent: Intent?): Pair<LaunchTarget, ReminderId?>? {
        if (intent?.action != ACTION_OPEN) return null
        val target = when (intent.getStringExtra(EXTRA_TARGET)) {
            TARGET_FOCUS -> intent.getStringExtra(EXTRA_TASK_ID)?.takeIf { it.isNotBlank() }?.let { LaunchTarget.Focus(it) }
            TARGET_BRAIN_DUMP -> LaunchTarget.BrainDump
            else -> null
        } ?: return null
        val reminderId = intent.getStringExtra(EXTRA_REMINDER_ID)?.takeIf { it.isNotBlank() }?.let(::ReminderId)
        return target to reminderId
    }
}
