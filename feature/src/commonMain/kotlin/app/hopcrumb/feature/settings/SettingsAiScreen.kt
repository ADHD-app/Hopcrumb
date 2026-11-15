package app.hopcrumb.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.a11y.exposeTestTagsInWindow
import app.hopcrumb.core.designsystem.component.ChoiceGroup
import app.hopcrumb.core.designsystem.component.ChoiceRow
import app.hopcrumb.core.designsystem.component.HopcrumbTopBar
import app.hopcrumb.core.designsystem.component.Paragraph
import app.hopcrumb.core.designsystem.component.ScreenScaffold
import app.hopcrumb.core.designsystem.component.SecondaryButton
import app.hopcrumb.core.designsystem.component.SectionHeader
import app.hopcrumb.core.designsystem.component.SwitchRow
import app.hopcrumb.core.designsystem.component.TertiaryButton
import app.hopcrumb.core.designsystem.resources.*
import app.hopcrumb.core.designsystem.theme.Spacing
import app.hopcrumb.core.domain.model.AiPreference
import app.hopcrumb.core.domain.model.AiTier
import app.hopcrumb.core.domain.model.LocalModelStatus
import app.hopcrumb.core.domain.model.ModelFailure
import app.hopcrumb.core.domain.model.PlatformAiStatus
import app.hopcrumb.feature.common.HelperDownloadPhase
import app.hopcrumb.feature.common.HelperDownloadProgress
import app.hopcrumb.feature.common.HelperDownloadUi
import org.jetbrains.compose.resources.stringResource

/**
 * S2 AI and steps (F10): current mode in plain words, four mode choices, the built-in AI card, the downloaded helper
 * card and [Try it]. Test tags: `settings_ai_screen`, `settings_ai_mode_<auto|platform|local|off>`, `settings_ai_*`.
 */
