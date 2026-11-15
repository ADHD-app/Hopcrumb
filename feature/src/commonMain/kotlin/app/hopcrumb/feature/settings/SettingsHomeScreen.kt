package app.hopcrumb.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import app.hopcrumb.core.designsystem.brand.enterStagger
import app.hopcrumb.core.designsystem.component.CardDivider
import app.hopcrumb.core.designsystem.component.HopcrumbTopBar
import app.hopcrumb.core.designsystem.component.NavigationRow
import app.hopcrumb.core.designsystem.component.ScreenScaffold
import app.hopcrumb.core.designsystem.component.SectionHeader
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.settings_row_capture_tile
import app.hopcrumb.core.designsystem.resources.settings_row_capture_tile_sub
import app.hopcrumb.core.designsystem.resources.screen_settings
import app.hopcrumb.core.designsystem.resources.settings_group_app
import app.hopcrumb.core.designsystem.resources.settings_group_more
import app.hopcrumb.core.designsystem.resources.settings_row_about
import app.hopcrumb.core.designsystem.resources.settings_row_about_sub
import app.hopcrumb.core.designsystem.resources.settings_row_ai
import app.hopcrumb.core.designsystem.resources.settings_row_appearance
import app.hopcrumb.core.designsystem.resources.settings_row_appearance_sub
import app.hopcrumb.core.designsystem.resources.settings_row_data
import app.hopcrumb.core.designsystem.resources.settings_row_data_sub
import app.hopcrumb.core.designsystem.resources.settings_row_how_it_works
import app.hopcrumb.core.designsystem.resources.settings_row_notifications
import app.hopcrumb.core.designsystem.resources.settings_row_notifications_sub
import app.hopcrumb.core.designsystem.resources.settings_row_plus
import app.hopcrumb.core.designsystem.resources.settings_row_plus_owned
import app.hopcrumb.core.designsystem.resources.settings_row_plus_sub
import app.hopcrumb.core.designsystem.theme.Spacing
import org.jetbrains.compose.resources.stringResource

/**
 * S1 Settings: two brand cards with Fredoka group titles; each row has a tinted icon circle.
 * Rows: AI and steps, Notifications, Appearance and focus, Your data | Plus, How it works, About.
 */
@Composable
fun SettingsHomeScreen(state: SettingsHomeUiState, onEvent: (SettingsHomeEvent) -> Unit, modifier: Modifier = Modifier) {
    ScreenScaffold(
        tag = "settings_screen",
        modifier = modifier,
        topBar = {
            HopcrumbTopBar(
                title = stringResource(Res.string.screen_settings),
                onBack = { onEvent(SettingsHomeEvent.Back) },
                tagPrefix = "settings",
            )
        },
    ) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            SectionHeader(stringResource(Res.string.settings_group_app), modifier = Modifier.enterStagger(0))
            SettingsCard(modifier = Modifier.enterStagger(1)) {
                NavigationRow(
                    title = stringResource(Res.string.settings_row_ai),
                    subtitle = tierName(state.activeTier),
                    icon = HopcrumbIcons.Sparkle,
                    iconContainer = SettingsTints.butter,
                    onClick = { onEvent(SettingsHomeEvent.OpenAi) },
                    modifier = Modifier.testTag("settings_row_ai"),
                )
                CardDivider(startIndent = RowTextIndent)
                NavigationRow(
                    title = stringResource(Res.string.settings_row_notifications),
                    subtitle = stringResource(Res.string.settings_row_notifications_sub),
                    icon = HopcrumbIcons.Bell,
                    iconContainer = SettingsTints.peach,
                    onClick = { onEvent(SettingsHomeEvent.OpenNotifications) },
                    modifier = Modifier.testTag("settings_row_notifications"),
                )
                if (state.canOfferCaptureTile) {
                    CardDivider(startIndent = RowTextIndent)
                    NavigationRow(
                        title = stringResource(Res.string.settings_row_capture_tile),
                        subtitle = stringResource(Res.string.settings_row_capture_tile_sub),
                        icon = HopcrumbIcons.Edit,
                        iconContainer = SettingsTints.butter,
                        onClick = { onEvent(SettingsHomeEvent.OfferCaptureTile) },
                        showChevron = false,
                        modifier = Modifier.testTag("settings_row_capture_tile"),
                    )
                }
                CardDivider(startIndent = RowTextIndent)
                NavigationRow(
                    title = stringResource(Res.string.settings_row_appearance),
                    subtitle = stringResource(Res.string.settings_row_appearance_sub),
                    icon = HopcrumbIcons.Palette,
                    iconContainer = SettingsTints.coral,
                    onClick = { onEvent(SettingsHomeEvent.OpenAppearance) },
                    modifier = Modifier.testTag("settings_row_appearance"),
                )
                CardDivider(startIndent = RowTextIndent)
                NavigationRow(
                    title = stringResource(Res.string.settings_row_data),
                    subtitle = stringResource(Res.string.settings_row_data_sub),
                    icon = HopcrumbIcons.Folder,
                    iconContainer = SettingsTints.sage,
                    onClick = { onEvent(SettingsHomeEvent.OpenData) },
                    modifier = Modifier.testTag("settings_row_data"),
                )
            }
            SectionHeader(
                stringResource(Res.string.settings_group_more),
                modifier = Modifier.padding(top = Spacing.sm).enterStagger(2),
            )
            SettingsCard(modifier = Modifier.enterStagger(3)) {
                NavigationRow(
                    title = stringResource(Res.string.settings_row_plus),
                    subtitle = stringResource(if (state.plusUnlocked) Res.string.settings_row_plus_owned else Res.string.settings_row_plus_sub),
                    icon = HopcrumbIcons.Star,
                    iconContainer = SettingsTints.butter,
                    onClick = { onEvent(SettingsHomeEvent.OpenPlus) },
                    modifier = Modifier.testTag("settings_row_plus"),
                )
                CardDivider(startIndent = RowTextIndent)
                NavigationRow(
                    title = stringResource(Res.string.settings_row_how_it_works),
                    icon = HopcrumbIcons.Help,
                    iconContainer = SettingsTints.mist,
                    onClick = { onEvent(SettingsHomeEvent.OpenHowItWorks) },
                    modifier = Modifier.testTag("settings_row_how_it_works"),
                )
                CardDivider(startIndent = RowTextIndent)
                NavigationRow(
                    title = stringResource(Res.string.settings_row_about),
                    subtitle = stringResource(Res.string.settings_row_about_sub),
                    icon = HopcrumbIcons.Info,
                    iconContainer = SettingsTints.cream,
                    onClick = { onEvent(SettingsHomeEvent.OpenAbout) },
                    modifier = Modifier.testTag("settings_row_about"),
                )
            }
        }
    }
}

/** Dividers start under the row text (gutter + 40 dp icon + gap). */
internal val RowTextIndent = Spacing.screenGutter + androidx.compose.ui.unit.Dp(40f) + Spacing.lg

