package app.hopcrumb.platform

import app.hopcrumb.core.domain.port.AppForegroundState
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryAmbient
import platform.AVFAudio.AVAudioSessionCategoryOptionMixWithOthers
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.setActive
import platform.Foundation.NSBundle
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSThread
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenNotificationSettingsURLString
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import platform.UIKit.UINotificationFeedbackGenerator
import platform.UIKit.UINotificationFeedbackType
import platform.UIKit.UIPasteboard
import platform.UIKit.UISelectionFeedbackGenerator
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UniformTypeIdentifiers.UTTypeJSON
import platform.UniformTypeIdentifiers.UTTypePlainText
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.coroutines.resume

/** Runs [block] on the main thread (UIKit), synchronously when already there. */
internal fun onMain(block: () -> Unit) {
    if (NSThread.isMainThread) block() else dispatch_async(dispatch_get_main_queue(), block)
}

/** UIKit feedback generators (plan §8.7). */
class IosHaptics : Haptics {
    override fun stepDone() = onMain { UIImpactFeedbackGenerator(style = UIImpactFeedbackStyle.UIImpactFeedbackStyleMedium).impactOccurred() }
    override fun taskDone() = onMain { UINotificationFeedbackGenerator().notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeSuccess) }
    override fun tick() = onMain { UISelectionFeedbackGenerator().selectionChanged() }
}

/** `AVAudioPlayer` with the `.ambient` session category, which obeys the silent switch (plan §8.7). Foreground only. */
@OptIn(ExperimentalForeignApi::class)
class IosSoundPlayer(private val foreground: AppForegroundState) : SoundPlayer {
    private val players = mutableMapOf<String, AVAudioPlayer>()
    private var sessionReady = false

    override fun playTimerEnd() = play("hopcrumb_chime")
    override fun playCelebration() = play("hopcrumb_celebration")
    override fun playCheckIn() = play("hopcrumb_chime", CHECK_IN_VOLUME)

    private fun play(name: String, volume: Float = VOLUME) = onMain {
        if (!foreground.isForeground.value) return@onMain
        if (!sessionReady) {
            val session = AVAudioSession.sharedInstance()
            session.setCategory(AVAudioSessionCategoryAmbient, error = null)
            session.setActive(true, error = null)
            sessionReady = true
        }
        val player = players[name] ?: run {
            val path = NSBundle.mainBundle.pathForResource(name, ofType = "caf") ?: return@onMain
            AVAudioPlayer(contentsOfURL = NSURL.fileURLWithPath(path), error = null).also {
                it.prepareToPlay()
                players[name] = it
            }
        }
        player.setVolume(volume)
        player.setCurrentTime(0.0)
        player.play()
    }

    private companion object {
        const val VOLUME = 0.6f
        const val CHECK_IN_VOLUME = 0.3f
    }
}

/**
 * Room sound (docs/plans/FOCUS_COMPANION.md C13): `AVAudioPlayer` looping an AAC loop forever. The user chose it like
 * music, so the session is `.playback` with `.mixWithOthers`: it plays with the silent switch on and mixes with other
 * audio. No background audio mode, and the caller stops it when Focus leaves the screen. On stop the session goes back
 * to `.ambient`, so chimes follow the silent switch again.
 */
@OptIn(ExperimentalForeignApi::class)
class IosAmbientSoundPlayer : AmbientSoundPlayer {
    private var player: AVAudioPlayer? = null
    private var current: app.hopcrumb.core.domain.model.AmbientSound? = null

    override fun play(sound: app.hopcrumb.core.domain.model.AmbientSound, volume: Float) = onMain {
        if (current == sound && player != null) {
            player?.setVolume(volume.coerceIn(0f, 1f))
            return@onMain
        }
        player?.stop()
        val session = AVAudioSession.sharedInstance()
        session.setCategory(AVAudioSessionCategoryPlayback, withOptions = AVAudioSessionCategoryOptionMixWithOthers, error = null)
        session.setActive(true, error = null)
        val path = NSBundle.mainBundle.pathForResource(sound.file, ofType = "m4a") ?: return@onMain
        player = AVAudioPlayer(contentsOfURL = NSURL.fileURLWithPath(path), error = null).also {
            it.setNumberOfLoops(-1)
            it.setVolume(volume.coerceIn(0f, 1f))
            it.prepareToPlay()
            it.play()
        }
        current = sound
    }

    override fun setVolume(volume: Float) = onMain { player?.setVolume(volume.coerceIn(0f, 1f)) }

    override fun stop() = onMain {
        if (player == null) return@onMain
        player?.stop()
        player = null
        current = null
        AVAudioSession.sharedInstance().setCategory(AVAudioSessionCategoryAmbient, error = null)
    }
}

class IosKeepScreenOn : KeepScreenOn {
    override fun set(enabled: Boolean) = onMain { UIApplication.sharedApplication.setIdleTimerDisabled(enabled) }
}

/** The top-most view controller of the key window, to present system pickers from. */
internal fun topViewController(): UIViewController? {
    val scenes = UIApplication.sharedApplication.connectedScenes.filterIsInstance<UIWindowScene>()
    val windows = scenes.flatMap { scene -> scene.windows.filterIsInstance<UIWindow>() }
    var top = (windows.firstOrNull { it.isKeyWindow() } ?: windows.firstOrNull())?.rootViewController ?: return null
    while (true) top = top.presentedViewController ?: break
    return top
}

/**
 * `UIDocumentPickerViewController(forExporting:asCopy:)` from the key window (plan §8.9, AC-F11-4). The file is copied
 * under [suggestedName] into a temporary folder first so the picker shows that name.
 */
@OptIn(ExperimentalForeignApi::class)
class IosFileExporter : FileExporter {
    private var activeDelegate: NSObject? = null

