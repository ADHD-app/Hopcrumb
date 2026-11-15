package app.hopcrumb.ai.provider.local

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CoroutineDispatcher
import okio.FileSystem
import okio.Path

internal actual fun platformHttpDelivery(
    urlFor: (ModelManifestEntry) -> String?,
    dir: Path,
    network: NetworkStatus,
    io: CoroutineDispatcher,
): ModelDelivery = HttpModelDelivery(urlFor, dir, FileSystem.SYSTEM, createModelHttpClient(), network, io)

/** No cookies, redirects followed, status codes handled by the delivery, no overall timeout (a 731 MB file takes long). */
internal fun createModelHttpClient(): HttpClient = HttpClient(OkHttp) {
    expectSuccess = false
    followRedirects = true
    install(HttpTimeout) {
        connectTimeoutMillis = CONNECT_TIMEOUT_MS
        socketTimeoutMillis = SOCKET_TIMEOUT_MS
    }
}

/** [NetworkStatus] from the active network's capabilities (ACCESS_NETWORK_STATE is already merged from ML Kit and declared). */
class AndroidNetworkStatus(context: Context) : NetworkStatus {
    private val connectivity = context.applicationContext.getSystemService(ConnectivityManager::class.java)

    override fun isOnline(): Boolean = capabilities()?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

    override fun isUnmetered(): Boolean {
        val caps = capabilities() ?: return false
        if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) return true
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_TEMPORARILY_NOT_METERED)
    }

    private fun capabilities(): NetworkCapabilities? = runCatching {
        connectivity?.getNetworkCapabilities(connectivity.activeNetwork)
    }.getOrNull()
}
