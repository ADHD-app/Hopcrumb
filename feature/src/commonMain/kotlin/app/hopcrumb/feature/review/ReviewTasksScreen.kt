package app.hopcrumb.feature.review

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.brand.CrumbTrail
import app.hopcrumb.core.designsystem.brand.enterStagger
import app.hopcrumb.core.designsystem.component.HopcrumbCard
import app.hopcrumb.core.designsystem.component.WorkingStatus
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import app.hopcrumb.core.designsystem.a11y.exposeTestTagsInWindow
import app.hopcrumb.core.designsystem.component.HopcrumbTopBar
import app.hopcrumb.core.designsystem.component.LabeledIconButton
import app.hopcrumb.core.designsystem.component.NoticeCard
import app.hopcrumb.core.designsystem.component.Paragraph
import app.hopcrumb.core.designsystem.component.PrimaryButton
import app.hopcrumb.core.designsystem.component.ScreenScaffold
import app.hopcrumb.core.designsystem.component.SecondaryButton
import app.hopcrumb.core.designsystem.component.SkeletonRows
import app.hopcrumb.core.designsystem.component.TertiaryButton
import app.hopcrumb.core.designsystem.component.UndoSnackbarHost
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.resources.*
import app.hopcrumb.core.designsystem.theme.Spacing
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * D2 Review tasks (F3), brand styled: each proposed task is a card (number crumb, borderless field with a pencil hint,
 * row menu) cascading in with a stagger; the thinking bird while titles arrive. Editable rows with split / merge / remove in a row menu, "Add a task", [Save n tasks].
 * Test tags: `review_screen`, `review_back_button`, `review_list`, `review_intro`, `review_nothing_detected`,
 * `review_task_row_<i>` (text field), `review_task_menu_<i>`, `review_task_split_<i>`, `review_task_merge_<i>`,
 * `review_task_delete_<i>`, `review_sorting`, `review_cancel_button`, `review_add_button`, `review_save_button`,
 * `review_snackbar`, `review_snackbar_action`.
 */
