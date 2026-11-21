package app.hopcrumb.ai.provider.local

import org.koin.core.scope.Scope

/**
 * Channel A (plan §6.8): the store-hosted AI pack delivery of this platform, or null where there is none.
 * Android: [PlayAiPackDelivery] (needs the Koin-bound `Context`). iOS: null until Background Assets (S5b).
 */
internal expect fun Scope.platformAiPackDelivery(): ModelDelivery?

/** True where [platformAiPackDelivery] can return a delivery (Android). */
internal expect val platformAiPackAvailable: Boolean
