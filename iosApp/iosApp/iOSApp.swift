import SwiftUI
import Shared

@main
struct iOSApp: App {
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

    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}
