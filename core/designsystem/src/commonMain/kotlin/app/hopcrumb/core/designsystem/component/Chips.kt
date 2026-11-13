package app.hopcrumb.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.source_ai_local
import app.hopcrumb.core.designsystem.resources.source_ai_platform
import app.hopcrumb.core.designsystem.resources.source_manual
import app.hopcrumb.core.designsystem.resources.source_template
import app.hopcrumb.core.designsystem.resources.time_about_min
import app.hopcrumb.core.designsystem.resources.time_add_estimate
import app.hopcrumb.core.designsystem.resources.time_chip_cd
import app.hopcrumb.core.designsystem.resources.time_chip_empty_cd
import app.hopcrumb.core.designsystem.theme.Sizes
import app.hopcrumb.core.designsystem.theme.Spacing
import app.hopcrumb.core.domain.model.StepSource
import org.jetbrains.compose.resources.stringResource

/**
 * Time guess of a step: "about 5 min", or "Add time" with no estimate (plan §7.1: every guess says "about").
 * Tappable when [onClick] is set (AC-F5-9: one tap to change). 48 dp touch target.
 */
@Composable
fun TimeChip(minutes: Int?, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val label = if (minutes != null) stringResource(Res.string.time_about_min, minutes.toString())
    else stringResource(Res.string.time_add_estimate)
    val cd = if (minutes != null) stringResource(Res.string.time_chip_cd, minutes.toString())
    else stringResource(Res.string.time_chip_empty_cd)
    val shape = MaterialTheme.shapes.small
    val content = @Composable {
        Box(
            modifier = Modifier.heightIn(min = Sizes.minTouch).widthIn(min = Sizes.minTouch),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Spacing.sm),
            )
        }
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = modifier.semantics {
                contentDescription = cd
                role = Role.Button
            },
            content = content,
        )
    } else {
        Surface(
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = modifier.semantics { contentDescription = cd },
            content = content,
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

/** Source label under every step list (AC-F4-9). Not interactive. */
@Composable
fun SourceLabelChip(source: StepSource, templateName: String?, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(width = androidx.compose.ui.unit.Dp.Hairline, color = MaterialTheme.colorScheme.outlineVariant),
    ) {
        Text(
            text = sourceLabelText(source, templateName),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
        )
    }
}

/** A tappable suggestion chip ("Try an example", starter chips of AC-F5-8). ≥ 48 dp high. */
@Composable
fun SuggestionChip(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = Sizes.minTouch),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Box(Modifier.heightIn(min = Sizes.minTouch), contentAlignment = Alignment.Center) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            )
        }
    }
}
