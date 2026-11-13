package com.example.steps.ai.core

import com.example.steps.core.domain.model.AiFailure
import com.example.steps.core.domain.model.AiTier
import kotlinx.coroutines.flow.Flow

// Placeholder for plan §6.2. The :ai:core agent replaces this file with the full interfaces
// (AiCapability, PromptSpec, AiChunk, …). It exists so provider modules have a type to bind against.

/** One tier's text generator. Parsing, validation, retry and fallback live in :ai:core (D-14). */
interface AiProvider {
    val tier: AiTier
}

class AiProviderException(val failure: AiFailure, val detail: String? = null, cause: Throwable? = null) :
    Exception(detail, cause)
