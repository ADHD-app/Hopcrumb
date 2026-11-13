package app.hopcrumb.platform

import app.hopcrumb.core.domain.model.EpochMs
import app.hopcrumb.core.domain.port.Clock
import kotlin.time.Clock as KotlinClock

/** Wall clock in UTC milliseconds (kotlin.time, no opt-in needed with Kotlin 2.4). */
object SystemClock : Clock {
    override fun nowMs(): EpochMs = KotlinClock.System.now().toEpochMilliseconds()
}
