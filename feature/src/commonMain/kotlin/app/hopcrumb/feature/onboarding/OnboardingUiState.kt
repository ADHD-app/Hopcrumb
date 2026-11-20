package app.hopcrumb.feature.onboarding

import androidx.compose.runtime.Immutable
import app.hopcrumb.feature.common.HelperDownloadUi

/** O1 Welcome (F1). Nothing to set up; no permission requested (AC-F1-1). */
@Immutable
data class WelcomeUiState(
    /** The full medical disclaimer is open (from the one-line disclaimer link, AC-F13-5). */
    val disclaimerOpen: Boolean = false,
    /** Opened from Settings → "How it works" (AC-F1-9): shows Back instead of Skip. */
    val fromSettings: Boolean = false,
)

sealed interface WelcomeEvent {
    /** [Start] → O2. */
    data object Start : WelcomeEvent

    /** Skip → D1, sets `onboardingCompleted` (AC-F1-2). */
    data object Skip : WelcomeEvent

    /** Back (only when opened from Settings). */
    data object Back : WelcomeEvent

    /** The disclaimer link. */
    data object OpenDisclaimer : WelcomeEvent

    /** Closes the disclaimer dialog. */
    data object CloseDisclaimer : WelcomeEvent
}

/** The O2 variant from runtime detection (AC-F1-3); exactly one is shown. */
enum class HowItWorksVariant {
    /** "Checking what your phone can do…" (at most 2 s, then NONE and a background re-check). */
    DETECTING,

    /** (a) PLATFORM available and allow-listed. [Continue]. */
    PLATFORM_AVAILABLE,

    /** (b) PLATFORM needs setup. [Set it up] [Not now]. */
    PLATFORM_NEEDS_SETUP,

    /** (c) No usable PLATFORM, eligible for LOCAL. [Download helper] [Use templates], equal weight (AC-F1-4). */
    LOCAL_ELIGIBLE,

    /** (d) Neither. [Continue]. */
    NONE,
}

/** The download offer details of AC-F1-5. */
@Immutable
data class HelperOffer(
    val sizeMb: Int,
    /** Free space needed (size + 1 GiB margin, plan 6.3.2). */
    val freeSpaceNeededMb: Int,
    /** "Wi-Fi only", default on. */
    val wifiOnly: Boolean = true,
)

/** Download problems shown on O2 instead of the buttons (F1 states). */
sealed interface HowItWorksNotice {
    /** "No connection right now. You can download the helper later in Settings." */
    data object NoNetwork : HowItWorksNotice

    /** "You need about {n} MB free. You can do this later in Settings." */
    data class NoSpace(val neededMb: Int) : HowItWorksNotice
}

/** O2 How your steps get written. */
@Immutable
data class HowItWorksUiState(
    val variant: HowItWorksVariant = HowItWorksVariant.DETECTING,
    /** Required for [HowItWorksVariant.LOCAL_ELIGIBLE]. */
    val offer: HelperOffer? = null,
    val notice: HowItWorksNotice? = null,
    /** Opened from Settings → "How it works": Back instead of Skip; the flow does not end on D1. */
    val fromSettings: Boolean = false,
    /** A helper download already running or paused: its progress replaces the offer and the two buttons. */
    val download: HelperDownloadUi? = null,
    /** Came from the O1b preview on a phone without built-in AI: the helper offer is highlighted (buttons unchanged). */
    val highlightHelper: Boolean = false,
)

sealed interface HowItWorksEvent {
    /** [Continue] in variants (a) and (d), and after a notice. */
    data object Continue : HowItWorksEvent

    /** [Set it up] in variant (b). */
    data object SetUp : HowItWorksEvent

    /** [Not now] in variant (b). */
    data object NotNow : HowItWorksEvent

    /** [Download helper] in variant (c); the download runs in the background (AC-F1-6). */
    data object DownloadHelper : HowItWorksEvent

    /** [Use templates] in variant (c). */
    data object UseTemplates : HowItWorksEvent

    /** "Wi-Fi only" switch of the offer. */
    data class WifiOnlyChanged(val wifiOnly: Boolean) : HowItWorksEvent

    /** Skip → D1 (AC-F1-2). */
    data object Skip : HowItWorksEvent

    /** Back. */
    data object Back : HowItWorksEvent
}
