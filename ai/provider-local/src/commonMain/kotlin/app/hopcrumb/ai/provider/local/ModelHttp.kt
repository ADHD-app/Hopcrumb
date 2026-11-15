package app.hopcrumb.ai.provider.local

import kotlinx.coroutines.CoroutineDispatcher
import okio.Path

/**
 * The HTTP channel of this platform (plan §6.8): Android uses the common [HttpModelDelivery] over OkHttp (kept alive by
 * the user-initiated transfer job); iOS uses [IosBackgroundModelDelivery], a background `URLSession` that the system
 * keeps running while the app is suspended or terminated.
 */
internal expect fun platformHttpDelivery(
    urlFor: (ModelManifestEntry) -> String?,
    dir: Path,
    network: NetworkStatus,
    io: CoroutineDispatcher,
): ModelDelivery

internal const val CONNECT_TIMEOUT_MS = 20_000L
internal const val SOCKET_TIMEOUT_MS = 60_000L
