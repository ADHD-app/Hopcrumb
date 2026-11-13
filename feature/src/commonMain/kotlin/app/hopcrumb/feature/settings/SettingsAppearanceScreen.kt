package app.hopcrumb.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.hopcrumb.core.designsystem.component.ChoiceGroup
import app.hopcrumb.core.designsystem.component.ChoiceRow
import app.hopcrumb.core.designsystem.component.HopcrumbTopBar
import app.hopcrumb.core.designsystem.component.NavigationRow
import app.hopcrumb.core.designsystem.component.ScreenScaffold
import app.hopcrumb.core.designsystem.component.SectionHeader
import app.hopcrumb.core.designsystem.component.SwitchRow
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.resources.*
import app.hopcrumb.core.designsystem.theme.Spacing
import app.hopcrumb.core.domain.model.CelebrationLevel
import app.hopcrumb.core.domain.model.DetailLevel
import app.hopcrumb.core.domain.model.ThemeMode
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * S4 Appearance and focus: theme, celebration, timer digits, start timer automatically, keep screen on, default
 * detail level, and the locked Plus items. Tags: `settings_theme_<system|light|dark>`,
 * `settings_celebration_<full|subtle|off>`, `settings_detail_<fewer|regular|tinier>`, `settings_locked_<…>`.
 */
@Composable
fun SettingsAppearanceScreen(
    state: SettingsAppearanceUiState,
    onEvent: (SettingsAppearanceEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    ScreenScaffold(
        tag = "settings_appearance_screen",
        modifier = modifier,
        topBar = {
            HopcrumbTopBar(
                title = stringResource(Res.string.screen_settings_appearance),
                onBack = { onEvent(SettingsAppearanceEvent.Back) },
                tagPrefix = "settings_appearance",
            )
        },
    ) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = Spacing.xl)) {
            SectionHeader(stringResource(Res.string.settings_theme_title))
            ChoiceGroup {
                listOf(
                    Triple(ThemeMode.SYSTEM, Res.string.settings_theme_system, "system"),
                    Triple(ThemeMode.LIGHT, Res.string.settings_theme_light, "light"),
                    Triple(ThemeMode.DARK, Res.string.settings_theme_dark, "dark"),
                ).forEach { (mode, label, tag) ->
                    ChoiceRow(
                        label = stringResource(label),
                        selected = state.themeMode == mode,
                        onClick = { onEvent(SettingsAppearanceEvent.SetTheme(mode)) },
                        modifier = Modifier.testTag("settings_theme_$tag"),
                    )
                }
            }
            SectionHeader(stringResource(Res.string.settings_celebration_title))
            ChoiceGroup {
                listOf<Triple<CelebrationLevel, StringResource, String>>(
                    Triple(CelebrationLevel.FULL, Res.string.settings_celebration_full, "full"),
                    Triple(CelebrationLevel.SUBTLE, Res.string.settings_celebration_subtle, "subtle"),
                    Triple(CelebrationLevel.OFF, Res.string.settings_celebration_off, "off"),
                ).forEach { (level, label, tag) ->
                    ChoiceRow(
                        label = stringResource(label),
                        selected = state.celebration == level,
                        onClick = { onEvent(SettingsAppearanceEvent.SetCelebration(level)) },
                        modifier = Modifier.testTag("settings_celebration_$tag"),
                    )
                }
            }
            SectionHeader(stringResource(Res.string.settings_focus_title))
            SwitchRow(
                title = stringResource(Res.string.settings_timer_digits),
                checked = state.showTimerDigits,
                onCheckedChange = { onEvent(SettingsAppearanceEvent.SetShowTimerDigits(it)) },
                modifier = Modifier.testTag("settings_timer_digits_switch"),
            )
            SwitchRow(
                title = stringResource(Res.string.settings_auto_start),
                checked = state.autoStartTimer,
                onCheckedChange = { onEvent(SettingsAppearanceEvent.SetAutoStartTimer(it)) },
                modifier = Modifier.testTag("settings_auto_start_switch"),
            )
            SwitchRow(
                title = stringResource(Res.string.settings_keep_screen_on),
                checked = state.keepScreenOn,
                onCheckedChange = { onEvent(SettingsAppearanceEvent.SetKeepScreenOn(it)) },
                modifier = Modifier.testTag("settings_keep_screen_on_switch"),
            )
            SectionHeader(stringResource(Res.string.settings_detail_title))
            ChoiceGroup {
                listOf<Triple<DetailLevel, StringResource, String>>(
                    Triple(DetailLevel.FEWER, Res.string.settings_detail_fewer, "fewer"),
                    Triple(DetailLevel.REGULAR, Res.string.settings_detail_regular, "regular"),
                    Triple(DetailLevel.TINIER, Res.string.settings_detail_tinier, "tinier"),
                ).forEach { (level, label, tag) ->
                    ChoiceRow(
                        label = stringResource(label),
                        supportingText = if (level == DetailLevel.REGULAR) stringResource(Res.string.settings_detail_sub) else null,
                        selected = state.defaultDetail == level,
                        onClick = { onEvent(SettingsAppearanceEvent.SetDefaultDetail(level)) },
                        modifier = Modifier.testTag("settings_detail_$tag"),
                    )
                }
            }
            if (!state.plusUnlocked) {
                SectionHeader(stringResource(Res.string.settings_plus_title))
                val lockedCd = stringResource(Res.string.settings_locked_cd)
                listOf<Triple<LockedAppearanceItem, StringResource, String>>(
                    Triple(LockedAppearanceItem.THEMES, Res.string.settings_locked_themes, "themes"),
                    Triple(LockedAppearanceItem.TIMER_FACES, Res.string.settings_locked_faces, "timer_faces"),
                    Triple(LockedAppearanceItem.CELEBRATION_STYLES, Res.string.settings_locked_celebrations, "celebrations"),
                ).forEach { (item, label, tag) ->
                    val title = stringResource(label)
                    NavigationRow(
                        title = title,
                        icon = HopcrumbIcons.Lock,
                        onClick = { onEvent(SettingsAppearanceEvent.OpenLocked(item)) },
                        modifier = Modifier.testTag("settings_locked_$tag").semantics { contentDescription = "$title. $lockedCd" },
                    )
                }
            }
        }
    }
}
