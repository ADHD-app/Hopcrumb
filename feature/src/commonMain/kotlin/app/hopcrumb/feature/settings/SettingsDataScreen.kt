package app.hopcrumb.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import app.hopcrumb.core.designsystem.brand.enterStagger
import app.hopcrumb.core.designsystem.component.HopcrumbCard
import app.hopcrumb.core.designsystem.component.StatTile
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.a11y.exposeTestTagsInWindow
import app.hopcrumb.core.designsystem.component.DestructiveButton
import app.hopcrumb.core.designsystem.component.HopcrumbTopBar
import app.hopcrumb.core.designsystem.component.Paragraph
import app.hopcrumb.core.designsystem.component.ScreenScaffold
import app.hopcrumb.core.designsystem.component.SecondaryButton
import app.hopcrumb.core.designsystem.component.SectionHeader
import app.hopcrumb.core.designsystem.resources.*
import app.hopcrumb.core.designsystem.theme.Spacing
import org.jetbrains.compose.resources.stringResource

/**
 * S5 Your data, in brand cards: two exports, storage used, "Your numbers" as stat tiles (each tile reads as its full
 * line, e.g. "Tasks added: 1") with [Copy summary], and "Delete all my data" with two confirmations.
 */
@Composable
fun SettingsDataScreen(state: SettingsDataUiState, onEvent: (SettingsDataEvent) -> Unit, modifier: Modifier = Modifier) {
    ScreenScaffold(
        tag = "settings_data_screen",
        modifier = modifier,
        topBar = {
            HopcrumbTopBar(
                title = stringResource(Res.string.screen_settings_data),
                onBack = { onEvent(SettingsDataEvent.Back) },
                tagPrefix = "settings_data",
            )
        },
    ) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            SectionHeader(stringResource(Res.string.settings_export_title))
            DataCard(Modifier.enterStagger(0)) {
                Paragraph(stringResource(Res.string.settings_export_sub), muted = true)
                ExportButton(
                    label = stringResource(Res.string.settings_export_json),
                    status = state.exportJson,
                    tag = "settings_export_json",
                    onClick = { onEvent(SettingsDataEvent.ExportJson) },
                )
                ExportButton(
                    label = stringResource(Res.string.settings_export_markdown),
                    status = state.exportMarkdown,
                    tag = "settings_export_markdown",
                    onClick = { onEvent(SettingsDataEvent.ExportMarkdown) },
                )
            }

            SectionHeader(stringResource(Res.string.settings_import_title))
            DataCard(Modifier.enterStagger(1)) {
                Paragraph(stringResource(Res.string.settings_import_sub), muted = true)
                ImportButton(state.import, onClick = { onEvent(SettingsDataEvent.Import) })
            }

            SectionHeader(stringResource(Res.string.settings_storage_title))
            DataCard(Modifier.enterStagger(2)) {
                Column(Modifier.testTag("settings_storage"), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(
                        state.tasksStorageBytes?.let { stringResource(Res.string.settings_storage_tasks, formatMb(it)) }
                            ?: stringResource(Res.string.loading_generic),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        state.modelStorageBytes?.let { stringResource(Res.string.settings_storage_model, formatMb(it)) }
                            ?: stringResource(Res.string.settings_storage_model_none),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }

            SectionHeader(stringResource(Res.string.settings_numbers_title))
            DataCard(Modifier.enterStagger(3)) {
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Icon(
                        HopcrumbIcons.Shield,
                        contentDescription = null,
                        tint = HopcrumbTheme.extendedColors.doneMark,
                        modifier = Modifier.padding(top = 2.dp).size(18.dp),
                    )
                    Paragraph(stringResource(Res.string.settings_numbers_sub), muted = true)
                }
                state.numbers?.let { n ->
                    val tiles = listOf(
                        n.tasksCreated to stringResource(Res.string.settings_numbers_tasks_created, n.tasksCreated.toString()),
                        n.tasksCompleted to stringResource(Res.string.settings_numbers_tasks_done, n.tasksCompleted.toString()),
                        n.stepsCompleted to stringResource(Res.string.settings_numbers_steps_done, n.stepsCompleted.toString()),
                        n.focusSessions to stringResource(Res.string.settings_numbers_focus, n.focusSessions.toString()),
                        n.fallbacksToTemplate to stringResource(Res.string.settings_numbers_fallbacks, n.fallbacksToTemplate.toString()),
                        n.makeSmallerUses to stringResource(Res.string.settings_numbers_smaller, n.makeSmallerUses.toString()),
                        n.stuckUses to stringResource(Res.string.settings_numbers_stuck, n.stuckUses.toString()),
                    )
                    val ext = HopcrumbTheme.extendedColors
                    val containers = listOf(ext.heroWash, ext.successContainer, ext.crumb.copy(alpha = if (ext.isDark) 0.2f else 0.3f))
                    Column(Modifier.testTag("settings_numbers"), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        tiles.chunked(2).forEachIndexed { r, pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                pair.forEachIndexed { c, (value, full) ->
                                    StatTile(
                                        value = value.toString(),
                                        label = statLabel(full, value.toString()),
                                        semanticsText = full,
                                        container = containers[(r * 2 + c) % containers.size],
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    SecondaryButton(
                        text = stringResource(Res.string.settings_copy_summary),
                        onClick = { onEvent(SettingsDataEvent.CopySummary) },
                        modifier = Modifier.fillMaxWidth().testTag("settings_copy_summary_button"),
                    )
                    if (state.summaryCopied) {
                        Text(
                            stringResource(Res.string.settings_summary_copied),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("settings_summary_copied"),
                        )
                    }
                }
            }

            SectionHeader(stringResource(Res.string.settings_delete_title))
            DataCard(Modifier.enterStagger(4)) {
                Paragraph(stringResource(Res.string.settings_delete_sub), muted = true)
                DestructiveButton(
                    text = stringResource(if (state.deleting) Res.string.settings_deleting else Res.string.settings_delete_all),
                    onClick = { onEvent(SettingsDataEvent.DeleteAll) },
                    enabled = !state.deleting,
                    modifier = Modifier.testTag("settings_delete_all_button"),
                )
            }
        }
    }
    when (state.deleteStep) {
        DeleteAllStep.NONE -> Unit
        DeleteAllStep.CONFIRM_FIRST -> DeleteDialog(
            title = stringResource(Res.string.settings_delete_confirm1_title),
            body = stringResource(Res.string.settings_delete_confirm1_body),
            confirm = stringResource(Res.string.settings_delete_confirm1_button),
            confirmTag = "settings_delete_confirm_1_button",
            onConfirm = { onEvent(SettingsDataEvent.ConfirmDeleteFirst) },
            onCancel = { onEvent(SettingsDataEvent.CancelDelete) },
        )
        DeleteAllStep.CONFIRM_SECOND -> DeleteDialog(
            title = stringResource(Res.string.settings_delete_confirm2_title),
            body = stringResource(Res.string.settings_delete_confirm2_body),
            confirm = stringResource(Res.string.settings_delete_confirm2_button),
            confirmTag = "settings_delete_confirm_2_button",
            onConfirm = { onEvent(SettingsDataEvent.ConfirmDeleteSecond) },
            onCancel = { onEvent(SettingsDataEvent.CancelDelete) },
        )
    }
}

/** A padded brand card for the S5 groups. */
@Composable
private fun DataCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    HopcrumbCard(
        modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.screenGutter),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
        content = content,
    )
}

/** "Tasks added: 4" → "Tasks added" for the tile label (the full string stays the tile's spoken text). */
private fun statLabel(full: String, value: String): String {
    val at = full.lastIndexOf(value)
    val head = if (at > 0) full.substring(0, at) else full
    return head.trimEnd().removeSuffix(":").trimEnd()
}

@Composable
private fun ExportButton(label: String, status: ExportStatus, tag: String, onClick: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        SecondaryButton(
            text = label,
            onClick = onClick,
            enabled = status != ExportStatus.EXPORTING,
            icon = HopcrumbIcons.Download,
            modifier = Modifier.fillMaxWidth().testTag("${tag}_button"),
        )
        val line = when (status) {
            ExportStatus.IDLE -> null
            ExportStatus.EXPORTING -> stringResource(Res.string.settings_export_working)
            ExportStatus.DONE -> stringResource(Res.string.settings_export_done)
            ExportStatus.PROBLEM -> stringResource(Res.string.settings_export_problem)
        }
        if (line != null) {
            Text(
                line,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("${tag}_status"),
            )
        }
    }
}

