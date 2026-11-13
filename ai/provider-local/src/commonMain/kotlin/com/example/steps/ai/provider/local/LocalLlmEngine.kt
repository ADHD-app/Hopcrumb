package com.example.steps.ai.provider.local

/**
 * LOCAL runtime boundary (plan §6.2, D-05). Every Llamatik call goes through this interface so the
 * llama.cpp contingency (§6.6.4) can replace it. Full signatures land with S1 / Phase 6.
 */
interface LocalLlmEngine {
    val isLoaded: Boolean
    suspend fun unload()
}
