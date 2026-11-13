package app.hopcrumb.shared.di

import app.hopcrumb.ai.provider.local.localProviderModule
import org.koin.core.module.Module

/** hopcrumb.localTierEnabled=true: the LOCAL tier (:ai:provider-local) is in the build. */
internal const val LOCAL_TIER_ENABLED: Boolean = true

internal val localTierModule: Module get() = localProviderModule
