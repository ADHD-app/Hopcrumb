package app.hopcrumb.feature.braindump

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import app.hopcrumb.core.designsystem.brand.BrandBackdrop
import app.hopcrumb.core.designsystem.brand.CrumbTrail
import app.hopcrumb.core.designsystem.brand.enterStagger
import app.hopcrumb.core.designsystem.component.CircleIconButton
import app.hopcrumb.core.designsystem.component.CrumbDot
import app.hopcrumb.core.designsystem.component.HopcrumbCard
import app.hopcrumb.core.designsystem.component.WorkingStatus
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Motion
import app.hopcrumb.core.designsystem.theme.Palette
import app.hopcrumb.core.designsystem.theme.PillShape
import app.hopcrumb.core.designsystem.theme.motionSpec
import app.hopcrumb.core.designsystem.theme.motionTween
import androidx.compose.animation.animateContentSize
import org.jetbrains.compose.resources.pluralStringResource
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
import androidx.compose.ui.semantics.heading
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
import app.hopcrumb.core.designsystem.component.SectionHeader
import app.hopcrumb.feature.common.HelperDownloadBar
import app.hopcrumb.feature.common.RollingPercent
import app.hopcrumb.feature.common.helperDownloadBody
import app.hopcrumb.core.designsystem.theme.Sizes
import app.hopcrumb.core.designsystem.theme.Spacing
import org.jetbrains.compose.resources.stringResource

/**
 * D1 Brain dump (F2), brand styled: a warm rounded text card (Peach halo while focused), a helper line, a live
 * "N lines so far" hint, pill actions and the thinking bird while sorting. One multiline field focused on open, counter from 4,500, limit message at 5,000, draft
 * indicator, mic when available, "Try an example", [Sort it out] and "Save as one task".
 * Test tags: `dump_screen`, `dump_back_button`, `dump_text_field`, `dump_counter`, `dump_limit_message`,
 * `dump_draft_indicator`, `dump_try_example_chip`, `dump_mic_button`, `dump_listening`, `dump_mic_message`,
 * `dump_mic_message_action` (reason → continue), `dump_mic_message_secondary_action` (dismiss),
 * `dump_sorting`, `dump_cancel_button`, `dump_continue_button` (Sort it out), `dump_save_one_button`.
 * Gated (no AI yet, helper downloading, [BrainDumpUiState.gate]): `dump_gate`, `dump_gate_progress`,
 * `dump_gate_template_<index>`, `dump_gate_home_button`; no field, dictation or sort actions.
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
    val gate = state.gate

    val ext = HopcrumbTheme.extendedColors
    ScreenScaffold(
        tag = "dump_screen",
        modifier = modifier,
        backdrop = { BrandBackdrop(Modifier.fillMaxWidth().height(220.dp), drifting = false) {} },
        topBar = {
            HopcrumbTopBar(
                title = stringResource(Res.string.screen_brain_dump),
                onBack = { onEvent(BrainDumpEvent.Back) },
                tagPrefix = "dump",
            ) {
                if (state.micAvailable && gate == null) {
                    val cd = stringResource(if (state.listening) Res.string.dump_mic_stop_cd else Res.string.dump_mic_start_cd)
                    CircleIconButton(
                        icon = HopcrumbIcons.Mic,
                        contentDescription = cd,
                        onClick = { onEvent(BrainDumpEvent.MicTapped) },
                        containerColor = if (state.listening) ext.crumb else ext.card,
                        contentColor = if (state.listening) ext.onCrumb else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("dump_mic_button"),
                    )
                }
            }
        },
        bottomBar = {
            if (gate != null) {
                SecondaryButton(
                    text = stringResource(Res.string.dump_gate_home),
                    onClick = { onEvent(BrainDumpEvent.Back) },
                    modifier = Modifier.fillMaxWidth().testTag("dump_gate_home_button"),
                )
            } else if (state.sorting) {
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
                    icon = HopcrumbIcons.Sparkle,
                    modifier = Modifier.testTag("dump_continue_button"),
                )
            }
        },
    ) {
        if (gate != null) {
            DumpGate(gate, onEvent)
            return@ScreenScaffold
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screenGutter, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Row(
                modifier = Modifier.enterStagger(0),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                CrumbDot(modifier = Modifier.padding(top = 8.dp))
                Paragraph(stringResource(Res.string.dump_helper), muted = true)
            }
            VoiceDictationRow(
                state = state,
                onEvent = onEvent,
                modifier = Modifier.enterStagger(1),
            )
            DumpField(
                text = state.text,
                enabled = !state.sorting,
                onTextChange = { onEvent(BrainDumpEvent.TextChanged(it.take(BrainDumpUiState.MAX_CHARS))) },
                focusRequester = focusRequester,
                modifier = Modifier.enterStagger(2),
            )
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 28.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                LineHint(state.text)
                Row(Modifier.weight(1f)) {}
                AnimatedVisibility(
                    visible = state.draftSaved,
                    enter = if (HopcrumbTheme.reducedMotion) EnterTransition.None else fadeIn(motionTween(Motion.SHORT)),
                    exit = if (HopcrumbTheme.reducedMotion) ExitTransition.None else fadeOut(motionTween(Motion.SHORT)),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Icon(HopcrumbIcons.Check, contentDescription = null, tint = ext.doneMark, modifier = Modifier.size(16.dp))
                        Text(
                            text = stringResource(Res.string.dump_draft_saved),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("dump_draft_indicator"),
                        )
                    }
                }
                if (state.showCounter) {
                    Text(
                        text = stringResource(
                            Res.string.dump_counter,
                            state.length.toString(),
                            BrainDumpUiState.MAX_CHARS.toString(),
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (state.atLimit) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("dump_counter"),
                    )
                }
            }
            if (state.atLimit) {
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    CrumbDot(modifier = Modifier.padding(top = 8.dp))
                    Paragraph(
                        stringResource(Res.string.dump_limit_reached),
                        modifier = Modifier.testTag("dump_limit_message").semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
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
                    modifier = Modifier.enterStagger(2).testTag("dump_try_example_chip"),
                )
            }
            if (state.sorting) {
                HopcrumbCard(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    WorkingStatus(
                        text = stringResource(Res.string.dump_sorting),
                        textModifier = Modifier.testTag("dump_sorting").semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    SkeletonRows(count = 3)
                }
            }
        }
    }
}

/**
 * D1 while there is no AI yet and the helper is still downloading: a calm card with the live progress and why Brain
 * dump waits, then "Start from a template" rows (name + step count). Nothing here accepts text.
 */
