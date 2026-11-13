package app.hopcrumb.feature.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.a11y.screenRoot
import app.hopcrumb.core.designsystem.brand.CrumbTrail
import app.hopcrumb.core.designsystem.brand.MascotState
import app.hopcrumb.core.designsystem.brand.MascotSwitcher
import app.hopcrumb.core.designsystem.brand.enterStagger
import app.hopcrumb.core.designsystem.component.HopcrumbTopBar
import app.hopcrumb.core.designsystem.component.PrimaryButton
import app.hopcrumb.core.designsystem.component.TertiaryButton
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.resources.*
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Motion
import app.hopcrumb.core.designsystem.theme.Spacing
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** When the Start button springs in (the last thing on O1; well under the 600 ms budget for e2e). */
private const val StartButtonDelayMs = 380

/**
 * O1 Welcome: the mascot hops in and waves, the "hopcrumb" wordmark, the headline with a Butter marker swept under
 * its last line, three short lines as cards with rising crumb bullets, the privacy line, the disclaimer link and a
 * Coral [Start] that springs in last. Skip in the top bar (Back when opened from Settings).
 * Everything is tappable from the first frame: the entrances only change how things are drawn.
 * Test tags: `welcome_screen`, `welcome_skip_button`, `welcome_back_button`, `welcome_headline`,
 * `welcome_disclaimer_link`, `welcome_disclaimer_dialog`, `welcome_disclaimer_close_button`, `welcome_start_button`.
 */
@Composable
fun WelcomeScreen(state: WelcomeUiState, onEvent: (WelcomeEvent) -> Unit, modifier: Modifier = Modifier) {
    OnboardingFrame(
        tag = "welcome_screen",
        modifier = modifier,
        topBar = {
            Box(contentAlignment = Alignment.Center) {
                HopcrumbTopBar(
                    title = null,
                    onBack = if (state.fromSettings) ({ onEvent(WelcomeEvent.Back) }) else null,
                    tagPrefix = "welcome",
                ) {
                    if (!state.fromSettings) {
                        TertiaryButton(
                            text = stringResource(Res.string.action_skip),
                            onClick = { onEvent(WelcomeEvent.Skip) },
                            modifier = Modifier.testTag("welcome_skip_button"),
                        )
                    }
                }
                if (!state.fromSettings) OnboardingProgress(filled = 1)
            }
        },
        bottomBar = {
            PrimaryButton(
                text = stringResource(Res.string.onboarding_welcome_start),
                onClick = { onEvent(WelcomeEvent.Start) },
                modifier = Modifier.springIn(StartButtonDelayMs).testTag("welcome_start_button"),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.xl, vertical = Spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            WelcomeMascot()
            Spacer(Modifier.height(Spacing.sm))
            Wordmark(Modifier.enterStagger(0))
            Spacer(Modifier.height(Spacing.sm))
            MarkedHeadline(
                text = stringResource(Res.string.onboarding_welcome_headline),
                modifier = Modifier.enterStagger(1).semantics { heading() }.testTag("welcome_headline"),
            )
            Spacer(Modifier.height(Spacing.xl))
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                WelcomeLine(stringResource(Res.string.onboarding_welcome_line_1), bulletSize = 12, tilt = -10f, index = 2)
                WelcomeLine(stringResource(Res.string.onboarding_welcome_line_2), bulletSize = 15, tilt = 8f, index = 3)
                WelcomeLine(stringResource(Res.string.onboarding_welcome_line_3), bulletSize = 18, tilt = -6f, index = 4)
            }
            Spacer(Modifier.height(Spacing.lg))
            PrivacyLine(Modifier.enterStagger(5))
            Spacer(Modifier.height(Spacing.lg))
            Column(
                modifier = Modifier.fillMaxWidth().enterStagger(6),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(Res.string.disclaimer_short),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                TertiaryButton(
                    text = stringResource(Res.string.onboarding_disclaimer_link),
                    onClick = { onEvent(WelcomeEvent.OpenDisclaimer) },
                    modifier = Modifier.testTag("welcome_disclaimer_link"),
                )
            }
            Spacer(Modifier.height(Spacing.sm))
        }
    }
    if (state.disclaimerOpen) {
        AlertDialog(
            onDismissRequest = { onEvent(WelcomeEvent.CloseDisclaimer) },
            modifier = Modifier.screenRoot("welcome_disclaimer_dialog"),
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = HopcrumbTheme.extendedColors.card,
            icon = { CrumbTrail(Modifier.size(width = 52.dp, height = 26.dp)) },
            title = { Text(stringResource(Res.string.onboarding_disclaimer_title), textAlign = TextAlign.Center) },
            text = {
                Text(
                    stringResource(Res.string.disclaimer_full),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TertiaryButton(
                    text = stringResource(Res.string.action_close),
                    onClick = { onEvent(WelcomeEvent.CloseDisclaimer) },
                    modifier = Modifier.testTag("welcome_disclaimer_close_button"),
                )
            },
        )
    }
}

/**
 * The bird hops in, waves, then idles (3 loops, then holds still). Saved across recreation and the trip to O2 and
 * back, so it hops only on the first appearance. Under reduced motion it shows the idle still frame.
 */
@Composable
private fun WelcomeMascot() {
    val reduced = HopcrumbTheme.reducedMotion
    var mascot by rememberSaveable { mutableStateOf(if (reduced) MascotState.Idle else MascotState.Hop) }
    MascotSwitcher(
        state = mascot,
        modifier = Modifier.width(200.dp),
        onFinished = { finished ->
            mascot = when (finished) {
                MascotState.Hop -> MascotState.Wave
                MascotState.Wave -> MascotState.Idle
                else -> mascot
            }
        },
    )
}

/** Lowercase "hopcrumb" in Fredoka with a tiny crumb trail, like the logo lockup. */
@Composable
private fun Wordmark(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(
            text = stringResource(Res.string.app_name).lowercase(),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary,
        )
        CrumbTrail(Modifier.size(width = 30.dp, height = 16.dp), showArcs = false)
    }
}

