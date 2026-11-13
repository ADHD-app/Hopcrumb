package app.hopcrumb.feature.support

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hopcrumb.core.domain.port.DeviceInfo
import app.hopcrumb.feature.common.SupportSheetController
import app.hopcrumb.platform.ExternalActions
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * X1 support card (plan §6.5.7), hosted once at the root of `App()`. The region comes from `DeviceInfo.countryCode`;
 * the buttons open the dialler, messages or the browser with the number filled in (no call is placed by the app).
 */
class SupportViewModel(
    private val controller: SupportSheetController,
    deviceInfo: DeviceInfo,
    private val externalActions: ExternalActions,
) : ViewModel() {
    private val region = regionFor(deviceInfo.countryCode)

    /** Null while the card is closed. */
    val uiState: StateFlow<SupportUiState?> = controller.request
        .map { request -> request?.let { SupportUiState(region = region, nothingLeftToSort = it.nothingLeftToSort) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun onEvent(event: SupportEvent) {
        when (event) {
            is SupportEvent.Call -> externalActions.dial(event.number)
            is SupportEvent.Text -> externalActions.sms(event.number)
            is SupportEvent.OpenUrl -> externalActions.openUrl(event.url)
            SupportEvent.Continue, SupportEvent.Dismiss -> controller.dismiss()
        }
    }

    companion object {
        fun regionFor(countryCode: String): SupportRegion = when (countryCode.uppercase()) {
            "US", "CA" -> SupportRegion.US_CA
            "GB", "UK" -> SupportRegion.UK
            "IE" -> SupportRegion.IE
            "AU" -> SupportRegion.AU
            else -> SupportRegion.OTHER
        }
    }
}