@Composable
private fun DumpGate(gate: DumpGateUiState, onEvent: (BrainDumpEvent) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.screenGutter, vertical = Spacing.sm)
            .testTag("dump_gate"),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        HopcrumbCard(modifier = Modifier.fillMaxWidth().enterStagger(0), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(
                    stringResource(Res.string.dump_gate_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                gate.download.percent?.let { RollingPercent(it, style = MaterialTheme.typography.titleLarge) }
            }
            HelperDownloadBar(gate.download, tag = "dump_gate_progress")
            Text(
                helperDownloadBody(gate.download),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Paragraph(stringResource(Res.string.dump_gate_body), muted = true)
        }
        if (gate.templates.isNotEmpty()) {
            SectionHeader(stringResource(Res.string.dump_gate_templates_header), modifier = Modifier.enterStagger(1))
            gate.templates.forEachIndexed { index, template ->
                val count = pluralStringResource(Res.plurals.template_steps_count, template.stepCount, template.stepCount.toString())
                HopcrumbCard(
                    onClick = if (gate.starting) null else { { onEvent(BrainDumpEvent.StartFromTemplate(template.id)) } },
                    contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = Sizes.minTouch)
                        .enterStagger(2 + index)
                        .testTag("dump_gate_template_$index"),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        CrumbTrail(Modifier.size(width = 36.dp, height = 22.dp))
                        Text(template.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text(
                            count,
                            style = MaterialTheme.typography.labelMedium,
                            color = HopcrumbTheme.extendedColors.onCrumb,
                            modifier = Modifier
                                .background(HopcrumbTheme.extendedColors.crumb, PillShape)
                                .padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
                        )
                    }
                }
            }
        }
    }
}

/**
 * On-device dictation affordance. The "Dictate" button is always present, so the e2e contract is stable; when no
 * local engine exists a tap reports a calm inline notice instead of starting a recorder (graceful degradation).
 * Recording: a calm (reduced-motion-safe) pulse, a live transcript and Stop/Cancel. The final transcript is inserted
 * into the existing field by the ViewModel through [BrainDumpEvent.TextChanged], so the usual splitter still runs.
 *
 * Tags: `voice_dump_status`, `voice_dump_button`, `voice_dump_stop_button`, `voice_dump_cancel_button`,
 * `voice_dump_transcript`, `voice_dump_error`.
 */
