import ActivityKit
import SwiftUI
import Shared

/// Plan §6.8 channel D: iOS relaunches the app in the background when the helper download's background URLSession has
/// news (finished, failed). The completion handler goes to Kotlin, which calls it once the session delivered its events.
final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(
        _ application: UIApplication,
        handleEventsForBackgroundURLSession identifier: String,
        completionHandler: @escaping () -> Void
    ) {
        IosEntryKt.handleBackgroundDownloadEvents(identifier: identifier, completion: completionHandler)
    }
}

@main
struct iOSApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate

    init() {
        #if DEBUG
        let isDebug = true
        #else
        let isDebug = false
        #endif
        let versionName = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "0.0.0"
        // Swift bridges (Foundation Models, StoreKit, …) are constructed here and passed in as they land (plan §12.2).
        IosEntryKt.startShared(bridges: IosBridges(llm: FoundationModelsBridge()), isDebug: isDebug, versionName: versionName)
    }

    #if DEBUG
    /// Spike (docs/plans/FOCUS_LOCK_SCREEN.md §8 step 0): launch with `-liveActivitySpike` to show a hard-coded Live
    /// Activity and confirm the free team can sign and run the widget extension. Removed once the real bridge lands.
    @MainActor static func liveActivitySpikeIfAsked() {
        guard ProcessInfo.processInfo.arguments.contains("-liveActivitySpike") else { return }
        let now = Date()
        let state = FocusActivityAttributes.ContentState(
            taskId: "spike", stepId: "s1", stepText: "Put all visible trash in the bag", taskTitle: "Clean my room",
            showStepText: true, startedAt: now, endAt: now.addingTimeInterval(120), paused: false, remainingSec: 120,
            stepIndex: 1, stepCount: 4, stepsDone: 1
        )
        do {
            let activity = try Activity.request(
                attributes: FocusActivityAttributes(),
                content: ActivityContent(state: state, staleDate: state.endAt),
                pushType: nil
            )
            print("[spike] Live Activity started: \(activity.id), enabled=\(ActivityAuthorizationInfo().areActivitiesEnabled)")
        } catch {
            print("[spike] Live Activity failed: \(error)")
        }
    }
    #endif

    var body: some Scene {
        WindowGroup {
            ContentView()
                #if DEBUG
                .task { iOSApp.liveActivitySpikeIfAsked() }
                #endif
        }
    }
}
