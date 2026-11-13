package app.hopcrumb.ai.provider.local

import app.hopcrumb.ai.core.AiProvider
import app.hopcrumb.ai.core.LocalModelSource
import app.hopcrumb.core.common.AppConfig
import app.hopcrumb.core.common.AppDispatchers
import app.hopcrumb.core.domain.port.AppForegroundState
import app.hopcrumb.core.domain.port.AppPaths
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.DeviceInfo
import app.hopcrumb.core.domain.port.DeviceStateRepository
import app.hopcrumb.core.domain.port.LocalModelController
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
 * - [LlamatikEngine] as [LocalLlmEngine], [DebugModelDelivery] as [ModelDelivery] (the only channel today; AI pack /
 *   HTTP / Background Assets delivery land in Phase 6/12), [MemoryPressureSource] per platform.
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
    single<ModelDelivery> {
        DebugModelDelivery(searchDirs = listOf(get<AppPaths>().modelsDir.toPath()), fileSystem = FileSystem.SYSTEM)
    }

    single {
        val clock = get<Clock>()
        DefaultModelManager(
            manifest = get(),
            delivery = get(),
            fileSystem = FileSystem.SYSTEM,
            device = getOrNull<DeviceInfo>() ?: UnknownDeviceInfo,
            localTierEnabled = getOrNull<AppConfig>()?.localTierEnabled ?: true,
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
}
