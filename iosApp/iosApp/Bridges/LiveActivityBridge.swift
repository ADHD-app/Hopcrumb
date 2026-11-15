import ActivityKit
import Foundation
import Shared

/// Focus timer Live Activity (docs/plans/FOCUS_LOCK_SCREEN.md §7.2), driven from Kotlin `IosFocusTimerSurface`.
/// Decodes the `LiveActivityState` JSON; never throws into Kotlin (errors are only printed in Debug).
final class LiveActivityBridge: NSObject, NativeLiveActivityBridge {
    func start(stateJson: String) {
        guard let state = Self.decode(stateJson) else { return }
        Task { @MainActor in
            if let current = Activity<FocusActivityAttributes>.activities.first {
                await current.update(Self.content(state))
                return
            }
            guard ActivityAuthorizationInfo().areActivitiesEnabled else { return }
            do {
                _ = try Activity.request(attributes: FocusActivityAttributes(), content: Self.content(state), pushType: nil)
            } catch {
                Self.log("start failed: \(error)")
            }
        }
    }

    func update(stateJson: String) {
        guard let state = Self.decode(stateJson) else { return }
        Task { @MainActor in
            for activity in Activity<FocusActivityAttributes>.activities {
                await activity.update(Self.content(state))
            }
        }
    }

    func end() {
        Task { @MainActor in
            for activity in Activity<FocusActivityAttributes>.activities {
                await activity.end(nil, dismissalPolicy: .immediate)
            }
        }
    }

    /// Running: stale at the end time, so the lock screen switches to the calm overtime line on its own.
    private static func content(_ state: FocusActivityAttributes.ContentState) -> ActivityContent<FocusActivityAttributes.ContentState> {
        ActivityContent(state: state, staleDate: state.paused ? nil : state.endAt)
    }

    private struct Payload: Decodable {
        let taskId: String
        let stepId: String
        let stepText: String
        let taskTitle: String
        let showStepText: Bool
        let startedAtMs: Int64
        let endAtMs: Int64
        let paused: Bool
        let remainingSec: Int
        let stepIndex: Int
        let stepCount: Int
        let stepsDone: Int
        /// Optional so an older payload still decodes.
        let finishAtMs: Int64?
    }

    static func decode(_ json: String) -> FocusActivityAttributes.ContentState? {
        guard let data = json.data(using: .utf8), let p = try? JSONDecoder().decode(Payload.self, from: data) else {
            log("bad state JSON")
            return nil
        }
        let now = Date()
        let endAt = p.endAtMs > 0 ? Date(timeIntervalSince1970: Double(p.endAtMs) / 1000) : now.addingTimeInterval(Double(max(p.remainingSec, 0)))
        let startedAt = p.startedAtMs > 0 ? Date(timeIntervalSince1970: Double(p.startedAtMs) / 1000) : now
        return FocusActivityAttributes.ContentState(
            taskId: p.taskId, stepId: p.stepId, stepText: p.stepText, taskTitle: p.taskTitle, showStepText: p.showStepText,
            startedAt: min(startedAt, endAt), endAt: endAt, paused: p.paused, remainingSec: p.remainingSec,
            stepIndex: p.stepIndex, stepCount: p.stepCount, stepsDone: p.stepsDone,
            finishAt: (p.finishAtMs ?? 0) > 0 ? Date(timeIntervalSince1970: Double(p.finishAtMs!) / 1000) : nil
        )
    }

    private static func log(_ message: String) {
        #if DEBUG
        print("[LiveActivity] \(message)")
        #endif
    }
}
