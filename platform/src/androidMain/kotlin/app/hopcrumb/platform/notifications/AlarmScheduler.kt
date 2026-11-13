package app.hopcrumb.platform.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import androidx.core.content.getSystemService

/** How an alarm was handed to the system (for tests and logs). */
enum class AlarmMode { EXACT, WINDOW }

/**
 * Alarm policy of plan §8.1 / §8.2 and 0.1 #21. Nudges and the daily check-in always use a 10-minute window
 * (AC-F9-4); the timer end is exact only while `SCHEDULE_EXACT_ALARM` is granted, else the same window.
 */
class AlarmScheduler(context: Context) {
    private val alarmManager: AlarmManager = requireNotNull(context.getSystemService())

    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    fun scheduleWindowed(triggerAtMs: Long, operation: PendingIntent): AlarmMode {
        alarmManager.setWindow(AlarmManager.RTC_WAKEUP, triggerAtMs, WINDOW_MS, operation)
        return AlarmMode.WINDOW
    }

    fun schedulePrecise(triggerAtMs: Long, operation: PendingIntent): AlarmMode {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()) {
            try {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, operation)
                return AlarmMode.EXACT
            } catch (_: SecurityException) {
                // Revoked between the check and the call: fall back to the window.
            }
        }
        return scheduleWindowed(triggerAtMs, operation)
    }

    fun cancel(operation: PendingIntent) {
        alarmManager.cancel(operation)
    }

    companion object {
        /** AC-F9-4: delivered within 10 minutes of the chosen time. */
        const val WINDOW_MS: Long = 10L * 60L * 1000L
    }
}
