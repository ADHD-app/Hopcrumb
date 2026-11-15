package app.hopcrumb.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Motion
import app.hopcrumb.core.designsystem.theme.Spacing
import app.hopcrumb.core.designsystem.theme.motionTween

/**
 * A speech bubble from the bird (docs/plans/FOCUS_COMPANION.md §4.2): card colour, ink text, a small tail on the
 * start side pointing at the mascot. It fades and grows in softly when [visible] changes; no motion under reduced
 * motion. The content is the bubble's text and optional buttons.
 */
@Composable
fun SpeechBubble(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val reduced = HopcrumbTheme.reducedMotion
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (reduced) EnterTransition.None else fadeIn(motionTween(Motion.MEDIUM)) + scaleIn(motionTween(Motion.MEDIUM), initialScale = 0.92f),
        exit = if (reduced) ExitTransition.None else fadeOut(motionTween(Motion.SHORT)),
    ) {
        val ext = HopcrumbTheme.extendedColors
        val shape = BubbleShape(tail = BubbleTail)
        Surface(
            shape = shape,
            color = ext.card,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.border(1.dp, ext.cardBorder, shape),
        ) {
            Column(
                modifier = Modifier.padding(start = BubbleTail + Spacing.md, end = Spacing.md, top = Spacing.sm, bottom = Spacing.sm),
                content = content,
            )
        }
    }
}

private val BubbleTail = 8.dp

/** A rounded rectangle with a small triangular tail on the start edge, near the top. */
private class BubbleShape(private val tail: Dp, private val radius: Dp = 18.dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val t = with(density) { tail.toPx() }
        val r = with(density) { radius.toPx() }
        val tailY = minOf(with(density) { 28.dp.toPx() }, size.height / 2)
        val rtl = layoutDirection == LayoutDirection.Rtl
        val body = Path().apply {
            addRoundRect(
                if (rtl) RoundRect(0f, 0f, size.width - t, size.height, CornerRadius(r)) else RoundRect(t, 0f, size.width, size.height, CornerRadius(r)),
            )
        }
        val edge = if (rtl) size.width - t else t
        val tip = if (rtl) size.width else 0f
        val pointer = Path().apply {
            moveTo(edge, tailY - t)
            lineTo(tip, tailY)
            lineTo(edge, tailY + t)
            close()
        }
        // One outline, so the border does not draw a line across the base of the tail.
        return Outline.Generic(Path.combine(PathOperation.Union, body, pointer))
    }
}
