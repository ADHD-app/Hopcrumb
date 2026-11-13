package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.ReminderPlanner
import app.hopcrumb.core.domain.model.ReminderKind
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.ReminderRepository
import kotlinx.coroutines.flow.first

/**
 * App-open reconciliation (plan §8.1): task nudges whose time passed while the app could not observe them end quietly
 * (`→ ENDED`, never "missed"). The daily check-in is re-planned by [PlanDailyCheckIn] instead. Returns how many ended.
 */
class ReconcileReminders(
    private val reminders: ReminderRepository,
    private val planner: ReminderPlanner,
    private val clock: Clock,
) {
    suspend operator fun invoke(): Int {
        val now = clock.nowMs()
        var ended = 0
        reminders.observeScheduled().first()
            .filter { it.kind == ReminderKind.TASK_NUDGE }
            .forEach { reminder ->
                planner.reconcile(reminder, now)?.let {
                    reminders.updateStatus(it.id, it.status)
                    ended++
                }
            }
        return ended
    }
}
