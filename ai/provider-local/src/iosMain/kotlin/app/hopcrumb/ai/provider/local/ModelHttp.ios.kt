package app.hopcrumb.ai.provider.local

import kotlinx.coroutines.CoroutineDispatcher
import okio.FileSystem
import okio.Path
import platform.Foundation.NSBundle
import kotlin.concurrent.Volatile
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Network.nw_path_get_status
import platform.Network.nw_path_is_constrained
import platform.Network.nw_path_is_expensive
import platform.Network.nw_path_monitor_create
import platform.Network.nw_path_monitor_set_queue
import platform.Network.nw_path_monitor_set_update_handler
import platform.Network.nw_path_monitor_start
import platform.Network.nw_path_status_satisfied
import platform.darwin.DISPATCH_QUEUE_PRIORITY_DEFAULT
import platform.darwin.dispatch_get_global_queue

internal actual fun platformHttpDelivery(
    urlFor: (ModelManifestEntry) -> String?,
    dir: Path,
    network: NetworkStatus,
    io: CoroutineDispatcher,
): ModelDelivery = IosBackgroundModelDelivery(
    urlFor = urlFor,
    dir = dir,
    fileSystem = FileSystem.SYSTEM,
    network = network,
    identifier = "${NSBundle.mainBundle.bundleIdentifier ?: "app.hopcrumb"}.helper-download",
)

/** [NetworkStatus] over `NWPathMonitor`. Until the first path update arrives the network counts as usable. */
@OptIn(ExperimentalForeignApi::class)
class IosNetworkStatus : NetworkStatus {
    @Volatile private var state = UNKNOWN

    init {
        val monitor = nw_path_monitor_create()
        nw_path_monitor_set_update_handler(monitor) { path ->
            state = when {
                nw_path_get_status(path) != nw_path_status_satisfied -> OFFLINE
                nw_path_is_expensive(path) || nw_path_is_constrained(path) -> METERED
                else -> UNMETERED
            }
        }
        nw_path_monitor_set_queue(monitor, dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT.toLong(), 0u))
        nw_path_monitor_start(monitor)
    }

    override fun isOnline(): Boolean = state != OFFLINE
    override fun isUnmetered(): Boolean = state == UNMETERED || state == UNKNOWN

    private companion object {
        const val UNKNOWN = 0
        const val OFFLINE = 1
        const val METERED = 2
        const val UNMETERED = 3
    }
}
