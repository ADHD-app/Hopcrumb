package app.hopcrumb.platform.notifications

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.hopcrumb.core.common.Log
import app.hopcrumb.core.domain.port.AppForegroundState
import app.hopcrumb.core.domain.port.LocalModelController
import app.hopcrumb.platform.PlatformScope
import app.hopcrumb.platform.ReminderEventHandler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

private val log = Log.tag("Receivers")

/** Runs [block] off the main thread with `goAsync()`, finishing within the broadcast time limit. */
private fun BroadcastReceiver.runAsync(koin: KoinComponent, block: suspend () -> Unit) {
    val pending: BroadcastReceiver.PendingResult? = goAsync()
    koin.get<PlatformScope>().scope.launch {
        try {
            withTimeout(ASYNC_BUDGET_MS) { block() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.w(e) { "broadcast handling failed" }
        } finally {
            pending?.finish()
        }
    }
}

/** `goAsync()` allows about 10 s; leave headroom. */
private const val ASYNC_BUDGET_MS = 9_000L

/**
 * Not exported. Fires for a due reminder (posts the nudge or check-in, then `→ FIRED`) and for the focus timer end
 * (posts "Time's up" on the chime channel, switches the ongoing notification to counting up).
 */
class ReminderAlarmReceiver : BroadcastReceiver(), KoinComponent {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != NotificationIntents.ACTION_FIRE_REMINDER && intent.action != NotificationIntents.ACTION_TIMER_END) return
        runAsync(this) { handle(intent) }
    }

    suspend fun handle(intent: Intent) {
        val notifier = get<HopcrumbNotifier>()
        when (intent.action) {
            NotificationIntents.ACTION_FIRE_REMINDER -> {
                val id = NotificationIntents.reminderIdOf(intent) ?: return
                val handler = get<ReminderEventHandler>()
                val content = handler.dueContent(id) ?: return
                notifier.postReminder(content)
                handler.onFired(id)
            }
            NotificationIntents.ACTION_TIMER_END -> {
                // In the foreground the Focus screen chimes itself (plan §8.2 step 1).
                if (get<AppForegroundState>().isForeground.value) return
                val state = NotificationIntents.timerStateOf(intent) ?: return
                notifier.postTimerFinished(state.taskId, silent = !get<ReminderEventHandler>().timerSoundOn())
                get<AndroidFocusTimerSurface>().let { surface ->
                    if (surface.lastState == null || surface.lastState?.taskId == state.taskId) {
                        notifier.postFocusOngoing(state, nowMs = Long.MAX_VALUE) // counts up from the end time
                    }
                }
            }
        }
    }
}

/** Not exported. **Later** (snooze or end quietly) and the delete intent (swiped away → ENDED). */
class NotificationActionReceiver : BroadcastReceiver(), KoinComponent {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != NotificationIntents.ACTION_LATER && intent.action != NotificationIntents.ACTION_DISMISSED) return
        runAsync(this) { handle(intent) }
    }

    suspend fun handle(intent: Intent) {
        val id = NotificationIntents.reminderIdOf(intent) ?: return
        val handler = get<ReminderEventHandler>()
        when (intent.action) {
            NotificationIntents.ACTION_LATER -> {
                get<HopcrumbNotifier>().cancelReminder(id)
                handler.onLater(id)
            }
            NotificationIntents.ACTION_DISMISSED -> handler.onDismissed(id)
        }
    }
}

/** Not exported. Pause / Resume / Cancel on the helper download notification. */
class ModelDownloadActionReceiver : BroadcastReceiver(), KoinComponent {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in DOWNLOAD_ACTIONS) return
        runAsync(this) { handle(intent) }
    }

    suspend fun handle(intent: Intent) {
        // Null when the LOCAL tier is not in this build; then no download notification exists either.
        val controller = getKoin().getOrNull<LocalModelController>() ?: return get<HopcrumbNotifier>().cancelModelDownload()
        when (intent.action) {
            NotificationIntents.ACTION_DOWNLOAD_PAUSE -> controller.pause()
            NotificationIntents.ACTION_DOWNLOAD_RESUME -> controller.resume()
            NotificationIntents.ACTION_DOWNLOAD_CANCEL -> controller.cancel()
        }
    }

    private companion object {
        val DOWNLOAD_ACTIONS = setOf(
            NotificationIntents.ACTION_DOWNLOAD_PAUSE,
            NotificationIntents.ACTION_DOWNLOAD_RESUME,
            NotificationIntents.ACTION_DOWNLOAD_CANCEL,
        )
    }
}

/**
 * Not exported (these broadcasts come from the system, which is not subject to `exported`). Re-registers every open
 * reminder, the daily check-in and a running timer's end alarm after boot, an app update, or a time / time-zone
 * change; refreshes the exact-alarm state when the user changes it (plan §8.1, §8.2 step 7, AC-F9-4).
 */
class SystemEventsReceiver : BroadcastReceiver(), KoinComponent {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in HANDLED) return
        runAsync(this) { handle(intent) }
    }

    suspend fun handle(intent: Intent) {
        val scheduler = get<AndroidNotificationScheduler>()
        val surface = get<AndroidFocusTimerSurface>()
        scheduler.refresh()
        when (intent.action) {
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> surface.reschedule()
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                get<ReminderEventHandler>().rescheduleAll()
                surface.reschedule()
            }
            else -> {
                val handler = get<ReminderEventHandler>()
                handler.rescheduleAll()
                // Process is fresh after boot or update: rebuild the timer surface from the stored session.
                if (!get<AppForegroundState>().isForeground.value) handler.activeFocusState()?.let(surface::show)
            }
        }
    }

    private companion object {
        val HANDLED = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
        )
    }
}
