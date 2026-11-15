package app.hopcrumb

import android.app.Application
import app.hopcrumb.core.common.AppConfig
import app.hopcrumb.core.common.ModelDelivery
import app.hopcrumb.di.androidAppModule
import app.hopcrumb.di.platformAiModule
import app.hopcrumb.platform.CurrentActivityHolder
import app.hopcrumb.platform.notifications.HopcrumbChannels
import app.hopcrumb.shared.di.commonModules
import app.hopcrumb.widget.WidgetRefresher
import org.koin.android.ext.android.get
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
            modelBaseUrl = BuildConfig.MODEL_BASE_URL.ifBlank { null },
        )
        startKoin {
            androidContext(this@HopcrumbApplication)
            modules(commonModules(config) + androidAppModule + platformAiModule)
        }
        // Plan §8.1 / D-28: the four channels exist from the first launch, so they show in system settings.
        HopcrumbChannels.ensure(this)
        // Registers its ActivityLifecycleCallbacks now, before the first Activity is created.
        get<CurrentActivityHolder>()
        // Placed widgets follow every change to the next step (docs/plans/WIDGETS.md W3).
        get<WidgetRefresher>().start()
    }
}
