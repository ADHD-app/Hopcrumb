package app.hopcrumb.shared

import app.hopcrumb.ai.provider.apple.appleAiModule
import app.hopcrumb.bridge.NativeLiveActivityBridge
import app.hopcrumb.bridge.NativeLlmBridge
import app.hopcrumb.core.common.Log
import app.hopcrumb.core.domain.model.StepId
import app.hopcrumb.core.domain.model.TaskId
import app.hopcrumb.core.domain.usecase.FocusRemoteAction
import app.hopcrumb.core.domain.usecase.FocusRemoteControl
import app.hopcrumb.platform.PlatformScope
import app.hopcrumb.platform.LaunchTarget
import app.hopcrumb.platform.PendingNavigation
import app.hopcrumb.core.domain.usecase.AddToDumpDraft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatformTools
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
    /** Focus timer Live Activity (`LiveActivityBridge.swift`); null leaves only the end-of-step notification. */
    val liveActivity: NativeLiveActivityBridge? = null,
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

/**
 * A lock-screen button on the Focus Live Activity (`FocusActionIntent.swift`, a `LiveActivityIntent` that runs in the
 * app process, launching it in the background if needed). [action] is a [FocusRemoteAction] name. [completion] runs
 * when the action has been applied and the activity redrawn; the intent awaits it.
 */
fun handleFocusAction(taskId: String, stepId: String, action: String, completion: () -> Unit) {
    val koin = KoinPlatformTools.defaultContext().getOrNull()
    val remote = FocusRemoteAction.entries.firstOrNull { it.name == action }
    if (koin == null || remote == null || taskId.isBlank()) return completion()
    koin.get<PlatformScope>().scope.launch {
        try {
            koin.get<FocusRemoteControl>()(TaskId(taskId), stepId.takeIf { it.isNotBlank() }?.let(::StepId), remote)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.tag("FocusAction").w(e) { "lock-screen action failed" }
        } finally {
            completion()
        }
    }
}

/**
 * Siri, Spotlight, the Control Center control or a Shortcut (`CaptureIntents.swift`, docs/plans/WIDGETS.md W4–W5):
 * [text], when given, joins the end of the brain-dump draft; then Brain dump opens with the keyboard up. Nothing is
 * processed (AC-V2-4-3). [completion] runs once the navigation is posted.
 */
fun openBrainDump(text: String?, completion: () -> Unit) {
    val koin = KoinPlatformTools.defaultContext().getOrNull() ?: return completion()
    koin.get<PlatformScope>().scope.launch {
        try {
            if (!text.isNullOrBlank()) koin.get<AddToDumpDraft>()(text)
            koin.get<PendingNavigation>().post(LaunchTarget.BrainDump)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.tag("Capture").w(e) { "open brain dump failed" }
        } finally {
            completion()
        }
    }
}

/** Called from `iOSApp.init()`. Idempotent: a relaunch for a Live Activity button may reach it twice. */
fun startShared(bridges: IosBridges, isDebug: Boolean, versionName: String) {
    if (KoinPlatformTools.defaultContext().getOrNull() != null) return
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
    bridges.liveActivity?.let { b -> single<NativeLiveActivityBridge> { b } }
    includes(appleAiModule)
}
