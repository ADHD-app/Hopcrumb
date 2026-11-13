package app.hopcrumb.ai.provider.local

import app.hopcrumb.ai.core.ChatMessage
import app.hopcrumb.ai.core.PromptSpec

internal val ChatMessage.Role.wireName: String
    get() = when (this) {
        ChatMessage.Role.SYSTEM -> "system"
        ChatMessage.Role.USER -> "user"
        ChatMessage.Role.ASSISTANT -> "assistant"
    }

/** Prompt text helpers for engines (pure, tested). */
object PromptRendering {
    /** BOS texts some GGUF templates emit; llama.cpp tokenizes with add_bos = true, so a textual one would double it. */
    private val BOS_TEXTS = listOf("<|startoftext|>", "<|begin_of_text|>", "<s>")

    /** ChatML, used only when a GGUF has no embedded template (both manifest families are ChatML-like). */
    fun chatMl(messages: List<ChatMessage>): String = buildString {
        messages.forEach { m -> append("<|im_start|>").append(m.role.wireName).append('\n').append(m.text).append("<|im_end|>\n") }
        append("<|im_start|>assistant\n")
    }

    fun stripLeadingBos(prompt: String): String {
        val bos = BOS_TEXTS.firstOrNull { prompt.startsWith(it) } ?: return prompt
        return prompt.removePrefix(bos)
    }
}

/**
 * [PromptSpec] → [EngineRequest] for one manifest entry (plan §6.6.1–6.6.3):
 * - [PromptVariant.COMPACT] keeps the instructions and the first example only (about 450 tokens for prompt A).
 * - [PromptStyle.SINGLE_BLOCK] sends prefix block + request block as one user turn.
 * - [ModelManifestEntry.userTurnSuffix] ("/no_think" for Qwen3) is appended to the last user turn.
 * - Temperature: the entry's vendor value (LFM2.5: 0.1) or the spec's when the entry has none; halved on attempt 2,
 *   because Llamatik 2.2.2 has a fixed seed (a "new seed" retry is not possible).
 */
object LocalRequestBuilder {
    fun build(spec: PromptSpec, entry: ModelManifestEntry): EngineRequest {
        val variantSpec = when (entry.promptVariant) {
            PromptVariant.FULL -> spec
            PromptVariant.COMPACT -> spec.copy(examples = spec.examples.take(1))
        }
        val (prefix, turn) = when (entry.promptStyle) {
            PromptStyle.MESSAGES -> variantSpec.prefixMessages() to variantSpec.requestMessages()
            PromptStyle.SINGLE_BLOCK -> emptyList<ChatMessage>() to listOf(
                ChatMessage(ChatMessage.Role.USER, variantSpec.prefixBlock() + "\n" + variantSpec.requestBlock()),
            )
        }
        val baseTemperature = entry.sampling.temperature ?: spec.temperature
        return EngineRequest(
            prefix = prefix,
            turn = appendSuffix(turn, entry.userTurnSuffix),
            constraint = OutputConstraint.JsonSchema(spec.jsonSchema),
            temperature = if (spec.retry == null) baseTemperature else baseTemperature / 2f,
            sampling = entry.sampling,
            seed = if (spec.retry == null) 0 else 1,
            maxTokens = spec.maxOutputTokens,
        )
    }

    private fun appendSuffix(turn: List<ChatMessage>, suffix: String?): List<ChatMessage> {
        if (suffix.isNullOrEmpty()) return turn
        val last = turn.indexOfLast { it.role == ChatMessage.Role.USER }
        if (last < 0) return turn
        return turn.mapIndexed { i, m -> if (i == last) m.copy(text = m.text + " " + suffix) else m }
    }
}
