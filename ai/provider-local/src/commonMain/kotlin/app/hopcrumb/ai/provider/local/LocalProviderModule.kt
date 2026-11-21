package app.hopcrumb.ai.provider.local

import app.hopcrumb.ai.core.AiProvider
import app.hopcrumb.ai.core.LocalModelSource
import app.hopcrumb.core.common.AppConfig
import app.hopcrumb.core.common.AppDispatchers
import app.hopcrumb.core.common.ModelDelivery as DeliveryChannel
import app.hopcrumb.core.domain.port.AiStatusRepository
import app.hopcrumb.core.domain.port.AppForegroundState
import app.hopcrumb.core.domain.port.AppPaths
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.DeviceInfo
import app.hopcrumb.core.domain.port.DeviceStateRepository
import app.hopcrumb.core.domain.port.LocalModelController
import app.hopcrumb.core.domain.port.ModelDownloadSurface
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import okio.FileSystem
import okio.Path.Companion.toPath
import org.koin.core.module.Module
import org.koin.dsl.bind
import org.koin.dsl.binds
import org.koin.dsl.module

/** Process-lifetime scope for downloads, the speed probe and unload timers of the LOCAL tier. */
class LocalAiScope(dispatcher: CoroutineDispatcher) {
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + dispatcher)
}

/** Used until `:platform` binds [DeviceInfo]: reports a device that is not eligible, so LOCAL stays off safely. */
internal object UnknownDeviceInfo : DeviceInfo {
    override val totalRamBytes: Long = 0L
    override fun availableRamBytes(): Long = 0L
    override val isLowRamDevice: Boolean = true
    override val isArm64: Boolean = false
    override fun freeStorageBytes(): Long = 0L
    override val countryCode: String = ""
    override val osVersion: String = ""
}

/**
 * Koin bindings of :ai:provider-local, included only through `localTierModule` in :shared (src/localOn) when
 * hopcrumb.localTierEnabled=true:
 * - [LocalLlmProvider] as [AiProvider] (collected by `aiCoreModule` with `getAll<AiProvider>()`),
 * - [DefaultModelManager] as [ModelManager] and `:ai:core` [LocalModelSource],
 * - [DefaultLocalModelController] as the domain [LocalModelController],
 * - [ModelDownloadObserver], created at start: drives the [ModelDownloadSurface] (Android download notification) and
 *   re-resolves the tier when a download finishes,
 * - [LlamatikEngine] as [LocalLlmEngine], [MemoryPressureSource] and [NetworkStatus] per platform,
 * - the [ModelDelivery] picked by [DeliveryChoice]: Play AI packs in an Android release build with
 *   hopcrumb.modelDelivery=aipack, [HttpModelDelivery] when a download URL is configured, else the debug side-load
 *   ([DebugModelDelivery]); a release build with no channel turns LOCAL off (no download offer).
 *
 * Needs: `AiGuardStore`, `PromptCatalog` (`:ai:core`), [AppPaths] and [Clock] (`:platform`). Uses when bound:
 * [DeviceInfo] (else LOCAL is not eligible), [AppForegroundState], [DeviceStateRepository] (persisted model state),
 * [AppConfig], [AppDispatchers].
 */
