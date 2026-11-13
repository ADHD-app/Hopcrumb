package app.hopcrumb.feature.support

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.hopcrumb.core.designsystem.component.Paragraph
import app.hopcrumb.core.designsystem.component.PrimaryButton
import app.hopcrumb.core.designsystem.component.SecondaryButton
import app.hopcrumb.core.designsystem.component.SheetContent
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.support_body
import app.hopcrumb.core.designsystem.resources.support_call_988
import app.hopcrumb.core.designsystem.resources.support_call_lifeline
import app.hopcrumb.core.designsystem.resources.support_call_samaritans
import app.hopcrumb.core.designsystem.resources.support_continue
import app.hopcrumb.core.designsystem.resources.support_danger_au
import app.hopcrumb.core.designsystem.resources.support_danger_ie
import app.hopcrumb.core.designsystem.resources.support_danger_other
import app.hopcrumb.core.designsystem.resources.support_danger_uk
import app.hopcrumb.core.designsystem.resources.support_danger_us
import app.hopcrumb.core.designsystem.resources.support_disclaimer
import app.hopcrumb.core.designsystem.resources.support_line_au
import app.hopcrumb.core.designsystem.resources.support_line_other
import app.hopcrumb.core.designsystem.resources.support_line_uk
import app.hopcrumb.core.designsystem.resources.support_line_us
import app.hopcrumb.core.designsystem.resources.support_open_findahelpline
import app.hopcrumb.core.designsystem.resources.support_saved
import app.hopcrumb.core.designsystem.resources.support_saved_nothing_left
import app.hopcrumb.core.designsystem.resources.support_text_988
import app.hopcrumb.core.designsystem.resources.support_title
import app.hopcrumb.core.designsystem.theme.Spacing
import org.jetbrains.compose.resources.stringResource

/**
 * X1 support card as a root-level modal sheet (plan §7.3; hosted once in `App()` via `SupportSheetController`).
 * Test tags: `support_sheet`, `support_call_button`, `support_text_button`, `support_helpline_button`,
 * `support_continue_button`, `support_sheet_close_button`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupportSheet(state: SupportUiState, onEvent: (SupportEvent) -> Unit, modifier: Modifier = Modifier) {
    // SheetScaffold would wrap the content in a second scrolling SheetContent, so the sheet hosts it directly.
    ModalBottomSheet(
        onDismissRequest = { onEvent(SupportEvent.Dismiss) },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        SupportSheetContent(state, onEvent, modifier)
    }
}

/** Content of X1 (copy of plan §6.5.7). Renders on its own in tests and previews. */
@Composable
fun SupportSheetContent(state: SupportUiState, onEvent: (SupportEvent) -> Unit, modifier: Modifier = Modifier) {
    SheetContent(
        tag = "support_sheet",
        title = null,
        onClose = { onEvent(SupportEvent.Dismiss) },
        modifier = modifier,
    ) {
        Text(
            text = stringResource(Res.string.support_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() }.testTag("support_title"),
        )
        Paragraph(stringResource(Res.string.support_body))
        Paragraph(
            text = stringResource(
                when (state.region) {
                    SupportRegion.US_CA -> Res.string.support_line_us
                    SupportRegion.UK, SupportRegion.IE -> Res.string.support_line_uk
                    SupportRegion.AU -> Res.string.support_line_au
                    SupportRegion.OTHER -> Res.string.support_line_other
                },
            ),
            modifier = Modifier.testTag("support_line"),
        )
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            when (state.region) {
                SupportRegion.US_CA -> {
                    SecondaryButton(
                        text = stringResource(Res.string.support_call_988),
                        onClick = { onEvent(SupportEvent.Call(SupportNumbers.US_CA_LINE)) },
                        modifier = Modifier.fillMaxWidth().testTag("support_call_button"),
                    )
                    SecondaryButton(
                        text = stringResource(Res.string.support_text_988),
                        onClick = { onEvent(SupportEvent.Text(SupportNumbers.US_CA_LINE)) },
                        modifier = Modifier.fillMaxWidth().testTag("support_text_button"),
                    )
                }
                SupportRegion.UK, SupportRegion.IE -> SecondaryButton(
                    text = stringResource(Res.string.support_call_samaritans),
                    onClick = { onEvent(SupportEvent.Call(SupportNumbers.UK_IE_LINE)) },
                    modifier = Modifier.fillMaxWidth().testTag("support_call_button"),
                )
                SupportRegion.AU -> SecondaryButton(
                    text = stringResource(Res.string.support_call_lifeline),
                    onClick = { onEvent(SupportEvent.Call(SupportNumbers.AU_LINE)) },
                    modifier = Modifier.fillMaxWidth().testTag("support_call_button"),
                )
                SupportRegion.OTHER -> SecondaryButton(
                    text = stringResource(Res.string.support_open_findahelpline),
                    onClick = { onEvent(SupportEvent.OpenUrl(SupportNumbers.FIND_A_HELPLINE_URL)) },
                    modifier = Modifier.fillMaxWidth().testTag("support_helpline_button"),
                )
            }
        }
        Paragraph(
            stringResource(
                when (state.region) {
                    SupportRegion.US_CA -> Res.string.support_danger_us
                    SupportRegion.UK -> Res.string.support_danger_uk
                    SupportRegion.IE -> Res.string.support_danger_ie
                    SupportRegion.AU -> Res.string.support_danger_au
                    SupportRegion.OTHER -> Res.string.support_danger_other
                },
            ),
        )
        Paragraph(
            stringResource(if (state.nothingLeftToSort) Res.string.support_saved_nothing_left else Res.string.support_saved),
            modifier = Modifier.testTag("support_saved_line"),
        )
        PrimaryButton(
            text = stringResource(Res.string.support_continue),
            onClick = { onEvent(SupportEvent.Continue) },
            modifier = Modifier.testTag("support_continue_button"),
        )
        Paragraph(stringResource(Res.string.support_disclaimer), muted = true)
    }
}
