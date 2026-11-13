package com.example.steps.shared.di

import org.koin.core.module.Module
import org.koin.dsl.module

/** steps.localTierEnabled=false: no LOCAL tier, no Llamatik in the build (D-31). */
internal const val LOCAL_TIER_ENABLED: Boolean = false

internal val localTierModule: Module = module { }
