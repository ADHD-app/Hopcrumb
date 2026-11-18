package app.hopcrumb.core.domain.port

/**
 * OPTIONAL port for phrasing the "Why this?" line of the What now card with the existing on-device model.
 *
 * The recommendation itself is deterministic and NEVER waits on this: the Home view model fires [phrase] in a
 * background coroutine and fills the line only if a short string comes back. With no binding (the default in this
 * build) the card shows only the fixed, explainable reason from Compose resources.
 *
 * Implementation must be on-device only and must never log, store or transmit the [input].
 */
interface WhatNowRationale {
    /** A single short, gentle sentence; null when the model is unavailable or returns nothing usable. */
    suspend fun phrase(input: RationaleInput): String?
}

/** Minimal, non-identifying context handed to [WhatNowRationale]. */
data class RationaleInput(
    val taskTitle: String,
    /** Stable reason key (e.g. the `WhatNowReason.name`), not user-facing prose. */
    val reasonKey: String,
    /** `LOW`, `MEDIUM`, `HIGH`, or `NONE` when there is no check-in. */
    val energyKey: String,
)
