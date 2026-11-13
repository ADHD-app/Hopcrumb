package app.hopcrumb

import android.app.Application
import app.hopcrumb.core.common.AppConfig
import app.hopcrumb.core.common.ModelDelivery
import app.hopcrumb.di.androidAppModule
import app.hopcrumb.di.platformAiModule
import app.hopcrumb.shared.di.commonModules
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class HopcrumbApplication : Application() {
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
            androidContext(this@HopcrumbApplication)
            modules(commonModules(config) + androidAppModule + platformAiModule)
        }
    }
}
