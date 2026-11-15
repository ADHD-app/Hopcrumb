package app.hopcrumb.platform

import app.hopcrumb.bridge.NativeLiveActivityBridge
import app.hopcrumb.core.common.Log
import app.hopcrumb.core.domain.model.Reminder
import app.hopcrumb.core.domain.model.ReminderId
import app.hopcrumb.core.domain.model.ReminderKind
import app.hopcrumb.core.domain.port.AppForegroundState
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.DeviceStateRepository
import app.hopcrumb.core.domain.port.FocusSurfaceState
import app.hopcrumb.core.domain.port.FocusTimerSurface
import app.hopcrumb.core.domain.port.LocalTimeCalculator
import app.hopcrumb.core.domain.port.NotificationPermission
import app.hopcrumb.core.domain.port.NotificationScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSDateComponents
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationStatus
import platform.UserNotifications.UNAuthorizationStatusDenied
import platform.UserNotifications.UNAuthorizationStatusNotDetermined
import platform.UserNotifications.UNCalendarNotificationTrigger
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationAction
import platform.UserNotifications.UNNotificationActionOptionForeground
import platform.UserNotifications.UNNotificationActionOptionNone
import platform.UserNotifications.UNNotificationCategory
import platform.UserNotifications.UNNotificationCategoryOptionCustomDismissAction
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNNotificationTrigger
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Identifiers shared by the scheduler, the timer surface and the delegate. */
internal object IosNotificationIds {
    const val CATEGORY_NUDGE = "hopcrumb.nudge"
    const val CATEGORY_CHECK_IN = "hopcrumb.checkin"
    const val CATEGORY_TIMER_END = "hopcrumb.timer_end"

    /** A routine's reminder (docs/plans/ROUTINES.md R5): Start only; the occurrence is made when it is opened. */
    const val CATEGORY_ROUTINE = "hopcrumb.routine"
    const val ACTION_START = "hopcrumb.start"
    const val ACTION_LATER = "hopcrumb.later"
    const val TIMER_END_REQUEST = "hopcrumb.focus.timer_end"
    const val KEY_REMINDER_ID = "reminderId"
    const val KEY_TASK_ID = "taskId"
    const val CHIME = "hopcrumb_chime.caf"
}

/** Maps `UNAuthorizationStatus` (authorized, provisional and ephemeral all allow delivery). */
fun iosNotificationPermission(status: UNAuthorizationStatus): NotificationPermission = when (status) {
    UNAuthorizationStatusNotDetermined -> NotificationPermission.NOT_ASKED
    UNAuthorizationStatusDenied -> NotificationPermission.DENIED
    else -> NotificationPermission.GRANTED
}

/** iOS local notifications are delivered on time; there is no exact/inexact distinction. */
private const val IOS_EXACT = true

/**
 * `UNUserNotificationCenter` called directly from Kotlin (plan §8.1). Nudges and snoozes use a time-interval trigger,
 * the daily check-in a repeating calendar trigger at its local time. The identifier is the reminder id, so a new
 * schedule replaces the old one. iOS keeps at most 64 pending requests; [ReminderEventHandler.rescheduleAll] refills.
 */
