package app.hopcrumb.feature.task

import app.hopcrumb.core.designsystem.resources.timing_estimate_explain
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.brand.enterStagger
import app.hopcrumb.core.designsystem.brand.pressScale
import app.hopcrumb.core.designsystem.component.SecondaryButton
import app.hopcrumb.core.designsystem.component.SheetContent
import app.hopcrumb.core.designsystem.component.SheetScaffold
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.estimate_custom_invalid
import app.hopcrumb.core.designsystem.resources.estimate_custom_set
import app.hopcrumb.core.designsystem.resources.estimate_option_min
import app.hopcrumb.core.designsystem.resources.time_custom
import app.hopcrumb.core.designsystem.resources.time_custom_hint
import app.hopcrumb.core.designsystem.resources.time_minutes
import app.hopcrumb.core.designsystem.resources.time_picker_title
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.PillShape
import app.hopcrumb.core.designsystem.theme.Sizes
import app.hopcrumb.core.designsystem.theme.Spacing
import app.hopcrumb.core.domain.model.StepId
import org.jetbrains.compose.resources.stringResource

/** Estimate sheet of a step (AC-F5-9): 1, 2, 5, 10, 15, 25, 45 or custom 1–180 minutes. */
@Immutable
data class EstimatePickerUiState(
    val stepId: StepId,
    val currentMinutes: Int?,
    /** The user's factor for this step's source, when learned and not ~1×: "about 1.5× the first guess". */
    val factor: Double? = null,
) {
    companion object {
        val PRESETS: List<Int> = listOf(1, 2, 5, 10, 15, 25, 45)
        const val MIN = 1
        const val MAX = 180
    }
}

sealed interface EstimatePickerEvent {
    /** A preset or a valid custom value (1..180); the sheet closes. */
    data class MinutesChosen(val stepId: StepId, val minutes: Int) : EstimatePickerEvent
    data object Dismiss : EstimatePickerEvent
}

@Composable
fun EstimatePickerSheet(state: EstimatePickerUiState, onEvent: (EstimatePickerEvent) -> Unit, modifier: Modifier = Modifier) {
    SheetScaffold(
        tag = "estimate_picker_sheet",
        title = stringResource(Res.string.time_picker_title),
        onDismiss = { onEvent(EstimatePickerEvent.Dismiss) },
        modifier = modifier,
    ) {
        EstimatePickerBody(state, onEvent)
    }
}

/** Estimate content without the sheet window (tests, previews). */
@Composable
fun EstimatePickerSheetContent(state: EstimatePickerUiState, onEvent: (EstimatePickerEvent) -> Unit, modifier: Modifier = Modifier) {
    SheetContent(
        tag = "estimate_picker_sheet",
        title = stringResource(Res.string.time_picker_title),
        onClose = { onEvent(EstimatePickerEvent.Dismiss) },
        modifier = modifier,
    ) {
        EstimatePickerBody(state, onEvent)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EstimatePickerBody(state: EstimatePickerUiState, onEvent: (EstimatePickerEvent) -> Unit) {
    state.factor?.let { factor ->
        // One decimal, no trailing ".0" ("1.5", "2"); never a score, just what the chip is based on.
        val tenths = kotlin.math.round(factor * 10).toInt()
        val shown = if (tenths % 10 == 0) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
        Text(
            text = stringResource(Res.string.timing_estimate_explain, shown),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.sm).testTag("estimate_learned_explain"),
        )
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        modifier = Modifier.fillMaxWidth(),
    ) {
        EstimatePickerUiState.PRESETS.forEachIndexed { i, minutes ->
            val cd = stringResource(Res.string.time_minutes, minutes.toString())
            EstimatePill(
                label = stringResource(Res.string.estimate_option_min, minutes.toString()),
                selected = state.currentMinutes == minutes,
                onClick = { onEvent(EstimatePickerEvent.MinutesChosen(state.stepId, minutes)) },
                modifier = Modifier
                    .enterStagger(i, offsetY = 10.dp)
                    .testTag("estimate_option_$minutes")
                    .semantics { contentDescription = cd },
            )
        }
    }
    val initial = state.currentMinutes?.takeIf { it !in EstimatePickerUiState.PRESETS }?.toString().orEmpty()
    var custom by remember(state.stepId) { mutableStateOf(initial) }
    val parsed = custom.toIntOrNull()
    val valid = parsed != null && parsed in EstimatePickerUiState.MIN..EstimatePickerUiState.MAX
    val showError = custom.isNotEmpty() && !valid
    val submit = { if (valid) onEvent(EstimatePickerEvent.MinutesChosen(state.stepId, parsed!!)) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = custom,
            onValueChange = { v -> custom = v.filter { it.isDigit() }.take(3) },
            label = { Text(stringResource(Res.string.time_custom)) },
            placeholder = { Text(stringResource(Res.string.time_custom_hint)) },
            // Not styled as an error: red is reserved for destructive actions (plan §7.1).
            supportingText = if (showError) {
                { Text(stringResource(Res.string.estimate_custom_invalid)) }
            } else {
                null
            },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = HopcrumbTheme.extendedColors.card,
                focusedContainerColor = HopcrumbTheme.extendedColors.card,
                unfocusedBorderColor = HopcrumbTheme.extendedColors.cardBorder,
            ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier.weight(1f).testTag("estimate_custom_field"),
        )
        SecondaryButton(
            text = stringResource(Res.string.estimate_custom_set),
            onClick = submit,
            enabled = valid,
            modifier = Modifier.testTag("estimate_custom_set_button"),
        )
    }
}

/**
 * A preset as a pill: Coral with Ink text when it is the current estimate (never white on Coral), a white card with
 * the hairline border otherwise. ≥ 48 dp high; shrinks a little while pressed.
 */
@Composable
private fun EstimatePill(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val ext = HopcrumbTheme.extendedColors
    val interaction = remember { MutableInteractionSource() }
    Surface(
        selected = selected,
        onClick = onClick,
        shape = PillShape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else ext.card,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        border = if (selected) null else BorderStroke(1.dp, ext.cardBorder),
        interactionSource = interaction,
        modifier = modifier.heightIn(min = Sizes.minTouch).widthIn(min = 76.dp).pressScale(interaction),
    ) {
        Box(Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm), contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.titleMedium)
        }
    }
}