@Composable
fun ReviewTasksScreen(state: ReviewUiState, onEvent: (ReviewEvent) -> Unit, modifier: Modifier = Modifier) {
    val count = state.saveCount
    ScreenScaffold(
        tag = "review_screen",
        modifier = modifier,
        topBar = {
            HopcrumbTopBar(
                title = stringResource(Res.string.screen_review_tasks),
                onBack = { onEvent(ReviewEvent.Back) },
                tagPrefix = "review",
            )
        },
        bottomBar = {
            PrimaryButton(
                text = if (count == 0) stringResource(Res.string.review_nothing_to_save)
                else pluralStringResource(Res.plurals.review_save, count, count.toString()),
                onClick = { onEvent(ReviewEvent.Save) },
                enabled = count > 0,
                icon = if (count > 0) HopcrumbIcons.Check else null,
                modifier = Modifier.testTag("review_save_button"),
            )
        },
        overlay = {
            val undo = state.undo
            UndoSnackbarHost(
                message = undo?.let { stringResource(Res.string.snackbar_task_removed) },
                messageKey = undo?.id,
                actionLabel = stringResource(Res.string.action_undo),
                onAction = { undo?.let { onEvent(ReviewEvent.Undo(it.id)) } },
                onDismissed = { undo?.let { onEvent(ReviewEvent.UndoDismissed(it.id)) } },
                tag = "review_snackbar",
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("review_list"),
            contentPadding = PaddingValues(horizontal = Spacing.screenGutter, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item(key = "intro") {
                if (state.nothingDetected) {
                    NoticeCard(text = stringResource(Res.string.review_nothing_detected), tag = "review_nothing_detected")
                } else {
                    Row(
                        modifier = Modifier.padding(vertical = Spacing.xs),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        CrumbTrail(Modifier.padding(top = 2.dp).size(width = 30.dp, height = 18.dp), showArcs = false)
                        Paragraph(
                            stringResource(Res.string.review_intro),
                            muted = true,
                            modifier = Modifier.testTag("review_intro"),
                        )
                    }
                }
            }
            itemsIndexed(state.rows, key = { _, row -> row.key }) { index, row ->
                ReviewRowItem(
                    row = row,
                    index = index,
                    isLast = index == state.rows.lastIndex,
                    requestFocus = state.focusRowKey == row.key,
                    onEvent = onEvent,
                )
            }
            if (state.streaming) {
                item(key = "streaming") {
                    HopcrumbCard(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        WorkingStatus(
                            text = stringResource(Res.string.review_sorting),
                            textModifier = Modifier.testTag("review_sorting").semantics { liveRegion = LiveRegionMode.Polite },
                        )
                        SkeletonRows(count = if (state.rows.isEmpty()) 3 else 1)
                        TertiaryButton(
                            text = stringResource(Res.string.action_cancel),
                            onClick = { onEvent(ReviewEvent.CancelStreaming) },
                            modifier = Modifier.testTag("review_cancel_button"),
                        )
                    }
                }
            }
            item(key = "add") {
                SecondaryButton(
                    text = stringResource(Res.string.review_add_task),
                    onClick = { onEvent(ReviewEvent.AddTask) },
                    icon = HopcrumbIcons.Add,
                    modifier = Modifier.fillMaxWidth().testTag("review_add_button"),
                )
            }
        }
    }
}

@Composable
private fun ReviewRowItem(
    row: ReviewRow,
    index: Int,
    isLast: Boolean,
    requestFocus: Boolean,
    onEvent: (ReviewEvent) -> Unit,
) {
    // Local TextFieldValue keeps the cursor (needed for "Split at the cursor"); the title itself lives in state.
    var field by remember(row.key) { mutableStateOf(TextFieldValue(row.title, TextRange(row.title.length))) }
    // Sync only when the title changes from outside (merge, split, undo), never back to a value the state has not
    // caught up with yet, so typing is not reset when the ViewModel's state lags a frame.
    var lastExternalTitle by remember(row.key) { mutableStateOf(row.title) }
    if (row.title != lastExternalTitle) {
        lastExternalTitle = row.title
        if (row.title != field.text) {
            field = field.copy(text = row.title, selection = TextRange(field.selection.start.coerceAtMost(row.title.length)))
        }
    }
    var menuOpen by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    if (requestFocus) {
        LaunchedEffect(row.key) { runCatching { focusRequester.requestFocus() } }
    }
    val number = (index + 1).toString()

    val ext = HopcrumbTheme.extendedColors
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    HopcrumbCard(
        modifier = Modifier.fillMaxWidth().enterStagger(index),
        border = if (focused) ext.timerRing else ext.cardBorder,
        contentPadding = PaddingValues(start = Spacing.md, end = Spacing.xs, top = Spacing.sm, bottom = Spacing.sm),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // Number crumb: which task this is at a glance (the field's label says it for screen readers).
            Box(
                modifier = Modifier.size(32.dp).background(ext.crumb, RoundedCornerShape(10.dp)).clearAndSetSemantics { },
                contentAlignment = Alignment.Center,
            ) {
                Text(number, style = MaterialTheme.typography.titleMedium, color = ext.onCrumb)
            }
            Spacer(Modifier.width(Spacing.sm))
            OutlinedTextField(
                value = field,
                onValueChange = { raw ->
                    // A title is one line: Enter (a hardware key, or a pasted line break) works like Done.
                    val value = if ('\n' in raw.text) {
                        focusManager.clearFocus()
                        raw.copy(text = raw.text.replace("\r", "").replace('\n', ' ').trimEnd())
                    } else {
                        raw
                    }
                    val capped = if (value.text.length > MAX_TITLE) value.copy(text = value.text.take(MAX_TITLE)) else value
                    val changed = capped.text != field.text
                    field = capped
                    if (changed) onEvent(ReviewEvent.TitleChanged(row.key, capped.text))
                },
                modifier = Modifier.weight(1f).focusRequester(focusRequester).onFocusChanged { focused = it.isFocused }
                    .testTag("review_task_row_$index"),
                label = { Text(stringResource(Res.string.review_row_label, number)) },
                // A pencil says "you can edit this" until the field is focused.
                trailingIcon = if (!focused) {
                    { Icon(HopcrumbIcons.Edit, contentDescription = null, modifier = Modifier.size(18.dp)) }
                } else {
                    null
                },
                textStyle = MaterialTheme.typography.titleMedium,
                // A title is one line: "Done" closes the keyboard (an iPhone keyboard has no other way down).
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = Color.Transparent,
                    focusedBorderColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedContainerColor = Color.Transparent,
                    focusedLabelColor = MaterialTheme.colorScheme.primary,
                    cursorColor = ext.timerRing,
                    unfocusedTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
            Box {
                LabeledIconButton(
                    icon = HopcrumbIcons.MoreVert,
                    contentDescription = stringResource(Res.string.review_row_menu_cd, number),
                    onClick = { menuOpen = true },
                    modifier = Modifier.testTag("review_task_menu_$index"),
                )
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    shape = MaterialTheme.shapes.large,
                    containerColor = ext.card,
                    modifier = Modifier.exposeTestTagsInWindow(),
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.review_split)) },
                        leadingIcon = { Icon(HopcrumbIcons.Add, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onEvent(ReviewEvent.Split(row.key, field.selection.start))
                        },
                        modifier = Modifier.testTag("review_task_split_$index"),
                    )
                    if (!isLast) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.review_merge)) },
                            leadingIcon = { Icon(HopcrumbIcons.ExpandMore, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onEvent(ReviewEvent.MergeWithNext(row.key))
                            },
                            modifier = Modifier.testTag("review_task_merge_$index"),
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.review_delete)) },
                        leadingIcon = { Icon(HopcrumbIcons.Delete, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onEvent(ReviewEvent.Delete(row.key))
                        },
                        modifier = Modifier.testTag("review_task_delete_$index"),
                    )
                }
            }
        }
    }
}

/** Title cap of the rule splitter (plan §6.5.6). */
private const val MAX_TITLE = 120
