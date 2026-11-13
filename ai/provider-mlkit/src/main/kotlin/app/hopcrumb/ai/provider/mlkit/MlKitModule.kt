package app.hopcrumb.ai.provider.mlkit

import app.hopcrumb.ai.core.AiProvider
import app.hopcrumb.core.common.AppConfig
import app.hopcrumb.core.domain.port.AppForegroundState
import com.google.mlkit.genai.prompt.Generation
import org.koin.core.module.Module
import org.koin.dsl.bind
import org.koin.dsl.module

/**
 * Koin bindings of :ai:provider-mlkit; included by `platformAiModule` in androidApp/src/nano (hopcrumb.includeNano=true).
 * `aiCoreModule` collects the provider with `getAll<AiProvider>()`.
 *
 * Uses from other modules: `ModelAllowList` (`:ai:core`), and when bound `AppForegroundState` (`:platform`) and
 * `AppConfig` (debug logging of the base model name and token limit).
 */
val mlKitModule: Module = module {
    single {
        MlKitNanoProvider(
            // Default configuration = ModelReleaseStage.STABLE. Never PREVIEW (plan §6.4.1).
            modelFactory = { MlKitNanoModel(Generation.getClient()) },
            allowList = get(),
            foreground = getOrNull<AppForegroundState>(),
            isDebug = getOrNull<AppConfig>()?.isDebug ?: false,
        )
    } bind AiProvider::class
}
