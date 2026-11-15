package app.hopcrumb.platform

import app.hopcrumb.bridge.NativeLiveActivityBridge
import app.hopcrumb.core.domain.port.FocusSurfaceState
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The JSON the Swift `FocusActivityAttributes.ContentState` decodes (field names are the contract). */
internal object LiveActivityJson {
    fun of(state: FocusSurfaceState): String = buildJsonObject {
        put("taskId", state.taskId)
        put("stepId", state.stepId)
        put("stepText", if (state.showStepText) state.stepText else "")
        put("taskTitle", if (state.showStepText) state.taskTitle else "")
        put("showStepText", state.showStepText)
        put("startedAtMs", if (state.paused) 0L else state.startedAtMs ?: 0L)
        put("endAtMs", if (state.paused) 0L else state.endAtMs ?: 0L)
        put("paused", state.paused)
        put("remainingSec", state.remainingSec)
        put("stepIndex", state.stepIndex)
        put("stepCount", state.stepCount)
        put("stepsDone", state.stepsDone)
        // "Done around 4:35" (docs/plans/TIME_BLINDNESS.md §4.4); 0 = none. Never sent with the step text hidden.
        put("finishAtMs", if (state.showStepText && !state.paused) state.finishAtMs ?: 0L else 0L)
    }.toString()
}

/**
 * Drives the Live Activity through the Swift bridge. A null bridge (not wired, or Live Activities unsupported) makes
 * every call a no-op, so the end-of-step notification still works alone. With "Show the step on the lock screen"
 * off, no step or task text is sent to the activity at all.
 */
internal class LiveActivityDriver(private val bridge: NativeLiveActivityBridge?) {
    fun start(state: FocusSurfaceState) = bridge?.start(LiveActivityJson.of(state))
    fun update(state: FocusSurfaceState) = bridge?.update(LiveActivityJson.of(state))
    fun end() = bridge?.end()
}
