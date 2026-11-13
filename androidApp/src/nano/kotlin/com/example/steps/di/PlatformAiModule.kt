package com.example.steps.di

import com.example.steps.ai.provider.mlkit.mlKitModule
import org.koin.core.module.Module

/** steps.includeNano=true: Gemini Nano (ML Kit) is in the build. */
val platformAiModule: Module get() = mlKitModule
