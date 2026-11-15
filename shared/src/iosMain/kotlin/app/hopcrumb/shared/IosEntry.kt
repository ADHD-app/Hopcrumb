package app.hopcrumb.shared

import app.hopcrumb.ai.provider.apple.appleAiModule
import app.hopcrumb.bridge.NativeLlmBridge
import app.hopcrumb.core.common.AppConfig
import app.hopcrumb.core.common.BackgroundDownloadEvents
import app.hopcrumb.core.common.ModelDelivery
import app.hopcrumb.shared.di.LOCAL_TIER_ENABLED
import app.hopcrumb.shared.di.commonModules
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.dsl.module
import platform.Foundation.NSBundle

/**
 * Swift implementations of the `:bridge` interfaces, built in iOSApp.swift (plan §12.2).
 * Bridges are added here as they land (llm, modelDelivery, store, speech, liveActivity, widget, localLlm).
 */
class IosBridges(
    /** Foundation Models (`FoundationModelsBridge.swift`); null leaves the PLATFORM tier unavailable. */
    val llm: NativeLlmBridge? = null,
)

/**
 * Folder URL of the model files (plan §6.8 channel D, the owner's bucket), from Info.plist `HopcrumbModelBaseURL`, which
 * the build setting `HOPCRUMB_MODEL_BASE_URL` fills (empty by default; e.g. `xcodebuild … HOPCRUMB_MODEL_BASE_URL=https://…`).
 * Empty: a debug build side-loads, a release build offers no helper download. Keep it equal to Android's
 * `hopcrumb.modelBaseUrl`.
 */
private fun iosModelBaseUrl(): String? =
    (NSBundle.mainBundle.objectForInfoDictionaryKey("HopcrumbModelBaseURL") as? String)?.trim()?.takeIf { it.isNotEmpty() }

/**
 * From the AppDelegate's `application(_:handleEventsForBackgroundURLSession:completionHandler:)`: iOS relaunched the app
 * for the helper download's background session; [completion] runs once the session has delivered its events.
 */
fun handleBackgroundDownloadEvents(identifier: String, completion: () -> Unit) {
    if (identifier.endsWith(".helper-download")) BackgroundDownloadEvents.handle(completion) else completion()
}

/** Called once from `iOSApp.init()`. */
fun startShared(bridges: IosBridges, isDebug: Boolean, versionName: String) {
    val config = AppConfig(
        isDebug = isDebug,
        versionName = versionName,
        includeNano = false,
        localTierEnabled = LOCAL_TIER_ENABLED,
        // Background Assets (S5b) needs a paid Apple account; the HTTP channel needs only the bucket URL.
        modelDelivery = ModelDelivery.HTTP,
        modelBaseUrl = iosModelBaseUrl(),
    )
    startKoin { modules(commonModules(config) + iosModule(bridges)) }
}

/** iOS-only bindings: the bridges and the Foundation Models provider. */
internal fun iosModule(bridges: IosBridges): Module = module {
    single { bridges }
    bridges.llm?.let { b -> single<NativeLlmBridge> { b } }
    includes(appleAiModule)
}
