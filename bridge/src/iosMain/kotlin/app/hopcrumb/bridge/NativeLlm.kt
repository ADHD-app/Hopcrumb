package app.hopcrumb.bridge

// Foundation Models bridge (plan §6.4.2, §12.3). Implemented by iosApp/iosApp/Bridges/FoundationModelsBridge.swift.
// Every payload is a JSON string; the Kotlin side decodes it with kotlinx.serialization (ignoreUnknownKeys = true).

/** Streaming listener. Swift calls it from arbitrary threads; exactly one of [onDone] / [onError] ends a request. */
interface NativeLlmListener {
    /** The whole partial JSON so far (guided generation, so well formed; the last item may be unfinished). */
    fun onSnapshot(json: String)

    /** The final JSON. */
    fun onDone(json: String)

    /**
     * [code]: `guardrailViolation`, `refusal`, `exceededContextWindowSize`, `rateLimited`, `concurrentRequests`,
     * `unsupportedLanguageOrLocale`, `assetsUnavailable`, `decodingFailure`, `unsupportedGuide`, `badRequest`, `other`.
     * Never called after Kotlin cancelled the request.
     */
    fun onError(code: String, message: String)
}

interface NativeLlmBridge {
    /**
     * `{"status":"available|deviceNotEligible|appleIntelligenceNotEnabled|modelNotReady|unsupportedLocale|unknown",
     *   "contextSize":4096,"os":"26.4"}`. Cheap and synchronous.
     */
    fun statusJson(localeTag: String): String

    /** Creates a session with these instructions and pre-warms it; the next [generate] with the same instructions uses it. */
    fun prewarm(instructions: String)

    /**
     * requestJson: `{"instructions":"…","prompt":"…","outputKind":"steps|smallerSteps|nudge|tasks",
     *                "temperature":0.4,"maxTokens":400,"localeTag":"en-US"}`.
     * Returns at once; results arrive on [listener]. [NativeCancelHandle.cancel] stops generation silently.
     */
    fun generate(requestJson: String, listener: NativeLlmListener): NativeCancelHandle
}
