package app.hopcrumb.feature.focus

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.component.ChoiceGroup
import app.hopcrumb.core.designsystem.component.ChoiceRow
import app.hopcrumb.core.designsystem.component.Paragraph
import app.hopcrumb.core.designsystem.component.PrimaryButton
import app.hopcrumb.core.designsystem.component.SheetScaffold
import app.hopcrumb.core.designsystem.component.TertiaryButton
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.focus_presence_checkin_dismiss
import app.hopcrumb.core.designsystem.resources.focus_presence_intention_default
import app.hopcrumb.core.designsystem.resources.focus_presence_intention_hint
import app.hopcrumb.core.designsystem.resources.focus_presence_intention_label
import app.hopcrumb.core.designsystem.resources.focus_presence_intention_prefix
import app.hopcrumb.core.designsystem.resources.focus_presence_note
import app.hopcrumb.core.designsystem.resources.focus_presence_panel_title
import app.hopcrumb.core.designsystem.resources.focus_presence_salience_gentle
import app.hopcrumb.core.designsystem.resources.focus_presence_salience_gentle_note
import app.hopcrumb.core.designsystem.resources.focus_presence_salience_label
import app.hopcrumb.core.designsystem.resources.focus_presence_salience_noticeable
import app.hopcrumb.core.designsystem.resources.focus_presence_salience_noticeable_note
import app.hopcrumb.core.designsystem.resources.focus_presence_salience_quiet
import app.hopcrumb.core.designsystem.resources.focus_presence_salience_quiet_note
import app.hopcrumb.core.designsystem.resources.focus_presence_simulated
import app.hopcrumb.core.designsystem.resources.focus_presence_start
import app.hopcrumb.core.designsystem.resources.focus_presence_stop
import app.hopcrumb.core.designsystem.resources.focus_presence_title
import app.hopcrumb.core.designsystem.resources.presence_checkin_1
import app.hopcrumb.core.designsystem.resources.presence_checkin_2
import app.hopcrumb.core.designsystem.resources.presence_checkin_3
import app.hopcrumb.core.designsystem.resources.presence_checkin_4
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Spacing
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.sin

private val CheckInLines = listOf(
    Res.string.presence_checkin_1,
    Res.string.presence_checkin_2,
    Res.string.presence_checkin_3,
    Res.string.presence_checkin_4,
)

private fun PresenceSalience.label(): StringResource = when (this) {
    PresenceSalience.QUIET -> Res.string.focus_presence_salience_quiet
    PresenceSalience.GENTLE -> Res.string.focus_presence_salience_gentle
    PresenceSalience.NOTICEABLE -> Res.string.focus_presence_salience_noticeable
}

private fun PresenceSalience.note(): StringResource = when (this) {
    PresenceSalience.QUIET -> Res.string.focus_presence_salience_quiet_note
    PresenceSalience.GENTLE -> Res.string.focus_presence_salience_gentle_note
    PresenceSalience.NOTICEABLE -> Res.string.focus_presence_salience_noticeable_note
}

/**
 * The "Focus together" panel under the progress row. It is a small, calm local animation plus the declared intention;
 * every copy point says "simulated / on this device only", so nobody can mistake the crumbs for real people watching.
 * Tags: `focus_presence_panel`, `focus_presence_crumb_0..`, `focus_presence_checkin`, `focus_presence_checkin_dismiss`.
 */
