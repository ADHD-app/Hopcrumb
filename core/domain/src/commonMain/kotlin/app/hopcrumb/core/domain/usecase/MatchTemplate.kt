package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.TemplateMatching
import app.hopcrumb.core.domain.model.Template
import app.hopcrumb.core.domain.model.TemplateOrigin
import app.hopcrumb.core.domain.port.PurchaseRepository
import app.hopcrumb.core.domain.port.TemplateRepository
import kotlinx.coroutines.flow.first

/**
 * NONE-tier template match (AC-F4-6, 05 §2.4): most keyword hits wins, ties go to the earlier template in the
 * repository's order (built-ins in table order, then user templates), no hit → Generic starter. Plus templates are
 * considered only with the Plus entitlement. Null only when no template exists at all.
 */
class MatchTemplate(
    private val templates: TemplateRepository,
    private val purchases: PurchaseRepository,
) {
    suspend operator fun invoke(title: String): Template? {
        val plus = purchases.entitlement.value.plus
        val candidates = templates.observeAll().first().filter { plus || it.origin != TemplateOrigin.BUILT_IN_PLUS }
        return TemplateMatching.best(title, candidates)
    }
}
