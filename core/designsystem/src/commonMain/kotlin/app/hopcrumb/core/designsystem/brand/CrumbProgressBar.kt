package app.hopcrumb.core.designsystem.brand

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import app.hopcrumb.core.designsystem.theme.Palette
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Motion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * The brand progress bar: a rounded track filled with a Coral → Butter gradient, with a tilted Butter crumb riding
 * the head of the fill. While [running] the fill carries slow diagonal stripes, the head crumb hops in place, and two
 * small crumbs keep hopping along the fill from the start of the bar to the current progress, landing on the head
 * crumb and starting over. [progress] null = indeterminate: a short gradient segment glides along the track.
 *
 * Decorative: the caller gives the meaning in text (and a progress semantics node if needed). Under reduced motion the
 * fill snaps to each value and nothing loops.
 */
@Composable
fun CrumbProgressBar(
    progress: Float?,
    modifier: Modifier = Modifier,
    running: Boolean = true,
    height: Dp = 14.dp,
    startColor: Color = Palette.Coral,
    endColor: Color = HopcrumbTheme.extendedColors.crumb,
    trackColor: Color = HopcrumbTheme.extendedColors.cardBorder,
) {
    val reduced = HopcrumbTheme.reducedMotion
    val animated by animateFloatAsState(
        targetValue = (progress ?: 0f).coerceIn(0f, 1f),
        animationSpec = if (reduced) snap() else Motion.gentle(),
        label = "crumbProgress",
    )
    val loop = !reduced && (running || progress == null)
    // 0 → 1 forever; every moving part derives from this one clock. No clock at all while still (paused, reduced
    // motion), so nothing keeps requesting frames.
    val t = if (loop) {
        val clock by rememberInfiniteTransition(label = "crumbProgressLoop").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2_400, easing = LinearEasing), RepeatMode.Restart),
            label = "crumbProgressClock",
        )
        clock
    } else {
        0f
    }
    val dim = !running && progress != null
    val fillStart = if (dim) startColor.copy(alpha = 0.55f) else startColor
    val fillEnd = if (dim) endColor.copy(alpha = 0.55f) else endColor

    // Headroom above the bar for the hopping crumbs.
    Canvas(modifier.fillMaxWidth().height(height + 16.dp)) {
        val barH = height.toPx()
        val crumb = barH * 1.25f
        val top = size.height - barH - 1.dp.toPx()
        val radius = CornerRadius(barH / 2)
        val trackW = size.width
        drawRoundRect(trackColor, Offset(0f, top), Size(trackW, barH), radius)

        if (progress == null) {
            drawIndeterminate(t = if (loop) t else 0.35f, top = top, barH = barH, radius = radius, start = fillStart, end = fillEnd)
            return@Canvas
        }

        val fillW = (trackW * animated).coerceAtLeast(if (animated > 0f) barH else 0f)
        if (fillW > 0f) {
            val gradient = Brush.horizontalGradient(listOf(fillStart, fillEnd), startX = 0f, endX = trackW.coerceAtLeast(1f))
            drawRoundRect(gradient, Offset(0f, top), Size(fillW, barH), radius)
            if (loop && running) drawStripes(t, top, barH, fillW, radius)
        }

        // The crumb at the head: hops three times per loop while running, and tilts with the progress.
        val headX = (trackW * animated).coerceIn(crumb / 2, trackW - crumb / 2)
        val hop = if (loop && running) abs(sin(t * 2f * PI.toFloat() * 3f)) * barH * 0.55f else 0f
        val cy = top + barH / 2 - hop
        if (loop && running) {
            // Two crumbs half a loop apart, so one is always on its way.
            drawTravellingCrumb(t, headX, top, barH, endColor, shadow = startColor)
            drawTravellingCrumb((t + 0.5f) % 1f, headX, top, barH, endColor, shadow = startColor)
        }
        rotate(-10f + 20f * animated + hop / barH * 12f, pivot = Offset(headX, cy)) {
            drawRoundRect(
                color = endColor,
                topLeft = Offset(headX - crumb / 2, cy - crumb / 2),
                size = Size(crumb, crumb),
                cornerRadius = CornerRadius(crumb * 0.32f),
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.45f),
                topLeft = Offset(headX - crumb * 0.28f, cy - crumb * 0.3f),
                size = Size(crumb * 0.22f, crumb * 0.22f),
                cornerRadius = CornerRadius(crumb * 0.11f),
            )
        }
    }
}

