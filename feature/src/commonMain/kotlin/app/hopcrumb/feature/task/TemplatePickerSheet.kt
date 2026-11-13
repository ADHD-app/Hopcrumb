package app.hopcrumb.feature.task

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.brand.CrumbTrail
import app.hopcrumb.core.designsystem.brand.enterStagger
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
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.PillShape
import app.hopcrumb.core.designsystem.theme.Sizes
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

/** T2 Template picker (brand cards in a sheet). Lists are already filtered by [query] (the VM filters). */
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
        shape = PillShape,
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = HopcrumbTheme.extendedColors.card,
            focusedContainerColor = HopcrumbTheme.extendedColors.card,
            unfocusedBorderColor = HopcrumbTheme.extendedColors.cardBorder,
        ),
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
    var index = 0
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        if (state.freeTemplates.isNotEmpty()) {
            SectionHeader(stringResource(Res.string.template_section_free))
            state.freeTemplates.forEach { TemplateCard(it, onEvent, Modifier.enterStagger(index++)) }
        }
        if (state.ownTemplates.isNotEmpty()) {
            SectionHeader(stringResource(Res.string.template_section_own))
            state.ownTemplates.forEach { TemplateCard(it, onEvent, Modifier.enterStagger(index++)) }
        }
        if (state.lockedPacks.isNotEmpty()) {
            SectionHeader(stringResource(Res.string.template_section_plus))
            val lockedCd = stringResource(Res.string.template_locked_cd)
            state.lockedPacks.forEach { pack ->
                LockedPackCard(pack, lockedCd, onEvent, Modifier.enterStagger(index++))
            }
        }
    }
}

/** One template as a card: name (Fredoka), a butter "N steps" pill and the total time. The whole card is the button. */
@Composable
private fun TemplateCard(item: TemplateItem, onEvent: (TemplatePickerEvent) -> Unit, modifier: Modifier = Modifier) {
    val count = pluralStringResource(Res.plurals.template_steps_count, item.stepCount, item.stepCount.toString())
    DoingCard(
        onClick = { onEvent(TemplatePickerEvent.TemplateChosen(item.id)) },
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.md),
        modifier = modifier.fillMaxWidth().heightIn(min = Sizes.minTouch).testTag("template_row_${item.id.value}"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            CrumbTrail(modifier = Modifier.size(width = 36.dp, height = 22.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(item.name, style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text(
                        count,
                        style = MaterialTheme.typography.labelMedium,
                        color = HopcrumbTheme.extendedColors.onCrumb,
                        modifier = Modifier
                            .background(HopcrumbTheme.extendedColors.crumb, PillShape)
                            .padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
                    )
                    if (item.totalMinutes != null) {
                        Text(
                            stringResource(Res.string.time_total_about, item.totalMinutes.toString()),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** A locked Plus pack: lock badge, name and the template names; tapping opens P1. */
@Composable
private fun LockedPackCard(
    pack: LockedPackItem,
    lockedCd: String,
    onEvent: (TemplatePickerEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    DoingCard(
        onClick = { onEvent(TemplatePickerEvent.LockedPackTapped(pack.packId)) },
        shape = MaterialTheme.shapes.medium,
        color = HopcrumbTheme.extendedColors.heroWash,
        contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.md),
        modifier = modifier.fillMaxWidth().heightIn(min = Sizes.minTouch).testTag("template_pack_${pack.packId}"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Box(
                modifier = Modifier.size(36.dp).background(HopcrumbTheme.extendedColors.card, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(HopcrumbIcons.Lock, contentDescription = null, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text(pack.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    pack.templateNames.joinToString(", ").ifEmpty { null }?.let { "$lockedCd. $it" } ?: lockedCd,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
