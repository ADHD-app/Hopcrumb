package app.hopcrumb.ai.provider.local

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.koin.core.module.Module

/**
 * Memory-pressure signals for the unload policy (D-20, plan §6.6.5). Android: `onTrimMemory(level >= RUNNING_LOW)` and
 * `onLowMemory`, plus `ActivityManager.MemoryInfo.lowMemory`. iOS: `UIApplicationDidReceiveMemoryWarningNotification`.
 */
interface MemoryPressureSource {
    /** Hot while collected; one element per pressure signal. */
    val events: Flow<Unit>

    /** "System low memory" for the load precondition of plan §6.3.2. */
    fun isSystemLowMemory(): Boolean
}

object NoMemoryPressure : MemoryPressureSource {
    override val events: Flow<Unit> = emptyFlow()
    override fun isSystemLowMemory(): Boolean = false
}

/** Platform bindings of this module: the [MemoryPressureSource]. */
internal expect fun platformLocalModule(): Module

/** Layers llama.cpp offloads to the GPU: 0 on Android (CPU-only AAR), Metal on iOS devices (CPU in the simulator). */
internal expect val defaultGpuLayers: Int