@Composable
private fun ImportButton(status: ImportStatus, onClick: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        SecondaryButton(
            text = stringResource(Res.string.settings_import_button),
            onClick = onClick,
            enabled = status != ImportStatus.Importing,
            icon = HopcrumbIcons.Upload,
            modifier = Modifier.fillMaxWidth().testTag("settings_import_button"),
        )
        val line = when (status) {
            ImportStatus.Idle -> null
            ImportStatus.Importing -> stringResource(Res.string.settings_import_working)
            is ImportStatus.Done -> stringResource(
                Res.string.settings_import_done,
                status.tasks.toString(), status.brainDumps.toString(), status.templates.toString(),
            )
            ImportStatus.NothingNew -> stringResource(Res.string.settings_import_nothing_new)
            ImportStatus.NotAnExport -> stringResource(Res.string.settings_import_not_export)
            ImportStatus.NewerVersion -> stringResource(Res.string.settings_import_newer)
            ImportStatus.TooLarge -> stringResource(Res.string.settings_import_too_large)
            ImportStatus.Problem -> stringResource(Res.string.settings_import_problem)
        }
        if (line != null) {
            Text(
                line,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("settings_import_status"),
            )
        }
    }
}

@Composable
private fun DeleteDialog(
    title: String,
    body: String,
    confirm: String,
    confirmTag: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        modifier = Modifier.exposeTestTagsInWindow(),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
        containerColor = HopcrumbTheme.extendedColors.card,
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        text = { Text(body) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.heightIn(min = 48.dp).testTag(confirmTag),
            ) { Text(confirm, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.heightIn(min = 48.dp).testTag("settings_delete_cancel_button"),
            ) { Text(stringResource(Res.string.action_cancel)) }
        },
    )
}
