package com.example.steps.shared.di

import com.example.steps.ai.provider.local.localProviderModule
import org.koin.core.module.Module

/** steps.localTierEnabled=true: the LOCAL tier (:ai:provider-local) is in the build. */
internal const val LOCAL_TIER_ENABLED: Boolean = true

internal val localTierModule: Module get() = localProviderModule
