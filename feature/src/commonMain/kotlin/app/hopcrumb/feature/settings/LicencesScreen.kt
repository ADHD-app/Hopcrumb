package app.hopcrumb.feature.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import app.hopcrumb.core.designsystem.component.HopcrumbTopBar
import app.hopcrumb.core.designsystem.component.Paragraph
import app.hopcrumb.core.designsystem.component.ScreenScaffold
import app.hopcrumb.core.designsystem.component.SectionHeader
import app.hopcrumb.core.designsystem.resources.*
import app.hopcrumb.core.designsystem.theme.Spacing
import org.jetbrains.compose.resources.stringResource

/** Licences: each entry is a collapsible header (`licences_row_<i>`) with its licence text (`licences_text_<i>`). */
@Composable
fun LicencesScreen(state: LicencesUiState, onEvent: (LicencesEvent) -> Unit, modifier: Modifier = Modifier) {
    ScreenScaffold(
        tag = "licences_screen",
        modifier = modifier,
        topBar = {
            HopcrumbTopBar(
                title = stringResource(Res.string.screen_licences),
                onBack = { onEvent(LicencesEvent.Back) },
                tagPrefix = "licences",
            )
        },
    ) {
        val expandedLabel = stringResource(Res.string.settings_expanded)
        val collapsedLabel = stringResource(Res.string.settings_collapsed)
        LazyColumn(Modifier.fillMaxSize().testTag("licences_list")) {
            item {
                Paragraph(
                    stringResource(Res.string.licences_intro),
                    modifier = Modifier.padding(horizontal = Spacing.screenGutter, vertical = Spacing.sm),
                    muted = true,
                )
            }
            itemsIndexed(state.entries, key = { _, e -> e.id }) { index, entry ->
                val expanded = entry.id in state.expandedIds
                SectionHeader(
                    text = entry.name,
                    trailingText = entry.licenceName,
                    expanded = expanded,
                    onToggle = { onEvent(LicencesEvent.ToggleEntry(entry.id)) },
                    expandedLabel = expandedLabel,
                    collapsedLabel = collapsedLabel,
                    modifier = Modifier.testTag("licences_row_$index"),
                )
                if (expanded) {
                    Text(
                        entry.text,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = Spacing.screenGutter, vertical = Spacing.sm)
                            .testTag("licences_text_$index"),
                    )
                }
            }
        }
    }
}
