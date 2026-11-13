package app.hopcrumb.feature.settings

import androidx.compose.runtime.Immutable

/** S6 About (AC-F11-7). */
@Immutable
data class AboutUiState(val appVersion: String = "")

sealed interface AboutEvent {
    data object Back : AboutEvent

    /** Opens X1 (the support card with regional crisis lines). */
    data object OpenCrisisResources : AboutEvent
    data object OpenLicences : AboutEvent

    /** Opens the email app with nothing attached. */
    data object SendFeedback : AboutEvent
    data object RateApp : AboutEvent
    data object OpenHowItWorks : AboutEvent
}
