package app.hopcrumb.feature.settings

import app.hopcrumb.core.designsystem.resources.settings_time_title
import app.hopcrumb.core.designsystem.resources.settings_companion_title
import app.hopcrumb.core.designsystem.resources.settings_companion_default
import app.hopcrumb.core.designsystem.resources.settings_companion_default_sub
import app.hopcrumb.core.designsystem.resources.settings_checkin_title
import app.hopcrumb.core.designsystem.resources.settings_checkin_5
import app.hopcrumb.core.designsystem.resources.settings_checkin_10
import app.hopcrumb.core.designsystem.resources.settings_checkin_15
import app.hopcrumb.core.designsystem.resources.settings_checkin_off
import app.hopcrumb.core.designsystem.resources.settings_companion_sounds
import app.hopcrumb.core.designsystem.resources.settings_companion_sounds_sub
import app.hopcrumb.core.designsystem.resources.settings_real_times
import app.hopcrumb.core.designsystem.resources.settings_real_times_sub
import app.hopcrumb.core.designsystem.resources.settings_time_cues
import app.hopcrumb.core.designsystem.resources.settings_time_cues_sub
import app.hopcrumb.core.designsystem.resources.settings_reset_timing
import app.hopcrumb.core.designsystem.resources.settings_reset_timing_sub
import app.hopcrumb.core.designsystem.resources.settings_reset_timing_done
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.brand.enterStagger
import app.hopcrumb.core.designsystem.component.CardDivider
import app.hopcrumb.core.designsystem.component.ChoiceGroup
import app.hopcrumb.core.designsystem.component.ChoiceRow
import app.hopcrumb.core.designsystem.component.HopcrumbTopBar
import app.hopcrumb.core.designsystem.component.NavigationRow
import app.hopcrumb.core.designsystem.component.ScreenScaffold
import app.hopcrumb.core.designsystem.component.SectionHeader
import app.hopcrumb.core.designsystem.component.SwitchRow
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.resources.*
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Motion
import app.hopcrumb.core.designsystem.theme.Palette
import app.hopcrumb.core.designsystem.theme.Spacing
import app.hopcrumb.core.designsystem.theme.motionSpec
import app.hopcrumb.core.designsystem.theme.motionTween
import app.hopcrumb.core.domain.model.CelebrationLevel
import app.hopcrumb.core.domain.model.DetailLevel
import app.hopcrumb.core.domain.model.ThemeMode
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * S4 Appearance and focus: theme (three visual swatches: phone / light / dark mini previews), celebration, timer
 * digits, start timer automatically, keep screen on, default detail level, and the locked Plus items, grouped in brand
 * cards. Tags: `settings_theme_<system|light|dark>` (each swatch is a radio button), `settings_celebration_<full|subtle|off>`,
 * `settings_detail_<fewer|regular|tinier>`, `settings_locked_<…>`.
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
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            SectionHeader(stringResource(Res.string.settings_theme_title))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screenGutter).selectableGroup().enterStagger(0),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                listOf(
                    Triple(ThemeMode.SYSTEM, Res.string.settings_theme_system, "system"),
                    Triple(ThemeMode.LIGHT, Res.string.settings_theme_light, "light"),
                    Triple(ThemeMode.DARK, Res.string.settings_theme_dark, "dark"),
                ).forEach { (mode, label, tag) ->
                    ThemeSwatch(
                        mode = mode,
                        label = stringResource(label),
                        selected = state.themeMode == mode,
                        onClick = { onEvent(SettingsAppearanceEvent.SetTheme(mode)) },
                        modifier = Modifier.weight(1f).testTag("settings_theme_$tag"),
                    )
                }
            }

            SectionHeader(stringResource(Res.string.settings_celebration_title), modifier = Modifier.padding(top = Spacing.sm))
            SettingsCard(modifier = Modifier.enterStagger(1)) {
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
            }

            SectionHeader(stringResource(Res.string.settings_focus_title), modifier = Modifier.padding(top = Spacing.sm))
            SettingsCard(modifier = Modifier.enterStagger(2)) {
                SwitchRow(
                    title = stringResource(Res.string.settings_timer_digits),
                    checked = state.showTimerDigits,
                    onCheckedChange = { onEvent(SettingsAppearanceEvent.SetShowTimerDigits(it)) },
                    modifier = Modifier.testTag("settings_timer_digits_switch"),
                )
                CardDivider()
                SwitchRow(
                    title = stringResource(Res.string.settings_auto_start),
                    checked = state.autoStartTimer,
                    onCheckedChange = { onEvent(SettingsAppearanceEvent.SetAutoStartTimer(it)) },
                    modifier = Modifier.testTag("settings_auto_start_switch"),
                )
                CardDivider()
                SwitchRow(
                    title = stringResource(Res.string.settings_keep_screen_on),
                    checked = state.keepScreenOn,
                    onCheckedChange = { onEvent(SettingsAppearanceEvent.SetKeepScreenOn(it)) },
                    modifier = Modifier.testTag("settings_keep_screen_on_switch"),
                )
                CardDivider()
                SwitchRow(
                    title = stringResource(Res.string.settings_lockscreen_step),
                    subtitle = stringResource(Res.string.settings_lockscreen_step_sub),
                    checked = state.lockScreenShowsStep,
                    onCheckedChange = { onEvent(SettingsAppearanceEvent.SetLockScreenShowsStep(it)) },
                    modifier = Modifier.testTag("settings_lockscreen_step_switch"),
                )
            }

            // Time-blindness aids (docs/plans/TIME_BLINDNESS.md D10).
            SectionHeader(stringResource(Res.string.settings_time_title), modifier = Modifier.padding(top = Spacing.sm))
            SettingsCard(modifier = Modifier.enterStagger(3)) {
                SwitchRow(
                    title = stringResource(Res.string.settings_real_times),
                    subtitle = stringResource(Res.string.settings_real_times_sub),
                    checked = state.useRealTimes,
                    onCheckedChange = { onEvent(SettingsAppearanceEvent.SetUseRealTimes(it)) },
                    modifier = Modifier.testTag("settings_real_times_switch"),
                )
                CardDivider()
                SwitchRow(
                    title = stringResource(Res.string.settings_time_cues),
                    subtitle = stringResource(Res.string.settings_time_cues_sub),
                    checked = state.timeCues,
                    onCheckedChange = { onEvent(SettingsAppearanceEvent.SetTimeCues(it)) },
                    modifier = Modifier.testTag("settings_time_cues_switch"),
                )
                CardDivider()
                NavigationRow(
                    title = stringResource(Res.string.settings_reset_timing),
                    subtitle = stringResource(
                        if (state.timingReset) Res.string.settings_reset_timing_done else Res.string.settings_reset_timing_sub,
                    ),
                    onClick = { onEvent(SettingsAppearanceEvent.ResetTiming) },
                    showChevron = false,
                    modifier = Modifier.testTag("settings_reset_timing_button"),
                )
            }

            // Focus companion (docs/plans/FOCUS_COMPANION.md C5).
            SectionHeader(stringResource(Res.string.settings_companion_title), modifier = Modifier.padding(top = Spacing.sm))
            SettingsCard(modifier = Modifier.enterStagger(4)) {
                SwitchRow(
                    title = stringResource(Res.string.settings_companion_default),
                    subtitle = stringResource(Res.string.settings_companion_default_sub),
                    checked = state.companionDefault,
                    onCheckedChange = { onEvent(SettingsAppearanceEvent.SetCompanionDefault(it)) },
                    modifier = Modifier.testTag("settings_companion_switch"),
                )
                CardDivider()
                Text(
                    stringResource(Res.string.settings_checkin_title),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.md),
                )
                ChoiceGroup {
                    listOf<Triple<Int, StringResource, String>>(
                        Triple(5, Res.string.settings_checkin_5, "5"),
                        Triple(10, Res.string.settings_checkin_10, "10"),
                        Triple(15, Res.string.settings_checkin_15, "15"),
                        Triple(0, Res.string.settings_checkin_off, "off"),
                    ).forEach { (minutes, label, tag) ->
                        ChoiceRow(
                            label = stringResource(label),
                            selected = state.checkInMinutes == minutes,
                            onClick = { onEvent(SettingsAppearanceEvent.SetCheckInMinutes(minutes)) },
                            modifier = Modifier.testTag("settings_checkin_$tag"),
                        )
                    }
                }
                CardDivider()
                SwitchRow(
                    title = stringResource(Res.string.settings_companion_sounds),
                    subtitle = stringResource(Res.string.settings_companion_sounds_sub),
                    checked = state.companionSounds,
                    onCheckedChange = { onEvent(SettingsAppearanceEvent.SetCompanionSounds(it)) },
                    modifier = Modifier.testTag("settings_companion_sounds_switch"),
                )
            }

            SectionHeader(stringResource(Res.string.settings_detail_title), modifier = Modifier.padding(top = Spacing.sm))
            SettingsCard(modifier = Modifier.enterStagger(5)) {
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
            }
            if (!state.plusUnlocked) {
                SectionHeader(stringResource(Res.string.settings_plus_title), modifier = Modifier.padding(top = Spacing.sm))
                val lockedCd = stringResource(Res.string.settings_locked_cd)
                SettingsCard(modifier = Modifier.enterStagger(6)) {
                    listOf<Triple<LockedAppearanceItem, StringResource, String>>(
                        Triple(LockedAppearanceItem.THEMES, Res.string.settings_locked_themes, "themes"),
                        Triple(LockedAppearanceItem.TIMER_FACES, Res.string.settings_locked_faces, "timer_faces"),
                        Triple(LockedAppearanceItem.CELEBRATION_STYLES, Res.string.settings_locked_celebrations, "celebrations"),
                    ).forEachIndexed { i, (item, label, tag) ->
                        if (i > 0) CardDivider(startIndent = RowTextIndent)
                        val title = stringResource(label)
                        NavigationRow(
                            title = title,
                            icon = HopcrumbIcons.Lock,
                            iconContainer = SettingsTints.butter,
                            onClick = { onEvent(SettingsAppearanceEvent.OpenLocked(item)) },
                            modifier = Modifier.testTag("settings_locked_$tag").semantics { contentDescription = "$title. $lockedCd" },
                        )
                    }
                }
            }
        }
    }
}

