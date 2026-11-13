package app.hopcrumb.core.designsystem.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.hopcrumb.core.designsystem.brand.pressScale
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Palette
import app.hopcrumb.core.designsystem.theme.PillShape
import app.hopcrumb.core.designsystem.theme.Sizes
import app.hopcrumb.core.designsystem.theme.Spacing

/** Corner radius of brand cards (BRAND-GUIDE "Shapes": 16–28 dp for cards). */
val CardShape: Shape = RoundedCornerShape(22.dp)

/**
 * The brand card: white (`extendedColors.card`) on Cream with a hairline `cardBorder`, 22 dp corners and at most the
 * brand shadow (light theme only). When [onClick] is set the whole card is one button with a ripple, a gentle
 * press-scale and an optional long press; put the test tag on [modifier] so it lands on the tappable node.
 *
 * Interactivity never waits for an animation: the card is tappable from its first frame.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HopcrumbCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    onLongClickLabel: String? = null,
    shape: Shape = CardShape,
    color: Color = HopcrumbTheme.extendedColors.card,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    border: Color? = HopcrumbTheme.extendedColors.cardBorder,
    elevated: Boolean = true,
    pressScale: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(Spacing.lg),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(Spacing.sm),
    content: @Composable ColumnScope.() -> Unit,
) {
    val ext = HopcrumbTheme.extendedColors
    val interaction = remember { MutableInteractionSource() }
    val shadowColor = Palette.Ink.copy(alpha = 0.16f)
    Column(
        modifier = modifier
            .then(if (onClick != null && pressScale) Modifier.pressScale(interaction, pressedScale = 0.98f) else Modifier)
            .then(
                if (elevated && !ext.isDark) {
                    Modifier.shadow(elevation = 3.dp, shape = shape, ambientColor = shadowColor, spotColor = shadowColor)
                } else {
                    Modifier
                },
            )
            .clip(shape)
            .background(color)
            .then(if (border != null) Modifier.border(1.dp, border, shape) else Modifier)
            .then(
                if (onClick != null) {
                    Modifier.combinedClickable(
                        interactionSource = interaction,
                        indication = ripple(),
                        role = Role.Button,
                        onClickLabel = onClickLabel,
                        onLongClick = onLongClick,
                        onLongClickLabel = onLongClickLabel,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .padding(contentPadding),
        verticalArrangement = verticalArrangement,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) { content() }
    }
}

/** A small rounded "crumb" (the brand motif), tilted a little. Decorative. */
@Composable
fun CrumbDot(modifier: Modifier = Modifier, color: Color = HopcrumbTheme.extendedColors.crumb, size: Dp = 10.dp, tilt: Float = -10f) {
    Box(
        modifier
            .size(size)
            .rotate(tilt)
            .background(color, RoundedCornerShape(size * 0.3f))
            .clearAndSetSemantics { },
    )
}

/** A leading icon in a soft tinted circle (settings rows, cards). Decorative unless the row has no text. */
@Composable
fun TintedIcon(
    icon: ImageVector,
    container: Color,
    modifier: Modifier = Modifier,
    tint: Color = Palette.Ink,
    size: Dp = 40.dp,
) {
    Box(modifier.size(size).background(container, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.52f))
    }
}

/**
 * A number tile: a big Fredoka [value] over a small [label]. Screen readers (and text lookups) get one node whose text
 * is [semanticsText], so "Tasks added: 1" stays one readable string.
 */
@Composable
fun StatTile(
    value: String,
    label: String,
    semanticsText: String,
    modifier: Modifier = Modifier,
    container: Color = HopcrumbTheme.extendedColors.heroWash,
    accent: Color = HopcrumbTheme.extendedColors.crumb,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(container)
            .clearAndSetSemantics { text = AnnotatedString(semanticsText) }
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.width(Spacing.xs))
            CrumbDot(color = accent, size = 8.dp)
        }
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Inset hairline between rows inside a card. */
@Composable
fun CardDivider(modifier: Modifier = Modifier, startIndent: Dp = Spacing.screenGutter) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(start = startIndent, end = Spacing.screenGutter)
            .height(1.dp)
            .background(HopcrumbTheme.extendedColors.cardBorder),
    )
}

/**
 * Empty state that is never a dead end (plan §7.1): an optional illustration (the mascot), a Fredoka line, an
 * optional body, and the next action. Test tags: `<tag>`, `<tag>_primary`, `<tag>_secondary`.
 */
@Composable
fun EmptyState(
    title: String,
    modifier: Modifier = Modifier,
    tag: String? = null,
    body: String? = null,
    primaryLabel: String? = null,
    onPrimary: (() -> Unit)? = null,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    illustration: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth().then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .padding(horizontal = Spacing.xl, vertical = Spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
        horizontalAlignment = Alignment.Start,
    ) {
        if (illustration != null) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { illustration() }
        }
        Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        if (body != null) {
            Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (primaryLabel != null && onPrimary != null) {
            PrimaryButton(
                text = primaryLabel,
                onClick = onPrimary,
                modifier = if (tag != null) Modifier.testTag("${tag}_primary") else Modifier,
            )
        }
        if (secondaryLabel != null && onSecondary != null) {
            SecondaryButton(
                text = secondaryLabel,
                onClick = onSecondary,
                modifier = Modifier.fillMaxWidth().then(if (tag != null) Modifier.testTag("${tag}_secondary") else Modifier),
            )
        }
    }
}