@Composable
internal fun PresencePanel(presence: PresenceUi, onEvent: (FocusEvent) -> Unit, modifier: Modifier = Modifier) {
    val intention = presence.intention.ifBlank { stringResource(Res.string.focus_presence_intention_default) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(HopcrumbTheme.extendedColors.heroWash, RoundedCornerShape(Spacing.md))
            .padding(Spacing.md)
            .testTag("focus_presence_panel"),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            PresenceCrumbs(count = presence.crumbCount, salience = presence.salience)
            Column {
                Text(
                    text = stringResource(Res.string.focus_presence_panel_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = stringResource(Res.string.focus_presence_simulated),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = stringResource(Res.string.focus_presence_intention_prefix) + ": " + intention,
            style = MaterialTheme.typography.bodyMedium,
        )
        // Stop from the panel too, so a running room never requires reopening the overflow sheet.
        TertiaryButton(
            text = stringResource(Res.string.focus_presence_stop),
            onClick = { onEvent(PresenceEvent.Stop) },
            modifier = Modifier.testTag("focus_presence_panel_stop"),
        )
        presence.checkInLine?.let { line ->
            Text(
                text = stringResource(CheckInLines[line.coerceIn(0, PresenceLines.CHECK_IN - 1)]),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("focus_presence_checkin")
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            TertiaryButton(
                text = stringResource(Res.string.focus_presence_checkin_dismiss),
                onClick = { onEvent(PresenceEvent.DismissCheckIn) },
                modifier = Modifier.testTag("focus_presence_checkin_dismiss"),
            )
        }
    }
}

/**
 * 2–4 crumbs "working" alongside you. Decorative only (no semantics, no descriptions). The gentle bob is a local
 * [Animatable] and is completely static under `HopcrumbTheme.reducedMotion` — and under test, which sets it on.
 */
@Composable
private fun PresenceCrumbs(count: Int, salience: PresenceSalience) {
    val reduced = HopcrumbTheme.reducedMotion
    val bob = remember { Animatable(0f) }
    LaunchedEffect(reduced) {
        if (!reduced) {
            while (true) {
                bob.animateTo(1f, tween(1200))
                bob.animateTo(0f, tween(1200))
            }
        }
    }
    val amplitude = when (salience) {
        PresenceSalience.QUIET -> 1.5f
        PresenceSalience.GENTLE -> 3f
        PresenceSalience.NOTICEABLE -> 5f
    }
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(count) { i ->
            val lift = if (reduced) 0f else sin((bob.value + i * 0.35f) * 3.14f).toFloat() * amplitude
            val color = if (i % 2 == 0) HopcrumbTheme.extendedColors.crumb else HopcrumbTheme.extendedColors.confetti[2]
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer { translationY = lift }
                    .drawBehind {
                        val w = size.width * 0.78f
                        val h = size.height * 0.55f
                        drawRoundRect(
                            color = color,
                            topLeft = Offset((size.width - w) / 2, (size.height - h) / 2),
                            size = Size(w, h),
                            cornerRadius = CornerRadius(h * 0.45f),
                        )
                    }
                    .testTag("focus_presence_crumb_$i"),
            )
        }
    }
}

/**
 * Opt-in sheet. The intention is the accountability trigger; salience is only how noticeable the local animation is.
 * Both Start and Stop are always present (one disabled) so state and tests are unambiguous.
 * Tags: `focus_presence_sheet`, `focus_presence_intention_field`, `focus_presence_start`, `focus_presence_stop`,
 * `focus_presence_salience_quiet|gentle|noticeable`.
 */
@Composable
internal fun PresenceSheet(state: PresenceSheetUiState, onEvent: (FocusEvent) -> Unit) {
    SheetScaffold(
        tag = "focus_presence_sheet",
        title = stringResource(Res.string.focus_presence_title),
        onDismiss = { onEvent(PresenceEvent.Close) },
    ) {
        Paragraph(stringResource(Res.string.focus_presence_note), muted = true)
        Text(stringResource(Res.string.focus_presence_salience_label), style = MaterialTheme.typography.titleSmall)
        ChoiceGroup {
            PresenceSalience.entries.forEach { salience ->
                ChoiceRow(
                    label = stringResource(salience.label()),
                    supportingText = stringResource(salience.note()),
                    selected = state.salience == salience,
                    onClick = { onEvent(PresenceEvent.SetSalience(salience)) },
                    modifier = Modifier.testTag("focus_presence_salience_${salience.name.lowercase()}"),
                )
            }
        }
        OutlinedTextField(
            value = state.intention,
            onValueChange = { onEvent(PresenceEvent.IntentionChanged(it.take(80))) },
            label = { Text(stringResource(Res.string.focus_presence_intention_label)) },
            placeholder = { Text(stringResource(Res.string.focus_presence_intention_hint)) },
            modifier = Modifier.fillMaxWidth().testTag("focus_presence_intention_field"),
        )
        PrimaryButton(
            text = stringResource(Res.string.focus_presence_start),
            onClick = { onEvent(PresenceEvent.Start) },
            enabled = !state.running,
            modifier = Modifier.testTag("focus_presence_start"),
        )
        PrimaryButton(
            text = stringResource(Res.string.focus_presence_stop),
            onClick = { onEvent(PresenceEvent.Stop) },
            enabled = state.running,
            modifier = Modifier.testTag("focus_presence_stop"),
        )
    }
}
