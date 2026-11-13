package com.example.steps.ai.provider.mlkit

import org.koin.core.module.Module
import org.koin.dsl.module

/** Koin bindings of :ai:provider-mlkit; included by `platformAiModule` in androidApp/src/nano. */
val mlKitModule: Module = module {
    single { MlKitNanoProvider() }
}
