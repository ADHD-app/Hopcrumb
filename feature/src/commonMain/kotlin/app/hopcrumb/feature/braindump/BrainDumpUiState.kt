package app.hopcrumb.feature.braindump

import androidx.compose.runtime.Immutable
import app.hopcrumb.core.domain.model.TemplateId
import app.hopcrumb.feature.common.HelperDownloadUi

/** Messages around the mic (AC-F2-7, AC-F2-9). */
enum class DumpMicMessage {
    /** First mic tap: one-line reason before the system permission ("To turn your voice into text on this phone"). */
    PERMISSION_REASON,

    /** Permission denied: the mic hides; "You can still use your keyboard's mic." */
    PERMISSION_DENIED,

    /** Speech error; all text is kept: "Didn't catch that. What you have so far is safe." */
    SPEECH_ERROR,
}

/** Why on-device dictation could not produce text. Shown as a calm inline notice; the draft is never lost. */
enum class VoiceDumpError {
    /** No local engine (Android without on-device recognition, or iOS without on-device support). */
    UNAVAILABLE,
    /** Microphone / speech authorization denied. */
    PERMISSION_DENIED,
    /** Recognizer failed mid-session. */
    FAILED,
    /** The user stopped before anything was heard. */
    EMPTY,
}

/** D1 Brain dump (F2). The draft is saved by the ViewModel within 500 ms of each change (AC-F2-3). */
@Immutable
data class BrainDumpUiState(
    val text: String = "",
    /** "Draft saved" indicator after the last autosave. */
    val draftSaved: Boolean = false,
    /** Mic button only when on-device recognition is available (AC-F2-6) and permission was not denied. */
    val micAvailable: Boolean = false,
    /** Recognition is running (AC-F2-8: tap again to stop). */
    val listening: Boolean = false,
    val micMessage: DumpMicMessage? = null,
    /** True when the platform has an on-device engine; gates the "Dictate" button. */
    val voiceAvailable: Boolean = false,
    /** A dictation session is recording (drives the calm recording state). */
    val isRecording: Boolean = false,
    /** Live partial transcript while recording; cleared when the session ends. */
    val voiceTranscript: String = "",
    /** Last dictation failure, if any. */
    val voiceError: VoiceDumpError? = null,
    /** "Try an example" chip (AC-F1-7); hidden once there is text. */
    val showTryExample: Boolean = true,
    /** Waiting for the split after "Sort it out": skeleton + "Sorting your dump…" + Cancel. */
    val sorting: Boolean = false,
    /**
     * Set while no AI tier is active and the helper is still downloading: D1 shows the "still downloading" card and
     * template rows instead of the field (the draft in [text] is kept, just not shown). Null → the normal D1.
     */
    val gate: DumpGateUiState? = null,
) {
    val length: Int get() = text.length
    val showCounter: Boolean get() = length >= COUNTER_FROM
    val atLimit: Boolean get() = length >= MAX_CHARS
    /** "Sort it out" and "Save as one task" are disabled when empty or whitespace (AC-F2-4). */
    val canSubmit: Boolean get() = text.isNotBlank() && !sorting

    companion object {
        /** AC-F2-2. */
        const val MAX_CHARS = 5_000
        const val COUNTER_FROM = 4_500
    }
}

/** The D1 gate while the helper downloads: its progress and the templates the user can start from instead. */
@Immutable
data class DumpGateUiState(
    val download: HelperDownloadUi,
    val templates: List<DumpGateTemplate> = emptyList(),
    /** A template was tapped and its task is being created (rows ignore further taps). */
    val starting: Boolean = false,
)

/** One "Start from a template" row: free built-ins, the user's own, and Plus ones only with Plus. */
@Immutable
data class DumpGateTemplate(val id: TemplateId, val name: String, val stepCount: Int)

sealed interface BrainDumpEvent {
    /** Every edit (already capped at [BrainDumpUiState.MAX_CHARS] by the screen). */
    data class TextChanged(val text: String) : BrainDumpEvent

    /** [Sort it out] (the safety check runs first, AC-F2-11). */
    data object SortItOut : BrainDumpEvent

    /** "Save as one task". */
    data object SaveAsOneTask : BrainDumpEvent

    /** "Try an example": the screen passes the sample text from resources. */
    data class TryExample(val exampleText: String) : BrainDumpEvent

    /** Mic button: start, or stop while listening. */
    data object MicTapped : BrainDumpEvent

    /** The user read the permission reason line and continues to the system prompt. */
    data object MicReasonContinue : BrainDumpEvent

    /** Dismiss the current mic message (also clears a dictation error). */
    data object DismissMicMessage : BrainDumpEvent

    /** Dictate: start an on-device recognition session. */
    data object StartVoice : BrainDumpEvent

    /** Dictate: finish the session and insert the final transcript into [BrainDumpUiState.text]. */
    data object StopVoice : BrainDumpEvent

    /** Dictate: throw the current session away without inserting anything. */
    data object CancelVoice : BrainDumpEvent

    /** Cancel while sorting (the rule-splitter result is shown, F3 states). */
    data object CancelSorting : BrainDumpEvent

    /** Gate: start a task from this template, then open it in T1 (replacing D1). */
    data class StartFromTemplate(val templateId: TemplateId) : BrainDumpEvent

    /** Back: the draft is kept, no dialog (AC-F2-10). Also the gate's "Back to Home". */
    data object Back : BrainDumpEvent
}
