package app.hopcrumb.ai.provider.apple

import app.hopcrumb.ai.core.AiProvider
import app.hopcrumb.core.domain.model.AiTier

/** PLATFORM tier on iOS through the Swift Foundation Models bridge. Stub until S3 / Phase 12. */
class FoundationModelsProvider : AiProvider {
    override val tier: AiTier = AiTier.PLATFORM
}
