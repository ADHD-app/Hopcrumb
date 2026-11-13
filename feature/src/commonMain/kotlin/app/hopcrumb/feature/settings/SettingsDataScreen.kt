package app.hopcrumb.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
 * S5 Your data: two exports, storage used, "Your numbers" with [Copy summary], and "Delete all my data" with two
 * confirmations.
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
        val gutter = Modifier.padding(horizontal = Spacing.screenGutter)
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            SectionHeader(stringResource(Res.string.settings_export_title))
            Paragraph(stringResource(Res.string.settings_export_sub), modifier = gutter, muted = true)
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

            SectionHeader(stringResource(Res.string.settings_storage_title))
            Column(gutter.testTag("settings_storage"), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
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

            SectionHeader(stringResource(Res.string.settings_numbers_title))
            Paragraph(stringResource(Res.string.settings_numbers_sub), modifier = gutter, muted = true)
            state.numbers?.let { n ->
                Column(gutter.testTag("settings_numbers"), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    listOf(
                        stringResource(Res.string.settings_numbers_tasks_created, n.tasksCreated.toString()),
                        stringResource(Res.string.settings_numbers_tasks_done, n.tasksCompleted.toString()),
                        stringResource(Res.string.settings_numbers_steps_done, n.stepsCompleted.toString()),
                        stringResource(Res.string.settings_numbers_focus, n.focusSessions.toString()),
                        stringResource(Res.string.settings_numbers_fallbacks, n.fallbacksToTemplate.toString()),
                        stringResource(Res.string.settings_numbers_smaller, n.makeSmallerUses.toString()),
                        stringResource(Res.string.settings_numbers_stuck, n.stuckUses.toString()),
                    ).forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
                }
                SecondaryButton(
                    text = stringResource(Res.string.settings_copy_summary),
                    onClick = { onEvent(SettingsDataEvent.CopySummary) },
                    modifier = gutter.fillMaxWidth().testTag("settings_copy_summary_button"),
                )
                if (state.summaryCopied) {
                    Text(
                        stringResource(Res.string.settings_summary_copied),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = gutter.semantics { liveRegion = LiveRegionMode.Polite }.testTag("settings_summary_copied"),
                    )
                }
            }

            SectionHeader(stringResource(Res.string.settings_delete_title))
            Paragraph(stringResource(Res.string.settings_delete_sub), modifier = gutter, muted = true)
            DestructiveButton(
                text = stringResource(if (state.deleting) Res.string.settings_deleting else Res.string.settings_delete_all),
                onClick = { onEvent(SettingsDataEvent.DeleteAll) },
                enabled = !state.deleting,
                modifier = gutter.testTag("settings_delete_all_button"),
            )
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

@Composable
private fun ExportButton(label: String, status: ExportStatus, tag: String, onClick: () -> Unit) {
    Column(Modifier.padding(horizontal = Spacing.screenGutter), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        SecondaryButton(
            text = label,
            onClick = onClick,
            enabled = status != ExportStatus.EXPORTING,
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
        title = { Text(title) },
        text = { Text(body, modifier = Modifier.exposeTestTagsInWindow()) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.heightIn(min = 48.dp).exposeTestTagsInWindow().testTag(confirmTag),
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
