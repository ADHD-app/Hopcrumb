package app.hopcrumb.di

import app.hopcrumb.ai.provider.mlkit.mlKitModule
import org.koin.core.module.Module

/** hopcrumb.includeNano=true: Gemini Nano (ML Kit) is in the build. */
val platformAiModule: Module get() = mlKitModule