/**
 * The headline with a Butter marker band swept under its last line (like the website hero), drawn behind the
 * text. In the dark theme the band is translucent so the light text keeps its contrast.
 */
@Composable
private fun MarkedHeadline(text: String, modifier: Modifier = Modifier) {
    val reduced = HopcrumbTheme.reducedMotion
    val ext = HopcrumbTheme.extendedColors
    val sweep = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!reduced) {
            delay(320)
            sweep.animateTo(1f, tween(Motion.LONG, easing = Motion.EmphasizedDecelerate))
        }
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val band = ext.crumb.copy(alpha = if (ext.isDark) 0.38f else 0.9f)
    Text(
        text = text,
        style = MaterialTheme.typography.headlineLarge,
        textAlign = TextAlign.Center,
        onTextLayout = { layout = it },
        modifier = modifier.drawBehind {
            val l = layout ?: return@drawBehind
            val line = l.lineCount - 1
            if (line < 0) return@drawBehind
            val left = l.getLineLeft(line)
            val right = l.getLineRight(line)
            val top = l.getLineTop(line)
            val height = l.getLineBottom(line) - top
            val pad = 3.dp.toPx()
            val width = (right - left + 2 * pad) * sweep.value
            if (width <= 0f) return@drawBehind
            drawRoundRect(
                color = band,
                topLeft = Offset(minOf(left, right) - pad, top + height * 0.56f),
                size = Size(width, height * 0.3f),
                cornerRadius = CornerRadius(6.dp.toPx()),
            )
        },
    )
}

/** One of the three short lines: a card with a crumb bullet; the bullets grow like rising crumbs. */
@Composable
private fun WelcomeLine(text: String, bulletSize: Int, tilt: Float, index: Int) {
    OnboardingCard(Modifier.enterStagger(index, offsetY = 24.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                CrumbBullet(size = bulletSize.dp, tilt = tilt)
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** The privacy line in a soft Sage pill with a lock. */
@Composable
private fun PrivacyLine(modifier: Modifier = Modifier) {
    val ext = HopcrumbTheme.extendedColors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = ext.successContainer,
        contentColor = ext.onSuccessContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Icon(
                imageVector = HopcrumbIcons.Lock,
                contentDescription = null,
                tint = ext.doneMark,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = stringResource(Res.string.privacy_short),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
