package app.hopcrumb.ai.provider.mlkit

import app.hopcrumb.ai.core.AiProviderException
import app.hopcrumb.ai.core.PromptSpec
import app.hopcrumb.core.domain.model.AiFailure

/**
 * ML Kit `GenAiException.ErrorCode` → [AiFailure] (plan §6.4.1). Matched on the numeric code, because the guide and
 * the reference disagree on names. Codes confirmed from `genai-common-1.0.0-beta5.aar` (`javap -constants`), except
 * 601 and 606, which the plan lists but the AAR does not name (kept as UNAVAILABLE).
 */
object NanoErrorMapping {
    const val UNKNOWN = 0
    const val REQUEST_PROCESSING_ERROR = 4
    const val CANCELLED = 7
    const val NOT_AVAILABLE = 8
    const val BUSY = 9
    const val RESPONSE_PROCESSING_ERROR = 11
    const val REQUEST_TOO_LARGE = 12
    const val RESPONSE_GENERATION_ERROR = 15
    const val NOT_SUPPORTED = 16
    const val PER_APP_BATTERY_USE_QUOTA_EXCEEDED = 27
    const val BACKGROUND_USE_BLOCKED = 30
    const val NOT_ENOUGH_DISK_SPACE = 501
    const val UNNAMED_601 = 601
    const val NEEDS_SYSTEM_UPDATE = 604
    const val UNNAMED_606 = 606
    const val REQUEST_TOO_SMALL = -100
    const val AICORE_INCOMPATIBLE = -101
    const val CACHE_PROCESSING_ERROR = -103

    data class Mapped(val failure: AiFailure, val isQuota: Boolean = false)

    fun map(code: Int): Mapped = when (code) {
        BUSY -> Mapped(AiFailure.BUSY_OR_QUOTA, isQuota = false) // backoff 0.5 s, 1 s, 2 s
        PER_APP_BATTERY_USE_QUOTA_EXCEEDED -> Mapped(AiFailure.BUSY_OR_QUOTA, isQuota = true) // pause PLATFORM 60 min
        BACKGROUND_USE_BLOCKED -> Mapped(AiFailure.NOT_FOREGROUND)
        REQUEST_PROCESSING_ERROR, RESPONSE_PROCESSING_ERROR, RESPONSE_GENERATION_ERROR -> Mapped(AiFailure.BLOCKED)
        NOT_AVAILABLE, NOT_SUPPORTED, NOT_ENOUGH_DISK_SPACE, NEEDS_SYSTEM_UPDATE, AICORE_INCOMPATIBLE,
        UNNAMED_601, UNNAMED_606,
        -> Mapped(AiFailure.UNAVAILABLE)
        CANCELLED -> Mapped(AiFailure.CANCELLED)
        else -> Mapped(AiFailure.UNKNOWN) // REQUEST_TOO_LARGE, REQUEST_TOO_SMALL, CACHE_PROCESSING_ERROR, …
    }

    fun toException(e: NanoError): AiProviderException {
        val m = map(e.code)
        return AiProviderException(m.failure, "ML Kit ${e.code}: ${e.message}", e, isQuota = m.isQuota)
    }
}

/** ML Kit `FeatureStatus` int → the constant name that `PlatformStatusMapping.fromAndroid` reads. */
object NanoStatusMapping {
    fun featureStatusName(status: Int): String? = when (status) {
        0 -> "UNAVAILABLE"
        1 -> "DOWNLOADABLE"
        2 -> "DOWNLOADING"
        3 -> "AVAILABLE"
        else -> null
    }
}

/**
 * D-15 / D-16 request assembly: one block, no `SystemInstruction`. With prefix caching the constant prefix block goes
 * into `promptPrefix` (byte-identical for every request of one action, so AICore can reuse it) and the text is the
 * request block only; without it the text is prefix + "\n" + request.
 */
object NanoPromptAssembly {
    fun build(spec: PromptSpec, usePrefixCache: Boolean): NanoRequest {
        val prefix = spec.prefixBlock()
        val request = spec.requestBlock()
        return NanoRequest(
            text = if (usePrefixCache) request else prefix + "\n" + request,
            promptPrefix = if (usePrefixCache) prefix else null,
            temperature = spec.temperature,
            maxOutputTokens = spec.maxOutputTokens,
            candidateCount = 1,
        )
    }

    /** Download progress → percent for "Set it up" (0 until the total is known; 100 only on completion). */
    fun percent(downloaded: Long, total: Long): Int =
        if (total <= 0L) 0 else ((downloaded.coerceAtLeast(0L) * 100) / total).toInt().coerceIn(0, 99)
}
