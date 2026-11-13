package app.hopcrumb.shared

import app.hopcrumb.core.domain.model.DetailLevel
import app.hopcrumb.core.domain.model.Task
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.model.TaskStatus
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.TaskRepository
import kotlinx.coroutines.flow.first

/**
 * S0 PASS criterion: Home shows a row read from Room. Debug builds insert one task when the table is empty.
 * Remove when Phase 2 lands real task creation.
 */
internal suspend fun seedSkeletonRow(tasks: TaskRepository, clock: Clock) {
    if (tasks.observeTasks().first().isNotEmpty()) return
    val now = clock.nowMs()
    tasks.upsertTask(
        Task(
            id = TaskId("skeleton-seed"), title = "Room is working", notes = null, status = TaskStatus.INBOX,
            brainDumpId = null, detailLevel = DetailLevel.REGULAR, templateId = null,
            createdAt = now, updatedAt = now, lastTouchedAt = now, completedAt = null, archivedAt = null,
        ),
    )
}
