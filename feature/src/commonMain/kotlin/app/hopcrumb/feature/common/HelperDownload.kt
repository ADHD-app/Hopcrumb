package app.hopcrumb.feature.common

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import app.hopcrumb.core.designsystem.brand.CrumbProgressBar
import app.hopcrumb.core.designsystem.resources.*
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Motion
import app.hopcrumb.core.designsystem.theme.Spacing
import app.hopcrumb.core.domain.model.LocalModel
import app.hopcrumb.core.domain.model.LocalModelStatus
import app.hopcrumb.core.domain.model.ModelFailure
import app.hopcrumb.core.domain.port.DeviceStateRepository
import app.hopcrumb.core.domain.port.ModelDownloadSurface
import app.hopcrumb.core.domain.port.NotificationPermission
import app.hopcrumb.core.domain.port.NotificationScheduler
import app.hopcrumb.platform.PermissionRequester
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource

/** Where a helper download is, as the progress UI on Home, Settings and O2 shows it. */
enum class HelperDownloadPhase { QUEUED, DOWNLOADING, PAUSED, VERIFYING, DONE, FAILED }

/** One helper download for the progress UI. [percent] is null when there is nothing measurable to show. */
@Immutable
data class HelperDownloadUi(
    val phase: HelperDownloadPhase,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val failure: ModelFailure? = null,
) {
    val percent: Int?
        get() = when (phase) {
            HelperDownloadPhase.DONE -> 100
            HelperDownloadPhase.DOWNLOADING, HelperDownloadPhase.PAUSED ->
                if (totalBytes > 0) ((downloadedBytes * 100) / totalBytes).toInt().coerceIn(0, 100) else null
            else -> null
        }

    /** A transfer is under way or waiting to resume (Pause / Resume apply). */
    val inProgress: Boolean
        get() = phase == HelperDownloadPhase.QUEUED || phase == HelperDownloadPhase.DOWNLOADING ||
            phase == HelperDownloadPhase.PAUSED || phase == HelperDownloadPhase.VERIFYING
}

/** The progress UI for a model state that has a running or paused transfer; null otherwise (DONE/FAILED are the caller's call). */
fun LocalModel.toActiveDownloadUi(): HelperDownloadUi? {
    val phase = when (status) {
        LocalModelStatus.QUEUED -> HelperDownloadPhase.QUEUED
        LocalModelStatus.DOWNLOADING -> HelperDownloadPhase.DOWNLOADING
        LocalModelStatus.PAUSED -> HelperDownloadPhase.PAUSED
        LocalModelStatus.VERIFYING -> HelperDownloadPhase.VERIFYING
        else -> return null
    }
    val total = sizeBytes ?: 0L
    return HelperDownloadUi(phase, downloadedBytes.coerceIn(0L, total.coerceAtLeast(0L)), total, failure)
}

/** Rounded like the Settings size line ("731 MB"), so the two never disagree. */
internal fun mb(bytes: Long): String = ((bytes + 500_000L) / 1_000_000L).toString()

@Composable
fun helperDownloadTitle(ui: HelperDownloadUi): String = stringResource(
    when (ui.phase) {
        HelperDownloadPhase.QUEUED -> Res.string.download_title_queued
        HelperDownloadPhase.DOWNLOADING -> Res.string.download_title_downloading
        HelperDownloadPhase.PAUSED -> Res.string.download_title_paused
        HelperDownloadPhase.VERIFYING -> Res.string.download_title_verifying
        HelperDownloadPhase.DONE -> Res.string.download_title_done
        HelperDownloadPhase.FAILED -> Res.string.download_title_failed
    },
)

@Composable
fun helperDownloadBody(ui: HelperDownloadUi): String = when (ui.phase) {
    HelperDownloadPhase.QUEUED -> stringResource(Res.string.download_body_queued)
    HelperDownloadPhase.DOWNLOADING -> stringResource(Res.string.download_body_downloading, mb(ui.downloadedBytes), mb(ui.totalBytes))
    HelperDownloadPhase.PAUSED -> stringResource(Res.string.download_body_paused, mb(ui.downloadedBytes), mb(ui.totalBytes))
    HelperDownloadPhase.VERIFYING -> stringResource(Res.string.download_body_verifying)
    HelperDownloadPhase.DONE -> stringResource(Res.string.download_body_done)
    HelperDownloadPhase.FAILED -> stringResource(Res.string.download_body_failed)
}

