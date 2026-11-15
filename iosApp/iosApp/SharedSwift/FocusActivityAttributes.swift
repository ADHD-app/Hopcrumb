import ActivityKit
import Foundation

/// The Focus Live Activity's data (docs/plans/FOCUS_LOCK_SCREEN.md §7.2). Compiled into both the app and the
/// HopcrumbWidgets extension; the extension links nothing from Kotlin and needs no App Group, so everything it shows
/// travels in [ContentState]. Field names match the Kotlin `LiveActivityState` JSON.
struct FocusActivityAttributes: ActivityAttributes {
    struct ContentState: Codable, Hashable {
        var taskId: String
        var stepId: String
        var stepText: String
        var taskTitle: String
        var showStepText: Bool
        var startedAt: Date
        var endAt: Date
        var paused: Bool
        var remainingSec: Int
        var stepIndex: Int
        var stepCount: Int
        var stepsDone: Int
        /// "Done around 4:35" for the whole task (docs/plans/TIME_BLINDNESS.md §4.4); nil hides the line.
        var finishAt: Date?
    }
}
