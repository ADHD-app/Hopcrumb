package app.hopcrumb.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hopcrumb.core.domain.model.PlatformAiStatus
import app.hopcrumb.core.domain.port.AiStatusRepository
import app.hopcrumb.core.domain.port.LocalModelController
import app.hopcrumb.core.domain.port.LocalModelOffer
import app.hopcrumb.core.domain.port.SettingsRepository
import app.hopcrumb.feature.common.AppScope
import app.hopcrumb.feature.common.DownloadNotificationPrompt
import app.hopcrumb.feature.common.toActiveDownloadUi
import app.hopcrumb.feature.navigation.BrainDump
import app.hopcrumb.feature.navigation.DumpPreview
import kotlinx.coroutines.async
import app.hopcrumb.feature.navigation.Home
import app.hopcrumb.feature.navigation.HowItWorks
import app.hopcrumb.feature.navigation.NavAction
import app.hopcrumb.feature.navigation.NavEffects
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** First launch ends on D1 with H1 underneath (AC-F1-7, plan §7.3 "back: D1 → H1"). */
internal val OnboardingEnd = NavAction.ResetTo(listOf(Home, BrainDump))

/**
 * O1 Welcome. Opened from Settings → "How it works" (AC-F1-9) once onboarding is complete: Back instead of Skip.
 */
private const val DETECT_TIMEOUT_MS = 2_000L

class WelcomeViewModel(
    private val settings: SettingsRepository,
    /** Null in tests that do not need the no-built-in-AI path. */
    private val aiStatus: AiStatusRepository? = null,
    private val localModels: LocalModelController? = null,
) : ViewModel() {
    private val state = MutableStateFlow(WelcomeUiState())
    val uiState: StateFlow<WelcomeUiState> = state.asStateFlow()
    private val nav = NavEffects()
    val navigation: Flow<NavAction> = nav.actions

    /**
     * True when this phone has no built-in AI (the platform model is unsupported, not just still being checked): the
     * first run then shows the O1b Brain dump preview before O2 (DumpPreview). Checked for at most 2 s, like O2.
     */
    private val noBuiltInAi = viewModelScope.async {
        val repo = aiStatus ?: return@async false
        withTimeoutOrNull(DETECT_TIMEOUT_MS) { runCatching { repo.refresh() } }
        when (repo.modelState.value.platform) {
            PlatformAiStatus.UNSUPPORTED -> true
            // Still unknown after 2 s: go by whether the helper is offered here (it is only for phones without one).
            PlatformAiStatus.UNKNOWN -> localModels?.offer() is LocalModelOffer.Offer
            PlatformAiStatus.AVAILABLE, PlatformAiStatus.NEEDS_SETUP, PlatformAiStatus.SETTING_UP -> false
        }
    }

    init {
        viewModelScope.launch {
            val fromSettings = settings.settings.first().onboardingCompleted
            state.update { it.copy(fromSettings = fromSettings) }
        }
    }

    fun onEvent(event: WelcomeEvent) {
        when (event) {
            WelcomeEvent.Start -> viewModelScope.launch {
                val fromSettings = state.value.fromSettings || settings.settings.first().onboardingCompleted
                val target = if (!fromSettings && noBuiltInAi.await()) DumpPreview else HowItWorks(fromSettings = fromSettings)
                nav.send(NavAction.Push(target))
            }
            WelcomeEvent.Skip -> viewModelScope.launch {
                settings.update { it.copy(onboardingCompleted = true) }
                nav.send(OnboardingEnd)
            }
            WelcomeEvent.Back -> nav.send(NavAction.Back)
            WelcomeEvent.OpenDisclaimer -> state.update { it.copy(disclaimerOpen = true) }
            WelcomeEvent.CloseDisclaimer -> state.update { it.copy(disclaimerOpen = false) }
        }
    }
}

/**
 * O2 How your steps get written (AC-F1-3): exactly one variant from runtime detection, "Checking…" for at most 2 s,
 * then NONE (the tier keeps resolving in the background). Every exit sets `onboardingCompleted` and ends on D1, or
 * returns to Settings when opened from there.
 */
class HowItWorksViewModel(
    private val key: HowItWorks,
    private val settings: SettingsRepository,
    private val aiStatus: AiStatusRepository,
    private val localModels: LocalModelController?,
    private val appScope: AppScope,
    private val notificationPrompt: DownloadNotificationPrompt? = null,
) : ViewModel() {
    private val state = MutableStateFlow(HowItWorksUiState(fromSettings = key.fromSettings, highlightHelper = key.highlightHelper))
    val uiState: StateFlow<HowItWorksUiState> = state.asStateFlow()
    private val nav = NavEffects()
    val navigation: Flow<NavAction> = nav.actions

    init {
        viewModelScope.launch {
            withTimeoutOrNull(DETECT_TIMEOUT_MS) { runCatching { aiStatus.refresh() } }
            state.update { it.copy(variant = detectVariant(), offer = helperOffer()) }
        }
        localModels?.let { controller ->
            viewModelScope.launch {
                controller.state.collect { model -> state.update { it.copy(download = model.toActiveDownloadUi()) } }
            }
        }
    }

    private fun detectVariant(): HowItWorksVariant {
        val model = aiStatus.modelState.value
        return when {
            model.platform == PlatformAiStatus.AVAILABLE -> HowItWorksVariant.PLATFORM_AVAILABLE
            model.platform == PlatformAiStatus.NEEDS_SETUP -> HowItWorksVariant.PLATFORM_NEEDS_SETUP
            localModels?.offer() is LocalModelOffer.Offer -> HowItWorksVariant.LOCAL_ELIGIBLE
            else -> HowItWorksVariant.NONE
        }
    }

    private fun helperOffer(): HelperOffer? {
        val offer = localModels?.offer() as? LocalModelOffer.Offer ?: return null
        return HelperOffer(sizeMb = (offer.sizeBytes / MB).toInt(), freeSpaceNeededMb = (offer.freeBytesNeeded / MB).toInt())
    }

    fun onEvent(event: HowItWorksEvent) {
        when (event) {
            HowItWorksEvent.Continue, HowItWorksEvent.NotNow, HowItWorksEvent.UseTemplates, HowItWorksEvent.Skip -> finish()
            HowItWorksEvent.SetUp -> {
                // Runs on after O2 closes (AC-F1-6: the user continues on NONE meanwhile).
                appScope.scope.launch { aiStatus.setUpPlatformModel().catch { }.collect { } }
                finish()
            }
            HowItWorksEvent.DownloadHelper -> {
                val offer = localModels?.offer() as? LocalModelOffer.Offer
                if (offer != null) {
                    val wifiOnly = state.value.offer?.wifiOnly ?: true
                    appScope.scope.launch {
                        runCatching { localModels.download(offer.modelId, wifiOnly) }
                        // Progress then shows on Home and in the notification shade (asked once, after it started).
                        notificationPrompt?.askOnce()
                    }
                }
                finish()
            }
            is HowItWorksEvent.WifiOnlyChanged -> state.update { it.copy(offer = it.offer?.copy(wifiOnly = event.wifiOnly)) }
            HowItWorksEvent.Back -> nav.send(NavAction.Back)
        }
    }

    private fun finish() {
        viewModelScope.launch {
            if (key.fromSettings) {
                // Opened from Settings: O1 and O2 sit above the settings screen.
                nav.send(NavAction.Back)
                nav.send(NavAction.Back)
            } else {
                settings.update { it.copy(onboardingCompleted = true) }
                nav.send(OnboardingEnd)
            }
        }
    }

    private companion object {
        const val MB = 1_000_000L
    }
}
