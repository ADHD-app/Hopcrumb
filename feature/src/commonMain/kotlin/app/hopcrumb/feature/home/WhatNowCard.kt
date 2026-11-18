package app.hopcrumb.feature.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.component.HopcrumbCard
import app.hopcrumb.core.designsystem.component.SecondaryButton
import app.hopcrumb.core.designsystem.component.TertiaryButton
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.whatnow_baseline_body
import app.hopcrumb.core.designsystem.resources.whatnow_baseline_header
import app.hopcrumb.core.designsystem.resources.whatnow_ideal_header
import app.hopcrumb.core.designsystem.resources.whatnow_item_cd
import app.hopcrumb.core.designsystem.resources.whatnow_pause_day_note
import app.hopcrumb.core.designsystem.resources.whatnow_reason_empty
import app.hopcrumb.core.designsystem.resources.whatnow_reason_few_options
import app.hopcrumb.core.designsystem.resources.whatnow_reason_gentle_due
import app.hopcrumb.core.designsystem.resources.whatnow_reason_low_energy_baseline
import app.hopcrumb.core.designsystem.resources.whatnow_reason_next_step_ready
import app.hopcrumb.core.designsystem.resources.whatnow_reason_prefix
import app.hopcrumb.core.designsystem.resources.whatnow_reason_recent_and_ready
import app.hopcrumb.core.designsystem.resources.whatnow_reason_short_and_easy
import app.hopcrumb.core.designsystem.resources.whatnow_refresh
import app.hopcrumb.core.designsystem.resources.whatnow_refresh_cd
import app.hopcrumb.core.designsystem.resources.whatnow_subtitle
import app.hopcrumb.core.designsystem.resources.whatnow_title
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Motion
import app.hopcrumb.core.designsystem.theme.Spacing
import app.hopcrumb.core.designsystem.theme.motionTween
import org.jetbrains.compose.resources.stringResource

/**
 * The "What now?" card: a short, explainable shortlist (research: "a short priority list, not a wall of tasks").
 *
 * Deterministic-first: [recommendation] is computed locally; an optional AI rationale already sits in the state and
 * never blocks rendering. Tags: `home_whatnow_card`, `home_whatnow_ideal`, `home_whatnow_baseline`,
 * `home_whatnow_reason`, `home_whatnow_refresh` (plus `home_whatnow_ideal_item_<i>` and `home_whatnow_baseline_item`).
 */
@Composable
fun WhatNowCard(
    recommendation: WhatNowRecommendation,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = HopcrumbTheme.extendedColors
    val reduced = HopcrumbTheme.reducedMotion
    val refreshCd = stringResource(Res.string.whatnow_refresh_cd)
    val showIdeal = recommendation.ambition == WhatNowAmbition.FULL && recommendation.ideal.isNotEmpty()
    HopcrumbCard(
        color = ext.heroWash,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.screenGutter, vertical = Spacing.xs)
            .testTag("home_whatnow_card"),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Icon(
                HopcrumbIcons.Sparkle,
                contentDescription = null,
                tint = ext.crumb,
                modifier = Modifier.size(20.dp),
            )
            Text(
                stringResource(Res.string.whatnow_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            TertiaryButton(
                text = stringResource(Res.string.whatnow_refresh),
                onClick = { onEvent(HomeEvent.RefreshWhatNow) },
                modifier = Modifier.testTag("home_whatnow_refresh")
                    .semantics { contentDescription = refreshCd },
            )
        }
        Text(
            stringResource(Res.string.whatnow_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // Ideal: up to three. With reduced motion the list is simply there, with no slide/fade to wait for.
        AnimatedVisibility(
            visible = showIdeal,
            enter = if (reduced) EnterTransition.None else fadeIn(motionTween(Motion.SHORT)) + slideInVertically { it / 3 },
            exit = if (reduced) ExitTransition.None else fadeOut() + slideOutVertically { -it / 3 },
        ) {
            if (showIdeal) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                    modifier = Modifier.fillMaxWidth().testTag("home_whatnow_ideal"),
                ) {
                    Text(
                        stringResource(Res.string.whatnow_ideal_header),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    recommendation.ideal.forEachIndexed { index, task ->
                        SecondaryButton(
                            text = task.title,
                            onClick = { onEvent(HomeEvent.OpenRecommended(task.id)) },
                            icon = HopcrumbIcons.ChevronRight,
                            modifier = Modifier.fillMaxWidth().testTag("home_whatnow_ideal_item_$index"),
                        )
                    }
                }
            }
        }

        recommendation.baseline?.let { baseline ->
            Column(
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                modifier = Modifier.fillMaxWidth().testTag("home_whatnow_baseline"),
            ) {
                Text(
                    stringResource(Res.string.whatnow_baseline_header),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(Res.string.whatnow_baseline_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SecondaryButton(
                    text = baseline.title,
                    onClick = { onEvent(HomeEvent.OpenRecommended(baseline.id)) },
                    icon = HopcrumbIcons.Check,
                    modifier = Modifier.fillMaxWidth().testTag("home_whatnow_baseline_item"),
                )
            }
        }

        val reason = recommendation.rationale ?: reasonText(recommendation.reason)
        Text(
            text = stringResource(Res.string.whatnow_reason_prefix) + reason,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("home_whatnow_reason")
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (recommendation.ambition == WhatNowAmbition.BASELINE_ONLY) {
            Text(
                stringResource(Res.string.whatnow_pause_day_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("home_whatnow_pause_day_note"),
            )
        }
    }
}

@Composable
private fun reasonText(reason: WhatNowReason): String = when (reason) {
    WhatNowReason.EMPTY -> stringResource(Res.string.whatnow_reason_empty)
    WhatNowReason.NEXT_STEP_READY -> stringResource(Res.string.whatnow_reason_next_step_ready)
    WhatNowReason.GENTLE_DUE -> stringResource(Res.string.whatnow_reason_gentle_due)
    WhatNowReason.SHORT_AND_EASY -> stringResource(Res.string.whatnow_reason_short_and_easy)
    WhatNowReason.RECENT_AND_READY -> stringResource(Res.string.whatnow_reason_recent_and_ready)
    WhatNowReason.FEW_OPTIONS -> stringResource(Res.string.whatnow_reason_few_options)
    WhatNowReason.LOW_ENERGY_BASELINE -> stringResource(Res.string.whatnow_reason_low_energy_baseline)
}
