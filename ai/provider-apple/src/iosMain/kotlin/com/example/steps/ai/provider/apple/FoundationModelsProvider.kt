package com.example.steps.ai.provider.apple

import com.example.steps.ai.core.AiProvider
import com.example.steps.core.domain.model.AiTier

/** PLATFORM tier on iOS through the Swift Foundation Models bridge. Stub until S3 / Phase 12. */
class FoundationModelsProvider : AiProvider {
    override val tier: AiTier = AiTier.PLATFORM
}
