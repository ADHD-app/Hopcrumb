package app.hopcrumb.feature.task

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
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
import app.hopcrumb.core.designsystem.theme.Sizes
import app.hopcrumb.core.designsystem.theme.Spacing
import app.hopcrumb.core.domain.model.StepId
import org.jetbrains.compose.resources.stringResource

/** Estimate sheet of a step (AC-F5-9): 1, 2, 5, 10, 15, 25, 45 or custom 1–180 minutes. */
@Immutable
data class EstimatePickerUiState(
    val stepId: StepId,
    val currentMinutes: Int?,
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
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        modifier = Modifier.fillMaxWidth(),
    ) {
        EstimatePickerUiState.PRESETS.forEach { minutes ->
            val cd = stringResource(Res.string.time_minutes, minutes.toString())
            FilterChip(
                selected = state.currentMinutes == minutes,
                onClick = { onEvent(EstimatePickerEvent.MinutesChosen(state.stepId, minutes)) },
                label = { Text(stringResource(Res.string.estimate_option_min, minutes.toString())) },
                modifier = Modifier
                    .heightIn(min = Sizes.minTouch)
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
