package app.hopcrumb.data.repository

import androidx.room3.withWriteTransaction
import app.hopcrumb.core.domain.model.FocusSession
import app.hopcrumb.core.domain.model.FocusSessionId
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.port.FocusSessionRepository
import app.hopcrumb.data.db.AppDatabase
import app.hopcrumb.data.db.toDomain
import app.hopcrumb.data.db.toEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** A session row plus its `step_run` rows, always written together in one transaction. */
internal class RoomFocusSessionRepository(private val db: AppDatabase) : FocusSessionRepository {
    private val dao = db.focusSessionDao()

    override fun observeActive(): Flow<FocusSession?> = dao.observeActive().map { it?.toDomain() }

    override fun observeActive(taskId: TaskId): Flow<FocusSession?> =
        dao.observeActiveForTask(taskId.value).map { it?.toDomain() }

    override suspend fun getActive(taskId: TaskId): FocusSession? = dao.getActiveForTask(taskId.value)?.toDomain()

    override suspend fun get(id: FocusSessionId): FocusSession? = dao.get(id.value)?.toDomain()

    override suspend fun upsert(session: FocusSession) = db.withWriteTransaction {
        dao.upsert(session.toEntity())
        dao.deleteRuns(session.id.value)
        if (session.stepRuns.isNotEmpty()) dao.insertRuns(session.stepRuns.map { it.toEntity(session.id) })
    }
}
