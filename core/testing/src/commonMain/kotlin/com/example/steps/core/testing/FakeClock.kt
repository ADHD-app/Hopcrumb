package com.example.steps.core.testing

import com.example.steps.core.domain.model.EpochMs
import com.example.steps.core.domain.port.Clock

/** Manually advanced clock. Fakes for every other port are added in Phase 1 item 7. */
class FakeClock(var now: EpochMs = 1_763_000_000_000L) : Clock {
    override fun nowMs(): EpochMs = now
    fun advanceBy(ms: Long) { now += ms }
}
