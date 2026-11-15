import ActivityKit
import AppIntents
import Foundation

/// A button on the Focus Live Activity: Done, +5 min, Pause, Resume (docs/plans/FOCUS_LOCK_SCREEN.md §7.2).
/// Compiled into both targets so the widget can draw `Button(intent:)`; a `LiveActivityIntent` always runs in the
/// **app** process (iOS launches it in the background if needed), where `iOSApp` sets [handler] to the Kotlin entry
/// point. In the extension [handler] stays nil and nothing runs.
struct FocusActionIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = "Focus timer action"
    static var isDiscoverable: Bool = false

    /// Set by the app at launch: `(taskId, stepId, action) async`.
    nonisolated(unsafe) static var handler: ((String, String, String) async -> Void)?

    @Parameter(title: "Task") var taskId: String
    @Parameter(title: "Step") var stepId: String
    @Parameter(title: "Action") var action: String

    init() {}

    init(taskId: String, stepId: String, action: String) {
        self.taskId = taskId
        self.stepId = stepId
        self.action = action
    }

    func perform() async throws -> some IntentResult {
        await Self.handler?(taskId, stepId, action)
        return .result()
    }
}
