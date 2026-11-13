package app.hopcrumb.di

import app.hopcrumb.ai.provider.mlkit.mlKitModule
import org.koin.core.module.Module

/**
 * hopcrumb.includeNano=true: Gemini Nano (ML Kit) is in the build. [mlKitModule] binds `MlKitNanoProvider` as an
 * `AiProvider`, which `aiCoreModule` picks up with `getAll<AiProvider>()` as the Android PLATFORM tier.
 */
val platformAiModule: Module get() = mlKitModule