/**
 * Section heading in a list (Home sections, settings groups): a butter crumb and a Fredoka title. Collapsible when
 * [expanded] and [onToggle] are set; the whole row is then the 48 dp toggle target and announces expanded/collapsed.
 * [trailingText] sits in a soft pill.
 */
@Composable
fun SectionHeader(
    text: String,
    modifier: Modifier = Modifier,
    trailingText: String? = null,
    expanded: Boolean? = null,
    onToggle: (() -> Unit)? = null,
    expandedLabel: String = "",
    collapsedLabel: String = "",
) {
    val toggle = expanded != null && onToggle != null
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (toggle) Sizes.minTouch else 40.dp)
            .then(
                if (toggle) {
                    Modifier.clickable(role = Role.Button, onClick = onToggle!!)
                        .semantics { stateDescription = if (expanded == true) expandedLabel else collapsedLabel }
                } else {
                    Modifier
                },
            )
            .semantics(mergeDescendants = true) { heading() }
            .padding(horizontal = Spacing.screenGutter, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CrumbDot()
        Spacer(Modifier.width(Spacing.sm + Spacing.xxs))
        Text(
            text = text,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (trailingText != null) {
            Text(
                trailingText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, PillShape)
                    .padding(horizontal = Spacing.md, vertical = Spacing.xs),
            )
        }
        if (toggle) {
            Spacer(Modifier.width(Spacing.xs))
            Icon(
                if (expanded == true) HopcrumbIcons.ExpandLess else HopcrumbIcons.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Progress dots of Focus ("Step 2 of 6" + dots, AC-F6-2). Decorative: the caller shows the text and the dots carry
 * [contentDescription] only when given.
 */
@Composable
fun ProgressDots(current: Int, total: Int, modifier: Modifier = Modifier, contentDescription: String? = null) {
    Row(
        modifier = modifier.then(
            if (contentDescription != null) Modifier.clearAndSetSemantics { this.contentDescription = contentDescription }
            else Modifier.clearAndSetSemantics { },
        ),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(total.coerceAtMost(30)) { i ->
            val color = when {
                i < current -> MaterialTheme.colorScheme.primary
                i == current -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.outlineVariant
            }
            Box(Modifier.size(if (i == current) 10.dp else 8.dp).background(color, CircleShape))
        }
    }
}

/**
 * Settings row that opens a screen. Test tag via [modifier]. With [iconContainer] the [icon] sits in a tinted circle.
 */
@Composable
fun NavigationRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    showChevron: Boolean = true,
    iconContainer: Color? = null,
    iconTint: Color? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.screenGutter, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        if (icon != null) {
            if (iconContainer != null) {
                TintedIcon(icon, container = iconContainer, tint = iconTint ?: Palette.Ink)
            } else {
                Icon(icon, contentDescription = null, tint = iconTint ?: MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (showChevron) {
            Icon(HopcrumbIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Settings row with a switch; the whole row toggles (one 56 dp target, role Switch). */
@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = Spacing.screenGutter, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // Brand: Coral track with an Ink thumb when on (≥ 3:1 against the track).
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedTrackColor = MaterialTheme.colorScheme.primaryContainer,
                checkedThumbColor = MaterialTheme.colorScheme.onPrimaryContainer,
                checkedBorderColor = Color.Transparent,
            ),
        )
    }
}

/** One option of a single-choice group; wrap a set of these in [ChoiceGroup]. */
@Composable
fun ChoiceRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    enabled: Boolean = true,
    trailingIcon: ImageVector? = null,
    trailingIconDescription: String? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = Spacing.screenGutter, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            enabled = enabled,
            colors = RadioButtonDefaults.colors(selectedColor = HopcrumbTheme.extendedColors.timerRing),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (supportingText != null) {
                Text(supportingText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (trailingIcon != null) {
            Icon(
                trailingIcon,
                contentDescription = trailingIconDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Container for [ChoiceRow]s so screen readers announce "1 of 3" (selectable group semantics). */
@Composable
fun ChoiceGroup(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.selectableGroup()) { content() }
}

/** Body paragraph with the readable defaults (left-aligned, ≥ 1.4 line height from the theme). */
@Composable
fun Paragraph(text: String, modifier: Modifier = Modifier, muted: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Start,
        modifier = modifier,
    )
}

/** Small "check" badge used on the Done moment when motion is off (static check mark, AC-F7-2). */
@Composable
fun CheckBadge(modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 96.dp) {
    Box(
        modifier = modifier.size(size).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            HopcrumbIcons.Check,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(size / 2),
        )
    }
}
