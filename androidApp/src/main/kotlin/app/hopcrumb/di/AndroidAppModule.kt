package app.hopcrumb.di

import app.hopcrumb.widget.ShareIntake
import app.hopcrumb.widget.WidgetRefresher
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

/** Android app-level bindings: share intake and widget refresh (docs/plans/WIDGETS.md). */
val androidAppModule: Module = module {
    single { ShareIntake(get(), get(), get()) }
    single { WidgetRefresher(androidContext(), get(), get()) }
}
