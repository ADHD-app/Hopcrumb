package app.hopcrumb.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.brand.pressScale
import app.hopcrumb.core.designsystem.theme.PillShape
import app.hopcrumb.core.designsystem.theme.Sizes
import app.hopcrumb.core.designsystem.theme.Spacing

private val ButtonPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)

/**
 * The one primary action of a screen (plan §7.1): filled, ≥ 56 dp high, full width by default.
 * The label wraps instead of clipping at 200 % font scale.
 *
 * @param loading shows a small progress indicator next to the label (the label stays: no spinner without text).
 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    minHeight: Dp = Sizes.primaryButtonHeight,
    fillWidth: Boolean = true,
    icon: ImageVector? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .heightIn(min = minHeight)
            .pressScale(interaction),
        contentPadding = ButtonPadding,
        shape = PillShape,
        // Brand: Coral fill with Ink text (5.1:1); never white on coral.
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp, pressedElevation = 0.dp),
        interactionSource = interaction,
    ) {
        ButtonContent(text = text, icon = icon, loading = loading, style = MaterialTheme.typography.titleMedium)
    }
}

/** Focus "Done": full width and ≥ 72 dp high (plan §7.1). */
@Composable
fun FocusDoneButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    PrimaryButton(text = text, onClick = onClick, modifier = modifier, enabled = enabled, minHeight = Sizes.focusDoneHeight)
}

/** A secondary action of equal or lower weight (outlined), ≥ 48 dp high. */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    minHeight: Dp = Sizes.minTouch,
    icon: ImageVector? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = minHeight).pressScale(interaction),
        contentPadding = ButtonPadding,
        shape = PillShape,
        border = BorderStroke(1.5.dp, if (enabled) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        interactionSource = interaction,
    ) {
        ButtonContent(text = text, icon = icon, loading = false, style = MaterialTheme.typography.labelLarge)
    }
}

/** A low-weight text action, ≥ 48 dp high. */
@Composable
fun TertiaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = Sizes.minTouch),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        shape = PillShape,
    ) {
        ButtonContent(text = text, icon = icon, loading = false, style = MaterialTheme.typography.labelLarge)
    }
}

/** Destructive action. The only place red is used (plan §7.1). */
@Composable
fun DestructiveButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().heightIn(min = Sizes.primaryButtonHeight),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
        ),
        contentPadding = ButtonPadding,
        shape = PillShape,
    ) {
        ButtonContent(text = text, icon = null, loading = false, style = MaterialTheme.typography.titleMedium)
    }
}

/** Icon-only button with a required label for screen readers; 48 dp target. */
@Composable
fun LabeledIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier.size(Sizes.minTouch)) {
        Icon(icon, contentDescription = contentDescription)
    }
}

@Composable
private fun RowScope.ButtonContent(
    text: String,
    icon: ImageVector?,
    loading: Boolean,
    style: androidx.compose.ui.text.TextStyle,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (loading) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(Spacing.sm))
        } else if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(Spacing.sm))
        }
        Text(text = text, style = style, textAlign = TextAlign.Center)
    }
}
