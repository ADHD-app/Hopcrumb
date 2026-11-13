package app.hopcrumb.feature.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.hopcrumb.core.designsystem.component.HopcrumbTopBar
import app.hopcrumb.core.designsystem.component.NoticeCard
import app.hopcrumb.core.designsystem.component.Paragraph
import app.hopcrumb.core.designsystem.component.PrimaryButton
import app.hopcrumb.core.designsystem.component.ScreenScaffold
import app.hopcrumb.core.designsystem.component.SecondaryButton
import app.hopcrumb.core.designsystem.component.SwitchRow
import app.hopcrumb.core.designsystem.component.TertiaryButton
import app.hopcrumb.core.designsystem.resources.*
import app.hopcrumb.core.designsystem.theme.Sizes
import app.hopcrumb.core.designsystem.theme.Spacing
import org.jetbrains.compose.resources.stringResource

/**
 * O2 How your steps get written: exactly one AC-F1-3 variant, the download offer (AC-F1-5), notices.
 * Test tags: `how_it_works_screen`, `how_it_works_back_button`, `how_it_works_skip_button`, `how_it_works_detecting`,
 * `how_it_works_variant_text`, `how_it_works_offer`, `how_it_works_wifi_switch`, `how_it_works_notice`,
 * `how_it_works_continue_button`, `how_it_works_set_up_button`, `how_it_works_not_now_button`,
 * `how_it_works_download_button`, `how_it_works_templates_button`.
 */
@Composable
fun HowItWorksScreen(state: HowItWorksUiState, onEvent: (HowItWorksEvent) -> Unit, modifier: Modifier = Modifier) {
    ScreenScaffold(
        tag = "how_it_works_screen",
        modifier = modifier,
        topBar = {
            HopcrumbTopBar(
                title = stringResource(Res.string.screen_how_it_works),
                onBack = { onEvent(HowItWorksEvent.Back) },
                tagPrefix = "how_it_works",
            ) {
                if (!state.fromSettings) {
                    TertiaryButton(
                        text = stringResource(Res.string.action_skip),
                        onClick = { onEvent(HowItWorksEvent.Skip) },
                        modifier = Modifier.testTag("how_it_works_skip_button"),
                    )
                }
            }
        },
        bottomBar = { HowItWorksButtons(state, onEvent) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.xl, vertical = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            when (state.variant) {
                HowItWorksVariant.DETECTING -> Row(
                    modifier = Modifier.fillMaxWidth().testTag("how_it_works_detecting")
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    CircularProgressIndicator(modifier = Modifier.padding(Spacing.xs))
                    Paragraph(stringResource(Res.string.onboarding_detecting), modifier = Modifier.weight(1f))
                }
                else -> Text(
                    text = variantText(state),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.testTag("how_it_works_variant_text"),
                )
            }
            val offer = state.offer
            if (state.variant == HowItWorksVariant.LOCAL_ELIGIBLE && offer != null && state.notice == null) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().testTag("how_it_works_offer"),
                ) {
                    Column(Modifier.padding(vertical = Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Paragraph(
                            stringResource(Res.string.onboarding_offer_size, offer.sizeMb.toString()),
                            modifier = Modifier.padding(horizontal = Spacing.screenGutter),
                        )
                        Paragraph(
                            stringResource(Res.string.onboarding_offer_space, offer.freeSpaceNeededMb.toString()),
                            modifier = Modifier.padding(horizontal = Spacing.screenGutter),
                        )
                        SwitchRow(
                            title = stringResource(Res.string.onboarding_offer_wifi),
                            checked = offer.wifiOnly,
                            onCheckedChange = { onEvent(HowItWorksEvent.WifiOnlyChanged(it)) },
                            modifier = Modifier.testTag("how_it_works_wifi_switch"),
                        )
                        Paragraph(
                            stringResource(Res.string.onboarding_offer_one_way),
                            muted = true,
                            modifier = Modifier.padding(horizontal = Spacing.screenGutter),
                        )
                    }
                }
            }
            when (val notice = state.notice) {
                HowItWorksNotice.NoNetwork -> NoticeCard(
                    text = stringResource(Res.string.onboarding_no_network),
                    tag = "how_it_works_notice",
                )
                is HowItWorksNotice.NoSpace -> NoticeCard(
                    text = stringResource(Res.string.onboarding_no_space, notice.neededMb.toString()),
                    tag = "how_it_works_notice",
                )
                null -> Unit
            }
        }
    }
}

