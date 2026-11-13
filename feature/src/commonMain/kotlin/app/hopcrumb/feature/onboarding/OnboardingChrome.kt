package app.hopcrumb.feature.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.brand.BrandBackdrop
import app.hopcrumb.core.designsystem.brand.CrumbTrail
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.onboarding_progress
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Sizes
import app.hopcrumb.core.designsystem.theme.Spacing
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** O1 → O2 → the first brain dump: the crumb progress at the top of onboarding counts these three. */
internal const val OnboardingParts = 3

/**
 * The onboarding frame: the brand gradient backdrop behind the whole screen (status bar area included), safe-drawing
 * insets, a top bar, scrolling content and a bottom action area that sits on the gradient without a divider. The
 * root carries the screen's test tag, like `ScreenScaffold`.
 */
@Composable
internal fun OnboardingFrame(
    tag: String,
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit,
    bottomBar: @Composable ColumnScope.() -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    Surface(modifier = modifier.fillMaxSize().testTag(tag), color = MaterialTheme.colorScheme.background) {
        BrandBackdrop(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                topBar()
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.widthIn(max = Sizes.maxContentWidth).fillMaxSize(), content = content)
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .widthIn(max = Sizes.maxContentWidth)
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.screenGutter, vertical = Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    content = bottomBar,
                )
            }
        }
    }
}

/** The crumb progress of onboarding ([filled] of [OnboardingParts]). The crumbs are decoration; the label is read. */
@Composable
internal fun OnboardingProgress(filled: Int, modifier: Modifier = Modifier, label: Int = filled) {
    val description = stringResource(Res.string.onboarding_progress, label.toString(), OnboardingParts.toString())
    CrumbTrail(
        modifier = modifier.size(width = 52.dp, height = 26.dp).semantics { contentDescription = description },
        filled = filled,
        total = OnboardingParts,
        emptyColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
    )
}

/** A small rounded Butter square, tilted like a crumb: the brand's list bullet. Decorative. */
@Composable
internal fun CrumbBullet(size: Dp, tilt: Float, modifier: Modifier = Modifier, color: Color = HopcrumbTheme.extendedColors.crumb) {
    Box(
        modifier
            .rotate(tilt)
            .size(size)
            .background(color, RoundedCornerShape(size * 0.3f)),
    )
}

/** Card surface on the onboarding gradient: white (night card in dark), hairline border, 24 dp corners. */
@Composable
internal fun OnboardingCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val ext = HopcrumbTheme.extendedColors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = ext.card,
        border = BorderStroke(1.dp, ext.cardBorder),
        shadowElevation = if (ext.isDark) 0.dp else 1.dp,
    ) {
        Column(content = content)
    }
}

/**
 * Pops an element in with a small springy overshoot after [delayMillis]. Only draws differently (alpha, scale), so
 * the element is laid out and tappable from the first frame. Instant under reduced motion.
 */
internal fun Modifier.springIn(delayMillis: Int, fromScale: Float = 0.82f): Modifier = composed {
    val reduced = HopcrumbTheme.reducedMotion
    val progress = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!reduced) {
            delay(delayMillis.toLong())
            progress.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow))
        }
    }
    graphicsLayer {
        val p = progress.value
        alpha = (p * 1.6f).coerceIn(0f, 1f)
        val s = fromScale + (1f - fromScale) * p
        scaleX = s
        scaleY = s
        translationY = (1f - p) * 14.dp.toPx()
    }
}
