package app.hopcrumb.core.testing

import app.hopcrumb.core.domain.ai.AiEvent
import app.hopcrumb.core.domain.ai.AiRequest
import app.hopcrumb.core.domain.model.AiAction
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.StepSource
import app.hopcrumb.core.domain.port.StepWriter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Scripted [StepWriter]: each action replays its script ([script]); [delayMs] between events uses virtual time under
 * `runTest`. Every request is recorded in [requests]. Without a script an action completes with nothing.
 */
class FakeStepWriter(var delayMs: Long = 0L) : StepWriter {
    val requests = mutableListOf<AiRequest>()
    private val scripts = mutableMapOf<AiAction, List<AiEvent>>()

    fun script(action: AiAction, vararg events: AiEvent) { scripts[action] = events.toList() }

    override fun run(request: AiRequest): Flow<AiEvent> = flow {
        requests += request
        for (event in scripts[request.action].orEmpty()) {
            if (delayMs > 0) delay(delayMs)
            emit(event)
        }
    }

    companion object {
        fun steps(vararg texts: String, source: StepSource = StepSource.AI_PLATFORM, estimate: Int? = 2): Array<AiEvent> =
            texts.map { AiEvent.StepReady(it, estimate, source) }.toTypedArray()

        fun completed(tier: AiTier = AiTier.PLATFORM, fellBack: Boolean = false, templateName: String? = null) =
            AiEvent.Completed(tier, totalMs = 1_000, fellBack = fellBack, templateName = templateName)
    }
}
