package app.hopcrumb.feature.task

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import app.hopcrumb.core.designsystem.component.NavigationRow
import app.hopcrumb.core.designsystem.component.Paragraph
import app.hopcrumb.core.designsystem.component.SectionHeader
import app.hopcrumb.core.designsystem.component.SheetContent
import app.hopcrumb.core.designsystem.component.SheetScaffold
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.template_locked_cd
import app.hopcrumb.core.designsystem.resources.template_no_results
import app.hopcrumb.core.designsystem.resources.template_picker_title
import app.hopcrumb.core.designsystem.resources.template_search_label
import app.hopcrumb.core.designsystem.resources.template_section_free
import app.hopcrumb.core.designsystem.resources.template_section_own
import app.hopcrumb.core.designsystem.resources.template_section_plus
import app.hopcrumb.core.designsystem.resources.template_steps_count
import app.hopcrumb.core.designsystem.resources.time_total_about
import app.hopcrumb.core.domain.model.TemplateId
import app.hopcrumb.core.designsystem.theme.Spacing
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** A usable template (free built-in or the user's own). */
@Immutable
data class TemplateItem(
    val id: TemplateId,
    val name: String,
    val stepCount: Int,
    /** Sum of step minutes; null hides the time. */
    val totalMinutes: Int?,
)

/** A locked Plus pack; tapping it opens P1 (plan §7.6 rule 4). */
@Immutable
data class LockedPackItem(
    val packId: String,
    val name: String,
    /** Template names in the pack (preview). */
    val templateNames: List<String>,
)

/** T2 Template picker. Lists are already filtered by [query] (the VM filters). */
@Immutable
data class TemplatePickerUiState(
    val query: String = "",
    val freeTemplates: List<TemplateItem> = emptyList(),
    val ownTemplates: List<TemplateItem> = emptyList(),
    val lockedPacks: List<LockedPackItem> = emptyList(),
) {
    val noResults: Boolean get() = freeTemplates.isEmpty() && ownTemplates.isEmpty() && lockedPacks.isEmpty()
}

sealed interface TemplatePickerEvent {
    data class QueryChanged(val query: String) : TemplatePickerEvent
    data class TemplateChosen(val templateId: TemplateId) : TemplatePickerEvent
    /** Opens P1 through `PlusSheetController`. */
    data class LockedPackTapped(val packId: String) : TemplatePickerEvent
    data object Dismiss : TemplatePickerEvent
}

/** T2 as a modal sheet hosted by T1. */
@Composable
fun TemplatePickerSheet(state: TemplatePickerUiState, onEvent: (TemplatePickerEvent) -> Unit, modifier: Modifier = Modifier) {
    SheetScaffold(
        tag = "template_picker_sheet",
        title = stringResource(Res.string.template_picker_title),
        onDismiss = { onEvent(TemplatePickerEvent.Dismiss) },
        modifier = modifier,
    ) {
        TemplatePickerBody(state, onEvent)
    }
}

/** T2 content without the sheet window (tests, previews). */
@Composable
fun TemplatePickerSheetContent(state: TemplatePickerUiState, onEvent: (TemplatePickerEvent) -> Unit, modifier: Modifier = Modifier) {
    SheetContent(
        tag = "template_picker_sheet",
        title = stringResource(Res.string.template_picker_title),
        onClose = { onEvent(TemplatePickerEvent.Dismiss) },
        modifier = modifier,
    ) {
        TemplatePickerBody(state, onEvent)
    }
}

@Composable
private fun TemplatePickerBody(state: TemplatePickerUiState, onEvent: (TemplatePickerEvent) -> Unit) {
    OutlinedTextField(
        value = state.query,
        onValueChange = { onEvent(TemplatePickerEvent.QueryChanged(it)) },
        label = { Text(stringResource(Res.string.template_search_label)) },
        leadingIcon = { Icon(HopcrumbIcons.Search, contentDescription = null) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        modifier = Modifier.fillMaxWidth().testTag("template_search_field"),
    )
    if (state.noResults) {
        Paragraph(
            text = stringResource(Res.string.template_no_results),
            muted = true,
            modifier = Modifier.testTag("template_no_results"),
        )
        return
    }
    // Rows reach the sheet edges; NavigationRow brings its own gutter.
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        if (state.freeTemplates.isNotEmpty()) {
            SectionHeader(stringResource(Res.string.template_section_free))
            state.freeTemplates.forEach { TemplateRow(it, onEvent) }
        }
        if (state.ownTemplates.isNotEmpty()) {
            SectionHeader(stringResource(Res.string.template_section_own))
            state.ownTemplates.forEach { TemplateRow(it, onEvent) }
        }
        if (state.lockedPacks.isNotEmpty()) {
            SectionHeader(stringResource(Res.string.template_section_plus))
            val lockedCd = stringResource(Res.string.template_locked_cd)
            state.lockedPacks.forEach { pack ->
                NavigationRow(
                    title = pack.name,
                    subtitle = pack.templateNames.joinToString(", ").ifEmpty { null }?.let { "$lockedCd. $it" } ?: lockedCd,
                    icon = HopcrumbIcons.Lock,
                    onClick = { onEvent(TemplatePickerEvent.LockedPackTapped(pack.packId)) },
                    modifier = Modifier.testTag("template_pack_${pack.packId}"),
                )
            }
        }
    }
}

@Composable
private fun TemplateRow(item: TemplateItem, onEvent: (TemplatePickerEvent) -> Unit) {
    val count = pluralStringResource(Res.plurals.template_steps_count, item.stepCount, item.stepCount.toString())
    val subtitle = if (item.totalMinutes != null) {
        count + " · " + stringResource(Res.string.time_total_about, item.totalMinutes.toString())
    } else {
        count
    }
    NavigationRow(
        title = item.name,
        subtitle = subtitle,
        onClick = { onEvent(TemplatePickerEvent.TemplateChosen(item.id)) },
        showChevron = false,
        modifier = Modifier.testTag("template_row_${item.id.value}"),
    )
}
