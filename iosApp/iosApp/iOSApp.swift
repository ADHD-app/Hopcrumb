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
        IosEntryKt.startShared(
            bridges: IosBridges(llm: FoundationModelsBridge(), liveActivity: LiveActivityBridge()),
            isDebug: isDebug,
            versionName: versionName
        )
        // Lock-screen buttons on the Focus Live Activity run here, in the app process (FocusActionIntent).
        FocusActionIntent.handler = { taskId, stepId, action in
            await withCheckedContinuation { continuation in
                IosEntryKt.handleFocusAction(taskId: taskId, stepId: stepId, action: action) { continuation.resume() }
            }
        }
        // Siri, Spotlight, the Control and Shortcuts open Brain dump here (CaptureIntents.swift).
        OpenBrainDumpIntent.handler = { text in
            await withCheckedContinuation { continuation in
                IosEntryKt.openBrainDump(text: text) { continuation.resume() }
            }
        }
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}
