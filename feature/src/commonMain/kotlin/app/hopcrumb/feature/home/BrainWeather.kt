package app.hopcrumb.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.component.HopcrumbCard
import app.hopcrumb.core.designsystem.component.Paragraph
import app.hopcrumb.core.designsystem.component.PrimaryButton
import app.hopcrumb.core.designsystem.component.SelectableChip
import app.hopcrumb.core.designsystem.component.SheetContent
import app.hopcrumb.core.designsystem.component.TertiaryButton
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.brainweather_button_bright
import app.hopcrumb.core.designsystem.resources.brainweather_button_cd
import app.hopcrumb.core.designsystem.resources.brainweather_button_hazy
import app.hopcrumb.core.designsystem.resources.brainweather_button_idle
import app.hopcrumb.core.designsystem.resources.brainweather_button_okay
import app.hopcrumb.core.designsystem.resources.brainweather_clear
import app.hopcrumb.core.designsystem.resources.brainweather_energy_header
import app.hopcrumb.core.designsystem.resources.brainweather_energy_high
import app.hopcrumb.core.designsystem.resources.brainweather_energy_low
import app.hopcrumb.core.designsystem.resources.brainweather_energy_medium
import app.hopcrumb.core.designsystem.resources.brainweather_mood_bright
import app.hopcrumb.core.designsystem.resources.brainweather_mood_hazy
import app.hopcrumb.core.designsystem.resources.brainweather_mood_header
import app.hopcrumb.core.designsystem.resources.brainweather_mood_okay
import app.hopcrumb.core.designsystem.resources.brainweather_optin_body
import app.hopcrumb.core.designsystem.resources.brainweather_optin_title
import app.hopcrumb.core.designsystem.resources.brainweather_pause_day
import app.hopcrumb.core.designsystem.resources.brainweather_pause_day_note
import app.hopcrumb.core.designsystem.resources.brainweather_save
import app.hopcrumb.core.designsystem.resources.brainweather_sheet_body
import app.hopcrumb.core.designsystem.resources.brainweather_sheet_title
import app.hopcrumb.core.domain.model.EnergyLevel
import app.hopcrumb.core.domain.model.MoodLevel
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Spacing
import org.jetbrains.compose.resources.stringResource

/**
 * One-tap, non-judgmental entry to the check-in. When nothing is stored (or the user has not opted in) it reads as an
 * invitation; when a check-in exists it shows only a calm metaphor — never a number, score, red badge or streak.
 * Test tag: `home_brainweather_button`.
 */
