package app.hopcrumb.feature.braindump

import app.hopcrumb.core.testing.FakeDomain
import app.hopcrumb.feature.common.AppScope
import app.hopcrumb.feature.common.SupportSheetController
import app.hopcrumb.platform.SpeechResult
import app.hopcrumb.platform.SpeechToText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A controllable on-device recognizer: [listen] suspends until the test calls [stop]. */
private class FakeSpeechToText : SpeechToText {
    override val isAvailable = MutableStateFlow(true)
    var nextResult: SpeechResult = SpeechResult.Text("Call mum")
    var listenCount = 0
    var stopCount = 0
    val partials = mutableListOf<String>()
    private var pending: CompletableDeferred<SpeechResult>? = null

    override suspend fun listen(onPartial: (String) -> Unit): SpeechResult {
        listenCount++
        val deferred = CompletableDeferred<SpeechResult>()
        pending = deferred
        partials += "Call"
        onPartial("Call")
        return try {
            deferred.await()
        } finally {
            pending = null
        }
    }

    override fun stop() {
        stopCount++
        pending?.complete(nextResult)
    }
}

/** ViewModel-side dictation behaviour: start/stop/cancel, error mapping and insertion through the existing text path. */
@OptIn(ExperimentalCoroutinesApi::class)
class BrainDumpVoiceViewModelTest {
    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun voiceTest(block: suspend TestScope.(FakeSpeechToText, BrainDumpViewModel) -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val domain = FakeDomain()
        val voice = FakeSpeechToText()
        val scope = CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler))
        val vm = BrainDumpViewModel(
            domain.dumps, domain.saveDumpDraft, domain.processDump,
            SupportSheetController(), AppScope(scope), voice,
        )
        try {
            block(voice, vm)
        } finally {
            vm.onEvent(BrainDumpEvent.CancelVoice)
        }
    }

    @Test
    fun startThenStop_insertsFinalTranscript_intoTopicField() = voiceTest { voice, vm ->
        advanceUntilIdle()
        assertTrue(vm.uiState.value.voiceAvailable)

        vm.onEvent(BrainDumpEvent.StartVoice)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isRecording)
        assertEquals(1, voice.listenCount)
        assertEquals("Call", vm.uiState.value.voiceTranscript)

        voice.nextResult = SpeechResult.Text("Call mum")
        vm.onEvent(BrainDumpEvent.StopVoice)
        advanceUntilIdle()
        assertEquals(1, voice.stopCount)
        assertFalse(vm.uiState.value.isRecording)
        assertEquals("Call mum", vm.uiState.value.text)
        assertEquals("", vm.uiState.value.voiceTranscript)
        assertNull(vm.uiState.value.voiceError)
    }

    @Test
    fun stopVoice_appendsToExistingTextWithoutDroppingIt() = voiceTest { voice, vm ->
        vm.onEvent(BrainDumpEvent.TextChanged("Laundry"))
        advanceUntilIdle()
        vm.onEvent(BrainDumpEvent.StartVoice)
        advanceUntilIdle()
        voice.nextResult = SpeechResult.Text("Call Sam")
        vm.onEvent(BrainDumpEvent.StopVoice)
        advanceUntilIdle()
        assertEquals("Laundry Call Sam", vm.uiState.value.text)
    }

    @Test
    fun permissionDenied_setsErrorAndKeepsText() = voiceTest { voice, vm ->
        vm.onEvent(BrainDumpEvent.TextChanged("Keep me"))
        advanceUntilIdle()
        vm.onEvent(BrainDumpEvent.StartVoice)
        advanceUntilIdle()
        voice.nextResult = SpeechResult.PermissionDenied
        vm.onEvent(BrainDumpEvent.StopVoice)
        advanceUntilIdle()
        assertEquals(VoiceDumpError.PERMISSION_DENIED, vm.uiState.value.voiceError)
        assertEquals("Keep me", vm.uiState.value.text)
    }

    @Test
    fun emptyTranscript_setsEmptyErrorAndKeepsText() = voiceTest { voice, vm ->
        vm.onEvent(BrainDumpEvent.TextChanged("Keep me"))
        advanceUntilIdle()
        vm.onEvent(BrainDumpEvent.StartVoice)
        advanceUntilIdle()
        voice.nextResult = SpeechResult.Text("   ")
        vm.onEvent(BrainDumpEvent.StopVoice)
        advanceUntilIdle()
        assertEquals(VoiceDumpError.EMPTY, vm.uiState.value.voiceError)
        assertEquals("Keep me", vm.uiState.value.text)
    }

    @Test
    fun speechError_setsFailedErrorAndKeepsText() = voiceTest { voice, vm ->
        vm.onEvent(BrainDumpEvent.TextChanged("Keep me"))
        advanceUntilIdle()
        vm.onEvent(BrainDumpEvent.StartVoice)
        advanceUntilIdle()
        voice.nextResult = SpeechResult.Error("mic failed")
        vm.onEvent(BrainDumpEvent.StopVoice)
        advanceUntilIdle()
        assertEquals(VoiceDumpError.FAILED, vm.uiState.value.voiceError)
        assertEquals("Keep me", vm.uiState.value.text)
    }

    @Test
    fun cancelVoice_discardsTranscriptWithoutInserting() = voiceTest { voice, vm ->
        vm.onEvent(BrainDumpEvent.StartVoice)
        advanceUntilIdle()
        vm.onEvent(BrainDumpEvent.CancelVoice)
        advanceUntilIdle()
        assertEquals(1, voice.stopCount)
        assertFalse(vm.uiState.value.isRecording)
        assertEquals("", vm.uiState.value.voiceTranscript)
        assertEquals("", vm.uiState.value.text)
        assertNull(vm.uiState.value.voiceError)
    }

    @Test
    fun unavailable_doesNotStartAndReportsError() = voiceTest { voice, vm ->
        voice.isAvailable.value = false
        advanceUntilIdle()
        assertFalse(vm.uiState.value.voiceAvailable)
        vm.onEvent(BrainDumpEvent.StartVoice)
        advanceUntilIdle()
        assertEquals(0, voice.listenCount)
        assertEquals(VoiceDumpError.UNAVAILABLE, vm.uiState.value.voiceError)
    }

    @Test
    fun dismissMessage_clearsVoiceError() = voiceTest { voice, vm ->
        vm.onEvent(BrainDumpEvent.StartVoice)
        advanceUntilIdle()
        voice.nextResult = SpeechResult.PermissionDenied
        vm.onEvent(BrainDumpEvent.StopVoice)
        advanceUntilIdle()
        vm.onEvent(BrainDumpEvent.DismissMicMessage)
        advanceUntilIdle()
        assertNull(vm.uiState.value.voiceError)
    }
}
