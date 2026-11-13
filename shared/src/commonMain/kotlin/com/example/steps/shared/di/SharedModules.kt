package com.example.steps.shared.di

import com.example.steps.ai.core.aiCoreModule
import com.example.steps.core.common.AppConfig
import com.example.steps.core.common.AppDispatchers
import com.example.steps.data.dataModule
import com.example.steps.feature.featureModule
import com.example.steps.platform.platformModule
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * The Koin graph shared by both platforms. Platform entry points add their own modules:
 * Android `androidAppModule` + `platformAiModule` (androidApp), iOS `iosModule(bridges)` (shared/iosMain).
 */
fun commonModules(config: AppConfig): List<Module> = listOf(
    appModule(config),
    platformModule,
    dataModule,
    aiCoreModule,
    localTierModule,
    featureModule,
)

private fun appModule(config: AppConfig): Module = module {
    single { config }
    single { AppDispatchers() }
}
