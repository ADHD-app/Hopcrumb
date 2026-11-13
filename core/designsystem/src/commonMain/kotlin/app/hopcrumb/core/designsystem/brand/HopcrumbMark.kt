package app.hopcrumb.core.designsystem.brand

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import app.hopcrumb.core.designsystem.theme.HopcrumbTheme
import app.hopcrumb.core.designsystem.theme.Motion
import app.hopcrumb.core.designsystem.theme.Palette

/** Aspect ratio of the mark's view box (branding/logo/mark.svg: 830 × 530). */
const val MarkAspect: Float = 830f / 530f

/**
 * The Hopcrumb bird and its three rising crumbs, drawn from the geometry of `branding/logo/mark.svg`.
 * Decorative: no content description.
 *
 * @param animateIn the crumbs pop in one after another and the bird drops in (skipped under reduced motion).
 * @param monochrome draws the silhouette in [tint] (no belly, wing or eye), like `android-monochrome.svg`.
 */
@Composable
fun HopcrumbMark(
    modifier: Modifier = Modifier,
    animateIn: Boolean = false,
    monochrome: Boolean = false,
    tint: Color = Palette.Ink,
) {
    val reduced = HopcrumbTheme.reducedMotion
    val start = if (animateIn && !reduced) 0f else 1f
    val bird = remember { Animatable(start) }
    val crumbs = remember { List(3) { Animatable(start) } }
    LaunchedEffect(animateIn, reduced) {
        if (!animateIn || reduced) return@LaunchedEffect
        bird.animateTo(1f, tween(420, easing = Motion.Hop))
        crumbs.forEach { it.animateTo(1f, tween(220, easing = Motion.Hop)) }
    }
    Canvas(modifier.aspectRatio(MarkAspect)) {
        val s = size.width / 830f
        scale(s, s, pivot = Offset.Zero) {
            translate(-120f, -250f) {
                drawMark(
                    birdT = bird.value,
                    crumbT = crumbs.map { it.value },
                    mono = if (monochrome) tint else null,
                )
            }
        }
    }
}

private val CrumbSpecs = listOf(
    // x, y, size, radius, rotation
    floatArrayOf(610f, 700f, 70f, 20f, -12f),
    floatArrayOf(735f, 612f, 78f, 22f, 8f),
    floatArrayOf(852f, 516f, 86f, 24f, -6f),
)

private fun DrawScope.drawMark(birdT: Float, crumbT: List<Float>, mono: Color?) {
    val butter = mono ?: Palette.Butter
    val coral = mono ?: Palette.Coral
    val coralDark = mono ?: Palette.CoralDark
    val peach = mono ?: Palette.Peach

    CrumbSpecs.forEachIndexed { i, (x, y, w, r, deg) ->
        val t = crumbT[i]
        if (t <= 0f) return@forEachIndexed
        val cx = x + w / 2f
        val cy = y + w / 2f
        rotate(deg, pivot = Offset(cx, cy)) {
            scale(t, t, pivot = Offset(cx, cy)) {
                drawRoundRect(butter, Offset(x, y), Size(w, w), CornerRadius(r, r))
            }
        }
    }

    if (birdT <= 0f) return
    val drop = (1f - birdT) * -120f
    translate(0f, drop) {
        scale(0.6f + 0.4f * birdT, 0.6f + 0.4f * birdT, pivot = Offset(400f, 670f)) {
            // Tail
            val tail = Path().apply { moveTo(236f, 418f); lineTo(132f, 356f); lineTo(170f, 488f); close() }
            drawPath(tail, coralDark, style = Fill)
            drawPath(tail, coralDark, style = Stroke(10f, join = StrokeJoin.Round))
            // Legs (behind the body)
            drawLine(butter, Offset(370f, 664f), Offset(356f, 720f), 20f, StrokeCap.Round)
            drawLine(butter, Offset(440f, 664f), Offset(452f, 720f), 20f, StrokeCap.Round)
            // Body + belly
            drawCircle(coral, 200f, Offset(400f, 470f))
            if (mono == null) {
                val body = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(400f, 470f), 200f)) }
                clipPath(body) {
                    drawOval(peach, Offset(465f - 150f, 575f - 100f), Size(300f, 200f))
                }
                // Wing
                rotate(-24f, pivot = Offset(318f, 492f)) {
                    drawOval(coralDark, Offset(318f - 92f, 492f - 58f), Size(184f, 116f))
                }
                // Eye
                drawCircle(Palette.Ink, 27f, Offset(482f, 405f))
                drawCircle(Color.White, 9f, Offset(491f, 396f))
            }
            // Beak
            val beak = Path().apply { moveTo(594f, 432f); lineTo(668f, 462f); lineTo(594f, 492f); close() }
            drawPath(beak, butter, style = Fill)
            drawPath(beak, butter, style = Stroke(14f, join = StrokeJoin.Round))
        }
    }
}
