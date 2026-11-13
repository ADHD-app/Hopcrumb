package app.hopcrumb.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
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
import app.hopcrumb.core.designsystem.theme.Motion
import app.hopcrumb.core.designsystem.theme.Sizes
import org.jetbrains.compose.resources.stringResource
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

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
 * At zero it counts up in the same colours; the digits get a "+" and the arc grows again (AC-F6-6).
 *
 * Look: a sweep gradient from `extendedColors.timerRing` to `timerRingEnd` along the arc, round caps, a soft glowing
 * butter crumb riding the head of the arc, and a quiet card-coloured face behind Fredoka digits. Progress is animated
 * continuously between the once-a-second ticks (linear, so the ring glides) and with a short eased move for bigger
 * changes (+2 / +5 min, a new step), so it never jumps. Under reduced motion it snaps.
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
    val reduced = HopcrumbTheme.reducedMotion
    // Unwrapped progress: 1 = full, 0 = time's up, negative = overtime (drawn as the arc growing again each lap).
    // Animating this one number (not remaining and total separately) keeps the ring continuous when either changes.
    val target = remainingSeconds.toFloat() / total
    val progress = remember { Animatable(target) }
    LaunchedEffect(target, reduced) {
        when {
            reduced -> progress.snapTo(target)
            // A tick moves the ring by one second of its lap: glide linearly until the next tick.
            abs(target - progress.value) * total <= 2.5f -> progress.animateTo(target, tween(1_000, easing = LinearEasing))
            else -> progress.animateTo(target, tween(Motion.LONG + 180, easing = Motion.EmphasizedDecelerate))
        }
    }

    val ext = HopcrumbTheme.extendedColors
    val ringColor = ext.timerRing
    val ringEnd = ext.timerRingEnd
    val trackColor = ext.timerTrack
    val crumbColor = ext.crumb
    val faceColor = ext.card
    val faceBorder = ext.cardBorder
    val haloColor = MaterialTheme.colorScheme.background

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
                drawTimerRing(
                    progress = progress.value,
                    stroke = strokePx,
                    track = trackColor,
                    ring = ringColor,
                    ringEnd = ringEnd,
                    crumb = crumbColor,
                    face = faceColor,
                    faceBorder = faceBorder,
                    halo = haloColor,
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (showDigits) {
                    Text(
                        text = timerDigits(remainingSeconds),
                        // Tabular figures: the digits do not wobble as they change.
                        style = HopcrumbTheme.timerDigits.copy(fontFeatureSettings = "tnum"),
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

/** Fraction of the ring that is drawn for an unwrapped [progress] (see [TimerRing]). */
internal fun ringSweepFraction(progress: Float): Float =
    if (progress >= 0f) progress.coerceAtMost(1f) else (-progress) % 1f

private fun DrawScope.drawTimerRing(
    progress: Float,
    stroke: Float,
    track: Color,
    ring: Color,
    ringEnd: Color,
    crumb: Color,
    face: Color,
    faceBorder: Color,
    halo: Color,
) {
    val c = center
    // Leave room for the crumb's glow at the head, which reaches a little past the stroke.
    val r = size.minDimension / 2f - stroke * 0.95f
    val arcTopLeft = Offset(c.x - r, c.y - r)
    val arcSize = Size(r * 2, r * 2)

    // Quiet face behind the digits.
    val faceR = r - stroke / 2f - stroke * 0.55f
    drawCircle(face, radius = faceR, center = c)
    drawCircle(faceBorder, radius = faceR, center = c, style = Stroke(width = 1.dp.toPx()))

    drawCircle(track, radius = r, center = c, style = Stroke(width = stroke))

    val sweep = 360f * ringSweepFraction(progress)
    // Angular size of a round cap, so the gradient starts behind the start cap instead of wrapping into it.
    val capDeg = ((stroke / 2f) / r * 180f / PI).toFloat()
    rotate(-90f - capDeg, pivot = c) {
        val end = ((sweep + 2 * capDeg) / 360f).coerceIn(0.01f, 1f)
        val brush = if (end >= 0.999f) {
            Brush.sweepGradient(0f to ring, 1f to ringEnd, center = c)
        } else {
            Brush.sweepGradient(0f to ring, end to ringEnd, 1f to ringEnd, center = c)
        }
        drawArc(
            brush = brush,
            startAngle = capDeg,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }

    // The butter crumb at the head of the arc, with a soft glow and a thin halo that keeps it apart from the ring.
    val theta = ((-90f + sweep) * PI / 180f).toFloat()
    val head = Offset(c.x + r * cos(theta), c.y + r * sin(theta))
    val glowR = stroke * 0.95f
    drawCircle(
        brush = Brush.radialGradient(
            0f to crumb.copy(alpha = 0.6f),
            0.55f to crumb.copy(alpha = 0.25f),
            1f to crumb.copy(alpha = 0f),
            center = head,
            radius = glowR,
        ),
        radius = glowR,
        center = head,
    )
    val s = stroke * 0.62f
    rotate(-90f + sweep + 45f, pivot = head) {
        val haloS = s + 3.dp.toPx()
        drawRoundRect(
            color = halo,
            topLeft = Offset(head.x - haloS / 2, head.y - haloS / 2),
            size = Size(haloS, haloS),
            cornerRadius = CornerRadius(haloS * 0.32f),
        )
        drawRoundRect(
            color = crumb,
            topLeft = Offset(head.x - s / 2, head.y - s / 2),
            size = Size(s, s),
            cornerRadius = CornerRadius(s * 0.3f),
        )
    }
}
