package app.hopcrumb.data.repository

import app.hopcrumb.core.domain.model.Routine
import app.hopcrumb.core.domain.model.RoutineId
import app.hopcrumb.core.domain.port.RoutineRepository
import app.hopcrumb.data.db.AppDatabase
import app.hopcrumb.data.db.toDomain
import app.hopcrumb.data.db.toEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Routines (docs/plans/ROUTINES.md R1, schema v2). */
internal class RoomRoutineRepository(db: AppDatabase) : RoutineRepository {
    private val dao = db.routineDao()

    override fun observeActive(): Flow<List<Routine>> = dao.observeActive().map { rows -> rows.map { it.toDomain() } }
    override suspend fun getActive(): List<Routine> = dao.getActive().map { it.toDomain() }
    override suspend fun get(id: RoutineId): Routine? = dao.get(id.value)?.toDomain()
    override suspend fun getAll(): List<Routine> = dao.getAll().map { it.toDomain() }
    override suspend fun upsert(routine: Routine) = dao.upsert(routine.toEntity())
}
