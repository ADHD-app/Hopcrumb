package com.example.steps.ai.provider.apple

import org.koin.core.module.Module
import org.koin.dsl.module

/** Koin bindings of :ai:provider-apple; included by `iosModule` in :shared. */
val appleAiModule: Module = module {
    single { FoundationModelsProvider() }
}
