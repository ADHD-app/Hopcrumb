package com.example.steps.ai.provider.local

import com.llamatik.core.platform.LlamaBridge

/**
 * First LocalLlmEngine implementation (D-05). S0 skeleton: only `unload` touches Llamatik, which is enough to
 * prove the dependency resolves and links into the Android APK and the static iOS framework.
 */
class LlamatikEngine : LocalLlmEngine {
    override var isLoaded: Boolean = false
        private set

    override suspend fun unload() {
        if (isLoaded) LlamaBridge.shutdown()
        isLoaded = false
    }
}
