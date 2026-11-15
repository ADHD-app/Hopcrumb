package app.hopcrumb.platform.notifications

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.hopcrumb.core.common.Log
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.AppForegroundState
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.usecase.FocusRemoteAction
import app.hopcrumb.core.domain.usecase.FocusRemoteControl
import app.hopcrumb.core.domain.usecase.FocusRemoteResult
import app.hopcrumb.platform.Haptics
import app.hopcrumb.core.domain.port.LocalModelController
import app.hopcrumb.platform.PlatformScope
import app.hopcrumb.platform.ReminderEventHandler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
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
                val fromIntent = NotificationIntents.timerStateOf(intent) ?: return
                val handler = get<ReminderEventHandler>()
                notifier.postTimerFinished(fromIntent.taskId, silent = !handler.timerSoundOn())
                // Redraw from the stored session (step id, track, setting); the Intent's copy is the fallback.
                val state = handler.activeFocusState()?.takeIf { it.taskId == fromIntent.taskId } ?: fromIntent
                val surface = get<AndroidFocusTimerSurface>()
                if (!state.paused && surface.mayPost(state) && (surface.lastState == null || surface.lastState?.taskId == state.taskId)) {
                    // Overtime: the same clock counts up from the end time, with "Time's up. No rush." and Done · +5 min.
                    notifier.postFocusOngoing(state, nowMs = maxOf(get<Clock>().nowMs(), state.endAtMs ?: 0L))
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

/**
 * Not exported. The Focus timer's lock-screen buttons (Done, +5 min, Pause, Resume) run [FocusRemoteControl], the
 * same use cases the Focus screen uses, which redraws or clears the notification. The delete intent records the
 * dismissal so the Live Update is not posted again for that session.
 */
class FocusActionReceiver : BroadcastReceiver(), KoinComponent {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in FOCUS_ACTIONS && intent.action != NotificationIntents.ACTION_FOCUS_DISMISSED) return
        runAsync(this) { handle(intent) }
    }

    suspend fun handle(intent: Intent) {
        if (intent.action == NotificationIntents.ACTION_FOCUS_DISMISSED) {
            get<AndroidFocusTimerSurface>().onDismissed(intent.getStringExtra(NotificationIntents.EXTRA_SESSION_ID))
            return
        }
        val action = FOCUS_ACTIONS[intent.action] ?: return
        val taskId = intent.getStringExtra(NotificationIntents.EXTRA_TASK_ID)?.takeIf { it.isNotBlank() } ?: return
        val stepId = intent.getStringExtra(NotificationIntents.EXTRA_STEP_ID)?.takeIf { it.isNotBlank() }?.let(::StepId)
        val result = get<FocusRemoteControl>()(TaskId(taskId), stepId, action)
        if (action == FocusRemoteAction.DONE && result != FocusRemoteResult.Ignored && get<SettingsRepository>().settings.first().haptics) {
            get<Haptics>().stepDone()
        }
    }

    private companion object {
        val FOCUS_ACTIONS = mapOf(
            NotificationIntents.ACTION_FOCUS_DONE to FocusRemoteAction.DONE,
            NotificationIntents.ACTION_FOCUS_PLUS_FIVE to FocusRemoteAction.PLUS_FIVE,
            NotificationIntents.ACTION_FOCUS_PAUSE to FocusRemoteAction.PAUSE,
            NotificationIntents.ACTION_FOCUS_RESUME to FocusRemoteAction.RESUME,
        )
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
