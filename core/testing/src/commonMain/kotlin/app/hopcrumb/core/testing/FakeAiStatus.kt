package app.hopcrumb.core.testing

import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.DeviceState
import app.hopcrumb.core.domain.model.LocalModel
import app.hopcrumb.core.domain.model.LocalModelStatus
import app.hopcrumb.core.domain.model.ModelFailure
import app.hopcrumb.core.domain.model.ModelState
import app.hopcrumb.core.domain.model.PlatformAiStatus
import app.hopcrumb.core.domain.port.AiStatusRepository
import app.hopcrumb.core.domain.port.LocalModelController
import app.hopcrumb.core.domain.port.LocalModelOffer
import app.hopcrumb.core.domain.port.TryItResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow

/** Scripted [AiStatusRepository] for UI and ViewModel tests; set [modelState] / [activeTier] directly. */
class FakeAiStatusRepository(
    tier: AiTier = AiTier.NONE,
    state: ModelState = ModelState(PlatformAiStatus.UNSUPPORTED, null, DeviceState.DEFAULT_LOCAL_MODEL),
    /** Percent values emitted by [setUpPlatformModel]. */
    var setUpProgress: List<Int> = listOf(0, 50, 100),
) : AiStatusRepository {
    override val modelState = MutableStateFlow(state)
    override val activeTier = MutableStateFlow(tier)
    var refreshCalls: Int = 0
        private set

    override suspend fun refresh() { refreshCalls++ }

    override fun setUpPlatformModel(): Flow<Int> = flow {
        modelState.value = modelState.value.copy(platform = PlatformAiStatus.SETTING_UP)
        setUpProgress.forEach { emit(it) }
        modelState.value = modelState.value.copy(platform = PlatformAiStatus.AVAILABLE)
    }
}

/** Scripted [LocalModelController]: [offer] and [tryItResult] are set by the test; actions update [model]. */
class FakeLocalModelController(
    var offer: LocalModelOffer = LocalModelOffer.Offer(
        modelId = "test-model", name = "Test model", sizeBytes = 800_000_000L, freeBytesNeeded = 1_600_000_000L,
        licenceName = "Apache-2.0", licenceUrl = "https://example.invalid/licence", smallerOption = null,
    ),
    var tryItResult: TryItResult = TryItResult.Success("Open the laptop", firstStepMs = 900, totalMs = 4_000),
) : LocalModelController {
    private val mutable = MutableStateFlow(DeviceState.DEFAULT_LOCAL_MODEL)
    override val state: StateFlow<LocalModel> = mutable
    val model: StateFlow<LocalModel> = mutable

    /** When set, [download] ends FAILED with this reason. */
    var failDownloadWith: ModelFailure? = null

    /** When true, [download] stops at DOWNLOADING (0 bytes) so a test can drive progress with [setModel]. */
    var holdDownload: Boolean = false

    /** Pushes any state, e.g. a progress tick of a running download. */
    fun setModel(model: LocalModel) { mutable.value = model }

    override fun offer(): LocalModelOffer = offer

    override suspend fun download(modelId: String, wifiOnly: Boolean) {
        val failure = failDownloadWith
        val size = (offer as? LocalModelOffer.Offer)?.sizeBytes
        mutable.value = when {
            failure != null -> mutable.value.copy(status = LocalModelStatus.FAILED, modelId = modelId, failure = failure)
            holdDownload -> mutable.value.copy(
                status = LocalModelStatus.DOWNLOADING, modelId = modelId, sizeBytes = size, downloadedBytes = 0L, failure = null,
            )
            else -> mutable.value.copy(status = LocalModelStatus.INSTALLED, modelId = modelId, failure = null)
        }
    }

    override suspend fun pause() { mutable.value = mutable.value.copy(status = LocalModelStatus.PAUSED) }

    override suspend fun resume() { mutable.value = mutable.value.copy(status = LocalModelStatus.DOWNLOADING) }

    override suspend fun cancel() { mutable.value = DeviceState.DEFAULT_LOCAL_MODEL }

    /** Calls of [resumeInterrupted]; it reports whether a download is under way. */
    var resumeInterruptedCalls: Int = 0
        private set

    override suspend fun resumeInterrupted(): Boolean {
        resumeInterruptedCalls++
        return mutable.value.status in setOf(LocalModelStatus.QUEUED, LocalModelStatus.DOWNLOADING, LocalModelStatus.VERIFYING)
    }

    override suspend fun delete() { mutable.value = DeviceState.DEFAULT_LOCAL_MODEL }

    override suspend fun tryIt(): TryItResult = tryItResult
}
