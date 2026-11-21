package app.hopcrumb.ai.core

import app.hopcrumb.core.domain.model.AiPreference
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.LocalModel
import app.hopcrumb.core.domain.model.LocalModelStatus
import app.hopcrumb.core.domain.model.ModelState
import app.hopcrumb.core.domain.model.PlatformAiStatus
import app.hopcrumb.core.domain.port.AiStatusRepository
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.DeviceStateRepository
import app.hopcrumb.core.domain.port.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Full LOCAL model state, provided by `:ai:provider-local` (`ModelManager.state`) when that tier is built in. */
interface LocalModelSource {
    val state: StateFlow<LocalModel>
}

/** The outcome of one tier resolution, with the providers and capabilities it was based on. */
data class TierResolution(
    val tier: AiTier,
    val preference: AiPreference,
    val platform: AiProvider?,
    val platformCapability: AiCapability?,
    val local: AiProvider?,
    val localCapability: AiCapability?,
    val guards: TierGuards,
    /** LOCAL could take a request now (used for the PLATFORM → LOCAL hop of plan §6.3.5). */
    val localUsable: Boolean = false,
) {
    /** The provider for [tier], or null for NONE. */
    val provider: AiProvider? get() = when (tier) {
        AiTier.PLATFORM -> platform
        AiTier.LOCAL -> local
        AiTier.NONE -> null
    }

    fun capabilityOf(tier: AiTier): AiCapability? = when (tier) {
        AiTier.PLATFORM -> platformCapability
        AiTier.LOCAL -> localCapability
        AiTier.NONE -> null
    }
}

/**
 * [AiStatusRepository] of `:ai:core`. Providers are optional (none are registered while the app ships NONE only); with
 * no providers every resolution is NONE.
 */
class DefaultAiStatusRepository(
    providers: List<AiProvider>,
    private val resolver: TierResolver,
    private val guardStore: AiGuardStore,
    private val clock: Clock,
    private val settings: SettingsRepository? = null,
    private val localModelSource: LocalModelSource? = null,
    private val localTierEnabled: Boolean = true,
    /** The persisted LOCAL model record, used when `:ai:provider-local` binds no [LocalModelSource]. */
    private val deviceState: DeviceStateRepository? = null,
) : AiStatusRepository, TierResolutionSource {

    private val platformProvider: AiProvider? = providers.firstOrNull { it.tier == AiTier.PLATFORM }
    private val localProvider: AiProvider? = providers.firstOrNull { it.tier == AiTier.LOCAL }

    private val _modelState = MutableStateFlow(
        ModelState(platform = PlatformAiStatus.UNKNOWN, platformModelName = null, local = localModelFor(null)),
    )
    override val modelState: StateFlow<ModelState> = _modelState.asStateFlow()

    private val _activeTier = MutableStateFlow(AiTier.NONE)
    override val activeTier: StateFlow<AiTier> = _activeTier.asStateFlow()

    override suspend fun refresh() {
        resolve()
    }

    /** Re-reads capabilities and the preference, publishes them, and returns the resolution. */
    override suspend fun resolve(): TierResolution {
        guardStore.load()
        val pref = runCatchingNonCancel { settings?.settings?.first()?.aiPreference } ?: AiPreference.AUTO
        val platformCap = platformProvider?.let { safeCapability(it) }
        val localCap = localProvider?.let { safeCapability(it) }
        val guards = guardStore.guards.value
        val tier = resolver.resolve(pref, platformCap, localCap, guards, clock.nowMs())
        _modelState.value = ModelState(
            platform = platformCap?.status ?: PlatformAiStatus.UNKNOWN,
            platformModelName = platformCap?.modelName,
            local = localModelSource?.state?.value
                ?: runCatchingNonCancel { deviceState?.state?.first()?.localModel }?.takeIf { localTierEnabled }
                ?: localModelFor(localCap),
        )
        _activeTier.value = tier
        return TierResolution(
            tier = tier,
            preference = pref,
            platform = platformProvider,
            platformCapability = platformCap,
            local = localProvider,
            localCapability = localCap,
            guards = guards,
            localUsable = resolver.isLocalUsable(localCap, guards),
        )
    }

    override fun setUpPlatformModel(): Flow<Int> = platformProvider?.setUp() ?: emptyFlow()

    /**
     * A PLATFORM check that never answers (ML Kit that failed to initialise leaves `checkStatus()` pending forever:
     * Pixel 6a release build 4) must not hold back LOCAL or the request: after [PLATFORM_CHECK_TIMEOUT_MS] it is
     * UNKNOWN, which is re-checked at the next resolution anyway.
     */
    private suspend fun safeCapability(provider: AiProvider): AiCapability = try {
        if (provider.tier == AiTier.PLATFORM) {
            withTimeoutOrNull(PLATFORM_CHECK_TIMEOUT_MS) { provider.capability() } ?: AiCapability.unknown(provider.tier)
        } else {
            provider.capability()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        AiCapability.unknown(provider.tier)
    }

    private fun localModelFor(cap: AiCapability?): LocalModel = LocalModel(
        status = when {
            !localTierEnabled -> LocalModelStatus.NOT_ELIGIBLE
            cap?.status == PlatformAiStatus.AVAILABLE -> LocalModelStatus.INSTALLED
            else -> LocalModelStatus.NOT_INSTALLED
        },
        modelId = cap?.modelName,
        version = null,
        sizeBytes = null,
        downloadedBytes = 0L,
        sha256 = null,
        failure = null,
        installedAt = null,
        measuredTokensPerSec = null,
    )

    internal companion object {
        const val PLATFORM_CHECK_TIMEOUT_MS = 3_000L
    }
}
