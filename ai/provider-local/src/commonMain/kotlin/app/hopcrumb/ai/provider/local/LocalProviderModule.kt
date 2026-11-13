package app.hopcrumb.ai.provider.local

import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Koin bindings of :ai:provider-local (LocalLlmProvider, ModelManager, ModelDelivery, LocalModelController).
 * Included only through `localTierModule` in :shared (src/localOn) when hopcrumb.localTierEnabled=true.
 */
val localProviderModule: Module = module {
    single<LocalLlmEngine> { LlamatikEngine() }
}