@Composable
private fun VoiceDictationRow(
    state: BrainDumpUiState,
    onEvent: (BrainDumpEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = HopcrumbTheme.extendedColors
    val pulse by animateColorAsState(
        targetValue = if (state.isRecording) ext.timerRing else ext.cardBorder,
        animationSpec = motionTween(Motion.MEDIUM),
        label = "voicePulse",
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(ext.card, RoundedCornerShape(20.dp))
            .padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Box(Modifier.size(10.dp).background(pulse, RoundedCornerShape(50)))
            Text(
                text = stringResource(
                    when {
                        state.isRecording -> Res.string.voice_dump_listening
                        state.voiceAvailable -> Res.string.voice_dump_ready
                        else -> Res.string.voice_dump_unavailable_hint
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).testTag("voice_dump_status").semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (state.isRecording) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                TertiaryButton(
                    text = stringResource(Res.string.voice_dump_cancel),
                    onClick = { onEvent(BrainDumpEvent.CancelVoice) },
                    modifier = Modifier.testTag("voice_dump_cancel_button"),
                )
                SecondaryButton(
                    text = stringResource(Res.string.voice_dump_stop),
                    onClick = { onEvent(BrainDumpEvent.StopVoice) },
                    modifier = Modifier.weight(1f).testTag("voice_dump_stop_button"),
                )
            }
            Text(
                text = state.voiceTranscript.ifBlank { stringResource(Res.string.voice_dump_waiting) },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth().testTag("voice_dump_transcript")
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        } else {
            SecondaryButton(
                text = stringResource(Res.string.voice_dump_dictate),
                onClick = { onEvent(BrainDumpEvent.StartVoice) },
                icon = HopcrumbIcons.Mic,
                modifier = Modifier.fillMaxWidth().testTag("voice_dump_button"),
            )
        }
    }
    state.voiceError?.let { error ->
        NoticeCard(
            text = stringResource(
                when (error) {
                    VoiceDumpError.UNAVAILABLE -> Res.string.voice_dump_error_unavailable
                    VoiceDumpError.PERMISSION_DENIED -> Res.string.voice_dump_error_permission
                    VoiceDumpError.FAILED -> Res.string.voice_dump_error_failed
                    VoiceDumpError.EMPTY -> Res.string.voice_dump_error_empty
                },
            ),
            tag = "voice_dump_error",
            secondaryActionLabel = stringResource(Res.string.action_close),
            onSecondaryAction = { onEvent(BrainDumpEvent.DismissMicMessage) },
        )
    }
}

/**
 * The warm text area: a big rounded white card whose border turns Coral-dark with a soft Peach halo while focused.
 * The field itself keeps the `dump_text_field` tag.
 */
@Composable
private fun DumpField(
    text: String,
    enabled: Boolean,
    onTextChange: (String) -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val ext = HopcrumbTheme.extendedColors
    var focused by remember { mutableStateOf(false) }
    val halo by animateColorAsState(
        if (focused) Palette.Peach.copy(alpha = if (ext.isDark) 0.35f else 0.55f) else Color.Transparent,
        animationSpec = motionTween(Motion.MEDIUM),
        label = "dumpHalo",
    )
    val shape = RoundedCornerShape(26.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .border(5.dp, halo, RoundedCornerShape(30.dp))
            .padding(4.dp)
            .animateContentSize(motionSpec(Motion.gentle())),
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = onTextChange,
            modifier = Modifier
                .fillMaxWidth()
                // Compact while typing so "Draft saved" and the counter below stay above the keyboard on small phones.
                .heightIn(min = if (focused) 120.dp else 220.dp)
                .focusRequester(focusRequester)
                .onFocusChanged { focused = it.isFocused }
                .testTag("dump_text_field"),
            enabled = enabled,
            shape = shape,
            label = { Text(stringResource(Res.string.dump_field_label)) },
            placeholder = { Text(stringResource(Res.string.dump_placeholder)) },
            textStyle = MaterialTheme.typography.bodyLarge,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            minLines = if (focused) 4 else 7,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = ext.card,
                unfocusedContainerColor = ext.card,
                disabledContainerColor = ext.card,
                focusedBorderColor = ext.timerRing,
                unfocusedBorderColor = ext.cardBorder,
                focusedLabelColor = MaterialTheme.colorScheme.primary,
                cursorColor = ext.timerRing,
            ),
        )
    }
}

/** "3 lines so far": a small pill whose number slides up as lines are added. Hidden while empty. */
@Composable
private fun LineHint(text: String) {
    val lines = remember(text) { text.lines().count { it.isNotBlank() } }
    if (lines == 0) return
    val reduced = HopcrumbTheme.reducedMotion
    val ext = HopcrumbTheme.extendedColors
    val label = pluralStringResource(Res.plurals.dump_line_hint, lines, lines.toString())
    Row(
        modifier = Modifier
            .background(ext.heroWash, PillShape)
            .semantics(mergeDescendants = true) { contentDescription = label }
            .padding(horizontal = Spacing.md, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        CrumbTrail(Modifier.size(width = 22.dp, height = 14.dp), filled = lines.coerceAtMost(3), showArcs = false)
        AnimatedContent(
            targetState = label,
            transitionSpec = {
                if (reduced) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    (slideInVertically(tween(Motion.SHORT)) { it } + fadeIn(tween(Motion.SHORT))) togetherWith
                        (slideOutVertically(tween(Motion.SHORT)) { -it } + fadeOut(tween(Motion.SHORT)))
                }
            },
            label = "lineHint",
        ) { l ->
            Text(l, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
