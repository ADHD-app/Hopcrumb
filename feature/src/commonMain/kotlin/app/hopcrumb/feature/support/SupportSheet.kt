package app.hopcrumb.feature.support

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.component.HopcrumbBottomSheet
import app.hopcrumb.core.designsystem.component.HopcrumbCard
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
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
 * Brand sheet shape, but deliberately calm and plain: no mascot, no confetti, no playful colour. The help line and
 * its call buttons sit together in one quiet Sage-tinted card so they are easy to find.
 * Test tags: `support_sheet`, `support_call_button`, `support_text_button`, `support_helpline_button`,
 * `support_continue_button`, `support_sheet_close_button`.
 */
@Composable
fun SupportSheet(state: SupportUiState, onEvent: (SupportEvent) -> Unit, modifier: Modifier = Modifier) {
    // SheetScaffold would wrap the content in a second scrolling SheetContent, so the sheet hosts it directly.
    HopcrumbBottomSheet(onDismissRequest = { onEvent(SupportEvent.Dismiss) }) {
        SupportSheetContent(state, onEvent, modifier)
    }
}

/** Content of X1 (copy of plan §6.5.7). Renders on its own in tests and previews. */
@Composable
fun SupportSheetContent(state: SupportUiState, onEvent: (SupportEvent) -> Unit, modifier: Modifier = Modifier) {
    val ext = HopcrumbTheme.extendedColors
    SheetContent(
        tag = "support_sheet",
        title = null,
        onClose = { onEvent(SupportEvent.Dismiss) },
        modifier = modifier,
    ) {
        Text(
            text = stringResource(Res.string.support_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }.testTag("support_title"),
        )
        Paragraph(stringResource(Res.string.support_body))
        HopcrumbCard(
            color = ext.successContainer,
            contentColor = ext.onSuccessContainer,
            border = null,
            elevated = false,
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                text = stringResource(
                    when (state.region) {
                        SupportRegion.US_CA -> Res.string.support_line_us
                        SupportRegion.UK, SupportRegion.IE -> Res.string.support_line_uk
                        SupportRegion.AU -> Res.string.support_line_au
                        SupportRegion.OTHER -> Res.string.support_line_other
                    },
                ),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.testTag("support_line"),
            )
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                when (state.region) {
                    SupportRegion.US_CA -> {
                        SupportButton(
                            text = stringResource(Res.string.support_call_988),
                            icon = HopcrumbIcons.Phone,
                            onClick = { onEvent(SupportEvent.Call(SupportNumbers.US_CA_LINE)) },
                            modifier = Modifier.testTag("support_call_button"),
                        )
                        SupportButton(
                            text = stringResource(Res.string.support_text_988),
                            icon = HopcrumbIcons.Message,
                            onClick = { onEvent(SupportEvent.Text(SupportNumbers.US_CA_LINE)) },
                            modifier = Modifier.testTag("support_text_button"),
                        )
                    }
                    SupportRegion.UK, SupportRegion.IE -> SupportButton(
                        text = stringResource(Res.string.support_call_samaritans),
                        icon = HopcrumbIcons.Phone,
                        onClick = { onEvent(SupportEvent.Call(SupportNumbers.UK_IE_LINE)) },
                        modifier = Modifier.testTag("support_call_button"),
                    )
                    SupportRegion.AU -> SupportButton(
                        text = stringResource(Res.string.support_call_lifeline),
                        icon = HopcrumbIcons.Phone,
                        onClick = { onEvent(SupportEvent.Call(SupportNumbers.AU_LINE)) },
                        modifier = Modifier.testTag("support_call_button"),
                    )
                    SupportRegion.OTHER -> SupportButton(
                        text = stringResource(Res.string.support_open_findahelpline),
                        icon = HopcrumbIcons.Public,
                        onClick = { onEvent(SupportEvent.OpenUrl(SupportNumbers.FIND_A_HELPLINE_URL)) },
                        modifier = Modifier.testTag("support_helpline_button"),
                    )
                }
            }
        }
        Text(
            stringResource(
                when (state.region) {
                    SupportRegion.US_CA -> Res.string.support_danger_us
                    SupportRegion.UK -> Res.string.support_danger_uk
                    SupportRegion.IE -> Res.string.support_danger_ie
                    SupportRegion.AU -> Res.string.support_danger_au
                    SupportRegion.OTHER -> Res.string.support_danger_other
                },
            ),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.Top) {
            Icon(
                HopcrumbIcons.Shield,
                contentDescription = null,
                tint = ext.doneMark,
                modifier = Modifier.padding(top = 3.dp).size(18.dp),
            )
            Paragraph(
                stringResource(if (state.nothingLeftToSort) Res.string.support_saved_nothing_left else Res.string.support_saved),
                modifier = Modifier.testTag("support_saved_line"),
            )
        }
        PrimaryButton(
            text = stringResource(Res.string.support_continue),
            onClick = { onEvent(SupportEvent.Continue) },
            modifier = Modifier.testTag("support_continue_button"),
        )
        Paragraph(stringResource(Res.string.support_disclaimer), muted = true)
    }
}

/** A clear, full-width outlined action on the calm card (Ink outline and text, ≥ 56 dp). */
@Composable
private fun SupportButton(text: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    SecondaryButton(
        text = text,
        onClick = onClick,
        icon = icon,
        minHeight = 56.dp,
        modifier = modifier.fillMaxWidth(),
    )
}