@Composable
fun BrainWeatherButton(state: BrainWeatherUi, onEvent: (HomeEvent) -> Unit, modifier: Modifier = Modifier) {
    val ext = HopcrumbTheme.extendedColors
    val buttonCd = stringResource(Res.string.brainweather_button_cd)
    HopcrumbCard(
        onClick = { onEvent(HomeEvent.OpenBrainWeather) },
        color = ext.card,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.screenGutter, vertical = Spacing.xs)
            .testTag("home_brainweather_button")
            .semantics { contentDescription = buttonCd },
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Icon(HopcrumbIcons.Sparkle, contentDescription = null, tint = ext.crumb, modifier = Modifier.size(18.dp))
            Text(weatherLabel(state), style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Standalone sheet body, usable directly in tests and previews (no modal window). Root tag: `brainweather_sheet`. */
@Composable
fun BrainWeatherSheetContent(
    state: BrainWeatherUi,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    SheetContent(
        tag = "brainweather_sheet",
        title = stringResource(Res.string.brainweather_sheet_title),
        onClose = { onEvent(HomeEvent.DismissBrainWeather) },
        modifier = modifier,
    ) {
        BrainWeatherFields(state, onEvent)
    }
}

/** The fields themselves, shared by the standalone content and the modal sheet hosted by Home. */
@Composable
fun BrainWeatherFields(state: BrainWeatherUi, onEvent: (HomeEvent) -> Unit) {
    val optInCd = stringResource(Res.string.brainweather_optin_title)
    Paragraph(stringResource(Res.string.brainweather_sheet_body), muted = true)

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            stringResource(Res.string.brainweather_optin_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = state.optedIn,
            onCheckedChange = { onEvent(HomeEvent.SetBrainWeatherOptIn(it)) },
            modifier = Modifier.testTag("brainweather_optin_toggle")
                .semantics { contentDescription = optInCd },
        )
    }
    Paragraph(stringResource(Res.string.brainweather_optin_body), muted = true)

    Text(
        stringResource(Res.string.brainweather_energy_header),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        SelectableChip(
            text = stringResource(Res.string.brainweather_energy_low),
            selected = state.draftEnergy == EnergyLevel.LOW,
            onClick = { onEvent(HomeEvent.SetBrainWeatherEnergy(EnergyLevel.LOW)) },
            modifier = Modifier.testTag("brainweather_energy_low"),
        )
        SelectableChip(
            text = stringResource(Res.string.brainweather_energy_medium),
            selected = state.draftEnergy == EnergyLevel.MEDIUM,
            onClick = { onEvent(HomeEvent.SetBrainWeatherEnergy(EnergyLevel.MEDIUM)) },
            modifier = Modifier.testTag("brainweather_energy_medium"),
        )
        SelectableChip(
            text = stringResource(Res.string.brainweather_energy_high),
            selected = state.draftEnergy == EnergyLevel.HIGH,
            onClick = { onEvent(HomeEvent.SetBrainWeatherEnergy(EnergyLevel.HIGH)) },
            modifier = Modifier.testTag("brainweather_energy_high"),
        )
    }

    Text(
        stringResource(Res.string.brainweather_mood_header),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        SelectableChip(
            text = stringResource(Res.string.brainweather_mood_hazy),
            selected = state.draftMood == MoodLevel.HAZY,
            onClick = { onEvent(HomeEvent.SetBrainWeatherMood(MoodLevel.HAZY)) },
            modifier = Modifier.testTag("brainweather_mood_hazy"),
        )
        SelectableChip(
            text = stringResource(Res.string.brainweather_mood_okay),
            selected = state.draftMood == MoodLevel.OKAY,
            onClick = { onEvent(HomeEvent.SetBrainWeatherMood(MoodLevel.OKAY)) },
            modifier = Modifier.testTag("brainweather_mood_okay"),
        )
        SelectableChip(
            text = stringResource(Res.string.brainweather_mood_bright),
            selected = state.draftMood == MoodLevel.BRIGHT,
            onClick = { onEvent(HomeEvent.SetBrainWeatherMood(MoodLevel.BRIGHT)) },
            modifier = Modifier.testTag("brainweather_mood_bright"),
        )
    }

    SelectableChip(
        text = stringResource(Res.string.brainweather_pause_day),
        selected = state.draftPauseDay,
        onClick = { onEvent(HomeEvent.SetPauseDay(!state.draftPauseDay)) },
        modifier = Modifier.testTag("brainweather_pause_day"),
    )
    if (state.draftPauseDay) {
        Paragraph(stringResource(Res.string.brainweather_pause_day_note), muted = true)
    }

    PrimaryButton(
        text = stringResource(Res.string.brainweather_save),
        onClick = { onEvent(HomeEvent.SaveBrainWeather) },
        enabled = state.draftComplete,
        modifier = Modifier.testTag("brainweather_save"),
    )
    TertiaryButton(
        text = stringResource(Res.string.brainweather_clear),
        onClick = { onEvent(HomeEvent.ClearBrainWeather) },
        modifier = Modifier.testTag("brainweather_clear"),
    )
}

/** Words only. No saved state (or not opted in) shows the invitation, so opting out hides the feature. */
@Composable
private fun weatherLabel(state: BrainWeatherUi): String {
    val checkIn = state.checkIn.takeIf { state.optedIn } ?: return stringResource(Res.string.brainweather_button_idle)
    return when (checkIn.mood) {
        MoodLevel.HAZY -> stringResource(Res.string.brainweather_button_hazy)
        MoodLevel.OKAY -> stringResource(Res.string.brainweather_button_okay)
        MoodLevel.BRIGHT -> stringResource(Res.string.brainweather_button_bright)
    }
}
