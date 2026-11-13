package app.hopcrumb.feature.support

import androidx.compose.runtime.Immutable

/** Region of the crisis lines shown in X1 (plan §6.5.7; chosen from `DeviceInfo.countryCode`; OD-14). */
enum class SupportRegion {
    /** United States and Canada: call or text 988, emergency 911. */
    US_CA,

    /** United Kingdom: Samaritans 116 123, emergency 999. */
    UK,

    /** Ireland: Samaritans 116 123, emergency 112. */
    IE,

    /** Australia: Lifeline 13 11 14, emergency 000. */
    AU,

    /** Anywhere else: local emergency number and findahelpline.com. */
    OTHER,
}

/** X1 support card. Never blocks; the dump is saved as usual. */
@Immutable
data class SupportUiState(
    val region: SupportRegion = SupportRegion.OTHER,
    /** Every sentence matched, so nothing was turned into tasks ("Saved. Nothing to turn into tasks right now."). */
    val nothingLeftToSort: Boolean = false,
)

sealed interface SupportEvent {
    /** Open the dialler with [number] filled in (`ExternalActions`; the app places no call). */
    data class Call(val number: String) : SupportEvent

    /** Open the messaging app with [number] filled in. */
    data class Text(val number: String) : SupportEvent

    /** Open [url] in the browser (findahelpline.com). */
    data class OpenUrl(val url: String) : SupportEvent

    /** "Continue to my list". */
    data object Continue : SupportEvent

    /** Close button, swipe down or back. */
    data object Dismiss : SupportEvent
}

/** Numbers and URLs per region (OD-14: the owner verifies every number before release). */
object SupportNumbers {
    const val US_CA_LINE = "988"
    const val UK_IE_LINE = "116123"
    const val AU_LINE = "131114"
    const val FIND_A_HELPLINE_URL = "https://findahelpline.com"
}
