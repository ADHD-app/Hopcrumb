package app.hopcrumb.feature.braindump

internal object BrainDumpSamples {
    val empty = BrainDumpUiState()
    val typing = BrainDumpUiState(
        text = "Clean my room, call the dentist, reply to Sam about Saturday",
        draftSaved = true,
        showTryExample = false,
    )
    val nearLimit = BrainDumpUiState(text = "a".repeat(4_620), draftSaved = true, showTryExample = false)
    val atLimit = BrainDumpUiState(text = "a".repeat(BrainDumpUiState.MAX_CHARS), draftSaved = true, showTryExample = false)
    val listening = typing.copy(micAvailable = true, listening = true)
    val micReason = empty.copy(micAvailable = true, micMessage = DumpMicMessage.PERMISSION_REASON)
    val speechError = typing.copy(micAvailable = true, micMessage = DumpMicMessage.SPEECH_ERROR)
    val sorting = typing.copy(sorting = true)

    val voiceReady = empty.copy(voiceAvailable = true)
    val voiceRecording = typing.copy(voiceAvailable = true, isRecording = true, voiceTranscript = "Call the dentist")
    val voicePermissionDenied = empty.copy(voiceAvailable = true, voiceError = VoiceDumpError.PERMISSION_DENIED)
}
