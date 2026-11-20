package app.hopcrumb.feature.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

/**
 * iOS has no reflection-based serialization: every key is registered here and the module is passed to
 * `rememberNavBackStack`. `ScreenSerializersTest` fails if a [Screen] subclass is missing.
 */
val screenSerializersModule: SerializersModule = SerializersModule {
    polymorphic(NavKey::class) {
        subclass(Welcome::class)
        subclass(HowItWorks::class)
        subclass(Home::class)
        subclass(BrainDump::class)
        subclass(ReviewTasks::class)
        subclass(TaskDetail::class)
        subclass(Focus::class)
        subclass(DoneMoment::class)
        subclass(SettingsHome::class)
        subclass(SettingsAi::class)
        subclass(SettingsNotifications::class)
        subclass(SettingsAppearance::class)
        subclass(SettingsData::class)
        subclass(About::class)
        subclass(Licences::class)
        subclass(EvalRunner::class)
        subclass(Routines::class)
        subclass(DumpPreview::class)
    }
}
