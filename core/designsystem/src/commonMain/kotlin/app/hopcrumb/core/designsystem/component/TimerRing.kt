package app.hopcrumb.core.designsystem.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.icon.HopcrumbIcons
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.timer_action_pause
import app.hopcrumb.core.designsystem.resources.timer_action_resume
import app.hopcrumb.core.designsystem.resources.timer_announce_half
import app.hopcrumb.core.designsystem.resources.timer_announce_one_minute
import app.hopcrumb.core.designsystem.resources.timer_announce_start
import app.hopcrumb.core.designsystem.resources.timer_announce_zero
import app.hopcrumb.core.designsystem.resources.timer_cd_overtime
import app.hopcrumb.core.designsystem.resources.timer_cd_paused
import app.hopcrumb.core.designsystem.resources.timer_cd_remaining
import app.hopcrumb.core.designsystem.resources.timer_cd_remaining_under_minute
import app.hopcrumb.core.designsystem.resources.timer_paused
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Sizes
import org.jetbrains.compose.resources.stringResource

/** "mm:ss" for a non-negative number of seconds; minutes are not capped at 59 ("75:00"). */
fun formatMmSs(seconds: Int): String {
    val s = if (seconds < 0) -seconds else seconds
    val mm = s / 60
    val ss = s % 60
    return "${mm.toString().padStart(2, '0')}:${ss.toString().padStart(2, '0')}"
}

/** Timer digits as shown: overtime gets a "+" (colour is never the only signal, plan §7.1). */
fun timerDigits(remainingSeconds: Int): String =
    if (remainingSeconds < 0) "+" + formatMmSs(-remainingSeconds) else formatMmSs(remainingSeconds)

/** Milestones the ring announces (plan §7.1: start, halfway, 1 minute left, zero; never every second). */
enum class TimerMilestone { START, HALF, ONE_MINUTE, ZERO, NONE }

fun timerMilestone(totalSeconds: Int, remainingSeconds: Int): TimerMilestone = when {
    remainingSeconds <= 0 -> TimerMilestone.ZERO
    remainingSeconds <= 60 && totalSeconds > 120 -> TimerMilestone.ONE_MINUTE
    remainingSeconds <= totalSeconds / 2 -> TimerMilestone.HALF
    remainingSeconds >= totalSeconds - 2 -> TimerMilestone.START
    else -> TimerMilestone.NONE
}

/**
 * Visual focus timer (F6, plan §8.2): a ring that empties as time passes, with optional mm:ss digits.
 * At zero it counts up in the same colour; the digits get a "+" and the arc grows again (AC-F6-6).
 * The ring animates smoothly between ticks unless reduced motion is on (then it jumps).
 *
 * The state is data: [remainingSeconds] comes from `TimerState` (negative = overtime). Tap toggles pause.
 * Accessibility: one node with a text alternative ("4 of 10 minutes left"), a pause/resume click label, and a polite
 * live region that speaks only at the milestones.
 */
@Composable
fun TimerRing(
    totalSeconds: Int,
    remainingSeconds: Int,
    running: Boolean,
    showDigits: Boolean,
    onToggle: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val total = totalSeconds.coerceAtLeast(1)
    val overtime = remainingSeconds < 0
    val fraction = if (overtime) ((-remainingSeconds) % total) / total.toFloat()
    else remainingSeconds.coerceIn(0, total) / total.toFloat()
    val reduced = HopcrumbTheme.reducedMotion
    val animated by animateFloatAsState(
        targetValue = fraction,
        animationSpec = if (reduced) snap() else tween(durationMillis = 900, easing = LinearEasing),
        label = "timerRing",
    )
    val ringColor = HopcrumbTheme.extendedColors.timerRing
    val trackColor = HopcrumbTheme.extendedColors.timerTrack

    val totalMinutes = ((total + 59) / 60).toString()
    val description = when {
        !running && !overtime -> stringResource(Res.string.timer_cd_paused) + " " +
            stringResource(Res.string.timer_cd_remaining, ((remainingSeconds + 59) / 60).toString(), totalMinutes)
        overtime -> stringResource(Res.string.timer_cd_overtime, formatMmSs(-remainingSeconds))
        remainingSeconds < 60 -> stringResource(Res.string.timer_cd_remaining_under_minute, totalMinutes)
        else -> stringResource(Res.string.timer_cd_remaining, ((remainingSeconds + 59) / 60).toString(), totalMinutes)
    }
    val pauseLabel = stringResource(if (running) Res.string.timer_action_pause else Res.string.timer_action_resume)
    val milestoneText = when (if (running) timerMilestone(total, remainingSeconds) else TimerMilestone.NONE) {
        TimerMilestone.START -> stringResource(Res.string.timer_announce_start, totalMinutes)
        TimerMilestone.HALF -> stringResource(Res.string.timer_announce_half)
        TimerMilestone.ONE_MINUTE -> stringResource(Res.string.timer_announce_one_minute)
        TimerMilestone.ZERO -> stringResource(Res.string.timer_announce_zero)
        TimerMilestone.NONE -> ""
    }

    BoxWithConstraints(
        modifier = modifier.widthIn(max = Sizes.timerRing).aspectRatio(1f),
        contentAlignment = Alignment.Center,
    ) {
        val strokePx = with(LocalDensity.current) { Sizes.timerStroke.toPx() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .then(if (onToggle != null) Modifier.clickable(onClick = onToggle) else Modifier)
                .clearAndSetSemantics {
                    contentDescription = description
                    if (onToggle != null) {
                        role = Role.Button
                        onClick(label = pauseLabel) { onToggle(); true }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val inset = strokePx / 2
                val arcSize = Size(size.width - strokePx, size.height - strokePx)
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx),
                )
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = 360f * animated,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (showDigits) {
                    Text(
                        text = timerDigits(remainingSeconds),
                        style = HopcrumbTheme.timerDigits,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (!running) {
                    Icon(
                        HopcrumbIcons.Play,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp),
                    )
                    Text(
                        text = stringResource(Res.string.timer_paused),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        // Milestone announcer: invisible, polite live region; its text changes only at the milestones.
        Box(
            Modifier.size(1.dp).semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = milestoneText
            },
        )
    }
}
