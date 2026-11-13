package app.hopcrumb.platform

import app.hopcrumb.core.domain.port.AppForegroundState
import app.hopcrumb.core.domain.port.AppPaths
import app.hopcrumb.core.domain.port.DeviceInfo
import app.hopcrumb.core.domain.port.FocusTimerSurface
import app.hopcrumb.core.domain.port.LocalTimeCalculator
import app.hopcrumb.core.domain.port.NotificationScheduler
import kotlinx.datetime.TimeZone
import org.koin.core.module.Module
import org.koin.dsl.bind
import org.koin.dsl.module
import platform.Foundation.NSTimeZone
import platform.Foundation.resetSystemTimeZone

actual val platformModule: Module = module {
    includes(commonPlatformModule)

    single<AppPaths> { IosAppPaths() }
    single<DeviceInfo> { IosDeviceInfo() }
    single<AppForegroundState> { IosAppForegroundState() }
    // NSTimeZone caches the system zone; reset it so a time-zone change is seen without a restart.
    single<LocalTimeCalculator> {
        KotlinxLocalTimeCalculator {
            NSTimeZone.resetSystemTimeZone()
            TimeZone.currentSystemDefault()
        }
    }

    single { IosNotificationScheduler(get(), get(), get(), get<PlatformScope>().scope) } bind NotificationScheduler::class
    single<FocusTimerSurface> { IosFocusTimerSurface(get(), inject(), get<PlatformScope>().scope) }
    // Eager: the delegate must be set before the app finishes launching (startShared runs in iOSApp.init()).
    single(createdAtStart = true) {
        IosNotificationDelegateHolder(inject(), get(), get<PlatformScope>().scope).also { it.install() }
    }

    single<Haptics> { IosHaptics() }
    single<SoundPlayer> { IosSoundPlayer(get()) }
    single<KeepScreenOn> { IosKeepScreenOn() }
    single<FileExporter> { IosFileExporter() }
    single<ExternalActions> { IosExternalActions() }
    single<PermissionRequester> { IosPermissionRequester(get(), get()) }
    single<Clipboard> { IosClipboard() }
}
