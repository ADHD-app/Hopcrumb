package app.hopcrumb.ai.core

import app.hopcrumb.core.domain.model.AiAction

/**
 * One fully rendered request (plan §6.2). [system] and [examples] are constant per action, so the prefix can be cached
 * by every tier (D-17); only [request] and [retry] change per request.
 *
 * Two render forms (plan §6.5.1):
 * - messages: [prefixMessages] + [requestMessages] (llama.cpp chat template),
 * - blocks: [prefixBlock] + [requestBlock] (Nano `promptPrefix` + suffix; Foundation Models instructions + prompt).
 */
data class PromptSpec(
    val action: AiAction,
    val outputKind: OutputKind,
    /** Constant per action. */
    val system: String,
    /** Constant per action: user turn → assistant turn. */
    val examples: List<Pair<String, String>>,
    /** The only part that changes per request. */
    val request: String,
    /** Attempt 2: previous reply + correction lines. */
    val retry: RetryTurn? = null,
    /** For GRAMMAR providers; per request (item counts). */
    val jsonSchema: String,
    val temperature: Float,
    val maxOutputTokens: Int,
    val localeTag: String,
) {
    /** System + examples (cacheable). */
    fun prefixMessages(): List<ChatMessage> = buildList {
        add(ChatMessage(ChatMessage.Role.SYSTEM, system))
        examples.forEach { (user, assistant) ->
            add(ChatMessage(ChatMessage.Role.USER, user))
            add(ChatMessage(ChatMessage.Role.ASSISTANT, assistant))
        }
    }

    /** Request (+ retry turns: the previous reply as the assistant, the corrections as the user). */
    fun requestMessages(): List<ChatMessage> = buildList {
        add(ChatMessage(ChatMessage.Role.USER, request))
        retry?.let {
            add(ChatMessage(ChatMessage.Role.ASSISTANT, it.previousReply))
            add(ChatMessage(ChatMessage.Role.USER, it.corrections))
        }
    }

    /** "## Instructions\n…\n## Example 1\nInput:\n…\nOutput:\n…". Byte-identical for every request of one action. */
    fun prefixBlock(): String = buildString {
        append("## Instructions\n").append(system)
        examples.forEachIndexed { i, (user, assistant) ->
            append("\n## Example ").append(i + 1)
            append("\nInput:\n").append(user)
            append("\nOutput:\n").append(assistant)
        }
    }

    /** "## Now do this one\n…" (+ the previous reply and the corrections on attempt 2). */
    fun requestBlock(): String = buildString {
        append("## Now do this one\n").append(request)
        retry?.let {
            append("\n## Your previous reply\n").append(it.previousReply)
            append("\n## Correction\n").append(it.corrections)
        }
    }
}
