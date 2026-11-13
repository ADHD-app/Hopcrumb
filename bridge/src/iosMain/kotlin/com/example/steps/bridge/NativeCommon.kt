package com.example.steps.bridge

// Interfaces implemented in Swift (iosApp/iosApp/Bridges). Payloads are JSON strings (plan §12.3).
// Exported in the "Shared" framework so Swift sees these names unchanged.

/** Returned by every long-running bridge call; Kotlin calls cancel() when its collector is cancelled. */
interface NativeCancelHandle {
    fun cancel()
}

/** One-shot JSON result callback. */
interface NativeJsonListener {
    fun onResult(json: String)
}
