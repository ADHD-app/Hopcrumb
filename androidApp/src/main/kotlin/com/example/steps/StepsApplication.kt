package com.example.steps

import android.app.Application
import com.example.steps.core.common.AppConfig
import com.example.steps.core.common.ModelDelivery
import com.example.steps.di.androidAppModule
import com.example.steps.di.platformAiModule
import com.example.steps.shared.di.commonModules
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class StepsApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val config = AppConfig(
            isDebug = BuildConfig.DEBUG,
            versionName = BuildConfig.VERSION_NAME,
            includeNano = BuildConfig.INCLUDE_NANO,
            localTierEnabled = BuildConfig.LOCAL_TIER_ENABLED,
            modelDelivery = ModelDelivery.fromGradleValue(BuildConfig.MODEL_DELIVERY),
        )
        startKoin {
            androidContext(this@StepsApplication)
            modules(commonModules(config) + androidAppModule + platformAiModule)
        }
    }
}