class IosNotificationScheduler(
    private val clock: Clock,
    private val localTime: LocalTimeCalculator,
    foreground: AppForegroundState,
    scope: CoroutineScope,
) : NotificationScheduler {
    private val center: UNUserNotificationCenter get() = UNUserNotificationCenter.currentNotificationCenter()
    private val permissionState = MutableStateFlow(NotificationPermission.NOT_ASKED)
    override val permission: StateFlow<NotificationPermission> = permissionState.asStateFlow()
    override val canScheduleExact: StateFlow<Boolean> = MutableStateFlow(IOS_EXACT).asStateFlow()

    init {
        registerCategories()
        // Re-read on every return to the foreground: the user may have changed it in Settings.
        foreground.isForeground.onEach { if (it) refresh() }.launchIn(scope)
    }

    fun refresh() {
        center.getNotificationSettingsWithCompletionHandler { settings ->
            settings?.let { permissionState.value = iosNotificationPermission(it.authorizationStatus) }
        }
    }

    /** Shows the system prompt (alert + sound, no badge). */
    suspend fun requestAuthorization(): Boolean = suspendCancellableCoroutine { cont ->
        center.requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { granted, _ ->
            refresh()
            cont.resume(granted)
        }
    }

    override suspend fun schedule(reminder: Reminder, title: String, body: String) {
        val content = UNMutableNotificationContent()
        content.setUserInfo(mapOf<Any?, Any?>(IosNotificationIds.KEY_REMINDER_ID to reminder.id.value) +
            (reminder.taskId?.let { mapOf<Any?, Any?>(IosNotificationIds.KEY_TASK_ID to it.value) } ?: emptyMap()))
        content.setSound(UNNotificationSound.defaultSound)
        val trigger: UNNotificationTrigger = when (reminder.kind) {
            ReminderKind.TASK_NUDGE -> {
                content.setTitle(title)
                content.setBody(if (body.isBlank()) "" else IosStrings.nudgeBody(body))
                content.setCategoryIdentifier(IosNotificationIds.CATEGORY_NUDGE)
                timeInterval(reminder.fireAt)
            }
            ReminderKind.ROUTINE -> {
                content.setTitle(title)
                content.setBody(if (body.isBlank()) IosStrings.routineBody else IosStrings.routineFirst(body))
                content.setCategoryIdentifier(IosNotificationIds.CATEGORY_ROUTINE)
                timeInterval(reminder.fireAt)
            }
            ReminderKind.DAILY_CHECK_IN -> {
                content.setTitle(IosStrings.checkInTitle)
                content.setBody(IosStrings.checkInBody)
                content.setCategoryIdentifier(IosNotificationIds.CATEGORY_CHECK_IN)
                val minute = localTime.minuteOfDay(reminder.fireAt)
                val components = NSDateComponents().apply {
                    setHour(minute / 60L)
                    setMinute(minute % 60L)
                }
                UNCalendarNotificationTrigger.triggerWithDateMatchingComponents(components, repeats = true)
            }
        }
        add(UNNotificationRequest.requestWithIdentifier(reminder.id.value, content, trigger))
    }

    internal fun timeInterval(fireAtMs: Long): UNTimeIntervalNotificationTrigger {
        val seconds = ((fireAtMs - clock.nowMs()) / 1000.0).coerceAtLeast(1.0)
        return UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(seconds, repeats = false)
    }

    internal suspend fun add(request: UNNotificationRequest) = suspendCancellableCoroutine { cont ->
        center.addNotificationRequest(request) { error ->
            if (error == null) cont.resume(Unit) else cont.resumeWithException(IllegalStateException(error.localizedDescription))
        }
    }

    override suspend fun cancel(id: ReminderId) {
        center.removePendingNotificationRequestsWithIdentifiers(listOf(id.value))
        center.removeDeliveredNotificationsWithIdentifiers(listOf(id.value))
    }

    override suspend fun cancelAll() {
        center.removeAllPendingNotificationRequests()
        center.removeAllDeliveredNotifications()
    }

    private fun registerCategories() {
        val start = UNNotificationAction.actionWithIdentifier(
            IosNotificationIds.ACTION_START, IosStrings.actionStart, UNNotificationActionOptionForeground,
        )
        val later = UNNotificationAction.actionWithIdentifier(
            IosNotificationIds.ACTION_LATER, IosStrings.actionLater, UNNotificationActionOptionNone,
        )
        center.setNotificationCategories(
            setOf(
                UNNotificationCategory.categoryWithIdentifier(
                    IosNotificationIds.CATEGORY_NUDGE, listOf(start, later), emptyList<String>(),
                    UNNotificationCategoryOptionCustomDismissAction,
                ),
                UNNotificationCategory.categoryWithIdentifier(
                    IosNotificationIds.CATEGORY_CHECK_IN, emptyList<UNNotificationAction>(), emptyList<String>(),
                    UNNotificationCategoryOptionCustomDismissAction,
                ),
                UNNotificationCategory.categoryWithIdentifier(
                    IosNotificationIds.CATEGORY_ROUTINE, listOf(start), emptyList<String>(),
                    UNNotificationCategoryOptionCustomDismissAction,
                ),
                UNNotificationCategory.categoryWithIdentifier(
                    IosNotificationIds.CATEGORY_TIMER_END, emptyList<UNNotificationAction>(), emptyList<String>(), 0u,
                ),
            ),
        )
    }
}

