package app.hopcrumb.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import app.hopcrumb.core.designsystem.component.HopcrumbTopBar
import app.hopcrumb.core.designsystem.component.NavigationRow
import app.hopcrumb.core.designsystem.component.Paragraph
import app.hopcrumb.core.designsystem.component.ScreenScaffold
import app.hopcrumb.core.designsystem.component.SecondaryButton
import app.hopcrumb.core.designsystem.component.SectionHeader
import app.hopcrumb.core.designsystem.resources.*
import app.hopcrumb.core.designsystem.theme.Spacing
import org.jetbrains.compose.resources.stringResource

/**
 * S6 About: privacy statement, medical disclaimer, crisis resources, licences, version, feedback, rating,
 * "How it works".
 */
@Composable
fun AboutScreen(state: AboutUiState, onEvent: (AboutEvent) -> Unit, modifier: Modifier = Modifier) {
    ScreenScaffold(
        tag = "about_screen",
        modifier = modifier,
        topBar = {
            HopcrumbTopBar(
                title = stringResource(Res.string.screen_about),
                onBack = { onEvent(AboutEvent.Back) },
                tagPrefix = "about",
            )
        },
    ) {
        val gutter = Modifier.padding(horizontal = Spacing.screenGutter)
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            SectionHeader(stringResource(Res.string.about_privacy_title))
            Column(gutter.testTag("about_privacy"), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Paragraph(stringResource(Res.string.privacy_full_1))
                Paragraph(stringResource(Res.string.privacy_full_2))
                Paragraph("1. " + stringResource(Res.string.privacy_full_3))
                Paragraph("2. " + stringResource(Res.string.privacy_full_4))
                Paragraph(stringResource(Res.string.privacy_full_5))
            }
            SectionHeader(stringResource(Res.string.about_disclaimer_title))
            Paragraph(stringResource(Res.string.disclaimer_full), modifier = gutter.testTag("about_disclaimer"))
            SectionHeader(stringResource(Res.string.about_crisis_title))
            Paragraph(stringResource(Res.string.about_crisis_body), modifier = gutter)
            Paragraph(stringResource(Res.string.support_disclaimer), modifier = gutter, muted = true)
            SecondaryButton(
                text = stringResource(Res.string.about_crisis_button),
                onClick = { onEvent(AboutEvent.OpenCrisisResources) },
                modifier = gutter.fillMaxWidth().testTag("about_crisis_button"),
            )
            NavigationRow(
                title = stringResource(Res.string.about_how_it_works),
                onClick = { onEvent(AboutEvent.OpenHowItWorks) },
                modifier = Modifier.testTag("about_how_it_works_row"),
            )
            NavigationRow(
                title = stringResource(Res.string.about_licences),
                onClick = { onEvent(AboutEvent.OpenLicences) },
                modifier = Modifier.testTag("about_licences_row"),
            )
            NavigationRow(
                title = stringResource(Res.string.about_feedback),
                subtitle = stringResource(Res.string.about_feedback_sub),
                onClick = { onEvent(AboutEvent.SendFeedback) },
                showChevron = false,
                modifier = Modifier.testTag("about_feedback_row"),
            )
            NavigationRow(
                title = stringResource(Res.string.about_rate),
                onClick = { onEvent(AboutEvent.RateApp) },
                showChevron = false,
                modifier = Modifier.testTag("about_rate_row"),
            )
            if (state.appVersion.isNotEmpty()) {
                Text(
                    stringResource(Res.string.about_version, state.appVersion),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = gutter.padding(top = Spacing.md).testTag("about_version"),
                )
            }
        }
    }
}
