package app.hopcrumb.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.brand.pressScale
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.source_ai_local
import app.hopcrumb.core.designsystem.resources.source_ai_platform
import app.hopcrumb.core.designsystem.resources.source_manual
import app.hopcrumb.core.designsystem.resources.source_template
import app.hopcrumb.core.designsystem.resources.time_about_min
import app.hopcrumb.core.designsystem.resources.time_add_estimate
import app.hopcrumb.core.designsystem.resources.time_chip_cd
import app.hopcrumb.core.designsystem.resources.time_chip_empty_cd
import app.hopcrumb.core.designsystem.resources.time_chip_learned_cd
import app.hopcrumb.core.designsystem.resources.time_learned_marker
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Motion
import app.hopcrumb.core.designsystem.theme.PillShape
import app.hopcrumb.core.designsystem.theme.Sizes
import app.hopcrumb.core.designsystem.theme.Spacing
import app.hopcrumb.core.designsystem.theme.motionTween
import app.hopcrumb.core.domain.model.StepSource
import org.jetbrains.compose.resources.stringResource

/**
 * Time guess of a step: "about 5 min", or "Add time" with no estimate (plan §7.1: every guess says "about").
 * A soft pill inside a 48 dp touch target; tappable when [onClick] is set (AC-F5-9: one tap to change).
 */
@Composable
fun TimeChip(minutes: Int?, onClick: (() -> Unit)?, modifier: Modifier = Modifier, learnedFrom: Int? = null) {
    val label = if (minutes != null) stringResource(Res.string.time_about_min, minutes.toString())
    else stringResource(Res.string.time_add_estimate)
    val cd = when {
        minutes == null -> stringResource(Res.string.time_chip_empty_cd)
        learnedFrom != null -> stringResource(Res.string.time_chip_learned_cd, minutes.toString(), learnedFrom.toString())
        else -> stringResource(Res.string.time_chip_cd, minutes.toString())
    }
    val ext = HopcrumbTheme.extendedColors
    val pill = @Composable {
        Box(
            modifier = Modifier.heightIn(min = Sizes.minTouch).widthIn(min = Sizes.minTouch),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier
                    .clip(PillShape)
                    .background(if (minutes != null) ext.heroWash else MaterialTheme.colorScheme.surfaceContainerHigh)
                    .then(
                        if (minutes == null) Modifier.border(1.dp, ext.cardBorder, PillShape) else Modifier,
                    )
                    .padding(horizontal = Spacing.md, vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                if (minutes != null) CrumbDot(size = 7.dp, color = ext.crumb)
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                // "≈ you": this time comes from the user's real times (docs/plans/TIME_BLINDNESS.md §4.3).
                if (minutes != null && learnedFrom != null) {
                    Text(
                        text = stringResource(Res.string.time_learned_marker),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = PillShape,
            color = Color.Transparent,
            modifier = modifier.semantics {
                contentDescription = cd
                role = Role.Button
            },
            content = pill,
        )
    } else {
        Surface(
            shape = PillShape,
            color = Color.Transparent,
            modifier = modifier.semantics { contentDescription = cd },
            content = pill,
        )
    }
}

/** Resolves the source label text of plan §6.5.9 item 7. */
@Composable
fun sourceLabelText(source: StepSource, templateName: String?): String = when (source) {
    StepSource.AI_PLATFORM -> stringResource(Res.string.source_ai_platform)
    StepSource.AI_LOCAL -> stringResource(Res.string.source_ai_local)
    StepSource.TEMPLATE -> stringResource(Res.string.source_template, templateName.orEmpty())
    StepSource.MANUAL -> stringResource(Res.string.source_manual)
}

/** Source label under every step list (AC-F4-9): a soft butter pill with a crumb. Not interactive. */
@Composable
fun SourceLabelChip(source: StepSource, templateName: String?, modifier: Modifier = Modifier) {
    val ext = HopcrumbTheme.extendedColors
    Surface(
        modifier = modifier,
        shape = PillShape,
        color = ext.crumb.copy(alpha = if (ext.isDark) 0.18f else 0.28f),
        border = BorderStroke(width = 1.dp, color = ext.crumb.copy(alpha = 0.55f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            CrumbDot(size = 8.dp)
            Text(
                text = sourceLabelText(source, templateName),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/** A tappable suggestion chip ("Try an example", starter chips of AC-F5-8): a Peach pill with a crumb. ≥ 48 dp high. */
@Composable
fun SuggestionChip(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val ext = HopcrumbTheme.extendedColors
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = Sizes.minTouch).pressScale(interaction),
        shape = PillShape,
        color = ext.heroWash,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, ext.cardBorder),
        interactionSource = interaction,
    ) {
        Row(
            modifier = Modifier.heightIn(min = Sizes.minTouch).padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            else CrumbDot()
            Text(text = text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * A selectable pill (filters, quick picks). Selected = Butter fill with Ink text; unselected = card with a hairline.
 * One target ≥ 48 dp; announces as [role] (radio button by default) with its selected state.
 */
@Composable
fun SelectableChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    role: Role = Role.RadioButton,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val ext = HopcrumbTheme.extendedColors
    val interaction = remember { MutableInteractionSource() }
    val container by animateColorAsState(
        if (selected) ext.crumb else ext.card,
        animationSpec = motionTween(Motion.SHORT),
        label = "chipContainer",
    )
    val borderColor by animateColorAsState(
        if (selected) ext.crumb else ext.cardBorder,
        animationSpec = motionTween(Motion.SHORT),
        label = "chipBorder",
    )
    val content = if (selected) ext.onCrumb else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = modifier
            .heightIn(min = Sizes.minTouch)
            .pressScale(interaction)
            .clip(PillShape)
            .background(container)
            .border(1.dp, borderColor, PillShape)
            .selectable(
                selected = selected,
                enabled = enabled,
                role = role,
                interactionSource = interaction,
                indication = ripple(),
                onClick = onClick,
            )
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = content)
    }
}
