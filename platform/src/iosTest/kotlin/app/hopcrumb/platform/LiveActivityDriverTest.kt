package app.hopcrumb.platform

import app.hopcrumb.bridge.NativeLiveActivityBridge
import app.hopcrumb.core.domain.port.FocusSurfaceState
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LiveActivityDriverTest {
    private val running = FocusSurfaceState(
        taskId = "t1", taskTitle = "Clean my room", stepText = "Grab one trash bag", stepIndex = 1, stepCount = 4,
        endAtMs = 1_763_200_300_000, paused = false, remainingSec = 300, stepId = "s2", startedAtMs = 1_763_200_000_000,
        plannedSec = 300, stepsDone = 1, showStepText = true, sessionId = "x", finishAtMs = 1_763_201_200_000,
    )

    private fun fields(json: String) = Json.parseToJsonElement(json).jsonObject

    @Test
    fun json_carriesTheContractFields() {
        val o = fields(LiveActivityJson.of(running))
        assertEquals(
            setOf("taskId", "stepId", "stepText", "taskTitle", "showStepText", "startedAtMs", "endAtMs", "paused", "remainingSec", "stepIndex", "stepCount", "stepsDone", "finishAtMs"),
            o.keys,
        )
        assertEquals("Grab one trash bag", o["stepText"]!!.jsonPrimitive.content)
        assertEquals(1_763_200_000_000, o["startedAtMs"]!!.jsonPrimitive.long)
        assertEquals(1_763_200_300_000, o["endAtMs"]!!.jsonPrimitive.long)
        assertEquals(4, o["stepCount"]!!.jsonPrimitive.int)
        assertFalse(o["paused"]!!.jsonPrimitive.boolean)
        assertEquals(1_763_201_200_000, o["finishAtMs"]!!.jsonPrimitive.long)
    }

    @Test
    fun settingOff_sendsNoStepOrTaskText() {
        val o = fields(LiveActivityJson.of(running.copy(showStepText = false)))
        assertEquals("", o["stepText"]!!.jsonPrimitive.content)
        assertEquals("", o["taskTitle"]!!.jsonPrimitive.content)
        assertFalse(o["showStepText"]!!.jsonPrimitive.boolean)
        assertEquals(0L, o["finishAtMs"]!!.jsonPrimitive.long, "no finish time with the step text hidden")
    }

    @Test
    fun paused_hasNoTimes_butKeepsTheRemaining() {
        val o = fields(LiveActivityJson.of(running.copy(paused = true, endAtMs = null, startedAtMs = null, remainingSec = 140)))
        assertTrue(o["paused"]!!.jsonPrimitive.boolean)
        assertEquals(0L, o["endAtMs"]!!.jsonPrimitive.long)
        assertEquals(140, o["remainingSec"]!!.jsonPrimitive.int)
    }

    @Test
    fun driver_forwardsInOrder_andANullBridgeIsANoOp() {
        val calls = mutableListOf<String>()
        val bridge = object : NativeLiveActivityBridge {
            override fun start(stateJson: String) { calls += "start" }
            override fun update(stateJson: String) { calls += "update" }
            override fun end() { calls += "end" }
        }
        LiveActivityDriver(bridge).run { start(running); update(running); end() }
        assertEquals(listOf("start", "update", "end"), calls)
        LiveActivityDriver(null).run { start(running); update(running); end() }
    }
}
