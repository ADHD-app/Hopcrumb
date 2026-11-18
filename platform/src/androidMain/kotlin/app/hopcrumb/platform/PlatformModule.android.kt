package app.hopcrumb.platform

import app.hopcrumb.core.domain.port.AppForegroundState
import app.hopcrumb.core.domain.port.AppPaths
import app.hopcrumb.core.domain.port.DeviceInfo
import app.hopcrumb.core.domain.port.FocusTimerSurface
import app.hopcrumb.core.domain.port.LocalModelController
import app.hopcrumb.core.domain.port.LocalTimeCalculator
import app.hopcrumb.core.domain.port.ModelDownloadSurface
import app.hopcrumb.core.domain.port.NotificationScheduler
import app.hopcrumb.platform.notifications.AlarmScheduler
import app.hopcrumb.platform.notifications.AndroidFocusTimerSurface
import app.hopcrumb.platform.notifications.AndroidModelDownloadSurface
import app.hopcrumb.platform.notifications.AndroidNotificationScheduler
import app.hopcrumb.platform.notifications.HopcrumbNotifier
import app.hopcrumb.platform.notifications.ModelDownloadKeepAlive
import app.hopcrumb.platform.notifications.NotificationLaunchHandler
import app.hopcrumb.platform.voice.AndroidSpeechToText
import org.koin.android.ext.koin.androidApplication
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.bind
import org.koin.dsl.module

actual val platformModule: Module = module {
    includes(commonPlatformModule)

    single<AppPaths> { AndroidAppPaths(androidContext()) }
    single<DeviceInfo> { AndroidDeviceInfo(androidContext()) }
    single<AppForegroundState> { AndroidAppForegroundState() }
    single<LocalTimeCalculator> {
        val context = androidContext()
        KotlinxLocalTimeCalculator(is24Hour = { android.text.format.DateFormat.is24HourFormat(context) })
    }

    // Notifications, alarms, timer surface (plan §8.1, §8.2).
    single { AlarmScheduler(androidContext()) }
    single { HopcrumbNotifier(androidContext()) }
    single {
        AndroidNotificationScheduler(androidContext(), get(), get(), get(), get(), get<PlatformScope>().scope)
    } bind NotificationScheduler::class
    single { AndroidFocusTimerSurface(androidContext(), get(), get(), get()) } bind FocusTimerSurface::class
    single {
        ModelDownloadKeepAlive(
            androidContext(), get(),
            controller = { getOrNull<LocalModelController>() },
            scope = get<PlatformScope>().scope,
            foreground = get<AppForegroundState>().isForeground,
        )
    }
    single<ModelDownloadSurface> { AndroidModelDownloadSurface(get(), get()) }
    single { NotificationLaunchHandler(get(), get(), inject(), get()) }

    // UI capabilities.
    single { CurrentActivityHolder(androidApplication()) }
    single<Haptics> { AndroidHaptics(androidContext()) }
    single<SoundPlayer> { AndroidSoundPlayer(androidContext(), get()) }
    single<AmbientSoundPlayer> { AndroidAmbientSoundPlayer(androidContext()) }
    single<KeepScreenOn> { AndroidKeepScreenOn(get()) }
    single<FileExporter> { AndroidFileExporter(androidContext(), get()) }
    single<FileImporter> { AndroidFileImporter(androidContext(), get()) }
    single<ExternalActions> { AndroidExternalActions(androidContext(), get()) }
    single<PermissionRequester> { AndroidPermissionRequester(get(), get(), get()) }
    single<Clipboard> { AndroidClipboard(androidContext()) }

    // On-device dictation only: gates on isOnDeviceRecognitionAvailable() (API 33+), never a cloud engine.
    single<SpeechToText> { AndroidSpeechToText(androidContext(), get()) }
}