@Composable
private fun variantText(state: HowItWorksUiState): String = when (state.variant) {
    HowItWorksVariant.PLATFORM_AVAILABLE -> stringResource(Res.string.onboarding_variant_platform)
    HowItWorksVariant.PLATFORM_NEEDS_SETUP -> stringResource(Res.string.onboarding_variant_needs_setup)
    HowItWorksVariant.LOCAL_ELIGIBLE ->
        stringResource(Res.string.onboarding_variant_local, (state.offer?.sizeMb ?: 0).toString())
    HowItWorksVariant.NONE, HowItWorksVariant.DETECTING -> stringResource(Res.string.onboarding_variant_none)
}

@Composable
private fun HowItWorksButtons(state: HowItWorksUiState, onEvent: (HowItWorksEvent) -> Unit) {
    val continueButton = @Composable {
        PrimaryButton(
            text = stringResource(Res.string.action_continue),
            onClick = { onEvent(HowItWorksEvent.Continue) },
            enabled = state.variant != HowItWorksVariant.DETECTING,
            modifier = Modifier.testTag("how_it_works_continue_button"),
        )
    }
    if (state.notice != null) {
        continueButton()
        return
    }
    when (state.variant) {
        HowItWorksVariant.DETECTING, HowItWorksVariant.PLATFORM_AVAILABLE, HowItWorksVariant.NONE -> continueButton()
        HowItWorksVariant.PLATFORM_NEEDS_SETUP -> {
            PrimaryButton(
                text = stringResource(Res.string.onboarding_set_it_up),
                onClick = { onEvent(HowItWorksEvent.SetUp) },
                modifier = Modifier.testTag("how_it_works_set_up_button"),
            )
            TertiaryButton(
                text = stringResource(Res.string.onboarding_not_now),
                onClick = { onEvent(HowItWorksEvent.NotNow) },
                modifier = Modifier.fillMaxWidth().testTag("how_it_works_not_now_button"),
            )
        }
        // AC-F1-4: equal size and weight, neither pre-selected.
        HowItWorksVariant.LOCAL_ELIGIBLE -> {
            SecondaryButton(
                text = stringResource(Res.string.onboarding_download_helper),
                onClick = { onEvent(HowItWorksEvent.DownloadHelper) },
                minHeight = Sizes.primaryButtonHeight,
                modifier = Modifier.fillMaxWidth().testTag("how_it_works_download_button"),
            )
            SecondaryButton(
                text = stringResource(Res.string.onboarding_use_templates),
                onClick = { onEvent(HowItWorksEvent.UseTemplates) },
                minHeight = Sizes.primaryButtonHeight,
                modifier = Modifier.fillMaxWidth().testTag("how_it_works_templates_button"),
            )
        }
    }
}

/** Temporary nav entry until the ViewModel agent wires HowItWorksViewModel; keeps :shared compiling. */
@Composable
fun HowItWorksScreen(onBack: () -> Unit, onContinue: () -> Unit) {
    var state by remember { mutableStateOf(HowItWorksUiState(variant = HowItWorksVariant.NONE)) }
    HowItWorksScreen(state = state, onEvent = { event ->
        when (event) {
            HowItWorksEvent.Back -> onBack()
            is HowItWorksEvent.WifiOnlyChanged -> state = state.copy(offer = state.offer?.copy(wifiOnly = event.wifiOnly))
            else -> onContinue()
        }
    })
}
