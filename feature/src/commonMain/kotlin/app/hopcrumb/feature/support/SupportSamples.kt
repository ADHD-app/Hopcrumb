package app.hopcrumb.feature.support

internal object SupportSamples {
    val us = SupportUiState(region = SupportRegion.US_CA)
    val uk = SupportUiState(region = SupportRegion.UK)
    val au = SupportUiState(region = SupportRegion.AU)
    val other = SupportUiState(region = SupportRegion.OTHER)
    val usNothingLeft = SupportUiState(region = SupportRegion.US_CA, nothingLeftToSort = true)
}
