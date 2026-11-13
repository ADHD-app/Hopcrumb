package app.hopcrumb.shared

import app.hopcrumb.ai.provider.apple.appleAiModule
import app.hopcrumb.bridge.NativeLlmBridge
import app.hopcrumb.core.common.AppConfig
import app.hopcrumb.core.common.ModelDelivery
import app.hopcrumb.shared.di.LOCAL_TIER_ENABLED
import app.hopcrumb.shared.di.commonModules
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Swift implementations of the `:bridge` interfaces, built in iOSApp.swift (plan §12.2).
 * Bridges are added here as they land (llm, modelDelivery, store, speech, liveActivity, widget, localLlm).
 */
class IosBridges(
    /** Foundation Models (`FoundationModelsBridge.swift`); null leaves the PLATFORM tier unavailable. */
    val llm: NativeLlmBridge? = null,
)

/** Called once from `iOSApp.init()`. */
fun startShared(bridges: IosBridges, isDebug: Boolean, versionName: String) {
    val config = AppConfig(
        isDebug = isDebug,
        versionName = versionName,
        includeNano = false,
        localTierEnabled = LOCAL_TIER_ENABLED,
        modelDelivery = ModelDelivery.APPLE_ASSET_PACK,
    )
    startKoin { modules(commonModules(config) + iosModule(bridges)) }
}

/** iOS-only bindings: the bridges and the Foundation Models provider. */
internal fun iosModule(bridges: IosBridges): Module = module {
    single { bridges }
    bridges.llm?.let { b -> single<NativeLlmBridge> { b } }
    includes(appleAiModule)
}
