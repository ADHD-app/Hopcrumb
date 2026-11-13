package app.hopcrumb.core.designsystem.brand

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Motion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Shrinks a pressable element a little while it is pressed and springs it back on release.
 * Pass the same [interactionSource] to the clickable/button. No-op under reduced motion.
 */
fun Modifier.pressScale(interactionSource: MutableInteractionSource, pressedScale: Float = 0.96f): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val reduced = HopcrumbTheme.reducedMotion
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduced) pressedScale else 1f,
        animationSpec = Motion.bouncy(),
        label = "pressScale",
    )
    graphicsLayer { scaleX = scale; scaleY = scale }
}

/**
 * Fades and slides an element up when it first appears, delayed by [index] × [Motion.STAGGER] so lists cascade in.
 * Runs once per composition; instant under reduced motion.
 */
fun Modifier.enterStagger(index: Int = 0, offsetY: Dp = 18.dp, maxStaggered: Int = 8): Modifier = composed {
    val reduced = HopcrumbTheme.reducedMotion
    val progress = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!reduced) {
            progress.animateTo(
                1f,
                tween(
                    durationMillis = Motion.LONG,
                    delayMillis = index.coerceAtMost(maxStaggered) * Motion.STAGGER,
                    easing = Motion.EmphasizedDecelerate,
                ),
            )
        }
    }
    graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = (1f - p) * offsetY.toPx()
    }
}

/** One confetti piece: a rounded crumb or a dot. */
private class Piece(
    val angle: Float,
    val speed: Float,
    val size: Float,
    val spin: Float,
    val color: Color,
    val square: Boolean,
)

/**
 * A one-shot burst of brand-coloured crumbs from the top centre of the box. Decorative only (no semantics).
 * Shows nothing under reduced motion. Re-runs when [trigger] changes.
 */
@Composable
fun ConfettiBurst(
    trigger: Any,
    modifier: Modifier = Modifier,
    pieces: Int = 42,
    durationMs: Int = 1400,
    origin: Offset = Offset(0.5f, 0.35f),
) {
    if (HopcrumbTheme.reducedMotion) return
    val colors = HopcrumbTheme.extendedColors.confetti
    val parts = remember(trigger) {
        val rnd = Random(trigger.hashCode())
        List(pieces) {
            Piece(
                angle = (rnd.nextFloat() * 2f * PI).toFloat(),
                speed = 0.45f + rnd.nextFloat() * 0.75f,
                size = 7f + rnd.nextFloat() * 9f,
                spin = (rnd.nextFloat() - 0.5f) * 720f,
                color = colors[rnd.nextInt(colors.size)],
                square = rnd.nextBoolean(),
            )
        }
    }
    val t = remember(trigger) { Animatable(0f) }
    LaunchedEffect(trigger) { t.animateTo(1f, tween(durationMs, easing = LinearEasing)) }
    Canvas(modifier.fillMaxSize()) {
        val p = t.value
        if (p >= 1f) return@Canvas
        val o = Offset(size.width * origin.x, size.height * origin.y)
        val reach = size.minDimension * 0.75f
        val gravity = size.height * 0.9f
        val alpha = if (p < 0.7f) 1f else (1f - (p - 0.7f) / 0.3f)
        val density = density
        parts.forEach { pc ->
            val ease = 1f - (1f - p) * (1f - p)
            val x = o.x + cos(pc.angle) * pc.speed * reach * ease
            val y = o.y + sin(pc.angle) * pc.speed * reach * ease + gravity * p * p * 0.6f
            val s = pc.size * density
            rotate(pc.spin * p, pivot = Offset(x, y)) {
                if (pc.square) {
                    drawRoundRect(
                        color = pc.color.copy(alpha = alpha),
                        topLeft = Offset(x - s / 2, y - s / 2),
                        size = Size(s, s),
                        cornerRadius = CornerRadius(s / 3.5f),
                    )
                } else {
                    drawCircle(pc.color.copy(alpha = alpha), s / 2.4f, Offset(x, y))
                }
            }
        }
    }
}

/** Above this many crumbs, [CrumbTrail] draws a progress pill instead of single crumbs. */
private const val MaxCrumbs = 5

/**
 * The brand motif: rounded crumbs rising left to right, joined by dotted hop arcs. [filled] of [total]
 * crumbs are drawn in Butter; the rest as outlines. With more than 5 crumbs it becomes a Butter progress pill with a
 * crumb at its head. Decorative; pair it with text for the meaning.
 */
