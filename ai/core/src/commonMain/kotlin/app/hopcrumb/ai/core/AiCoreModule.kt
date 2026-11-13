package app.hopcrumb.ai.core

import app.hopcrumb.core.common.AppConfig
import app.hopcrumb.core.common.AppDispatchers
import app.hopcrumb.core.domain.port.AiStatusRepository
import app.hopcrumb.core.domain.port.AppForegroundState
import app.hopcrumb.core.domain.port.Clock
import app.hopcrumb.core.domain.port.DeviceStateRepository
import app.hopcrumb.core.domain.port.DumpSplitter
import app.hopcrumb.core.domain.port.PurchaseRepository
import app.hopcrumb.core.domain.port.SafetyCheck
import app.hopcrumb.core.domain.port.SafetyResult
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.core.domain.port.StepWriter
import app.hopcrumb.core.domain.port.TemplateRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.koin.core.module.Module
import org.koin.dsl.binds
import org.koin.dsl.module

/**
 * Koin bindings of `:ai:core`, included by `commonModules()` in `:shared`.
 *
 * Optional tier modules plug in by binding their provider as an [AiProvider]:
 * ```
 * single { MlKitNanoProvider(get(), get()) } bind AiProvider::class
 * ```
 * and, for LOCAL, optionally a [LocalModelSource] (full model state for Settings). With no provider bound every
 * request takes the NONE path, which is the default product today.
 *
 * Needs from other modules: [Clock] (`:platform`), [TemplateRepository] (`:data`). Uses when present:
 * [SettingsRepository] (AI preference, nudge rotation), [DeviceStateRepository] (persisted AI guards and LOCAL model
 * record), [AppForegroundState] (`:platform`), [PurchaseRepository] (Plus templates), [AppConfig] (`localTierEnabled`),
 * [AppDispatchers] (background re-warm).
 */
val aiCoreModule: Module = module {
    single { PromptCatalog() }
    single { SafetyChecker() }
    single { ReplyValidator(get()) }
    single { RuleSplitter() }
    single { TemplateMatcher() }
    single { CannedNudges(getOrNull<SettingsRepository>()) }
    single<AiGuardStorage> {
        getOrNull<DeviceStateRepository>()?.let { DeviceStateAiGuardStorage(it) } ?: InMemoryAiGuardStorage()
    }
    single { AiGuardStore(get()) }
    single { AiBackgroundScope(getOrNull<AppDispatchers>()?.default ?: Dispatchers.Default) }
    single { AiTimeouts() }
    single { ModelAllowList.CURRENT }
    single { TierResolver(localTierEnabled = getOrNull<AppConfig>()?.localTierEnabled ?: false) }
    single<TemplateSource> { RepositoryTemplateSource(get<TemplateRepository>(), getOrNull<PurchaseRepository>()) }

    single {
        DefaultAiStatusRepository(
            providers = getAll<AiProvider>(),
            resolver = get(),
            guardStore = get(),
            clock = get<Clock>(),
            settings = getOrNull<SettingsRepository>(),
            localModelSource = getOrNull<LocalModelSource>(),
            localTierEnabled = getOrNull<AppConfig>()?.localTierEnabled ?: false,
            deviceState = getOrNull<DeviceStateRepository>(),
        )
    } binds arrayOf(AiStatusRepository::class, TierResolutionSource::class)

    single<StepWriter> {
        TieredStepWriter(
            tiers = get<DefaultAiStatusRepository>(),
            guardStore = get(),
            catalog = get(),
            validator = get(),
            safety = get(),
            splitter = get(),
            matcher = get(),
            templates = get(),
            nudges = get(),
            foreground = getOrNull<AppForegroundState>() ?: AlwaysForeground,
            clock = get<Clock>(),
            timeouts = get(),
            prewarmScope = get<AiBackgroundScope>().scope,
        )
    }

    // Domain service ports (plan §5.1 use cases ProcessDump, BreakDownTask, …).
    single<SafetyCheck> { SafetyCheckAdapter(get()) }
    single<DumpSplitter> { DumpSplitterAdapter(get()) }
}

/** [SafetyCheck] port over [SafetyChecker]. */
class SafetyCheckAdapter(private val checker: SafetyChecker) : SafetyCheck {
    override fun check(text: String): SafetyResult {
        val r = checker.check(text)
        return if (r.matched) SafetyResult(flagged = true, safeText = r.cleanedText) else SafetyResult.clear(text)
    }
}

/** [DumpSplitter] port over [RuleSplitter]. */
class DumpSplitterAdapter(private val splitter: RuleSplitter) : DumpSplitter {
    override fun split(text: String): List<String> = splitter.split(text)
}

/**
 * Process-lifetime scope for fire-and-forget AI housekeeping (the LOCAL prefix re-warm of plan §6.6.3). It lives as
 * long as the Koin graph; nothing in it holds user data or outlives a request's need.
 */
class AiBackgroundScope(dispatcher: CoroutineDispatcher) {
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + dispatcher)
}

/** Used only until `:platform` binds [AppForegroundState]. */
private object AlwaysForeground : AppForegroundState {
    override val isForeground: StateFlow<Boolean> = MutableStateFlow(true)
}
