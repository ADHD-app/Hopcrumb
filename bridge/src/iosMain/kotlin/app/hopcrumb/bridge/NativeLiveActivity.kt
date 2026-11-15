package app.hopcrumb.bridge

/**
 * The Focus timer's Live Activity (docs/plans/FOCUS_LOCK_SCREEN.md §7, plan §12.3), implemented in Swift by
 * `LiveActivityBridge.swift` with ActivityKit. [stateJson] is the `LiveActivityState` JSON built in `:platform`:
 * `{"taskId","stepId","stepText","taskTitle","showStepText","startedAtMs","endAtMs","paused","remainingSec",
 *   "stepIndex","stepCount","stepsDone"}` (times in epoch milliseconds; `startedAtMs`/`endAtMs` are 0 while paused).
 * Every call returns at once; errors are logged on the Swift side, never thrown into Kotlin.
 */
interface NativeLiveActivityBridge {
    /** Starts the activity, or updates the running one. Only works while the app is in the foreground. */
    fun start(stateJson: String)

    /** Updates the running activity; does nothing when none runs. */
    fun update(stateJson: String)

    /** Ends the activity at once. */
    fun end()
}
