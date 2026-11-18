package app.hopcrumb.platform.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import app.hopcrumb.platform.CurrentActivityHolder
import app.hopcrumb.platform.SpeechResult
import app.hopcrumb.platform.SpeechToText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * On-device dictation for the brain dump.
 *
 * Privacy: the system recognizer is only used when [SpeechRecognizer.isOnDeviceRecognitionAvailable] says a local
 * engine exists (API 33+). On older devices, or when only a network engine exists, [isAvailable] is false and the
 * Dictate button stays hidden — audio never leaves the device and no cloud fallback is attempted.
 *
 * SpeechRecognizer is main-thread only: availability is a static check, while [listen] and the recognizer callbacks
 * all run on [Dispatchers.Main]. [stop] posts to the main thread so it is safe from any caller.
 */
class AndroidSpeechToText(
    context: Context,
    private val holder: CurrentActivityHolder? = null,
) : SpeechToText {
    private val context = context.applicationContext

    override val isAvailable: StateFlow<Boolean> = MutableStateFlow(onDeviceEngineAvailable()).asStateFlow()

    /** Set/cleared on the main thread; [stop] reads it from the caller's thread. */
    @Volatile
    private var active: SpeechRecognizer? = null

    private fun onDeviceEngineAvailable(): Boolean {
        // API < 33 has no way to ask "is this engine on-device?", so do not risk a cloud recognizer.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        return runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
    }

    override suspend fun listen(onPartial: (String) -> Unit): SpeechResult = withContext(Dispatchers.Main) {
        if (!isAvailable.value) return@withContext SpeechResult.Unavailable
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            // Ask once through the existing Activity Result launcher; a refusal leaves the draft untouched.
            val granted = holder?.requestPermission(Manifest.permission.RECORD_AUDIO) == true
            if (!granted) return@withContext SpeechResult.PermissionDenied
        }
        if (active != null) return@withContext SpeechResult.Error("Recognition is already running")

        suspendCancellableCoroutine { cont ->
            val recognizer = runCatching { context.getSystemService(SpeechRecognizer::class.java) }.getOrNull()
                ?: run {
                    cont.resume(SpeechResult.Unavailable)
                    return@suspendCancellableCoroutine
                }

            var finished = false
            fun finish(result: SpeechResult) {
                if (finished) return
                finished = true
                active = null
                runCatching { recognizer.destroy() }
                if (cont.isActive) cont.resume(result)
            }

            val listener = object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit

                override fun onPartialResults(partialResults: Bundle?) {
                    val text = partialResults.bestTranscript() ?: return
                    if (text.isNotBlank()) onPartial(text)
                }

                override fun onResults(results: Bundle?) {
                    val text = results.bestTranscript()
                    finish(if (text.isNullOrBlank()) SpeechResult.Error("Nothing recognised") else SpeechResult.Text(text))
                }

                override fun onError(error: Int) {
                    finish(
                        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                            SpeechResult.PermissionDenied
                        } else {
                            SpeechResult.Error("Speech recognizer error $error")
                        },
                    )
                }
            }

            cont.invokeOnCancellation {
                // Cancellation (Back, screen closed) discards the session; cleanup is idempotent with finish().
                runCatching { recognizer.cancel() }
                active = null
                runCatching { recognizer.destroy() }
            }

            runCatching {
                recognizer.setRecognitionListener(listener)
                active = recognizer
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    // Ask the system to stay on-device; the availability gate above is the hard guarantee.
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                }
                recognizer.startListening(intent)
            }.onFailure { finish(SpeechResult.Error(it.message ?: "Could not start dictation")) }
        }
    }

    override fun stop() {
        val recognizer = active ?: return
        Handler(Looper.getMainLooper()).post { runCatching { recognizer.stopListening() } }
    }

    private fun Bundle?.bestTranscript(): String? =
        this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
}
