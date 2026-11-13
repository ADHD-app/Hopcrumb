package app.hopcrumb.feature.task

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.brand.Mascot
import app.hopcrumb.core.designsystem.brand.MascotForever
import app.hopcrumb.core.designsystem.brand.MascotState
import app.hopcrumb.core.designsystem.brand.enterStagger
import app.hopcrumb.core.designsystem.brand.pressScale
import app.hopcrumb.core.designsystem.theme.Palette
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Spacing

/*
 * Small brand building blocks shared by the "doing" screens (T1, F1, F2, C1). Private to this area so the shared
 * design system stays owned by its agent; they can move to `HopcrumbCard` in Layout.kt once that lands.
 */

/**
 * White card on Cream with the hairline brand border and the soft brand shadow (dark: Night14 with NightLine, no
 * shadow). With [onClick] the whole card is one button that shrinks a little while pressed.
 */
@Composable
internal fun DoingCard(
    modifier: Modifier = Modifier,
    color: Color = HopcrumbTheme.extendedColors.card,
    shape: Shape = MaterialTheme.shapes.large,
    contentPadding: PaddingValues = PaddingValues(Spacing.lg),
    border: Boolean = true,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val ext = HopcrumbTheme.extendedColors
    val shadow = Palette.Ink.copy(alpha = 0.14f)
    val interaction = remember { MutableInteractionSource() }
    val outer = modifier
        .then(if (onClick != null) Modifier.pressScale(interaction, pressedScale = 0.98f) else Modifier)
        .then(if (border && !ext.isDark) Modifier.shadow(3.dp, shape, ambientColor = shadow, spotColor = shadow) else Modifier)
    val stroke = if (border) BorderStroke(1.dp, ext.cardBorder) else null
    val body: @Composable () -> Unit = {
        Column(Modifier.padding(contentPadding), verticalArrangement = Arrangement.spacedBy(Spacing.sm), content = content)
    }
    if (onClick != null) {
        Surface(onClick = onClick, modifier = outer, shape = shape, color = color, border = stroke, interactionSource = interaction, content = body)
    } else {
        Surface(modifier = outer, shape = shape, color = color, border = stroke, content = body)
    }
}

/**
 * The bird beside a status line while work runs ("Writing your first step…", "Making it smaller…"). The loop runs
 * only while this is composed, i.e. only while the work it stands for runs (mascot README §3); under reduced motion the
 * bird shows its still frame. The text carries the meaning and keeps [textTag].
 */
@Composable
internal fun WorkingStatus(
    state: MascotState,
    text: String,
    textTag: String,
    modifier: Modifier = Modifier,
    mascotWidth: Dp = 84.dp,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = HopcrumbTheme.extendedColors.heroWash,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Mascot(state = state, iterations = MascotForever, modifier = Modifier.width(mascotWidth))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).testTag(textTag),
            )
        }
    }
}

/**
 * Entrance bookkeeping for a lazy list: each key cascades in once (staggered while the list first appears, at once
 * for rows added later) and never again when it scrolls back into view.
 */
@Stable
internal class ListEntrance {
    val seen = HashSet<Any>()
    var initialPhase = true
}

@Composable
internal fun Modifier.listEntrance(entrance: ListEntrance, key: Any, index: Int): Modifier {
    val animate = remember(key) { entrance.seen.add(key) }
    return if (animate) enterStagger(if (entrance.initialPhase) index else 0) else this
}