/**
 * Plan §8.2 and docs/plans/FOCUS_LOCK_SCREEN.md §4.3 (iOS): the Live Activity plus the end-of-step local notification.
 * - [start] (timer changed with Focus in front): start or update the activity; no notification, the app chimes itself.
 * - [show] / [update] (background, lock-screen action): update the activity and schedule the end notification.
 * - [hide] (back in front): remove the pending notification; the activity stays (iOS hides it inside its own app).
 * - [clear] (paused in the app, ended, completed): remove the notification and end the activity.
 * Calls are applied in order on one coroutine.
 */
class IosFocusTimerSurface(
    private val scheduler: IosNotificationScheduler,
    private val handler: Lazy<ReminderEventHandler>,
    scope: CoroutineScope,
    liveActivity: NativeLiveActivityBridge? = null,
) : FocusTimerSurface {
    private val center: UNUserNotificationCenter get() = UNUserNotificationCenter.currentNotificationCenter()
    private val activity = LiveActivityDriver(liveActivity)
    private val updates = Channel<Op>(Channel.UNLIMITED)
    private val log = Log.tag("FocusSurface")

    private sealed interface Op {
        data class Start(val state: FocusSurfaceState) : Op
        data class Update(val state: FocusSurfaceState) : Op
        data object Hide : Op
        data object Clear : Op
    }

    init {
        scope.launch {
            for (op in updates) {
                try {
                    when (op) {
                        is Op.Start -> {
                            activity.start(op.state)
                            remove()
                        }
                        is Op.Update -> {
                            activity.update(op.state)
                            apply(op.state)
                        }
                        Op.Hide -> remove()
                        Op.Clear -> {
                            activity.end()
                            remove()
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log.w(e) { "timer surface update failed" }
                }
            }
        }
    }

    override fun start(state: FocusSurfaceState) {
        updates.trySend(Op.Start(state))
    }

    override fun show(state: FocusSurfaceState) {
        updates.trySend(Op.Update(state))
    }

    override fun update(state: FocusSurfaceState) {
        updates.trySend(Op.Update(state))
    }

    override fun hide() {
        updates.trySend(Op.Hide)
    }

    override fun clear() {
        updates.trySend(Op.Clear)
    }

    private suspend fun apply(state: FocusSurfaceState) {
        remove()
        val endAt = state.endAtMs
        if (state.paused || endAt == null) return
        val content = UNMutableNotificationContent().apply {
            setTitle(IosStrings.timerEndTitle)
            setBody(IosStrings.timerEndBody)
            setCategoryIdentifier(IosNotificationIds.CATEGORY_TIMER_END)
            setUserInfo(mapOf<Any?, Any?>(IosNotificationIds.KEY_TASK_ID to state.taskId))
            if (handler.value.timerSoundOn()) setSound(UNNotificationSound.soundNamed(IosNotificationIds.CHIME))
        }
        scheduler.add(UNNotificationRequest.requestWithIdentifier(IosNotificationIds.TIMER_END_REQUEST, content, scheduler.timeInterval(endAt)))
    }

    private fun remove() {
        center.removePendingNotificationRequestsWithIdentifiers(listOf(IosNotificationIds.TIMER_END_REQUEST))
        center.removeDeliveredNotificationsWithIdentifiers(listOf(IosNotificationIds.TIMER_END_REQUEST))
    }
}

/** `requestAuthorization` at the moments of plan §8.1 (first reminder saved, Focus card); records the prompt. */
class IosPermissionRequester(
    private val scheduler: IosNotificationScheduler,
    private val deviceState: DeviceStateRepository,
) : app.hopcrumb.platform.PermissionRequester {
    override suspend fun requestNotifications(): Boolean {
        val granted = scheduler.requestAuthorization()
        deviceState.update { it.copy(notificationsAsked = true) }
        return granted
    }
}
