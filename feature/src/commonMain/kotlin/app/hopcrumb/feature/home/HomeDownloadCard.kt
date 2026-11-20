package app.hopcrumb.feature.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.brand.ConfettiBurst
import app.hopcrumb.core.designsystem.brand.Mascot
import app.hopcrumb.core.designsystem.brand.MascotForever
import app.hopcrumb.core.designsystem.brand.MascotState
import app.hopcrumb.core.designsystem.brand.enterStagger
import app.hopcrumb.core.designsystem.component.HopcrumbCard
import app.hopcrumb.core.designsystem.component.PrimaryButton
import app.hopcrumb.core.designsystem.component.SecondaryButton
import app.hopcrumb.core.designsystem.component.TertiaryButton
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.resources.*
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Motion
import app.hopcrumb.core.designsystem.theme.Spacing
import app.hopcrumb.feature.common.HelperDownloadBar
import app.hopcrumb.feature.common.HelperDownloadPhase
import app.hopcrumb.feature.common.HelperDownloadUi
import app.hopcrumb.feature.common.RollingPercent
import app.hopcrumb.feature.common.helperDownloadBody
import app.hopcrumb.feature.common.helperDownloadTitle
import org.jetbrains.compose.resources.stringResource

/**
 * H1 helper download card (only on phones without built-in AI): the bird pecks up crumbs while the brand bar fills,
 * the percent rolls digit by digit, and the card cross-fades between phases. Paused shows the bird resting; when the
 * download lands the bird celebrates under a crumb burst. Tapping the card opens Settings → AI and steps.
 *
 * Test tags: `home_download_card`, `home_download_title`, `home_download_body`, `home_download_progress`,
 * `home_download_percent`, `home_download_pause_button`, `home_download_resume_button`, `home_download_cancel_button`, `home_download_retry_button`,
 * `home_download_dismiss_button`.
 */
@Composable
internal fun HomeDownloadCard(ui: HelperDownloadUi, onEvent: (HomeEvent) -> Unit, modifier: Modifier = Modifier) {
    val ext = HopcrumbTheme.extendedColors
    val reduced = HopcrumbTheme.reducedMotion
    Box(modifier.fillMaxWidth().padding(horizontal = Spacing.screenGutter, vertical = Spacing.xs).enterStagger(0)) {
        HopcrumbCard(
            onClick = { onEvent(HomeEvent.OpenHelperSettings) },
            onClickLabel = stringResource(Res.string.download_open_settings),
            color = ext.heroWash,
            modifier = Modifier.fillMaxWidth().testTag("home_download_card"),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                // Keyed by the mascot state only, so progress ticks never restart the animation.
                AnimatedContent(
                    targetState = mascotFor(ui.phase),
                    transitionSpec = {
                        if (reduced) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            (scaleIn(Motion.bouncy(), initialScale = 0.7f) + fadeIn(tween(Motion.SHORT))) togetherWith
                                fadeOut(tween(Motion.SHORT))
                        }
                    },
                    label = "downloadMascot",
                ) { state ->
                    Mascot(
                        state = state,
                        iterations = if (state == MascotState.Peck || state == MascotState.Loader) MascotForever else 1,
                        modifier = Modifier.width(76.dp),
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    AnimatedContent(
                        targetState = ui.phase,
                        transitionSpec = {
                            (if (reduced) EnterTransition.None else fadeIn(tween(Motion.MEDIUM))) togetherWith
                                (if (reduced) ExitTransition.None else fadeOut(tween(Motion.SHORT))) using SizeTransform(clip = false)
                        },
                        label = "downloadTitle",
                    ) { phase ->
                        Text(
                            helperDownloadTitle(ui.copy(phase = phase)),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("home_download_title"),
                        )
                    }
                    Text(
                        helperDownloadBody(ui),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("home_download_body"),
                    )
                }
                ui.percent?.takeIf { ui.inProgress }?.let {
                    RollingPercent(
                        it,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("home_download_percent"),
                    )
                }
            }
            if (ui.inProgress) HelperDownloadBar(ui, tag = "home_download_progress")
            DownloadActions(ui, onEvent)
        }
        if (ui.phase == HelperDownloadPhase.DONE) {
            ConfettiBurst(trigger = ui.phase, modifier = Modifier.matchParentSize(), origin = Offset(0.18f, 0.3f))
        }
    }
}

/** Cancel: the same as Settings and the notification; every place follows the one download state. */
@Composable
private fun CancelButton(onEvent: (HomeEvent) -> Unit) {
    TertiaryButton(
        text = stringResource(Res.string.action_cancel),
        onClick = { onEvent(HomeEvent.CancelHelperDownload) },
        modifier = Modifier.testTag("home_download_cancel_button"),
    )
}

private fun mascotFor(phase: HelperDownloadPhase): MascotState = when (phase) {
    HelperDownloadPhase.QUEUED, HelperDownloadPhase.VERIFYING -> MascotState.Loader
    HelperDownloadPhase.DOWNLOADING -> MascotState.Peck
    HelperDownloadPhase.PAUSED -> MascotState.Sleepy
    HelperDownloadPhase.DONE -> MascotState.Celebrate
    HelperDownloadPhase.FAILED -> MascotState.Thinking
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DownloadActions(ui: HelperDownloadUi, onEvent: (HomeEvent) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        when (ui.phase) {
            HelperDownloadPhase.QUEUED, HelperDownloadPhase.DOWNLOADING -> {
                SecondaryButton(
                    text = stringResource(Res.string.settings_ai_pause),
                    onClick = { onEvent(HomeEvent.PauseHelperDownload) },
                    modifier = Modifier.testTag("home_download_pause_button"),
                )
                CancelButton(onEvent)
            }
            HelperDownloadPhase.PAUSED -> {
                PrimaryButton(
                    text = stringResource(Res.string.settings_ai_resume),
                    onClick = { onEvent(HomeEvent.ResumeHelperDownload) },
                    icon = HopcrumbIcons.Play,
                    fillWidth = false,
                    modifier = Modifier.testTag("home_download_resume_button"),
                )
                CancelButton(onEvent)
            }
            HelperDownloadPhase.VERIFYING -> Unit
            HelperDownloadPhase.DONE -> PrimaryButton(
                text = stringResource(Res.string.download_done_ok),
                onClick = { onEvent(HomeEvent.DismissHelperDownload) },
                icon = HopcrumbIcons.Check,
                fillWidth = false,
                modifier = Modifier.testTag("home_download_dismiss_button"),
            )
            HelperDownloadPhase.FAILED -> {
                SecondaryButton(
                    text = stringResource(Res.string.action_try_again),
                    onClick = { onEvent(HomeEvent.RetryHelperDownload) },
                    modifier = Modifier.testTag("home_download_retry_button"),
                )
                TertiaryButton(
                    text = stringResource(Res.string.download_not_now),
                    onClick = { onEvent(HomeEvent.DismissHelperDownload) },
                    modifier = Modifier.testTag("home_download_dismiss_button"),
                )
            }
        }
    }
}
