package com.example.steps.di

import org.koin.core.module.Module
import org.koin.dsl.module

/** steps.includeNano=false: no PLATFORM tier on Android, no ML Kit in the APK. */
val platformAiModule: Module = module { }
