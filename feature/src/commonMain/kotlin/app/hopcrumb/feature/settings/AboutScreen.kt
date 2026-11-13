package app.hopcrumb.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.brand.BrandBackdrop
import app.hopcrumb.core.designsystem.brand.HopcrumbMark
import app.hopcrumb.core.designsystem.brand.enterStagger
import app.hopcrumb.core.designsystem.component.CardDivider
import app.hopcrumb.core.designsystem.component.HopcrumbCard
import app.hopcrumb.core.designsystem.component.HopcrumbTopBar
import app.hopcrumb.core.designsystem.component.NavigationRow
import app.hopcrumb.core.designsystem.component.Paragraph
import app.hopcrumb.core.designsystem.component.ScreenScaffold
import app.hopcrumb.core.designsystem.component.SecondaryButton
import app.hopcrumb.core.designsystem.component.SectionHeader
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.resources.*
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Spacing
import org.jetbrains.compose.resources.stringResource

/**
 * S6 About: the bird popping in with the tagline "One tiny step at a time.", then privacy statement, medical
 * disclaimer, crisis resources (a calm, plain card), licences, version, feedback, rating, "How it works".
 */
@Composable
fun AboutScreen(state: AboutUiState, onEvent: (AboutEvent) -> Unit, modifier: Modifier = Modifier) {
    ScreenScaffold(
        tag = "about_screen",
        modifier = modifier,
        backdrop = { BrandBackdrop(Modifier.fillMaxWidth().height(300.dp), drifting = false) {} },
        topBar = {
            HopcrumbTopBar(
                title = stringResource(Res.string.screen_about),
                onBack = { onEvent(AboutEvent.Back) },
                tagPrefix = "about",
            )
        },
    ) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screenGutter, vertical = Spacing.md),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                HopcrumbMark(Modifier.height(84.dp), animateIn = true)
                Text(
                    stringResource(Res.string.about_tagline),
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.enterStagger(3),
                )
            }

            SectionHeader(stringResource(Res.string.about_privacy_title))
            HopcrumbCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screenGutter).enterStagger(1),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.Top) {
                    Icon(
                        HopcrumbIcons.Shield,
                        contentDescription = null,
                        tint = HopcrumbTheme.extendedColors.doneMark,
                        modifier = Modifier.padding(top = 2.dp).size(22.dp),
                    )
                    Column(Modifier.weight(1f).testTag("about_privacy"), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Paragraph(stringResource(Res.string.privacy_full_1))
                        Paragraph(stringResource(Res.string.privacy_full_2))
                        Paragraph("1. " + stringResource(Res.string.privacy_full_3))
                        Paragraph("2. " + stringResource(Res.string.privacy_full_4))
                        Paragraph(stringResource(Res.string.privacy_full_5))
                    }
                }
            }

            SectionHeader(stringResource(Res.string.about_disclaimer_title))
            HopcrumbCard(modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screenGutter).enterStagger(2)) {
                Paragraph(stringResource(Res.string.disclaimer_full), modifier = Modifier.testTag("about_disclaimer"))
            }

            // Crisis resources stay plain and serious: no mascot, no playful colour.
            SectionHeader(stringResource(Res.string.about_crisis_title))
            HopcrumbCard(modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screenGutter)) {
                Paragraph(stringResource(Res.string.about_crisis_body))
                Paragraph(stringResource(Res.string.support_disclaimer), muted = true)
                SecondaryButton(
                    text = stringResource(Res.string.about_crisis_button),
                    onClick = { onEvent(AboutEvent.OpenCrisisResources) },
                    icon = HopcrumbIcons.Phone,
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs).testTag("about_crisis_button"),
                )
            }

            HopcrumbCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screenGutter, vertical = Spacing.sm),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = Spacing.sm),
                verticalArrangement = Arrangement.Top,
            ) {
                NavigationRow(
                    title = stringResource(Res.string.about_how_it_works),
                    icon = HopcrumbIcons.Help,
                    iconContainer = SettingsTints.mist,
                    onClick = { onEvent(AboutEvent.OpenHowItWorks) },
                    modifier = Modifier.testTag("about_how_it_works_row"),
                )
                CardDivider(startIndent = RowTextIndent)
                NavigationRow(
                    title = stringResource(Res.string.about_licences),
                    icon = HopcrumbIcons.Info,
                    iconContainer = SettingsTints.cream,
                    onClick = { onEvent(AboutEvent.OpenLicences) },
                    modifier = Modifier.testTag("about_licences_row"),
                )
                CardDivider(startIndent = RowTextIndent)
                NavigationRow(
                    title = stringResource(Res.string.about_feedback),
                    subtitle = stringResource(Res.string.about_feedback_sub),
                    icon = HopcrumbIcons.Mail,
                    iconContainer = SettingsTints.peach,
                    onClick = { onEvent(AboutEvent.SendFeedback) },
                    showChevron = false,
                    modifier = Modifier.testTag("about_feedback_row"),
                )
                CardDivider(startIndent = RowTextIndent)
                NavigationRow(
                    title = stringResource(Res.string.about_rate),
                    icon = HopcrumbIcons.Star,
                    iconContainer = SettingsTints.butter,
                    onClick = { onEvent(AboutEvent.RateApp) },
                    showChevron = false,
                    modifier = Modifier.testTag("about_rate_row"),
                )
            }
            if (state.appVersion.isNotEmpty()) {
                Text(
                    stringResource(Res.string.about_version, state.appVersion),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm).testTag("about_version"),
                )
            }
        }
    }
}