@Composable
fun SettingsAiScreen(state: SettingsAiUiState, onEvent: (SettingsAiEvent) -> Unit, modifier: Modifier = Modifier) {
    ScreenScaffold(
        tag = "settings_ai_screen",
        modifier = modifier,
        topBar = {
            HopcrumbTopBar(
                title = stringResource(Res.string.screen_settings_ai),
                onBack = { onEvent(SettingsAiEvent.Back) },
                tagPrefix = "settings_ai",
            )
        },
    ) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Paragraph(
                text = stringResource(
                    when (state.activeTier) {
                        AiTier.PLATFORM -> Res.string.settings_ai_now_platform
                        AiTier.LOCAL -> Res.string.settings_ai_now_local
                        AiTier.NONE -> Res.string.settings_ai_now_none
                    },
                ),
                modifier = Modifier.padding(horizontal = Spacing.screenGutter).testTag("settings_ai_current"),
            )
            SectionHeader(stringResource(Res.string.settings_ai_mode_title))
            SettingsCard {
                ChoiceGroup {
                    state.modes.forEach { option ->
                        ChoiceRow(
                            label = modeLabel(option.preference),
                            supportingText = option.disabledReason?.let { reasonText(it) } ?: modeSupporting(option.preference),
                            selected = state.preference == option.preference,
                            enabled = option.enabled,
                            onClick = { onEvent(SettingsAiEvent.SelectMode(option.preference)) },
                            modifier = Modifier.testTag("settings_ai_mode_${option.preference.tagName()}"),
                        )
                    }
                }
            }
            SectionHeader(stringResource(Res.string.settings_ai_platform_title))
            BuiltInCard(state.builtIn, onEvent)
            SectionHeader(stringResource(Res.string.settings_ai_helper_title))
            HelperCardContent(state.helper, onEvent)
            if (state.tryIt.available) TryItContent(state.tryIt, onEvent)
        }
    }
    state.mobileDataConfirmBytes?.let { bytes ->
        AlertDialog(
            onDismissRequest = { onEvent(SettingsAiEvent.DismissMobileDataDownload) },
            modifier = Modifier.exposeTestTagsInWindow(),
            title = { Text(stringResource(Res.string.settings_ai_mobile_data_title)) },
            text = {
                Text(
                    stringResource(Res.string.settings_ai_mobile_data_body, formatMb(bytes)),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { onEvent(SettingsAiEvent.ConfirmMobileDataDownload) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("settings_ai_mobile_data_confirm_button"),
                ) { Text(stringResource(Res.string.settings_ai_mobile_data_confirm)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { onEvent(SettingsAiEvent.DismissMobileDataDownload) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("settings_ai_mobile_data_cancel_button"),
                ) { Text(stringResource(Res.string.action_cancel)) }
            },
        )
    }
}

internal fun AiPreference.tagName(): String = when (this) {
    AiPreference.AUTO -> "auto"
    AiPreference.PLATFORM -> "platform"
    AiPreference.LOCAL -> "local"
    AiPreference.OFF -> "off"
}

@Composable
private fun modeLabel(preference: AiPreference): String = stringResource(
    when (preference) {
        AiPreference.AUTO -> Res.string.settings_ai_mode_auto
        AiPreference.PLATFORM -> Res.string.settings_ai_mode_platform
        AiPreference.LOCAL -> Res.string.settings_ai_mode_local
        AiPreference.OFF -> Res.string.settings_ai_mode_off
    },
)

@Composable
private fun modeSupporting(preference: AiPreference): String? = when (preference) {
    AiPreference.AUTO -> stringResource(Res.string.settings_ai_mode_auto_sub)
    AiPreference.OFF -> stringResource(Res.string.settings_ai_mode_off_sub)
    else -> null
}

@Composable
private fun reasonText(reason: AiModeDisabledReason): String = stringResource(
    when (reason) {
        AiModeDisabledReason.NO_BUILT_IN -> Res.string.settings_ai_reason_no_built_in
        AiModeDisabledReason.BUILT_IN_NOT_ALLOWED -> Res.string.settings_ai_reason_built_in_not_allowed
        AiModeDisabledReason.BUILT_IN_NEEDS_SETUP -> Res.string.settings_ai_reason_built_in_setup
        AiModeDisabledReason.HELPER_NOT_ELIGIBLE -> Res.string.settings_ai_reason_helper_not_eligible
        AiModeDisabledReason.HELPER_NOT_INSTALLED -> Res.string.settings_ai_reason_helper_not_installed
    },
)

@Composable
private fun BuiltInCard(card: BuiltInAiCard, onEvent: (SettingsAiEvent) -> Unit) {
    SettingsCard(tag = "settings_ai_builtin_card") {
        val status = when {
            !card.onAllowList && card.status != PlatformAiStatus.UNSUPPORTED -> Res.string.settings_ai_platform_not_allowed
            else -> when (card.status) {
                PlatformAiStatus.AVAILABLE -> Res.string.settings_ai_platform_available
                PlatformAiStatus.NEEDS_SETUP -> Res.string.settings_ai_platform_needs_setup
                PlatformAiStatus.SETTING_UP -> Res.string.settings_ai_platform_setting_up
                PlatformAiStatus.UNSUPPORTED -> Res.string.settings_ai_platform_unsupported
                PlatformAiStatus.UNKNOWN -> Res.string.settings_ai_platform_checking
            }
        }
        Paragraph(
            stringResource(status),
            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm).testTag("settings_ai_builtin_status"),
        )
        if (card.onAllowList && card.status == PlatformAiStatus.NEEDS_SETUP) {
            SecondaryButton(
                text = stringResource(Res.string.settings_ai_set_up),
                onClick = { onEvent(SettingsAiEvent.SetUpBuiltIn) },
                modifier = Modifier.padding(horizontal = Spacing.lg).testTag("settings_ai_setup_button"),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HelperCardContent(card: HelperCard, onEvent: (SettingsAiEvent) -> Unit) {
    SettingsCard(tag = "settings_ai_helper_card") {
        val pad = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs)
        if (card.name != null && card.version != null) {
            Text(
                stringResource(Res.string.settings_ai_helper_name, card.name, card.version),
                style = MaterialTheme.typography.titleMedium,
                modifier = pad,
            )
        }
        if (card.sizeBytes != null && card.status != LocalModelStatus.NOT_ELIGIBLE) {
            Text(
                stringResource(Res.string.settings_ai_helper_size, formatMb(card.sizeBytes)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = pad,
            )
        }
        val percent = if (card.sizeBytes != null && card.sizeBytes > 0) {
            ((card.downloadedBytes * 100) / card.sizeBytes).toInt().coerceIn(0, 100)
        } else {
            0
        }
        val statusText = when (card.status) {
            LocalModelStatus.NOT_ELIGIBLE -> stringResource(
                when (card.ineligibleReason ?: HelperIneligibleReason.NOT_IN_THIS_BUILD) {
                    HelperIneligibleReason.NOT_ARM64 -> Res.string.settings_ai_helper_ineligible_arch
                    HelperIneligibleReason.NOT_ENOUGH_RAM -> Res.string.settings_ai_helper_ineligible_ram
                    HelperIneligibleReason.NOT_ENOUGH_SPACE -> Res.string.settings_ai_helper_ineligible_space
                    HelperIneligibleReason.NOT_IN_THIS_BUILD -> Res.string.settings_ai_helper_ineligible_build
                },
            )
            LocalModelStatus.NOT_INSTALLED -> stringResource(Res.string.settings_ai_helper_not_installed)
            LocalModelStatus.QUEUED -> stringResource(Res.string.settings_ai_helper_queued)
            LocalModelStatus.DOWNLOADING -> stringResource(
                Res.string.settings_ai_helper_downloading,
                "$percent%",
                formatMb(card.downloadedBytes),
                formatMb(card.sizeBytes ?: 0),
            )
            LocalModelStatus.PAUSED -> stringResource(Res.string.settings_ai_helper_paused, "$percent%")
            LocalModelStatus.VERIFYING -> stringResource(Res.string.settings_ai_helper_verifying)
            LocalModelStatus.INSTALLED -> stringResource(Res.string.settings_ai_helper_installed)
            LocalModelStatus.FAILED -> when (card.failure) {
                ModelFailure.NO_NETWORK -> stringResource(Res.string.settings_ai_helper_no_network)
                ModelFailure.NO_SPACE -> stringResource(
                    Res.string.settings_ai_helper_no_space,
                    formatMb(card.spaceNeededBytes ?: card.sizeBytes ?: 0),
                )
                ModelFailure.CHECKSUM_MISMATCH -> stringResource(Res.string.settings_ai_helper_checksum)
                ModelFailure.LOAD_FAILED -> stringResource(Res.string.settings_ai_helper_load)
                ModelFailure.UNKNOWN, null -> stringResource(Res.string.settings_ai_helper_stopped)
            }
        }
        val download = card.toActiveDownloadUi()
        if (download != null) {
            // Running or paused: the brand bar with a rolling percent, same as the Home card.
            HelperDownloadProgress(
                ui = download,
                tagPrefix = "settings_ai_helper",
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm)
                    .testTag("settings_ai_helper_status"),
            )
        } else {
            Paragraph(
                statusText,
                modifier = pad.semantics { liveRegion = LiveRegionMode.Polite }.testTag("settings_ai_helper_status"),
            )
        }
        if (card.crashGuardOff) Paragraph(stringResource(Res.string.settings_ai_crash_guard), modifier = pad, muted = true)
        if (card.slowPhone) Paragraph(stringResource(Res.string.settings_ai_slow), modifier = pad, muted = true)
        FlowRow(
            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            when (card.status) {
                LocalModelStatus.NOT_INSTALLED, LocalModelStatus.FAILED -> if (card.failure != ModelFailure.LOAD_FAILED) {
                    SecondaryButton(
                        text = stringResource(if (card.status == LocalModelStatus.FAILED) Res.string.action_try_again else Res.string.settings_ai_download),
                        onClick = { onEvent(SettingsAiEvent.DownloadHelper) },
                        modifier = Modifier.testTag("settings_ai_download_button"),
                    )
                }
                LocalModelStatus.QUEUED, LocalModelStatus.DOWNLOADING -> SecondaryButton(
                    text = stringResource(Res.string.settings_ai_pause),
                    onClick = { onEvent(SettingsAiEvent.PauseHelper) },
                    modifier = Modifier.testTag("settings_ai_pause_button"),
                )
                LocalModelStatus.PAUSED -> SecondaryButton(
                    text = stringResource(Res.string.settings_ai_resume),
                    onClick = { onEvent(SettingsAiEvent.ResumeHelper) },
                    modifier = Modifier.testTag("settings_ai_resume_button"),
                )
                LocalModelStatus.INSTALLED -> SecondaryButton(
                    text = stringResource(Res.string.settings_ai_delete),
                    onClick = { onEvent(SettingsAiEvent.DeleteHelper) },
                    modifier = Modifier.testTag("settings_ai_delete_button"),
                )
                LocalModelStatus.NOT_ELIGIBLE, LocalModelStatus.VERIFYING -> Unit
            }
            if (card.status in setOf(LocalModelStatus.QUEUED, LocalModelStatus.DOWNLOADING, LocalModelStatus.PAUSED)) {
                TertiaryButton(
                    text = stringResource(Res.string.action_cancel),
                    onClick = { onEvent(SettingsAiEvent.CancelHelper) },
                    modifier = Modifier.testTag("settings_ai_cancel_button"),
                )
            }
        }
        if (card.status != LocalModelStatus.NOT_ELIGIBLE) {
            SwitchRow(
                title = stringResource(Res.string.settings_ai_wifi_only),
                subtitle = stringResource(Res.string.settings_ai_wifi_only_sub),
                checked = card.wifiOnly,
                onCheckedChange = { onEvent(SettingsAiEvent.SetWifiOnly(it)) },
                modifier = Modifier.testTag("settings_ai_wifi_only_switch"),
            )
            Paragraph(stringResource(Res.string.settings_ai_one_way), modifier = pad, muted = true)
            TertiaryButton(
                text = stringResource(Res.string.settings_ai_licence),
                onClick = { onEvent(SettingsAiEvent.OpenHelperLicence) },
                modifier = Modifier.padding(horizontal = Spacing.sm).testTag("settings_ai_licence_button"),
            )
        }
    }
}

@Composable
private fun TryItContent(state: TryItState, onEvent: (SettingsAiEvent) -> Unit) {
    Column(
        modifier = Modifier.padding(horizontal = Spacing.screenGutter),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        SecondaryButton(
            text = stringResource(if (state.running) Res.string.settings_ai_trying else Res.string.settings_ai_try_it),
            onClick = { onEvent(SettingsAiEvent.TryIt) },
            enabled = !state.running,
            modifier = Modifier.fillMaxWidth().testTag("settings_ai_try_button"),
        )
        if (state.resultSteps.isNotEmpty()) {
            Column(
                Modifier.testTag("settings_ai_try_result").semantics(mergeDescendants = true) {},
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                state.resultSteps.forEachIndexed { i, step ->
                    Text("${i + 1}. $step", style = MaterialTheme.typography.bodyMedium)
                }
                state.seconds?.let {
                    Text(
                        stringResource(Res.string.settings_ai_try_result, it.toString()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** The progress block's model for a running or paused helper download; null in every other state. */
private fun HelperCard.toActiveDownloadUi(): HelperDownloadUi? {
    val phase = when (status) {
        LocalModelStatus.QUEUED -> HelperDownloadPhase.QUEUED
        LocalModelStatus.DOWNLOADING -> HelperDownloadPhase.DOWNLOADING
        LocalModelStatus.PAUSED -> HelperDownloadPhase.PAUSED
        LocalModelStatus.VERIFYING -> HelperDownloadPhase.VERIFYING
        else -> return null
    }
    return HelperDownloadUi(phase = phase, downloadedBytes = downloadedBytes, totalBytes = sizeBytes ?: 0L)
}
