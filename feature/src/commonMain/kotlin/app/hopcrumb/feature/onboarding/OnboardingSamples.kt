package app.hopcrumb.feature.onboarding

internal object OnboardingSamples {
    val welcome = WelcomeUiState()
    val welcomeDisclaimer = WelcomeUiState(disclaimerOpen = true)

    private val offer = HelperOffer(sizeMb = 812, freeSpaceNeededMb = 1836, wifiOnly = true)
    val detecting = HowItWorksUiState(variant = HowItWorksVariant.DETECTING)
    val platform = HowItWorksUiState(variant = HowItWorksVariant.PLATFORM_AVAILABLE)
    val needsSetup = HowItWorksUiState(variant = HowItWorksVariant.PLATFORM_NEEDS_SETUP)
    val local = HowItWorksUiState(variant = HowItWorksVariant.LOCAL_ELIGIBLE, offer = offer)
    val none = HowItWorksUiState(variant = HowItWorksVariant.NONE)
    val noNetwork = local.copy(notice = HowItWorksNotice.NoNetwork)
    val noSpace = local.copy(notice = HowItWorksNotice.NoSpace(neededMb = 1836))
}
