package app.hopcrumb.core.domain.usecase

import app.hopcrumb.core.domain.logic.DumpRules
import app.hopcrumb.core.domain.model.BrainDump
import app.hopcrumb.core.domain.model.BrainDumpStatus
import app.hopcrumb.core.domain.model.InputMethod
import app.hopcrumb.core.domain.port.BrainDumpRepository
import app.hopcrumb.core.domain.port.Clock

/**
 * Saves the single DRAFT dump (AC-F2-3). The caller debounces (300 ms) and flushes when the screen stops. Text is
 * capped at 5,000 characters (AC-F2-2). A blank field discards an existing draft, so Home shows no "Unfinished dump".
 */
class SaveDumpDraft(
    private val dumps: BrainDumpRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(rawText: String, inputMethod: InputMethod = InputMethod.TYPED): BrainDump? {
        if (rawText.isBlank()) {
            dumps.getDraft()?.let { dumps.upsert(it.copy(status = BrainDumpStatus.DISCARDED)) }
            return null
        }
        return dumps.saveDraft(rawText.take(DumpRules.MAX_DUMP_CHARS), inputMethod, clock.nowMs())
    }
}
