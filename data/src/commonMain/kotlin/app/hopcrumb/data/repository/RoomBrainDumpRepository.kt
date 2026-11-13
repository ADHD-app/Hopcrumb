package app.hopcrumb.data.repository

import androidx.room3.withWriteTransaction
import app.hopcrumb.core.domain.model.BrainDump
import app.hopcrumb.core.domain.model.BrainDumpId
import app.hopcrumb.core.domain.model.BrainDumpStatus
import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.model.InputMethod
import app.hopcrumb.core.domain.port.BrainDumpRepository
import app.hopcrumb.data.db.AppDatabase
import app.hopcrumb.data.db.toDomain
import app.hopcrumb.data.db.toEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** The dump draft (AC-F2-3) is the single `brain_dump` row with `status = DRAFT`. */
internal class RoomBrainDumpRepository(private val db: AppDatabase) : BrainDumpRepository {
    private val dao = db.brainDumpDao()

    override fun observeDraft(): Flow<BrainDump?> = dao.observeDraft().map { it?.toDomain() }

    override suspend fun getDraft(): BrainDump? = dao.getDraft()?.toDomain()

    @OptIn(ExperimentalUuidApi::class)
    override suspend fun saveDraft(rawText: String, inputMethod: InputMethod, at: EpochMs): BrainDump =
        db.withWriteTransaction {
            val existing = dao.getDraft()?.toDomain()
            val draft = existing?.copy(rawText = rawText, inputMethod = merge(existing.inputMethod, inputMethod))
                ?: BrainDump(
                    id = BrainDumpId(Uuid.random().toString()),
                    rawText = rawText,
                    inputMethod = inputMethod,
                    status = BrainDumpStatus.DRAFT,
                    splitMethod = null,
                    createdAt = at,
                    processedAt = null,
                )
            dao.upsert(draft.toEntity())
            dao.deleteOtherDrafts(keepId = draft.id.value)
            draft
        }

    override suspend fun upsert(dump: BrainDump) = db.withWriteTransaction {
        dao.upsert(dump.toEntity())
        if (dump.status == BrainDumpStatus.DRAFT) dao.deleteOtherDrafts(keepId = dump.id.value)
    }

    override suspend fun get(id: BrainDumpId): BrainDump? = dao.get(id.value)?.toDomain()

    override fun observeAll(): Flow<List<BrainDump>> = dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    /** The FK `task.brain_dump_id` is ON DELETE SET NULL, so the dump's tasks stay. */
    override suspend fun delete(id: BrainDumpId) = dao.delete(id.value)

    /** Typing into a voice draft (or the reverse) makes it MIXED. */
    private fun merge(old: InputMethod, new: InputMethod): InputMethod = if (old == new) old else InputMethod.MIXED
}
