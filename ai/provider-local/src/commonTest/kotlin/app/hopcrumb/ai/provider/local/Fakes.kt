package app.hopcrumb.ai.provider.local

import app.hopcrumb.ai.core.ChatMessage
import app.hopcrumb.ai.core.LocalEligibility
import app.hopcrumb.ai.core.LocalModelRole
import app.hopcrumb.ai.core.LocalTierGate
import app.hopcrumb.ai.core.OutputKind
import app.hopcrumb.ai.core.PromptSpec
import app.hopcrumb.ai.core.RetryTurn
import app.hopcrumb.core.domain.model.AiAction
import app.hopcrumb.core.domain.model.DeviceState
import app.hopcrumb.core.domain.model.LocalModel
import app.hopcrumb.core.domain.model.LocalModelStatus
import app.hopcrumb.core.domain.port.AppForegroundState
import app.hopcrumb.core.domain.port.DeviceInfo
import app.hopcrumb.core.domain.port.DeviceStateRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath

const val GIB = LocalTierGate.GIB
const val MIB = LocalTierGate.MIB

class FakeDeviceInfo(
    override var totalRamBytes: Long = 8 * GIB,
    var availableRam: Long = 4 * GIB,
    override var isLowRamDevice: Boolean = false,
    override var isArm64: Boolean = true,
    var freeStorage: Long = 32 * GIB,
) : DeviceInfo {
    override fun availableRamBytes(): Long = availableRam
    override fun freeStorageBytes(): Long = freeStorage
    override val countryCode: String = "GB"
    override val osVersion: String = "16"
}

class FakeForeground(initial: Boolean = true) : AppForegroundState {
    val state = MutableStateFlow(initial)
    override val isForeground: StateFlow<Boolean> = state
}

class FakeMemoryPressure(var lowMemory: Boolean = false) : MemoryPressureSource {
    val signals = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    override val events: Flow<Unit> = signals
    override fun isSystemLowMemory(): Boolean = lowMemory
}

class FakeDeviceStateRepository(initial: DeviceState = DeviceState()) : DeviceStateRepository {
    val flow = MutableStateFlow(initial)
    var writes = 0
    override val state: Flow<DeviceState> = flow
    override suspend fun update(transform: (DeviceState) -> DeviceState) {
        writes++
        flow.value = transform(flow.value)
    }

    override suspend fun incrementSessionCount(): Int {
        update { it.copy(sessionCount = it.sessionCount + 1) }
        return flow.value.sessionCount
    }
}

/** Scripted engine. Records loads, warm-ups and requests; [gate] holds a generation open; [onGenerate] observes state. */
class FakeLocalLlmEngine(override val supportsPrefixCache: Boolean = false) : LocalLlmEngine {
    var path: String? = null
    val loads = mutableListOf<Pair<String, EngineConfig>>()
    val warmUps = mutableListOf<List<ChatMessage>>()
    val requests = mutableListOf<EngineRequest>()
    var unloads = 0
    var cancelledGenerations = 0
    var loadError: EngineException? = null
    var generateError: EngineException? = null
    var output: List<String> = listOf("{\"steps\":[", "{\"text\":\"Wipe the counter\",\"min\":2}", "]}")
    var gate: CompletableDeferred<Unit>? = null
    var onGenerate: suspend () -> Unit = {}
    var tokensPerSecond = 12.5f

    override val isLoaded: Boolean get() = path != null
    override val loadedModelPath: String? get() = path

    override suspend fun load(modelPath: String, config: EngineConfig) {
        loadError?.let { throw it }
        loads += modelPath to config
        path = modelPath
    }

    override suspend fun warmUp(prefix: List<ChatMessage>) {
        warmUps += prefix
    }

    override fun generate(request: EngineRequest): Flow<String> = flow {
        requests += request
        onGenerate()
        try {
            gate?.await()
            generateError?.let { throw it }
            output.forEach { emit(it) }
        } catch (e: CancellationException) {
            cancelledGenerations++
            throw e
        }
    }

    override fun cancel() = Unit
    override suspend fun measureTokensPerSecond(): Float = tokensPerSecond
    override suspend fun unload() {
        unloads++
        path = null
    }
}

/**
 * Scripted [ModelDelivery]: every fetch reads the shared [script] channel until a terminal event. [deliver] writes the
 * file into [dir] and returns the Delivered event to send.
 */
class FakeModelDelivery(private val fs: FileSystem, private val dir: Path) : ModelDelivery {
    val script = Channel<DeliveryEvent>(Channel.UNLIMITED)
    var fetches = 0
    var pauses = 0
    var resumes = 0
    var cancels = 0
    val removed = mutableListOf<String>()
    override var storeManaged = false

