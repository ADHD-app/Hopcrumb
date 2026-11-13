package app.hopcrumb.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/** Spacing scale (4 dp grid). */
object Spacing {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val xxxl = 48.dp

    /** Side gutter of every screen. */
    val screenGutter = 16.dp
}

/** Sizes from plan §7.1. */
object Sizes {
    /** Minimum touch target of any control. */
    val minTouch = 48.dp
    /** Primary buttons. */
    val primaryButtonHeight = 56.dp
    /** Focus "Done" (AC: ≥ 72 dp high, full width). */
    val focusDoneHeight = 72.dp
    /** Timer ring diameter at 100 % font scale (it shrinks to fit narrow screens). */
    val timerRing = 240.dp
    val timerStroke = 14.dp
    val icon = 24.dp
    /** Max readable width (line length under ~70 characters). */
    val maxContentWidth = 640.dp
}

internal val HopcrumbShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)
