package app.hopcrumb.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import app.hopcrumb.core.designsystem.component.HopcrumbTopBar
import app.hopcrumb.core.designsystem.component.NavigationRow
import app.hopcrumb.core.designsystem.component.ScreenScaffold
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.screen_settings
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
import org.jetbrains.compose.resources.stringResource

/** S1 Settings. Rows: AI and steps, Notifications, Appearance and focus, Your data, Plus, How it works, About. */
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
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            NavigationRow(
                title = stringResource(Res.string.settings_row_ai),
                subtitle = tierName(state.activeTier),
                onClick = { onEvent(SettingsHomeEvent.OpenAi) },
                modifier = Modifier.testTag("settings_row_ai"),
            )
            NavigationRow(
                title = stringResource(Res.string.settings_row_notifications),
                subtitle = stringResource(Res.string.settings_row_notifications_sub),
                icon = HopcrumbIcons.Bell,
                onClick = { onEvent(SettingsHomeEvent.OpenNotifications) },
                modifier = Modifier.testTag("settings_row_notifications"),
            )
            NavigationRow(
                title = stringResource(Res.string.settings_row_appearance),
                subtitle = stringResource(Res.string.settings_row_appearance_sub),
                onClick = { onEvent(SettingsHomeEvent.OpenAppearance) },
                modifier = Modifier.testTag("settings_row_appearance"),
            )
            NavigationRow(
                title = stringResource(Res.string.settings_row_data),
                subtitle = stringResource(Res.string.settings_row_data_sub),
                onClick = { onEvent(SettingsHomeEvent.OpenData) },
                modifier = Modifier.testTag("settings_row_data"),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            NavigationRow(
                title = stringResource(Res.string.settings_row_plus),
                subtitle = stringResource(if (state.plusUnlocked) Res.string.settings_row_plus_owned else Res.string.settings_row_plus_sub),
                onClick = { onEvent(SettingsHomeEvent.OpenPlus) },
                modifier = Modifier.testTag("settings_row_plus"),
            )
            NavigationRow(
                title = stringResource(Res.string.settings_row_how_it_works),
                onClick = { onEvent(SettingsHomeEvent.OpenHowItWorks) },
                modifier = Modifier.testTag("settings_row_how_it_works"),
            )
            NavigationRow(
                title = stringResource(Res.string.settings_row_about),
                subtitle = stringResource(Res.string.settings_row_about_sub),
                onClick = { onEvent(SettingsHomeEvent.OpenAbout) },
                modifier = Modifier.testTag("settings_row_about"),
            )
        }
    }
}
