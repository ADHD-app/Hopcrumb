package com.example.steps.feature

import com.example.steps.feature.home.HomeViewModel
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Koin bindings of :feature (one ViewModel per screen); included by `commonModules()` in :shared. */
val featureModule: Module = module {
    viewModelOf(::HomeViewModel)
}