val localProviderModule: Module = module {
    includes(platformLocalModule())

    single { ModelManifest.CURRENT }
    single { LocalAiScope((getOrNull<AppDispatchers>() ?: AppDispatchers()).default) }
    single<LocalLlmEngine> { LlamatikEngine((getOrNull<AppDispatchers>() ?: AppDispatchers()).io.limitedParallelism(1)) }
    single { DeliveryChoice.from(getOrNull<AppConfig>(), get<ModelManifest>(), aiPackAvailable = platformAiPackAvailable) }
    single<ModelDelivery> {
        val modelsDir = get<AppPaths>().modelsDir.toPath()
        when (get<DeliveryChoice>()) {
            DeliveryChoice.AI_PACK -> platformAiPackDelivery()?.let { DetachingStoreDelivery(it, modelsDir, FileSystem.SYSTEM) }
                ?: DebugModelDelivery(searchDirs = listOf(modelsDir), fileSystem = FileSystem.SYSTEM)
            DeliveryChoice.HTTP -> platformHttpDelivery(
                urlFor = { entry -> HttpModelDelivery.urlFor(entry, getOrNull<AppConfig>()?.modelBaseUrl) },
                dir = modelsDir,
                network = getOrNull<NetworkStatus>() ?: AssumeUnmeteredNetwork,
                io = (getOrNull<AppDispatchers>() ?: AppDispatchers()).io,
            )
            DeliveryChoice.SIDE_LOAD, DeliveryChoice.NONE ->
                DebugModelDelivery(searchDirs = listOf(modelsDir), fileSystem = FileSystem.SYSTEM)
        }
    }

    single {
        val clock = get<Clock>()
        DefaultModelManager(
            manifest = get(),
            delivery = get(),
            fileSystem = FileSystem.SYSTEM,
            device = getOrNull<DeviceInfo>() ?: UnknownDeviceInfo,
            localTierEnabled = (getOrNull<AppConfig>()?.localTierEnabled ?: true) && get<DeliveryChoice>() != DeliveryChoice.NONE,
            scope = get<LocalAiScope>().scope,
            io = (getOrNull<AppDispatchers>() ?: AppDispatchers()).io,
            clock = clock::nowMs,
            store = getOrNull<DeviceStateRepository>(),
            // Resolved lazily: the provider depends on the manager.
            speedProbe = ModelSpeedProbe { path -> get<LocalLlmProvider>().measure(path) },
        )
    } binds arrayOf(ModelManager::class, LocalModelSource::class)

    single {
        LocalLlmProvider(
            engine = get(),
            models = get(),
            device = getOrNull<DeviceInfo>() ?: UnknownDeviceInfo,
            guardStore = get(),
            scope = get<LocalAiScope>().scope,
            foreground = getOrNull<AppForegroundState>(),
            memory = get(),
        )
    } bind AiProvider::class

    single<LocalModelController> {
        DefaultLocalModelController(
            manager = get(),
            provider = get(),
            manifest = get(),
            device = getOrNull<DeviceInfo>() ?: UnknownDeviceInfo,
            catalog = get(),
        )
    }

    single(createdAtStart = true) {
        ModelDownloadObserver(
            manager = get(),
            surface = getOrNull<ModelDownloadSurface>(),
            aiStatus = { getOrNull<AiStatusRepository>() },
            scope = get<LocalAiScope>().scope,
            storeShowsProgress = get<DeliveryChoice>() == DeliveryChoice.AI_PACK,
        ).also { it.start() }
    }
}

/**
 * Which [ModelDelivery] the build uses (plan §6.8):
 * - [AI_PACK]: an Android release build with `modelDelivery = AI_PACK`; Play delivers the on-demand AI packs
 *   `helper_primary` / `helper_small` (the AAB carries them, the base download stays small). Debug builds are
 *   sideloaded APKs, which have no packs, so they fall through to HTTP or the side-load.
 * - [HTTP]: `modelDelivery = HTTP` and a URL for the primary model (`AppConfig.modelBaseUrl` or a manifest `Http` source),
 * - [SIDE_LOAD]: a debug build without a URL (adb push, docs/spikes/RESULTS.md S1),
 * - [NONE]: a release build without a usable channel; LOCAL reports NOT_ELIGIBLE, so no screen offers the download.
 */
enum class DeliveryChoice {
    AI_PACK, HTTP, SIDE_LOAD, NONE;

    companion object {
        fun from(config: AppConfig?, manifest: ModelManifest, aiPackAvailable: Boolean = false): DeliveryChoice {
            val aiPack = config?.modelDelivery == DeliveryChannel.AI_PACK && !config.isDebug && aiPackAvailable &&
                listOf(manifest.primary, manifest.lowRam).all { e -> e.sources.any { it is ModelSource.PlayAiPack } }
            val http = config?.modelDelivery == DeliveryChannel.HTTP &&
                HttpModelDelivery.urlFor(manifest.primary, config.modelBaseUrl) != null
            val debugHttp = config?.isDebug == true && HttpModelDelivery.urlFor(manifest.primary, config.modelBaseUrl) != null
            return when {
                aiPack -> AI_PACK
                http || debugHttp -> HTTP
                config == null || config.isDebug -> SIDE_LOAD
                else -> NONE
            }
        }
    }
}