@Composable
fun CrumbTrail(
    modifier: Modifier = Modifier,
    filled: Int = 3,
    total: Int = 3,
    color: Color = HopcrumbTheme.extendedColors.crumb,
    emptyColor: Color = HopcrumbTheme.extendedColors.cardBorder,
    showArcs: Boolean = true,
) {
    val animated by animateFloatAsState(
        targetValue = filled.toFloat(),
        animationSpec = if (HopcrumbTheme.reducedMotion) androidx.compose.animation.core.snap() else Motion.bouncy(),
        label = "crumbs",
    )
    Canvas(modifier) {
        val n = total.coerceAtLeast(1)
        if (n > MaxCrumbs) {
            // Long lists: a rounded track filled in Butter, with a tilted crumb riding the head.
            val h = (size.height * 0.34f).coerceAtMost(8.dp.toPx())
            val crumb = (h * 2.1f).coerceAtMost(size.height)
            val top = size.height - crumb / 2 - h / 2
            val trackW = size.width - crumb / 2
            drawRoundRect(emptyColor, Offset(0f, top), Size(trackW, h), CornerRadius(h / 2))
            val frac = (animated / n).coerceIn(0f, 1f)
            if (frac > 0f) {
                drawRoundRect(color, Offset(0f, top), Size(trackW * frac, h), CornerRadius(h / 2))
            }
            val cx = (trackW * frac).coerceAtLeast(crumb / 2)
            val cy = top + h / 2
            rotate(-8f + 16f * frac, pivot = Offset(cx, cy)) {
                drawRoundRect(color, Offset(cx - crumb / 2, cy - crumb / 2), Size(crumb, crumb), CornerRadius(crumb * 0.3f))
            }
            return@Canvas
        }
        val gap = size.width / (n * 1.6f)
        val base = gap * 0.9f
        val rise = (size.height - base) / (n - 1).coerceAtLeast(1)
        val dash = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 5.dp.toPx()))
        for (i in 0 until n) {
            val sz = base * (0.82f + 0.09f * i)
            val x = i * (size.width - sz) / (n - 1).coerceAtLeast(1)
            val y = size.height - sz - i * rise
            val fillT = (animated - i).coerceIn(0f, 1f)
            val rot = if (i % 2 == 0) -8f else 7f
            if (showArcs && i < n - 1) {
                val nx = (i + 1) * (size.width - sz) / (n - 1).coerceAtLeast(1)
                val ny = size.height - sz - (i + 1) * rise
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(x + sz * 0.8f, y)
                    quadraticTo((x + nx) / 2 + sz / 2, minOf(y, ny) - rise * 0.9f, nx + sz * 0.2f, ny)
                }
                drawPath(path, emptyColor, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, pathEffect = dash))
            }
            rotate(rot, pivot = Offset(x + sz / 2, y + sz / 2)) {
                drawRoundRect(
                    color = emptyColor,
                    topLeft = Offset(x, y),
                    size = Size(sz, sz),
                    cornerRadius = CornerRadius(sz * 0.3f),
                    style = Stroke(2.dp.toPx()),
                )
                if (fillT > 0f) {
                    val fs = sz * fillT
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x + (sz - fs) / 2, y + (sz - fs) / 2),
                        size = Size(fs, fs),
                        cornerRadius = CornerRadius(fs * 0.3f),
                    )
                }
            }
        }
    }
}

/**
 * Brand backdrop: the hero gradient with a few butter and peach crumbs drifting slowly. The drift is very slow and
 * small (it is not beside reading text in a way that pulls the eye), and it stops under reduced motion.
 */
@Composable
fun BrandBackdrop(
    modifier: Modifier = Modifier,
    drifting: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val ext = HopcrumbTheme.extendedColors
    val reduced = HopcrumbTheme.reducedMotion
    val transition = rememberInfiniteTransition(label = "backdrop")
    val phase by if (drifting && !reduced) {
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(14_000, easing = LinearEasing), RepeatMode.Reverse),
            label = "drift",
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(0.5f) }
    }
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(ext.heroBrush)
            // Kept below the status bar area; solid tints in dark (translucent butter turns olive on navy).
            val specks = if (ext.isDark) {
                listOf(
                    Triple(0.12f, 0.22f, ext.crumb.copy(alpha = 0.9f)),
                    Triple(0.86f, 0.24f, ext.confetti[0].copy(alpha = 0.75f)),
                    Triple(0.78f, 0.46f, ext.crumb.copy(alpha = 0.8f)),
                    Triple(0.08f, 0.58f, ext.confetti[2].copy(alpha = 0.7f)),
                    Triple(0.92f, 0.74f, ext.crumb.copy(alpha = 0.7f)),
                )
            } else {
                listOf(
                    Triple(0.12f, 0.22f, ext.crumb),
                    Triple(0.86f, 0.24f, ext.heroWash),
                    Triple(0.78f, 0.46f, ext.crumb.copy(alpha = 0.6f)),
                    Triple(0.08f, 0.58f, ext.confetti[2].copy(alpha = 0.55f)),
                    Triple(0.92f, 0.74f, ext.crumb.copy(alpha = 0.45f)),
                )
            }
            specks.forEachIndexed { i, (fx, fy, c) ->
                val s = (10 + i * 4).dp.toPx()
                val dy = sin((phase * 2 * PI + i).toFloat()) * 10.dp.toPx()
                val dx = cos((phase * 2 * PI + i * 1.7f).toFloat()) * 6.dp.toPx()
                val cx = size.width * fx + dx
                val cy = size.height * fy + dy
                rotate(phase * 40f * (if (i % 2 == 0) 1 else -1) + i * 12f, pivot = Offset(cx, cy)) {
                    drawRoundRect(c, Offset(cx - s / 2, cy - s / 2), Size(s, s), CornerRadius(s * 0.3f))
                }
            }
        }
        content()
    }
}
