package com.example.steps.ai.core

import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Koin bindings of :ai:core (TieredStepWriter as StepWriter, AiStatusRepository, PromptCatalog, …).
 * Empty until the :ai:core agent lands; included by `commonModules()` in :shared.
 */
val aiCoreModule: Module = module {
}
