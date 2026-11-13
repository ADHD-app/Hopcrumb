package app.hopcrumb.platform

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Process-lifetime scope for platform work that outlives a screen: notification receivers and delegates, permission
 * state refreshes. One instance per process (Koin single); never cancelled.
 */
class PlatformScope(val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default))
