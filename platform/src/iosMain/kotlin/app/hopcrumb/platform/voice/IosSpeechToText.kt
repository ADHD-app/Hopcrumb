package app.hopcrumb.platform.voice

import app.hopcrumb.platform.SpeechResult
import app.hopcrumb.platform.SpeechToText
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryRecord
import platform.AVFAudio.AVAudioSessionInterruptionNotification
import platform.AVFAudio.setActive
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSThread
import platform.darwin.NSObjectProtocol
import platform.Foundation.NSLocale
import platform.Foundation.currentLocale
import platform.Speech.SFSpeechAudioBufferRecognitionRequest
import platform.Speech.SFSpeechRecognitionTask
import platform.Speech.SFSpeechRecognitionTaskHintDictation
import platform.Speech.SFSpeechRecognizer
import platform.Speech.SFSpeechRecognizerAuthorizationStatus
import platform.Speech.SFSpeechRecognizerDelegateProtocol
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.coroutines.resume

private fun onVoiceMain(block: () -> Unit) {
    if (NSThread.isMainThread) block() else dispatch_async(dispatch_get_main_queue(), block)
}

/**
 * On-device dictation for the brain dump (plan §research-driven-v2, voice input).
 *
 * Privacy: `requiresOnDeviceRecognition = true` on the request, and [isAvailable] is false unless Apple's recognizer
 * reports on-device support and the user granted speech authorization. No audio is ever uploaded.
 *
 * Uses SFSpeechRecognizer + AVAudioEngine directly from Kotlin/Native (no Swift bridge). All recognizer/audio work is
 * on the main queue; a stop or an audio interruption ends the task and releases the tap.
 */
@OptIn(ExperimentalForeignApi::class)
class IosSpeechToText : SpeechToText {
    private val recognizer: SFSpeechRecognizer? = SFSpeechRecognizer(locale = NSLocale.currentLocale)

    private val available = MutableStateFlow(false)
    override val isAvailable: StateFlow<Boolean> = available.asStateFlow()

    private var engine: AVAudioEngine? = null
    private var task: SFSpeechRecognitionTask? = null
    private var request: SFSpeechAudioBufferRecognitionRequest? = null
    private var listening = false
    private var interruptionObserver: NSObjectProtocol? = null
    private val delegate = AvailabilityDelegate { refreshAvailability() }

    init {
        recognizer?.delegate = delegate
        refreshAvailability()
        if (SFSpeechRecognizer.authorizationStatus() == SFSpeechRecognizerAuthorizationStatus.SFSpeechRecognizerAuthorizationStatusNotDetermined) {
            SFSpeechRecognizer.requestAuthorization { refreshAvailability() }
        }
        interruptionObserver = NSNotificationCenter.defaultCenter().addObserverForName(
            name = AVAudioSessionInterruptionNotification,
            `object` = null,
            queue = null,
            usingBlock = { onVoiceMain { if (listening) stop() } },
        )
    }

    private fun refreshAvailability() {
        val ok = SFSpeechRecognizer.authorizationStatus() == SFSpeechRecognizerAuthorizationStatus.SFSpeechRecognizerAuthorizationStatusAuthorized &&
            recognizer?.available == true &&
            (recognizer?.supportsOnDeviceRecognition() == true)
        available.value = ok
    }

    override suspend fun listen(onPartial: (String) -> Unit): SpeechResult = withContext(Dispatchers.Main) {
        if (!isAvailable.value) return@withContext SpeechResult.Unavailable
        if (listening) return@withContext SpeechResult.Error("Recognition is already running")
        val recognizer = recognizer ?: return@withContext SpeechResult.Unavailable

        suspendCancellableCoroutine { cont ->
            val localEngine = AVAudioEngine()
            val localRequest = SFSpeechAudioBufferRecognitionRequest().apply {
                requiresOnDeviceRecognition = true
                shouldReportPartialResults = true
                taskHint = SFSpeechRecognitionTaskHintDictation
            }

            fun releaseTap() {
                runCatching { localEngine.inputNode.removeTapOnBus(0u) }
            }

            var finished = false
            fun finish(result: SpeechResult) {
                if (finished) return
                finished = true
                releaseTap()
                runCatching { localEngine.stop() }
                runCatching { AVAudioSession.sharedInstance().setActive(false, error = null) }
                engine = null
                task = null
                request = null
                listening = false
                if (cont.isActive) cont.resume(result)
            }

            cont.invokeOnCancellation {
                runCatching { task?.cancel() }
                onVoiceMain { finish(SpeechResult.Unavailable) }
            }

            runCatching {
                val session = AVAudioSession.sharedInstance()
                session.setCategory(AVAudioSessionCategoryRecord, error = null)
                session.setActive(true, error = null)

                val input = localEngine.inputNode
                val format = input.outputFormatForBus(0u)
                input.installTapOnBus(0u, 1024u, format) { buffer, _ ->
                    buffer?.let { runCatching { localRequest.appendAudioPCMBuffer(it) } }
                }

                val localTask = recognizer.recognitionTaskWithRequest(localRequest) { result, error ->
                    val text = result?.bestTranscription?.formattedString
                    when {
                        error != null -> finish(SpeechResult.Error(error.localizedDescription ?: "Speech error"))
                        result?.isFinal() == true ->
                            finish(if (text.isNullOrBlank()) SpeechResult.Error("Nothing recognised") else SpeechResult.Text(text))
                        else -> if (!text.isNullOrBlank()) onPartial(text)
                    }
                }

                engine = localEngine
                request = localRequest
                task = localTask
                listening = true
                localEngine.prepare()
                if (!localEngine.startAndReturnError(null)) finish(SpeechResult.Error("Could not start the microphone"))
            }.onFailure { finish(SpeechResult.Error(it.message ?: "Could not start dictation")) }
        }
    }

    override fun stop() = onVoiceMain {
        // endAudio() + finish() lets the recognizer produce its final transcript instead of discarding it.
        request?.endAudio()
        task?.finish()
    }

    private class AvailabilityDelegate(private val onChange: () -> Unit) : NSObject(), SFSpeechRecognizerDelegateProtocol {
        override fun speechRecognizer(recognizer: SFSpeechRecognizer, availabilityDidChange: Boolean) = onChange()
    }
}
