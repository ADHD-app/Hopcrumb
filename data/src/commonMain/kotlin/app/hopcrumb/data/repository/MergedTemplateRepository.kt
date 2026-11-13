package app.hopcrumb.data.repository

import app.hopcrumb.core.domain.model.Template
import app.hopcrumb.core.domain.model.TemplateId
import app.hopcrumb.core.domain.model.TemplateOrigin
import app.hopcrumb.core.domain.port.TemplateRepository
import app.hopcrumb.data.db.AppDatabase
import app.hopcrumb.data.db.toDomain
import app.hopcrumb.data.db.toUserEntity
import app.hopcrumb.data.templates.BuiltInTemplates
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Built-in templates (Kotlin constants, free + Plus packs) followed by user templates (rows, oldest first).
 * Entitlement filtering of BUILT_IN_PLUS is the caller's job. Use counts are stored for user templates only;
 * built-ins always report 0.
 */
internal class MergedTemplateRepository(
    db: AppDatabase,
    private val builtIns: List<Template> = BuiltInTemplates.all,
) : TemplateRepository {
    private val dao = db.userTemplateDao()
    private val builtInById = builtIns.associateBy { it.id }

    override fun observeAll(): Flow<List<Template>> =
        dao.observeAll().map { rows -> builtIns + rows.map { it.toDomain() } }

    override suspend fun get(id: TemplateId): Template? = builtInById[id] ?: dao.get(id.value)?.toDomain()

    override suspend fun saveUserTemplate(template: Template) {
        require(template.id !in builtInById) { "Cannot overwrite built-in template ${template.id.value}" }
        dao.upsert(template.copy(origin = TemplateOrigin.USER, packId = null).toUserEntity())
    }

    override suspend fun deleteUserTemplate(id: TemplateId) = dao.delete(id.value)

    override suspend fun incrementUseCount(id: TemplateId) {
        if (id in builtInById) return
        dao.incrementUseCount(id.value)
    }
}
