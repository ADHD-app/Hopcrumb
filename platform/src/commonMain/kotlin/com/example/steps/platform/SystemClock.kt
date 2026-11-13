package com.example.steps.platform

import com.example.steps.core.domain.model.EpochMs
import com.example.steps.core.domain.port.Clock
import kotlin.time.Clock as KotlinClock

/** Wall clock in UTC milliseconds (kotlin.time, no opt-in needed with Kotlin 2.4). */
object SystemClock : Clock {
    override fun nowMs(): EpochMs = KotlinClock.System.now().toEpochMilliseconds()
}
