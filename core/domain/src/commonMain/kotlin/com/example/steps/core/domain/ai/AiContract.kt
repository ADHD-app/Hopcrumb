package com.example.steps.core.domain.ai

import com.example.steps.core.domain.model.AiAction
import com.example.steps.core.domain.model.AiFailure
import com.example.steps.core.domain.model.AiTier
import com.example.steps.core.domain.model.DetailLevel
import com.example.steps.core.domain.model.StepSource

// AI contract (transient). Plan §5.1 / 05 §4 with the D-29 additions.

data class AiRequest(
    val action: AiAction,
    val taskTitle: String?,
    val taskNotes: String?,
    val detail: DetailLevel?,
    val stepText: String?,
    val prevStepText: String?,
    val nextStepText: String?,
    val dumpText: String?,
    /** True when the user already started step 1 of an earlier attempt. */
    val keepFirstStep: Boolean = false,
)

sealed interface AiEvent {
    /** WAKING_UP ("Waking up the helper…"), WRITING, STILL_WRITING (after 10 s). */
    data class Stage(val kind: StageKind) : AiEvent
    data class StepReady(val text: String, val estimateMin: Int?, val source: StepSource) : AiEvent
    data class TaskTitleReady(val title: String) : AiEvent
    data class NudgeReady(val text: String) : AiEvent

    /** A failed attempt's steps must be removed from the screen. */
    data class Restarted(val keepFirst: Boolean) : AiEvent
    data class Completed(val tier: AiTier, val totalMs: Long, val fellBack: Boolean, val templateName: String?) : AiEvent

    /** Only MAKE_SMALLER and CANCELLED / NOT_FOREGROUND reach the UI. */
    data class Failed(val reason: AiFailure) : AiEvent
}

enum class StageKind { WAKING_UP, WRITING, STILL_WRITING }
