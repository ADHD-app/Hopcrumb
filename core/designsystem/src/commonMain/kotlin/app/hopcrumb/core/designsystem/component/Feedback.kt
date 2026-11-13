package app.hopcrumb.core.designsystem.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.brand.Mascot
import app.hopcrumb.core.designsystem.brand.MascotForever
import app.hopcrumb.core.designsystem.brand.MascotState
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.PillShape
import app.hopcrumb.core.designsystem.theme.Sizes
import app.hopcrumb.core.designsystem.theme.Spacing
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Shared shimmer phase (0..1) for skeletons. Runs only while a skeleton is on screen (skeletons stand for running work)
 * and stays still under reduced motion.
 */
@Composable
private fun rememberShimmerPhase(): State<Float> {
    if (HopcrumbTheme.reducedMotion) return remember { mutableFloatStateOf(-1f) }
    val transition = rememberInfiniteTransition(label = "shimmer")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmerPhase",
    )
}

/**
 * A skeleton block: a rounded fill with a soft highlight sweeping across. Without motion (phase < 0) it is a plain
 * fill. Decorative.
 */
private fun Modifier.skeleton(phase: State<Float>, shape: Shape, base: Color, highlight: Color): Modifier =
    this
        .background(base, shape)
        .drawWithCache {
            val band = size.width.coerceAtLeast(1f) * 0.6f
            onDrawWithContent {
                drawContent()
                val p = phase.value
                if (p >= 0f) {
                    val x = -band + (size.width + 2 * band) * p
                    drawRect(
                        brush = Brush.linearGradient(
                            listOf(base.copy(alpha = 0f), highlight, base.copy(alpha = 0f)),
                            start = Offset(x - band / 2, 0f),
                            end = Offset(x + band / 2, size.height),
                        ),
                    )
                }
            }
        }

/**
 * Placeholder row while text is being written (plan §6.5.9): a crumb, a line and a time pill with a soft shimmer that
 * stops under reduced motion. Hidden from screen readers; pair it with a visible status line ("Writing your first
 * step…").
 */
@Composable
fun SkeletonRow(modifier: Modifier = Modifier, widthFraction: Float = 0.8f) {
    val phase = rememberShimmerPhase()
    SkeletonRowContent(phase, widthFraction, modifier)
}

@Composable
private fun SkeletonRowContent(phase: State<Float>, widthFraction: Float, modifier: Modifier = Modifier) {
    val small = RoundedCornerShape(8.dp)
    val base = HopcrumbTheme.extendedColors.skeleton
    val hi = HopcrumbTheme.extendedColors.skeletonHighlight
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = Sizes.minTouch).semantics { hideFromAccessibility() }
            .padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Box(Modifier.size(24.dp).skeleton(phase, small, base, hi))
        Box(Modifier.weight(1f)) {
            Box(Modifier.fillMaxWidth(widthFraction).height(18.dp).skeleton(phase, PillShape, base, hi))
        }
        Box(Modifier.size(width = 64.dp, height = 24.dp).skeleton(phase, PillShape, base, hi))
    }
}

/** [count] skeleton rows with slightly varied widths, shimmering in step. */
@Composable
fun SkeletonRows(count: Int, modifier: Modifier = Modifier) {
    val phase = rememberShimmerPhase()
    Column(modifier) {
        repeat(count) { i -> SkeletonRowContent(phase, widthFraction = if (i % 2 == 0) 0.85f else 0.65f) }
    }
}

/**
 * The mascot beside a status line while work runs ("Sorting your dump…"). The bird loops only while this is shown
 * (README §3: `thinking` / `loader` run only while their work runs) and is decoration: the text carries the meaning.
 * [textModifier] takes the status line's test tag and live region.
 */
@Composable
fun WorkingStatus(
    text: String,
    modifier: Modifier = Modifier,
    textModifier: Modifier = Modifier,
    mascot: MascotState = MascotState.Thinking,
    mascotHeight: Dp = 64.dp,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Mascot(state = mascot, iterations = MascotForever, modifier = Modifier.height(mascotHeight))
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).then(textModifier),
        )
    }
}

