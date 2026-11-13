package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.ReminderPlanner
import app.hopcrumb.core.domain.model.Reminder
import app.hopcrumb.core.domain.model.ReminderId
import app.hopcrumb.core.domain.model.ReminderKind
import app.hopcrumb.core.domain.model.ReminderStatus
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.NotificationScheduler
import app.hopcrumb.core.domain.port.ReminderRepository
import app.hopcrumb.core.domain.port.SettingsRepository
import kotlinx.coroutines.flow.first

sealed interface DailyCheckInPlan {
    data class Scheduled(val reminder: Reminder) : DailyCheckInPlan
    data object Off : DailyCheckInPlan

    /**
     * Ignored 5 days in a row (AC-F9-7): the check-in was turned off. Show once: "I paused the daily check-in. Turn it
     * back on in Settings whenever you like." then call [PlanDailyCheckIn.acknowledgeAutoPause].
     */
    data object AutoPaused : DailyCheckInPlan
}

/**
 * Plans the daily check-in (AC-F9-6, AC-F9-7). Run when the setting or its time changes, on app open, after the
 * check-in fires, and after boot. The check-in is one reminder row with the fixed id [DAILY_CHECK_IN_ID], re-scheduled
 * for the next occurrence of the chosen time (a hand-picked time, so quiet hours do not move it). Notification copy
 * for this kind is the platform's fixed resource string, so title and body are passed empty.
 */
class PlanDailyCheckIn(
    private val settings: SettingsRepository,
    private val reminders: ReminderRepository,
    private val scheduler: NotificationScheduler,
    private val planner: ReminderPlanner,
    private val clock: Clock,
) {
    suspend operator fun invoke(): DailyCheckInPlan {
        val current = settings.settings.first()
        val existing = reminders.get(DAILY_CHECK_IN_ID)
        if (planner.shouldAutoPauseCheckIn(current)) {
            settings.update { it.copy(dailyCheckInEnabled = false) }
            cancelExisting(existing)
            return DailyCheckInPlan.AutoPaused
        }
        if (!current.dailyCheckInEnabled) {
            cancelExisting(existing)
            return if (current.dailyCheckInIgnoredDays >= ReminderPlanner.CHECK_IN_AUTO_OFF_DAYS) {
                DailyCheckInPlan.AutoPaused
            } else {
                DailyCheckInPlan.Off
            }
        }
        val now = clock.nowMs()
        val reminder = Reminder(
            id = DAILY_CHECK_IN_ID, kind = ReminderKind.DAILY_CHECK_IN, taskId = null,
            fireAt = planner.nextDailyCheckIn(now, current), status = ReminderStatus.SCHEDULED, snoozeCount = 0,
            createdAt = existing?.createdAt ?: now,
        )
        reminders.upsert(reminder)
        scheduler.schedule(reminder, title = "", body = "")
        return DailyCheckInPlan.Scheduled(reminder)
    }

    /**
     * Settings → Notifications (AC-F11-1) and the Home offer card (AC-F9-6): turns the check-in on or off, optionally at
     * a new time, resets the ignored count and plans it.
     */
    suspend fun setEnabled(enabled: Boolean, minuteOfDay: Int? = null): DailyCheckInPlan {
        settings.update {
            it.copy(
                dailyCheckInEnabled = enabled,
                dailyCheckInMinuteOfDay = minuteOfDay?.coerceIn(0, 24 * 60 - 1) ?: it.dailyCheckInMinuteOfDay,
                dailyCheckInIgnoredDays = 0,
            )
        }
        return invoke()
    }

    /** The auto-pause line was shown; resets the ignored count so it is not shown again. */
    suspend fun acknowledgeAutoPause() {
        settings.update { it.copy(dailyCheckInIgnoredDays = 0) }
    }

    private suspend fun cancelExisting(existing: Reminder?) {
        if (existing == null) return
        if (existing.status == ReminderStatus.SCHEDULED || existing.status == ReminderStatus.SNOOZED || existing.status == ReminderStatus.FIRED) {
            reminders.updateStatus(existing.id, ReminderStatus.CANCELLED)
            scheduler.cancel(existing.id)
        }
    }

    companion object {
        val DAILY_CHECK_IN_ID: ReminderId = ReminderId("daily-check-in")
    }
}
