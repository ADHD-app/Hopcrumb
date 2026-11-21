package app.hopcrumb.ai.provider.local

import android.content.Context
import org.koin.core.scope.Scope

internal actual fun Scope.platformAiPackDelivery(): ModelDelivery? = getOrNull<Context>()?.let { PlayAiPackDelivery(it) }

internal actual val platformAiPackAvailable: Boolean = true
