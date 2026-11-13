package app.hopcrumb.core.designsystem.component

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Sizes
import app.hopcrumb.core.designsystem.theme.Spacing
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Placeholder row while text is being written (plan §6.5.9). Pulses gently, and stays still when reduced motion is on.
 * Hidden from screen readers; pair it with a visible status line ("Writing your first step…").
 */
@Composable
fun SkeletonRow(modifier: Modifier = Modifier, widthFraction: Float = 0.8f) {
    val colors = HopcrumbTheme.extendedColors
    val alpha = if (HopcrumbTheme.reducedMotion) {
        1f
    } else {
        val transition = rememberInfiniteTransition(label = "skeleton")
        val a by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.55f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
            label = "skeletonAlpha",
        )
        a
    }
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = Sizes.minTouch).semantics { hideFromAccessibility() }
            .padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Box(Modifier.size(24.dp).alpha(alpha).background(colors.skeleton, MaterialTheme.shapes.extraSmall))
        Box(
            Modifier.weight(1f).height(18.dp).alpha(alpha)
                .background(colors.skeleton, MaterialTheme.shapes.extraSmall)
                .then(Modifier.fillMaxWidth(widthFraction)),
        )
        Box(Modifier.size(width = 56.dp, height = 18.dp).alpha(alpha).background(colors.skeleton, MaterialTheme.shapes.extraSmall))
    }
}

/** [count] skeleton rows with slightly varied widths. */
@Composable
fun SkeletonRows(count: Int, modifier: Modifier = Modifier) {
    Column(modifier) {
        repeat(count) { i -> SkeletonRow(widthFraction = if (i % 2 == 0) 0.85f else 0.65f) }
    }
}

/** Minimum time an undo bar stays (plan §7.1: ≥ 5 s). */
const val UndoDurationMillis: Long = 6_000

/**
 * Snackbar host driven by state, for stateless screens. When [message] changes to non-null (keyed by [messageKey]),
 * a snackbar shows for [durationMillis] (default 6 s; it never auto-hides sooner than 5 s, and screen readers
 * can reach the action). [onAction] fires when the action is tapped, [onDismissed] when it times out or is swiped.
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
    SnackbarHost(hostState = hostState, modifier = modifier.padding(Spacing.md)) { data ->
        Snackbar(
            modifier = Modifier.testTag(tag),
            action = data.visuals.actionLabel?.let { label ->
                {
                    TextButton(
                        onClick = { data.performAction() },
                        modifier = Modifier.heightIn(min = Sizes.minTouch).testTag("${tag}_action"),
                    ) { Text(label) }
                }
            },
        ) { Text(data.visuals.message, style = MaterialTheme.typography.bodyMedium) }
    }
}

/**
 * A calm inline notice (fallback notice, "Paused", permission hints). Never styled as an error.
 * Test tags: `<tag>`, `<tag>_action`.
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
    Surface(
        modifier = modifier.fillMaxWidth().then(if (tag != null) Modifier.testTag(tag) else Modifier),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(text, style = MaterialTheme.typography.bodyMedium)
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
