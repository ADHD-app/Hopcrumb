package app.hopcrumb.platform.notifications

import android.content.Context
import android.os.Build
import app.hopcrumb.core.domain.model.Reminder
import app.hopcrumb.core.domain.model.ReminderId
import app.hopcrumb.core.domain.port.AppForegroundState
import app.hopcrumb.core.domain.port.DeviceStateRepository
import app.hopcrumb.core.domain.port.NotificationPermission
import app.hopcrumb.core.domain.port.NotificationScheduler
import app.hopcrumb.platform.androidNotificationPermission
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

/**
 * Nudges and the daily check-in through `AlarmManager.setWindow` (never exact, plan §8.1). The alarm carries only
 * the reminder id; [ReminderAlarmReceiver] loads the next step from the database when it fires, so the text is
 * current and no user text sits in a system-held Intent. Permission state is refreshed whenever the app comes to the
 * foreground (the user may have changed it in system settings).
 */
class AndroidNotificationScheduler(
    context: Context,
    private val alarms: AlarmScheduler,
    private val notifier: HopcrumbNotifier,
    deviceState: DeviceStateRepository,
    foreground: AppForegroundState,
    scope: CoroutineScope,
) : NotificationScheduler {
    private val context = context.applicationContext
    private val ids = ScheduledIdStore(this.context)
    @Volatile private var asked: Boolean = false

    private val permissionState = MutableStateFlow(computePermission())
    private val exactState = MutableStateFlow(alarms.canScheduleExact())
    override val permission: StateFlow<NotificationPermission> = permissionState.asStateFlow()
    override val canScheduleExact: StateFlow<Boolean> = exactState.asStateFlow()

    init {
        combine(deviceState.state.map { it.notificationsAsked }.distinctUntilChanged(), foreground.isForeground) { a, _ -> a }
            .onEach { asked = it; refresh() }
            .launchIn(scope)
    }

    /** Re-reads the system state (after a prompt, on resume, after the exact-alarm permission broadcast). */
    fun refresh() {
        permissionState.value = computePermission()
        exactState.value = alarms.canScheduleExact()
    }

    /** Records that the system prompt was shown, before `DeviceState` catches up. */
    fun markAsked() {
        asked = true
        refresh()
    }

    private fun computePermission(): NotificationPermission =
        androidNotificationPermission(notifier.canPost(), Build.VERSION.SDK_INT, asked)

    override suspend fun schedule(reminder: Reminder, title: String, body: String) {
        alarms.scheduleWindowed(reminder.fireAt, NotificationIntents.fireReminder(context, reminder.id))
        ids.add(reminder.id.value)
    }

    override suspend fun cancel(id: ReminderId) {
        alarms.cancel(NotificationIntents.fireReminder(context, id))
        notifier.cancelReminder(id)
        ids.remove(id.value)
    }

    override suspend fun cancelAll() {
        ids.all().forEach { alarms.cancel(NotificationIntents.fireReminder(context, ReminderId(it))) }
        ids.clear()
        notifier.cancelAllReminders()
    }
}

/** Ids with a pending alarm, so [AndroidNotificationScheduler.cancelAll] can reach them (no AlarmManager query API). */
private class ScheduledIdStore(context: Context) {
    // shared_prefs is excluded from cloud backup and device transfer (backup rules, plan §8.5).
    private val prefs = context.getSharedPreferences("hopcrumb_scheduled_alarms", Context.MODE_PRIVATE)

    @Synchronized fun add(id: String) = prefs.edit().putStringSet(KEY, all() + id).apply()
    @Synchronized fun remove(id: String) = prefs.edit().putStringSet(KEY, all() - id).apply()
    @Synchronized fun clear() = prefs.edit().remove(KEY).apply()
    fun all(): Set<String> = prefs.getStringSet(KEY, emptySet()).orEmpty().toSet()

    private companion object {
        const val KEY = "ids"
    }
}
