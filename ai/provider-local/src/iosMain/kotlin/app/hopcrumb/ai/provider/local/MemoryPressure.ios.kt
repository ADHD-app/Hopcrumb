package app.hopcrumb.ai.provider.local

import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import org.koin.core.module.Module
import org.koin.dsl.module
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplicationDidReceiveMemoryWarningNotification

/** [MemoryPressureSource] over the iOS memory-warning notification. Never relies on the increased-memory entitlement. */
class IosMemoryPressure : MemoryPressureSource {
    override val events: Flow<Unit> = callbackFlow {
        val center = NSNotificationCenter.defaultCenter
        val observer = center.addObserverForName(
            name = UIApplicationDidReceiveMemoryWarningNotification,
            `object` = null,
            queue = NSOperationQueue.mainQueue,
        ) { _ -> trySend(Unit) }
        awaitClose { center.removeObserver(observer) }
    }

    override fun isSystemLowMemory(): Boolean = false
}

internal actual fun platformLocalModule(): Module = module {
    single<MemoryPressureSource> { IosMemoryPressure() }
    single<NetworkStatus> { IosNetworkStatus() }
}

/** llama.cpp's default (99 = all layers) uses Metal on a device; Llamatik forces CPU in the simulator itself. */
internal actual val defaultGpuLayers: Int = 99
