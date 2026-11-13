package app.hopcrumb.core.testing

import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.port.Clock

/** Manually advanced clock. Fakes for every other port are added in Phase 1 item 7. */
class FakeClock(var now: EpochMs = 1_763_000_000_000L) : Clock {
    override fun nowMs(): EpochMs = now
    fun advanceBy(ms: Long) { now += ms }
}