/**
 * The percent as a rolling number: each digit slides up as it changes (snaps under reduced motion). Decorative: the
 * progress semantics are on [HelperDownloadBar].
 */
@Composable
fun RollingPercent(percent: Int, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.headlineSmall, color: Color = MaterialTheme.colorScheme.onSurface) {
    val reduced = HopcrumbTheme.reducedMotion
    val digits = percent.coerceIn(0, 100).toString()
    Row(modifier.clearAndSetSemantics { }, verticalAlignment = Alignment.Bottom) {
        // Key each digit by its place from the right, so "9" → "10" rolls the tens in instead of shifting digits.
        digits.forEachIndexed { i, ch ->
            key(digits.length - i) {
            AnimatedContent(
                targetState = ch,
                transitionSpec = {
                    if (reduced) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        (slideInVertically(Motion.bouncyOffset) { it } + fadeIn(tween(Motion.SHORT))) togetherWith
                            (slideOutVertically(tween(Motion.SHORT)) { -it } + fadeOut(tween(Motion.SHORT)))
                    }
                },
                label = "percentDigit${digits.length - i}",
            ) { d -> Text(d.toString(), style = style, color = color) }
            }
        }
        Text("%", style = style, color = color)
    }
}

/**
 * The brand bar for one download with its progress semantics ("Helper download, 42 percent", polite live region).
 * Indeterminate while queued or verifying; still and dimmed while paused.
 */
@Composable
fun HelperDownloadBar(ui: HelperDownloadUi, modifier: Modifier = Modifier, tag: String? = null) {
    val percent = ui.percent
    val cd = stringResource(Res.string.download_progress_cd, (percent ?: 0).toString())
    val indeterminate = ui.phase == HelperDownloadPhase.QUEUED || ui.phase == HelperDownloadPhase.VERIFYING
    CrumbProgressBar(
        progress = if (indeterminate) null else (percent ?: 0) / 100f,
        running = ui.phase == HelperDownloadPhase.DOWNLOADING || indeterminate,
        modifier = modifier
            .clearAndSetSemantics {
                if (tag != null) testTag = tag
                contentDescription = cd
                liveRegion = LiveRegionMode.Polite
                progressBarRangeInfo = if (indeterminate) {
                    ProgressBarRangeInfo.Indeterminate
                } else {
                    ProgressBarRangeInfo((percent ?: 0) / 100f, 0f..1f)
                }
            },
    )
}

/**
 * The compact progress block used inside cards that already have a title (Settings helper card, O2 offer): rolling
 * percent + phase title on one line, the brand bar, and the MB line.
 */
@Composable
fun HelperDownloadProgress(ui: HelperDownloadUi, modifier: Modifier = Modifier, tagPrefix: String) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(
                helperDownloadTitle(ui),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f).testTag("${tagPrefix}_download_title"),
            )
            ui.percent?.let { RollingPercent(it, style = MaterialTheme.typography.titleLarge) }
        }
        HelperDownloadBar(ui, tag = "${tagPrefix}_download_progress")
        Text(
            helperDownloadBody(ui),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("${tagPrefix}_download_body"),
        )
    }
}

/**
 * Asks for the notification permission once, when the user starts the helper download, so its progress can show in
 * the notification shade (Android 13+). Not on iOS: its download progress is a system background-task banner that
 * needs no permission ([ModelDownloadSurface.needsNotificationPermission]). Never asks again after the system prompt
 * was shown once (`DeviceState.notificationsAsked`), and a refusal changes nothing in the app.
 */
class DownloadNotificationPrompt(
    private val scheduler: NotificationScheduler,
    private val deviceState: DeviceStateRepository,
    private val permissions: PermissionRequester,
    private val surface: ModelDownloadSurface? = null,
) {
    suspend fun askOnce() {
        if (surface?.needsNotificationPermission == false) return
        if (scheduler.permission.value != NotificationPermission.NOT_ASKED) return
        if (deviceState.state.first().notificationsAsked) return
        deviceState.update { it.copy(notificationsAsked = true) }
        runCatching { permissions.requestNotifications() }
    }
}