    override suspend fun export(sourcePath: String, suggestedName: String, mimeType: String): ExportOutcome {
        val files = NSFileManager.defaultManager
        if (!files.fileExistsAtPath(sourcePath)) return ExportOutcome.FAILED
        val dir = NSTemporaryDirectory() + "export-" + NSUUID().UUIDString
        val target = "$dir/$suggestedName"
        if (!files.createDirectoryAtPath(dir, withIntermediateDirectories = true, attributes = null, error = null) ||
            !files.copyItemAtPath(sourcePath, toPath = target, error = null)
        ) {
            return ExportOutcome.FAILED
        }
        return try {
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine { cont ->
                    val presenter = topViewController()
                    if (presenter == null) {
                        cont.resume(ExportOutcome.FAILED)
                        return@suspendCancellableCoroutine
                    }
                    val picker = UIDocumentPickerViewController(forExportingURLs = listOf(NSURL.fileURLWithPath(target)), asCopy = true)
                    val delegate = PickerDelegate { outcome ->
                        activeDelegate = null
                        if (cont.isActive) cont.resume(outcome)
                    }
                    activeDelegate = delegate // the picker holds its delegate weakly
                    picker.delegate = delegate
                    cont.invokeOnCancellation { onMain { picker.dismissViewControllerAnimated(true, null) } }
                    presenter.presentViewController(picker, animated = true, completion = null)
                }
            }
        } finally {
            files.removeItemAtPath(dir, error = null)
        }
    }

    private class PickerDelegate(private val done: (ExportOutcome) -> Unit) : NSObject(), UIDocumentPickerDelegateProtocol {
        override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) =
            done(ExportOutcome.SAVED)

        override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) = done(ExportOutcome.CANCELLED)
    }
}

/**
 * `UIDocumentPickerViewController` opening one JSON or plain-text file as a copy (no security-scoped access to keep).
 * The size is checked before the file is read.
 */
@OptIn(ExperimentalForeignApi::class)
class IosFileImporter : FileImporter {
    private var activeDelegate: NSObject? = null

    override suspend fun pickText(maxBytes: Long): ImportPick {
        val url = withContext(Dispatchers.Main) {
            suspendCancellableCoroutine<Result<NSURL?>> { cont ->
                val presenter = topViewController()
                if (presenter == null) {
                    cont.resume(Result.failure(IllegalStateException("No view controller")))
                    return@suspendCancellableCoroutine
                }
                val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeJSON, UTTypePlainText), asCopy = true)
                picker.allowsMultipleSelection = false
                val delegate = OpenDelegate { picked ->
                    activeDelegate = null
                    if (cont.isActive) cont.resume(Result.success(picked))
                }
                activeDelegate = delegate // the picker holds its delegate weakly
                picker.delegate = delegate
                cont.invokeOnCancellation { onMain { picker.dismissViewControllerAnimated(true, null) } }
                presenter.presentViewController(picker, animated = true, completion = null)
            }
        }.getOrElse { return ImportPick.Failed } ?: return ImportPick.Cancelled
        val path = url.path ?: return ImportPick.Failed
        return try {
            withContext(Dispatchers.Default) {
                val files = NSFileManager.defaultManager
                val size = (files.attributesOfItemAtPath(path, error = null)?.get(NSFileSize) as? NSNumber)?.longLongValue
                    ?: return@withContext ImportPick.Failed
                if (size > maxBytes) return@withContext ImportPick.TooLarge
                val text = NSString.stringWithContentsOfFile(path, encoding = NSUTF8StringEncoding, error = null)
                    ?: return@withContext ImportPick.Failed
                ImportPick.Picked(text)
            }
        } finally {
            NSFileManager.defaultManager.removeItemAtPath(path, error = null) // the picker's copy in our tmp/Inbox
        }
    }

    private class OpenDelegate(private val done: (NSURL?) -> Unit) : NSObject(), UIDocumentPickerDelegateProtocol {
        override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) =
            done(didPickDocumentsAtURLs.firstOrNull() as? NSURL)

        override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) = done(null)
    }
}

/** `UIApplication.openURL` (plan §8.9). tel/sms/mailto need `LSApplicationQueriesSchemes` for `canOpenURL` (Info.plist). */
class IosExternalActions : ExternalActions {
    override fun dial(number: String) = open("tel:" + percentEncode(number.filter { it.isDigit() || it in "+*#" }, keep = "+*#"))
    override fun sms(number: String) = open("sms:" + percentEncode(number.filter { it.isDigit() || it == '+' }, keep = "+"))
    override fun email(to: String, subject: String, body: String) = open(mailtoUri(to, subject, body))
    override fun openUrl(url: String) = open(url)
    override fun openNotificationSettings() = open(UIApplicationOpenNotificationSettingsURLString)

    /** iOS has no exact-alarm or battery settings page. */
    override fun openExactAlarmSettings() = false
    override fun openBatterySettings() = open(UIApplicationOpenSettingsURLString)

    /** No App Store id exists yet (Phase 14); returns false until it does. */
    override fun openAppStoreListing() = APP_STORE_ID?.let { open("itms-apps://apps.apple.com/app/id$it") } ?: false

    private fun open(value: String): Boolean {
        val url = NSURL.URLWithString(value) ?: return false
        val app = UIApplication.sharedApplication
        if (!app.canOpenURL(url)) return false
        app.openURL(url, options = emptyMap<Any?, Any?>(), completionHandler = null)
        return true
    }

    private companion object {
        val APP_STORE_ID: String? = null
    }
}

class IosClipboard : Clipboard {
    override fun copy(text: String) = onMain { UIPasteboard.generalPasteboard.setString(text) }
}
