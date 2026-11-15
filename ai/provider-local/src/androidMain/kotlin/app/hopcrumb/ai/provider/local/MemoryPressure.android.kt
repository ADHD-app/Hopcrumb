package app.hopcrumb.ai.provider.local

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import org.koin.core.module.Module
import org.koin.dsl.module

/** [MemoryPressureSource] over `ComponentCallbacks2` on the application context. */
class AndroidMemoryPressure(context: Context) : MemoryPressureSource {
    private val app = context.applicationContext

    override val events: Flow<Unit> = callbackFlow {
        val callbacks = object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                if (isPressure(level)) trySend(Unit)
            }

            override fun onConfigurationChanged(newConfig: Configuration) = Unit

            @Deprecated("Deprecated in Java")
            override fun onLowMemory() {
                trySend(Unit)
            }
        }
        app.registerComponentCallbacks(callbacks)
        awaitClose { app.unregisterComponentCallbacks(callbacks) }
    }

    override fun isSystemLowMemory(): Boolean = runCatching {
        val am = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.lowMemory
    }.getOrDefault(false)

    companion object {
        /**
         * RUNNING_LOW (10) and worse. UI_HIDDEN (20) is only "went to the background", which the 60-second background
         * timer handles. API 34+ delivers only UI_HIDDEN and BACKGROUND (40), so BACKGROUND counts as pressure too.
         */
        @Suppress("DEPRECATION")
        fun isPressure(level: Int): Boolean =
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW && level != ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
    }
}

internal actual fun platformLocalModule(): Module = module {
    single<MemoryPressureSource> { getOrNull<Context>()?.let { AndroidMemoryPressure(it) } ?: NoMemoryPressure }
    single<NetworkStatus> { getOrNull<Context>()?.let { AndroidNetworkStatus(it) } ?: AssumeUnmeteredNetwork }
}

internal actual val defaultGpuLayers: Int = 0