/**
 * One theme choice as a card: a mini preview of the app in that theme ("Same as my phone" is split light/dark), a
 * check badge and the label. The whole card is one radio button (≥ 48 dp); the selected card gets a Coral-dark
 * outline and springs up a little.
 */
@Composable
private fun ThemeSwatch(
    mode: ThemeMode,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = HopcrumbTheme.extendedColors
    val shape = RoundedCornerShape(20.dp)
    val borderColor by animateColorAsState(
        if (selected) ext.timerRing else ext.cardBorder,
        animationSpec = motionTween(Motion.SHORT),
        label = "swatchBorder",
    )
    val scale by animateFloatAsState(
        if (selected) 1f else 0.96f,
        animationSpec = motionSpec(Motion.bouncy()),
        label = "swatchScale",
    )
    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(ext.card)
            .border(if (selected) 2.dp else 1.dp, borderColor, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Box(Modifier.fillMaxWidth()) {
            ThemePreview(mode, Modifier.fillMaxWidth().aspectRatio(0.82f))
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(Spacing.xs)
                    .size(22.dp)
                    .background(if (selected) ext.crumb else ext.card.copy(alpha = 0.85f), CircleShape)
                    .border(1.5.dp, if (selected) ext.crumb else ext.cardBorder, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) Icon(HopcrumbIcons.Check, contentDescription = null, tint = ext.onCrumb, modifier = Modifier.size(15.dp))
            }
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** A tiny drawing of the app in a theme. Decorative (the label says which). */
@Composable
private fun ThemePreview(mode: ThemeMode, modifier: Modifier = Modifier) {
    val outline = HopcrumbTheme.extendedColors.cardBorder
    Canvas(modifier.clip(RoundedCornerShape(14.dp))) {
        when (mode) {
            ThemeMode.LIGHT -> drawMiniApp(light = true)
            ThemeMode.DARK -> drawMiniApp(light = false)
            ThemeMode.SYSTEM -> {
                clipRect(right = size.width / 2) { drawMiniApp(light = true) }
                clipRect(left = size.width / 2) { drawMiniApp(light = false) }
            }
        }
        drawRoundRect(outline, cornerRadius = CornerRadius(14.dp.toPx()), style = Stroke(1.dp.toPx()))
    }
}

private fun DrawScope.drawMiniApp(light: Boolean) {
    val w = size.width
    val h = size.height
    val bg = if (light) Palette.Cream else Palette.Night
    val wash = if (light) Palette.PeachSoft else Palette.InkSoft
    val card = if (light) Palette.White else Palette.Night14
    val line = if (light) Palette.Line else Palette.NightLine
    val ink = if (light) Palette.Ink else Palette.Cream
    drawRect(bg)
    drawRect(Brush.verticalGradient(listOf(wash, bg), startY = 0f, endY = h * 0.4f), size = Size(w, h * 0.4f))
    // Greeting line and a butter crumb.
    drawRoundRect(ink.copy(alpha = 0.85f), Offset(w * 0.12f, h * 0.1f), Size(w * 0.5f, h * 0.06f), CornerRadius(h * 0.03f))
    drawRoundRect(Palette.Butter, Offset(w * 0.12f, h * 0.2f), Size(w * 0.3f, h * 0.07f), CornerRadius(h * 0.035f))
    // A task card with two text lines.
    val cardTop = h * 0.34f
    drawRoundRect(card, Offset(w * 0.08f, cardTop), Size(w * 0.84f, h * 0.3f), CornerRadius(w * 0.08f))
    drawRoundRect(line, Offset(w * 0.08f, cardTop), Size(w * 0.84f, h * 0.3f), CornerRadius(w * 0.08f), style = Stroke(1f))
    drawRoundRect(ink.copy(alpha = 0.6f), Offset(w * 0.16f, cardTop + h * 0.07f), Size(w * 0.55f, h * 0.045f), CornerRadius(h * 0.03f))
    drawRoundRect(ink.copy(alpha = 0.3f), Offset(w * 0.16f, cardTop + h * 0.16f), Size(w * 0.4f, h * 0.04f), CornerRadius(h * 0.03f))
    // The Coral pill button.
    drawRoundRect(Palette.Coral, Offset(w * 0.08f, h * 0.76f), Size(w * 0.84f, h * 0.13f), CornerRadius(h * 0.065f))
}
