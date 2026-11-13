package app.hopcrumb.ai.provider.mlkit

import app.hopcrumb.ai.core.AiProvider
import app.hopcrumb.core.domain.model.AiTier

/** PLATFORM tier on Android: Gemini Nano through ML Kit `genai-prompt`. Stub until S2 / Phase 5. */
class MlKitNanoProvider : AiProvider {
    override val tier: AiTier = AiTier.PLATFORM
}
