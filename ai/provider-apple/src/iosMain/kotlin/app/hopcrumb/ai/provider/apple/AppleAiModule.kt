package app.hopcrumb.ai.provider.apple

import app.hopcrumb.ai.core.AiProvider
import app.hopcrumb.bridge.NativeLlmBridge
import app.hopcrumb.core.domain.port.AppForegroundState
import org.koin.core.module.Module
import org.koin.dsl.bind
import org.koin.dsl.module

/**
 * Koin bindings of :ai:provider-apple; included by `iosModule` in :shared.
 *
 * The Swift [NativeLlmBridge] is optional: `iosModule` binds it when iosApp passes one in `IosBridges`
 * (`single<NativeLlmBridge> { bridge }`). Without it the provider reports UNKNOWN and PLATFORM is never chosen.
 */
val appleAiModule: Module = module {
    single {
        FoundationModelsProvider(
            bridge = getOrNull<NativeLlmBridge>(),
            allowList = get(),
            foreground = getOrNull<AppForegroundState>(),
        )
    } bind AiProvider::class
}
