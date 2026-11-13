package app.hopcrumb.shared.di

import app.hopcrumb.ai.core.aiCoreModule
import app.hopcrumb.core.common.AppConfig
import app.hopcrumb.core.common.AppDispatchers
import app.hopcrumb.data.dataModule
import app.hopcrumb.feature.featureModule
import app.hopcrumb.platform.platformModule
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
