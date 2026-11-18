package app.hopcrumb.platform

import app.hopcrumb.bridge.NativeLiveActivityBridge
import app.hopcrumb.platform.voice.IosSpeechToText
import app.hopcrumb.core.domain.port.AppForegroundState
import app.hopcrumb.core.domain.port.AppPaths
import app.hopcrumb.core.domain.port.DeviceInfo
import app.hopcrumb.core.domain.port.FocusTimerSurface
import app.hopcrumb.core.domain.port.LocalModelController
import app.hopcrumb.core.domain.port.LocalTimeCalculator
import app.hopcrumb.core.domain.port.ModelDownloadSurface
import app.hopcrumb.core.domain.port.NotificationScheduler
import kotlinx.coroutines.launch
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.currentLocale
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
        KotlinxLocalTimeCalculator(
            // "j" is the locale's preferred hour: it carries "a" (AM/PM) on a 12-hour phone.
            is24Hour = {
                NSDateFormatter.dateFormatFromTemplate("j", 0u, NSLocale.currentLocale)?.contains('a') != true
            },
            zone = {
                NSTimeZone.resetSystemTimeZone()
                TimeZone.currentSystemDefault()
            },
        )
    }

    single { IosNotificationScheduler(get(), get(), get(), get<PlatformScope>().scope) } bind NotificationScheduler::class
    single<FocusTimerSurface> {
        IosFocusTimerSurface(get(), inject(), get<PlatformScope>().scope, getOrNull<NativeLiveActivityBridge>())
    }
    // Keeps a helper download running in the background (BGContinuedProcessingTask); stopping it pauses the download.
    single<ModelDownloadSurface> {
        val koin = getKoin()
        val scope = get<PlatformScope>().scope
        IosModelDownloadSurface(onStopped = {
            koin.getOrNull<LocalModelController>()?.let { controller -> scope.launch { runCatching { controller.pause() } } }
        })
    }
    // Eager: the delegate must be set before the app finishes launching (startShared runs in iOSApp.init()).
    single(createdAtStart = true) {
        IosNotificationDelegateHolder(inject(), get(), get<PlatformScope>().scope).also { it.install() }
    }

    single<Haptics> { IosHaptics() }
    single<SoundPlayer> { IosSoundPlayer(get()) }
    single<AmbientSoundPlayer> { IosAmbientSoundPlayer() }
    single<KeepScreenOn> { IosKeepScreenOn() }
    single<FileExporter> { IosFileExporter() }
    single<FileImporter> { IosFileImporter() }
    single<ExternalActions> { IosExternalActions() }
    single<PermissionRequester> { IosPermissionRequester(get(), get()) }
    single<Clipboard> { IosClipboard() }

    // SFSpeechRecognizer with requiresOnDeviceRecognition = true; no network, no Swift bridge needed.
    single<SpeechToText> { IosSpeechToText() }
}
