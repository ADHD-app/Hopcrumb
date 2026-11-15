package app.hopcrumb.platform.notifications

import android.content.Context
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.FocusSurfaceState
import app.hopcrumb.core.domain.port.FocusTimerSurface

/**
 * Plan §8.2 (D-12): no foreground service, no wake lock. [show]/[update] post the ongoing chronometer notification
 * and (re)arm the end alarm while the timer runs (exact when allowed, else a 10-minute window); a paused state
 * cancels the alarm. [hide] (Focus back in front: the in-app ticker chimes there) and [clear] remove both
 * notifications and the alarm. [start] draws nothing: in front the Focus screen is the timer.
 *
 * A Live Update the user swiped away is not posted again for that session ("Don't repost Live Updates that the user
 * dismissed"); its end alarm and the "Time's up" chime still run.
 */
class AndroidFocusTimerSurface(
    context: Context,
    private val alarms: AlarmScheduler,
    private val notifier: HopcrumbNotifier,
    private val clock: Clock,
) : FocusTimerSurface {
    private val context = context.applicationContext

    @Volatile var lastState: FocusSurfaceState? = null
        private set

    /** How the last end alarm was set, or null when none is armed (tests, logs). */
    @Volatile var lastAlarmMode: AlarmMode? = null
        private set

    /** The session whose Live Update the user dismissed, or null. */
    @Volatile var dismissedSessionId: String? = null
        private set

    override fun show(state: FocusSurfaceState) = render(state)

    override fun update(state: FocusSurfaceState) = render(state)

    override fun hide() {
        lastState = null
        lastAlarmMode = null
        alarms.cancel(NotificationIntents.timerEnd(context, null))
        notifier.cancelFocus()
    }

    override fun clear() {
        hide()
        dismissedSessionId = null
    }

    /** The user swiped the ongoing notification away (its delete intent). */
    fun onDismissed(sessionId: String?) {
        if (!sessionId.isNullOrEmpty()) dismissedSessionId = sessionId
    }

    /** Whether [state] may be drawn (false after the user dismissed this session's Live Update). */
    fun mayPost(state: FocusSurfaceState): Boolean = state.sessionId.isEmpty() || state.sessionId != dismissedSessionId

    /** Re-arms the end alarm for the current state (exact-alarm permission changed, time changed). */
    fun reschedule() {
        lastState?.let(::render)
    }

    private fun render(state: FocusSurfaceState) {
        lastState = state
        if (mayPost(state)) notifier.postFocusOngoing(state, clock.nowMs())
        val endAt = state.endAtMs
        lastAlarmMode = if (!state.paused && endAt != null) {
            alarms.schedulePrecise(endAt, NotificationIntents.timerEnd(context, state))
        } else {
            alarms.cancel(NotificationIntents.timerEnd(context, null))
            null
        }
    }
}