private fun DrawScope.drawStripes(t: Float, top: Float, barH: Float, fillW: Float, radius: CornerRadius) {
    val clip = Path().apply {
        addRoundRect(RoundRect(0f, top, fillW, top + barH, radius))
    }
    val gap = barH * 1.4f
    val shift = t * gap * 2f
    clipPath(clip) {
        var x = -barH * 2 + shift % (gap * 2)
        while (x < fillW + barH) {
            val stripe = Path().apply {
                moveTo(x, top + barH)
                lineTo(x + gap * 0.55f, top + barH)
                lineTo(x + gap * 0.55f + barH, top)
                lineTo(x + barH, top)
                close()
            }
            drawPath(stripe, Color.White.copy(alpha = 0.18f))
            x += gap * 2
        }
    }
}

/**
 * One crumb on its way from the start of the bar to the head at [headX]: [p] (0–1) is how far along it is. It hops in
 * arcs (about one per three bar heights, so a long fill gets more hops), spins a little with each hop, casts a soft
 * shadow on the bar, fades in at the start and shrinks into the head crumb at the end.
 */
private fun DrawScope.drawTravellingCrumb(p: Float, headX: Float, top: Float, barH: Float, color: Color, shadow: Color) {
    val start = barH * 0.5f
    val distance = headX - start
    if (distance < barH * 1.5f) return // too little fill to travel along yet
    val hops = (distance / (barH * 3f)).toInt().coerceIn(1, 12)
    val x = start + distance * p
    val hopPhase = (p * hops) % 1f
    val lift = sin(hopPhase * PI.toFloat()) * barH * 0.85f
    val cy = top + barH * 0.5f - lift
    val alpha = when {
        p < 0.08f -> p / 0.08f
        p > 0.9f -> (1f - p) / 0.1f
        else -> 1f
    }.coerceIn(0f, 1f)
    val s = barH * 0.62f * (if (p > 0.9f) 0.6f + 0.4f * (1f - p) / 0.1f else 1f)
    // The shadow tightens as the crumb comes down.
    val shadowW = s * (1f - 0.4f * lift / (barH * 0.85f))
    drawOval(
        color = shadow.copy(alpha = 0.25f * alpha),
        topLeft = Offset(x - shadowW / 2, top + barH * 0.5f - barH * 0.12f),
        size = Size(shadowW, barH * 0.24f),
    )
    rotate(-15f + 30f * hopPhase, pivot = Offset(x, cy)) {
        drawRoundRect(
            color = color.copy(alpha = alpha),
            topLeft = Offset(x - s / 2, cy - s / 2),
            size = Size(s, s),
            cornerRadius = CornerRadius(s * 0.3f),
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.5f * alpha),
            topLeft = Offset(x - s * 0.25f, cy - s * 0.28f),
            size = Size(s * 0.22f, s * 0.22f),
            cornerRadius = CornerRadius(s * 0.11f),
        )
    }
}

private fun DrawScope.drawIndeterminate(t: Float, top: Float, barH: Float, radius: CornerRadius, start: Color, end: Color) {
    val w = size.width
    val seg = w * 0.32f
    // Ease in and out across the track, then glide back: a calm back-and-forth, not a spinner.
    val phase = if (t < 0.5f) t * 2f else (1f - t) * 2f
    val eased = phase * phase * (3 - 2 * phase)
    val x = (w - seg) * eased
    val brush = Brush.horizontalGradient(listOf(start, end), startX = x, endX = x + seg)
    drawRoundRect(brush, Offset(x, top), Size(seg, barH), radius)
}