/** Minimum time an undo bar stays (plan §7.1: ≥ 5 s). */
const val UndoDurationMillis: Long = 6_000

/**
 * Snackbar host driven by state, for stateless screens. When [message] changes to non-null (keyed by [messageKey]),
 * a snackbar shows for [durationMillis] (default 6 s; it never auto-hides sooner than 5 s, and screen readers
 * can reach the action). [onAction] fires when the action is tapped, [onDismissed] when it times out or is swiped.
 * Brand: an Ink pill-ish bar with Cream text and a Butter action with an undo arrow.
 *
 * Test tags: `<tag>` on the snackbar, `<tag>_action` on its action.
 */
@Composable
fun UndoSnackbarHost(
    message: String?,
    messageKey: Any?,
    actionLabel: String?,
    onAction: () -> Unit,
    onDismissed: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String = "snackbar",
    durationMillis: Long = UndoDurationMillis,
) {
    val hostState = remember { SnackbarHostState() }
    val currentOnAction by rememberUpdatedState(onAction)
    val currentOnDismissed by rememberUpdatedState(onDismissed)
    LaunchedEffect(messageKey, message) {
        if (message == null) {
            hostState.currentSnackbarData?.dismiss()
            return@LaunchedEffect
        }
        val result = withTimeoutOrNull(durationMillis.coerceAtLeast(5_000)) {
            hostState.showSnackbar(message = message, actionLabel = actionLabel, duration = SnackbarDuration.Indefinite)
        }
        if (result == null) hostState.currentSnackbarData?.dismiss()
        if (result == SnackbarResult.ActionPerformed) currentOnAction() else currentOnDismissed()
    }
    val ext = HopcrumbTheme.extendedColors
    SnackbarHost(
        hostState = hostState,
        modifier = modifier.padding(start = Spacing.md, end = Spacing.md, top = Spacing.md, bottom = Spacing.xl),
    ) { data ->
        Snackbar(
            modifier = Modifier.testTag(tag),
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            action = data.visuals.actionLabel?.let { label ->
                {
                    TextButton(
                        onClick = { data.performAction() },
                        shape = PillShape,
                        modifier = Modifier.heightIn(min = Sizes.minTouch).testTag("${tag}_action"),
                    ) {
                        // Butter on Ink (light) / Coral text on Cream (dark): both ≥ 4.5:1.
                        val actionColor = if (ext.isDark) MaterialTheme.colorScheme.inversePrimary else ext.crumb
                        Icon(HopcrumbIcons.Undo, contentDescription = null, tint = actionColor, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(Spacing.xs))
                        Text(label, color = actionColor, style = MaterialTheme.typography.labelLarge)
                    }
                }
            },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(data.visuals.message, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/**
 * A calm inline notice (fallback notice, "Paused", permission hints): a soft Peach card with a butter crumb. Never
 * styled as an error. Test tags: `<tag>`, `<tag>_action`, `<tag>_secondary_action`.
 */
@Composable
fun NoticeCard(
    text: String,
    modifier: Modifier = Modifier,
    tag: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
) {
    val ext = HopcrumbTheme.extendedColors
    val shape = RoundedCornerShape(20.dp)
    Surface(
        modifier = modifier.fillMaxWidth().then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .border(1.dp, ext.cardBorder, shape),
        shape = shape,
        color = ext.heroWash,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.Top) {
                CrumbDot(modifier = Modifier.padding(top = 7.dp))
                Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            }
            if (actionLabel != null && onAction != null || secondaryActionLabel != null && onSecondaryAction != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    if (actionLabel != null && onAction != null) {
                        SecondaryButton(
                            text = actionLabel,
                            onClick = onAction,
                            modifier = if (tag != null) Modifier.testTag("${tag}_action") else Modifier,
                        )
                    }
                    if (secondaryActionLabel != null && onSecondaryAction != null) {
                        TertiaryButton(
                            text = secondaryActionLabel,
                            onClick = onSecondaryAction,
                            modifier = if (tag != null) Modifier.testTag("${tag}_secondary_action") else Modifier,
                        )
                    }
                }
            }
        }
    }
}
