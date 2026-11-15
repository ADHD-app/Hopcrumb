package app.hopcrumb.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.step_action_mark_done
import app.hopcrumb.core.designsystem.resources.step_action_mark_not_done
import app.hopcrumb.core.designsystem.resources.step_cd_done
import app.hopcrumb.core.designsystem.resources.step_cd_drag_handle
import app.hopcrumb.core.designsystem.resources.step_cd_skipped
import app.hopcrumb.core.designsystem.resources.step_cd_number
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Motion
import app.hopcrumb.core.designsystem.theme.motionTween
import app.hopcrumb.core.designsystem.theme.Sizes
import app.hopcrumb.core.designsystem.theme.Spacing
import app.hopcrumb.core.domain.model.StepStatus
import org.jetbrains.compose.resources.stringResource

/** One screen-reader action on a row (plan §7.1: Mark done, Edit, Move up, Move down, Make smaller, Delete). */
@Immutable
data class RowAction(val label: String, val onAction: () -> Unit)

/**
 * A step in a list: checkbox (done = check mark + strike-through, never colour alone; the check pops with a spring
 * and the text fades to muted), the step text, a time chip,
 * an optional drag handle and an optional trailing slot (overflow menu).
 *
 * Accessibility: the row is one focusable node whose custom actions are [actions], so drag is never the only way to
 * reorder. The drag handle is a hook: pass [dragHandleModifier] (for example a `pointerInput` with drag detection)
 * to show it.
 *
 * Test tags (when [tag] is set): `<tag>` on the row, `<tag>_check`, `<tag>_time`, `<tag>_handle`.
 */
@Composable
fun StepRow(
    text: String,
    estimateMin: Int?,
    status: StepStatus,
    modifier: Modifier = Modifier,
    number: Int? = null,
    tag: String? = null,
    onClick: (() -> Unit)? = null,
    onToggleDone: (() -> Unit)? = null,
    onTimeClick: (() -> Unit)? = null,
    actions: List<RowAction> = emptyList(),
    dragHandleModifier: Modifier? = null,
    trailing: (@Composable () -> Unit)? = null,
    /** The typed or generated guess when [estimateMin] was adjusted by the user's real times (shows "≈ you"). */
    learnedFrom: Int? = null,
) {
    val done = status == StepStatus.DONE
    val skipped = status == StepStatus.SKIPPED
    val doneLabel = stringResource(Res.string.step_cd_done)
    val skippedLabel = stringResource(Res.string.step_cd_skipped)
    val numberLabel = number?.let { stringResource(Res.string.step_cd_number, it.toString()) }
    val markDone = stringResource(Res.string.step_action_mark_done)
    val markNotDone = stringResource(Res.string.step_action_mark_not_done)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Sizes.minTouch)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) {
                if (numberLabel != null) contentDescription = "$numberLabel. $text"
                if (done) stateDescription = doneLabel else if (skipped) stateDescription = skippedLabel
                if (actions.isNotEmpty()) {
                    customActions = actions.map { action ->
                        CustomAccessibilityAction(action.label) { action.onAction(); true }
                    }
                }
            }
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // A little spring "pop" when a step turns done (no motion under reduced motion).
        val reduced = HopcrumbTheme.reducedMotion
        val pop = remember { Animatable(1f) }
        var wasDone by remember { mutableStateOf(done) }
        LaunchedEffect(done) {
            if (done && !wasDone && !reduced) {
                pop.snapTo(0.7f)
                pop.animateTo(1f, Motion.bouncy())
            }
            wasDone = done
        }
        val ext = HopcrumbTheme.extendedColors
        if (onToggleDone != null) {
            Checkbox(
                checked = done,
                onCheckedChange = { onToggleDone() },
                colors = CheckboxDefaults.colors(
                    checkedColor = ext.doneMark,
                    uncheckedColor = ext.timerRing,
                    checkmarkColor = ext.card,
                ),
                modifier = Modifier
                    .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                    .then(if (tag != null) Modifier.testTag("${tag}_check") else Modifier)
                    .semantics { contentDescription = if (done) markNotDone else markDone },
            )
        } else if (done) {
            Box(Modifier.size(Sizes.minTouch), contentAlignment = Alignment.Center) {
                Icon(
                    HopcrumbIcons.Check,
                    contentDescription = null,
                    tint = ext.doneMark,
                    modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value },
                )
            }
        } else {
            Box(Modifier.padding(start = Spacing.sm))
        }
        // Done text fades to the muted colour (and is struck through: never colour alone).
        val textColor by animateColorAsState(
            if (done || skipped) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            animationSpec = motionTween(Motion.MEDIUM),
            label = "stepText",
        )
        Column(
            modifier = Modifier.weight(1f).padding(horizontal = Spacing.xs, vertical = Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = textColor,
                textDecoration = if (done) TextDecoration.LineThrough else null,
            )
            if (skipped) {
                Text(skippedLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        TimeChip(
            minutes = estimateMin,
            learnedFrom = learnedFrom,
            onClick = onTimeClick,
            modifier = if (tag != null) Modifier.testTag("${tag}_time") else Modifier,
        )
        if (dragHandleModifier != null) {
            Box(
                modifier = Modifier
                    .size(Sizes.minTouch)
                    .then(if (tag != null) Modifier.testTag("${tag}_handle") else Modifier)
                    .then(dragHandleModifier),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    HopcrumbIcons.DragHandle,
                    contentDescription = stringResource(Res.string.step_cd_drag_handle),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing?.invoke()
        if (dragHandleModifier == null && trailing == null) Box(Modifier.padding(end = 4.dp))
    }
}