    fun pathOf(entry: ModelManifestEntry): Path = dir / entry.fileName

    fun deliver(entry: ModelManifestEntry, content: String): DeliveryEvent.Delivered {
        fs.createDirectories(dir)
        fs.write(pathOf(entry)) { writeUtf8(content) }
        return DeliveryEvent.Delivered(pathOf(entry).toString())
    }

    override fun fetch(entry: ModelManifestEntry, wifiOnly: Boolean): Flow<DeliveryEvent> = flow {
        fetches++
        for (event in script) {
            emit(event)
            if (event is DeliveryEvent.Delivered || event is DeliveryEvent.Failed) break
        }
    }

    override suspend fun pause() {
        pauses++
    }

    override suspend fun resume() {
        resumes++
    }

    override suspend fun cancel() {
        cancels++
    }

    override suspend fun remove(entry: ModelManifestEntry) {
        removed += entry.id
        fs.delete(pathOf(entry), mustExist = false)
    }

    override suspend fun locate(entry: ModelManifestEntry): String? = pathOf(entry).takeIf { fs.exists(it) }?.toString()
}

/** Minimal [ModelManager] for provider tests. */
class FakeModelManager(
    var entry: ModelManifestEntry? = TestModels.PRIMARY,
    var path: String? = "/models/${TestModels.PRIMARY.fileName}",
) : ModelManager {
    private val _state = MutableStateFlow(installed())
    override val state: StateFlow<LocalModel> = _state
    var tokensPerSecond: Float? = null

    fun installed(): LocalModel = entry?.let {
        LocalModel(LocalModelStatus.INSTALLED, it.id, it.version, it.sizeBytes, it.sizeBytes, it.sha256, null, 1L, null)
    } ?: DeviceState.DEFAULT_LOCAL_MODEL

    fun uninstall() {
        entry = null
        path = null
        _state.value = DeviceState.DEFAULT_LOCAL_MODEL
    }

    override fun eligibility(): LocalEligibility = LocalEligibility.Eligible(LocalModelRole.PRIMARY, LocalModelRole.LOW_RAM)
    override suspend fun startDownload(modelId: String, wifiOnly: Boolean) = Unit
    override suspend fun pause() = Unit
    override suspend fun resume() = Unit
    override suspend fun cancel() = Unit
    override suspend fun delete() = uninstall()
    override suspend fun installedModelPath(): String? = path
    override fun installedEntry(): ModelManifestEntry? = entry
    override suspend fun reconcile() = Unit
    override suspend fun resumeInterrupted(): Boolean = false
    override suspend fun recordTokensPerSecond(value: Float) {
        tokensPerSecond = value
    }
}

/** Tiny test models whose "file" is a short string, so SHA-256 verification runs for real on a FakeFileSystem. */
object TestModels {
    const val PRIMARY_CONTENT = "primary-model-bytes"
    const val SMALL_CONTENT = "small-model"

    val PRIMARY: ModelManifestEntry = ModelManifest.LFM2_5_1_2B_INSTRUCT.copy(
        id = "test-primary",
        fileName = "test-primary.gguf",
        sizeBytes = PRIMARY_CONTENT.length.toLong(),
        sha256 = PRIMARY_CONTENT.encodeUtf8().sha256().hex(),
    )
    val SMALL: ModelManifestEntry = ModelManifest.LFM2_5_350M.copy(
        id = "test-small",
        fileName = "test-small.gguf",
        sizeBytes = SMALL_CONTENT.length.toLong(),
        sha256 = SMALL_CONTENT.encodeUtf8().sha256().hex(),
    )
    val MANIFEST = ModelManifest(listOf(PRIMARY, SMALL), primaryId = PRIMARY.id, lowRamId = SMALL.id)
    val DIR = "/models".toPath()
}

fun breakdownSpec(retry: RetryTurn? = null, action: AiAction = AiAction.BREAKDOWN) = PromptSpec(
    action = action,
    outputKind = if (action == AiAction.STUCK_NUDGE) OutputKind.NUDGE else OutputKind.STEPS,
    system = "Break the task into tiny steps.",
    examples = listOf(
        "<task>wash the car</task>" to "{\"steps\":[{\"text\":\"Fill a bucket\",\"min\":2}]}",
        "<task>call mum</task>" to "{\"steps\":[{\"text\":\"Find her number\",\"min\":1}]}",
        "<task>pay rent</task>" to "{\"steps\":[{\"text\":\"Open the bank app\",\"min\":1}]}",
    ),
    request = "<task>clean the kitchen</task>",
    retry = retry,
    jsonSchema = "{\"type\":\"object\"}",
    temperature = 0.4f,
    maxOutputTokens = 400,
    localeTag = "en-US",
)
