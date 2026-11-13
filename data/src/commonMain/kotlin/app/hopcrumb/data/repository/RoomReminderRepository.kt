package app.hopcrumb.data.repository

import app.hopcrumb.core.domain.model.Reminder
import app.hopcrumb.core.domain.model.ReminderId
import app.hopcrumb.core.domain.model.ReminderStatus
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.ReminderRepository
import app.hopcrumb.data.db.AppDatabase
import app.hopcrumb.data.db.toDomain
import app.hopcrumb.data.db.toEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Scheduled = SCHEDULED or SNOOZED (waiting to fire). The active nudge of a task is its TASK_NUDGE that is SCHEDULED,
 * SNOOZED or FIRED (fired but not yet acted on, so a completed task can still cancel its notification).
 */
internal class RoomReminderRepository(db: AppDatabase) : ReminderRepository {
    private val dao = db.reminderDao()

    override fun observeScheduled(): Flow<List<Reminder>> = dao.observeScheduled().map { rows -> rows.map { it.toDomain() } }

    override fun observeForTask(taskId: TaskId): Flow<Reminder?> =
        dao.observeActiveForTask(taskId.value).map { it?.toDomain() }

    override suspend fun get(id: ReminderId): Reminder? = dao.get(id.value)?.toDomain()

    override suspend fun upsert(reminder: Reminder) = dao.upsert(reminder.toEntity())

    override suspend fun updateStatus(id: ReminderId, status: ReminderStatus) = dao.updateStatus(id.value, status.name)

    /** SCHEDULED, SNOOZED and FIRED reminders of the task become CANCELLED. */
    override suspend fun cancelForTask(taskId: TaskId) = dao.cancelOpenForTask(taskId.value)

    override suspend fun delete(id: ReminderId) = dao.delete(id.value)
}
