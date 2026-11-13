package app.hopcrumb.platform.notifications

import android.content.Context
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.FocusSurfaceState
import app.hopcrumb.core.domain.port.FocusTimerSurface

/**
 * Plan §8.2 (D-12): no foreground service, no wake lock. [show]/[update] post the ongoing chronometer notification
 * and (re)arm the end alarm while the timer runs (exact when allowed, else a 10-minute window); a paused state
 * cancels the alarm. [clear] removes both notifications and the alarm (call it when Focus is back in the foreground:
 * the in-app ticker chimes there).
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

    override fun show(state: FocusSurfaceState) = render(state)

    override fun update(state: FocusSurfaceState) = render(state)

    override fun clear() {
        lastState = null
        lastAlarmMode = null
        alarms.cancel(NotificationIntents.timerEnd(context, null))
        notifier.cancelFocus()
    }

    /** Re-arms the end alarm for the current state (exact-alarm permission changed, time changed). */
    fun reschedule() {
        lastState?.let(::render)
    }

    private fun render(state: FocusSurfaceState) {
        lastState = state
        notifier.postFocusOngoing(state, clock.nowMs())
        val endAt = state.endAtMs
        lastAlarmMode = if (!state.paused && endAt != null) {
            alarms.schedulePrecise(endAt, NotificationIntents.timerEnd(context, state))
        } else {
            alarms.cancel(NotificationIntents.timerEnd(context, null))
            null
        }
    }
}
