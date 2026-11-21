package app.hopcrumb.ai.provider.local

import org.koin.core.scope.Scope

/** Apple-hosted Background Assets are not built yet (S5b needs a paid Apple account). */
internal actual fun Scope.platformAiPackDelivery(): ModelDelivery? = null

internal actual val platformAiPackAvailable: Boolean = false
