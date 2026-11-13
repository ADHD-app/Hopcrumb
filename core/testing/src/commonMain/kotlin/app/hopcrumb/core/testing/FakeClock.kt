package app.hopcrumb.core.testing

import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.port.Clock

/** Manually advanced clock. Default start: 2025-11-13T02:13:20Z (UTC). */
class FakeClock(var now: EpochMs = DEFAULT_START) : Clock {
    override fun nowMs(): EpochMs = now
    fun advanceBy(ms: Long) { now += ms }
    fun advanceSeconds(seconds: Long) = advanceBy(seconds * 1_000L)
    fun advanceMinutes(minutes: Long) = advanceBy(minutes * 60_000L)
    fun advanceDays(days: Long) = advanceBy(days * 86_400_000L)

    companion object {
        const val DEFAULT_START: EpochMs = 1_763_000_000_000L
    }
}
