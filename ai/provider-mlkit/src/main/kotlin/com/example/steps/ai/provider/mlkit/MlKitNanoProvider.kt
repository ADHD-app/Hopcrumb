package com.example.steps.ai.provider.mlkit

import com.example.steps.ai.core.AiProvider
import com.example.steps.core.domain.model.AiTier

/** PLATFORM tier on Android: Gemini Nano through ML Kit `genai-prompt`. Stub until S2 / Phase 5. */
class MlKitNanoProvider : AiProvider {
    override val tier: AiTier = AiTier.PLATFORM
}
