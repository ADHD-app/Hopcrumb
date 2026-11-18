package app.hopcrumb.platform

import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.IdGenerator
import app.hopcrumb.core.domain.port.PurchaseRepository
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Koin bindings of :platform. One actual per platform; included by `commonModules()` in :shared.
 *
 * Domain ports: Clock, IdGenerator, LocalTimeCalculator, AppPaths, DeviceInfo, AppForegroundState,
 * NotificationScheduler, FocusTimerSurface, PurchaseRepository. UI capabilities: Haptics, SoundPlayer, KeepScreenOn,
 * FileExporter, FileImporter, ExternalActions, PermissionRequester, ReviewPrompter, SpeechToText, Clipboard. Helpers:
 * [PendingNavigation] (notification taps → navigation), [ReminderEventHandler], [PlatformScope].
 */
expect val platformModule: Module

/** Bindings that are the same on both platforms. */
internal val commonPlatformModule: Module = module {
    single<Clock> { SystemClock }
    single<IdGenerator> { UuidGenerator }
    single { PlatformScope() }
    single { PendingNavigation() }
    single {
        ReminderEventHandler(
            reminders = get(), tasks = get(), sessions = get(), settings = get(), scheduler = get(),
            pendingNavigation = get(), localTime = get(), clock = get(), timing = getOrNull(),
            routines = getOrNull(), spawn = getOrNull(),
        )
    }
    single<PurchaseRepository> { UnavailablePurchaseRepository() }
    single<ReviewPrompter> { NoOpReviewPrompter() }
    // SpeechToText is bound by each platform module (real on-device implementation). UnavailableSpeechToText remains
    // the safe default in any Koin graph that includes only this common module.
}
