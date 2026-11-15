package app.hopcrumb.core.common

import kotlin.test.Test
import kotlin.test.assertEquals

class BackgroundDownloadEventsTest {
    @Test
    fun handlerFirst_runsWhenTheSessionHasDeliveredItsEvents() {
        var calls = 0
        BackgroundDownloadEvents.handle { calls++ }
        assertEquals(0, calls)
        BackgroundDownloadEvents.eventsDelivered()
        assertEquals(1, calls)
        BackgroundDownloadEvents.eventsDelivered() // a later batch without a handler is remembered, not replayed
        BackgroundDownloadEvents.handle { calls++ }
        assertEquals(2, calls)
    }

    @Test
    fun eventsFirst_theHandlerRunsAtOnce_andOnlyOnce() {
        var calls = 0
        BackgroundDownloadEvents.eventsDelivered()
        BackgroundDownloadEvents.handle { calls++ }
        assertEquals(1, calls)
        BackgroundDownloadEvents.handle { calls++ }
        assertEquals(1, calls, "the next handler waits for the next batch")
        BackgroundDownloadEvents.eventsDelivered()
        assertEquals(2, calls)
    }
}
