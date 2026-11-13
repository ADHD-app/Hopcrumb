package app.hopcrumb.feature.braindump

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.component.HopcrumbTopBar
import app.hopcrumb.core.designsystem.component.NoticeCard
import app.hopcrumb.core.designsystem.component.Paragraph
import app.hopcrumb.core.designsystem.component.PrimaryButton
import app.hopcrumb.core.designsystem.component.ScreenScaffold
import app.hopcrumb.core.designsystem.component.SecondaryButton
import app.hopcrumb.core.designsystem.component.SkeletonRows
import app.hopcrumb.core.designsystem.component.SuggestionChip
import app.hopcrumb.core.designsystem.component.TertiaryButton
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.resources.*
import app.hopcrumb.core.designsystem.theme.Sizes
import app.hopcrumb.core.designsystem.theme.Spacing
import org.jetbrains.compose.resources.stringResource

/**
 * D1 Brain dump (F2): one multiline field focused on open, counter from 4,500, limit message at 5,000, draft
 * indicator, mic when available, "Try an example", [Sort it out] and "Save as one task".
 * Test tags: `dump_screen`, `dump_back_button`, `dump_text_field`, `dump_counter`, `dump_limit_message`,
 * `dump_draft_indicator`, `dump_try_example_chip`, `dump_mic_button`, `dump_listening`, `dump_mic_message`,
 * `dump_mic_message_action` (reason → continue), `dump_mic_message_secondary_action` (dismiss),
 * `dump_sorting`, `dump_cancel_button`, `dump_continue_button` (Sort it out), `dump_save_one_button`.
 */
