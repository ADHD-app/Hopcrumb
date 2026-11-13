package com.example.steps.shared

import com.example.steps.ai.provider.apple.appleAiModule
import com.example.steps.core.common.AppConfig
import com.example.steps.core.common.ModelDelivery
import com.example.steps.shared.di.LOCAL_TIER_ENABLED
import com.example.steps.shared.di.commonModules
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Swift implementations of the `:bridge` interfaces, built in iOSApp.swift (plan §12.2).
 * Bridges are added here as they land (llm, modelDelivery, store, speech, liveActivity, widget, localLlm).
 */
class IosBridges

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
    includes(appleAiModule)
}
