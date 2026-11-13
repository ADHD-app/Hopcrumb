package com.example.steps.platform

import com.example.steps.core.domain.port.AppPaths
import com.example.steps.core.domain.port.Clock
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

actual val platformModule: Module = module {
    single<Clock> { SystemClock }
    single<AppPaths> { AndroidAppPaths(androidContext()) }
}