@Composable
fun BrainDumpScreen(
    state: BrainDumpUiState,
    onEvent: (BrainDumpEvent) -> Unit,
    modifier: Modifier = Modifier,
    focusOnOpen: Boolean = true,
) {
    val focusRequester = remember { FocusRequester() }
    if (focusOnOpen) {
        LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
    }
    val exampleText = stringResource(Res.string.dump_example_text)

    ScreenScaffold(
        tag = "dump_screen",
        modifier = modifier,
        topBar = {
            HopcrumbTopBar(
                title = stringResource(Res.string.screen_brain_dump),
                onBack = { onEvent(BrainDumpEvent.Back) },
                tagPrefix = "dump",
            ) {
                if (state.micAvailable) {
                    val cd = stringResource(if (state.listening) Res.string.dump_mic_stop_cd else Res.string.dump_mic_start_cd)
                    IconButton(
                        onClick = { onEvent(BrainDumpEvent.MicTapped) },
                        modifier = Modifier.heightIn(min = Sizes.minTouch).testTag("dump_mic_button")
                            .semantics { contentDescription = cd },
                    ) {
                        Icon(
                            HopcrumbIcons.Mic,
                            contentDescription = null,
                            tint = if (state.listening) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        bottomBar = {
            if (state.sorting) {
                TertiaryButton(
                    text = stringResource(Res.string.action_cancel),
                    onClick = { onEvent(BrainDumpEvent.CancelSorting) },
                    modifier = Modifier.fillMaxWidth().testTag("dump_cancel_button"),
                )
            } else {
                SecondaryButton(
                    text = stringResource(Res.string.dump_save_as_one),
                    onClick = { onEvent(BrainDumpEvent.SaveAsOneTask) },
                    enabled = state.canSubmit,
                    modifier = Modifier.fillMaxWidth().testTag("dump_save_one_button"),
                )
                PrimaryButton(
                    text = stringResource(Res.string.dump_sort_it_out),
                    onClick = { onEvent(BrainDumpEvent.SortItOut) },
                    enabled = state.canSubmit,
                    modifier = Modifier.testTag("dump_continue_button"),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screenGutter, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            OutlinedTextField(
                value = state.text,
                onValueChange = { onEvent(BrainDumpEvent.TextChanged(it.take(BrainDumpUiState.MAX_CHARS))) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 200.dp)
                    .focusRequester(focusRequester)
                    .testTag("dump_text_field"),
                enabled = !state.sorting,
                label = { Text(stringResource(Res.string.dump_field_label)) },
                placeholder = { Text(stringResource(Res.string.dump_placeholder)) },
                textStyle = MaterialTheme.typography.bodyLarge,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                minLines = 6,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                if (state.draftSaved) {
                    Text(
                        text = stringResource(Res.string.dump_draft_saved),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("dump_draft_indicator"),
                    )
                }
                Row(Modifier.weight(1f)) {}
                if (state.showCounter) {
                    Text(
                        text = stringResource(
                            Res.string.dump_counter,
                            state.length.toString(),
                            BrainDumpUiState.MAX_CHARS.toString(),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("dump_counter"),
                    )
                }
            }
            if (state.atLimit) {
                Paragraph(
                    stringResource(Res.string.dump_limit_reached),
                    modifier = Modifier.testTag("dump_limit_message").semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (state.listening) {
                Paragraph(
                    stringResource(Res.string.dump_listening),
                    muted = true,
                    modifier = Modifier.testTag("dump_listening").semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            when (state.micMessage) {
                DumpMicMessage.PERMISSION_REASON -> NoticeCard(
                    text = stringResource(Res.string.dump_mic_reason),
                    tag = "dump_mic_message",
                    actionLabel = stringResource(Res.string.action_continue),
                    onAction = { onEvent(BrainDumpEvent.MicReasonContinue) },
                    secondaryActionLabel = stringResource(Res.string.action_cancel),
                    onSecondaryAction = { onEvent(BrainDumpEvent.DismissMicMessage) },
                )
                DumpMicMessage.PERMISSION_DENIED -> NoticeCard(
                    text = stringResource(Res.string.dump_mic_denied),
                    tag = "dump_mic_message",
                    secondaryActionLabel = stringResource(Res.string.action_close),
                    onSecondaryAction = { onEvent(BrainDumpEvent.DismissMicMessage) },
                )
                DumpMicMessage.SPEECH_ERROR -> NoticeCard(
                    text = stringResource(Res.string.dump_speech_error),
                    tag = "dump_mic_message",
                    secondaryActionLabel = stringResource(Res.string.action_close),
                    onSecondaryAction = { onEvent(BrainDumpEvent.DismissMicMessage) },
                )
                null -> Unit
            }
            if (state.showTryExample && state.text.isEmpty() && !state.sorting) {
                SuggestionChip(
                    text = stringResource(Res.string.dump_try_example),
                    onClick = { onEvent(BrainDumpEvent.TryExample(exampleText)) },
                    modifier = Modifier.testTag("dump_try_example_chip"),
                )
            }
            if (state.sorting) {
                Paragraph(
                    stringResource(Res.string.dump_sorting),
                    modifier = Modifier.testTag("dump_sorting").semantics { liveRegion = LiveRegionMode.Polite },
                )
                SkeletonRows(count = 3)
            }
        }
    }
}

/** Temporary nav entry until the ViewModel agent wires BrainDumpViewModel; keeps :shared compiling. */
@Composable
fun BrainDumpScreen(onBack: () -> Unit, onSortItOut: () -> Unit) {
    var state by remember { mutableStateOf(BrainDumpUiState()) }
    BrainDumpScreen(state = state, onEvent = { event ->
        when (event) {
            is BrainDumpEvent.TextChanged -> state = state.copy(text = event.text)
            is BrainDumpEvent.TryExample -> state = state.copy(text = event.exampleText)
            BrainDumpEvent.SortItOut, BrainDumpEvent.SaveAsOneTask -> onSortItOut()
            BrainDumpEvent.Back -> onBack()
            BrainDumpEvent.DismissMicMessage -> state = state.copy(micMessage = null)
            BrainDumpEvent.CancelSorting -> state = state.copy(sorting = false)
            BrainDumpEvent.MicTapped, BrainDumpEvent.MicReasonContinue -> Unit
        }
    })
}
