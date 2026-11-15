package app.hopcrumb.platform

import kotlinx.coroutines.flow.StateFlow

/*
 * UI-side capabilities (plan §4.2 `:platform`, §4.4). `:feature` ViewModels depend on these interfaces only;
 * Android and iOS implementations are bound in `platformModule`. Contract owner: orchestrator. Implementations may
 * add members only after agreeing with the ViewModel side.
 */

/** Short haptic cues. No-op when the user turned haptics off (the caller checks `Settings.haptics`). */
interface Haptics {
    fun stepDone()
    fun taskDone()
    fun tick()
}

/** In-app chime (foreground only; the timer-end chime in the background comes from the notification channel, D-28). */
interface SoundPlayer {
    fun playTimerEnd()
    fun playCelebration()

    /** The focus companion's check-in chime ("Companion sounds", docs/plans/FOCUS_COMPANION.md C5): softer than the timer end. */
    fun playCheckIn()
}

/**
 * Room sound in Focus (docs/plans/FOCUS_COMPANION.md C7, C8): one bundled CC0 loop at a time, **foreground only**
 * (the caller stops it when Focus leaves the screen). Lowers itself for other audio, follows the silent switch (iOS)
 * and stays quiet with the ringer off or Do Not Disturb on (Android). [volume] is 0..1.
 */
interface AmbientSoundPlayer {
    fun play(sound: app.hopcrumb.core.domain.model.AmbientSound, volume: Float)
    fun setVolume(volume: Float)
    fun stop()

    /** The phone keeps room sound quiet right now (Android: ringer on silent or vibrate, or Do Not Disturb). */
    val mutedByPhone: Boolean get() = false
}

/** Keeps the screen on while Focus is visible (`Settings.keepScreenOnInFocus`). */
interface KeepScreenOn {
    fun set(enabled: Boolean)
}

/** Hands an already written export file to the system (Android: Storage Access Framework create-document; iOS: document picker / share sheet). */
interface FileExporter {
    suspend fun export(sourcePath: String, suggestedName: String, mimeType: String): ExportOutcome
}

enum class ExportOutcome { SAVED, CANCELLED, FAILED }

/**
 * Lets the user pick one file and returns its text (Android: Storage Access Framework open-document; iOS: document
 * picker). No storage permission. Used by "Import from an export" in Your data.
 */
interface FileImporter {
    /** [maxBytes] guards memory: a bigger file returns [ImportPick.TooLarge] without being read whole. */
    suspend fun pickText(maxBytes: Long): ImportPick
}

sealed interface ImportPick {
    data class Picked(val text: String) : ImportPick
    data object Cancelled : ImportPick
    data object TooLarge : ImportPick
    data object Failed : ImportPick
}

/** Leaves the app for the system: dialler, SMS, e-mail, browser, settings pages. Each returns false when nothing can handle it. */
interface ExternalActions {
    fun dial(number: String): Boolean
    fun sms(number: String): Boolean
    fun email(to: String, subject: String, body: String): Boolean
    fun openUrl(url: String): Boolean
    fun openNotificationSettings(): Boolean
    fun openExactAlarmSettings(): Boolean
    fun openBatterySettings(): Boolean
    fun openAppStoreListing(): Boolean

    /** The system can offer to add the Brain dump Quick Settings tile (Android 13+; docs/plans/WIDGETS.md W4). */
    val canOfferCaptureTile: Boolean get() = false

    /** Shows the system "Add tile?" prompt. False when not supported. */
    fun offerCaptureTile(): Boolean = false
}

/** Runtime permission prompts that need an Activity / UIApplication. */
interface PermissionRequester {
    /** Shows the system notification prompt (Android 13+, iOS). Returns true when granted. */
    suspend fun requestNotifications(): Boolean
}

/** In-app review (plan §7.6 rating prompt). Never throws; silently does nothing when unavailable. */
interface ReviewPrompter {
    suspend fun request()
}

/** On-device speech recognition (cut line, OD-15). `isAvailable` is false where only network recognition exists. */
interface SpeechToText {
    val isAvailable: StateFlow<Boolean>
    suspend fun listen(onPartial: (String) -> Unit): SpeechResult
    fun stop()
}

sealed interface SpeechResult {
    data class Text(val text: String) : SpeechResult
    data object PermissionDenied : SpeechResult
    data object Unavailable : SpeechResult
    data class Error(val message: String) : SpeechResult
}

/** Copies plain text to the clipboard ("Copy summary" in Your data). */
interface Clipboard {
    fun copy(text: String)
}
