package app.hopcrumb.core.designsystem.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.unit.IntOffset

/**
 * Motion tokens. Hopcrumb moves like a small bird: quick, springy, then still. Every animation reads
 * [HopcrumbTheme.reducedMotion] and snaps instead when it is on (plan §7.1). Nothing loops forever beside text the
 * user must read (branding/mascot/README §3).
 */
object Motion {
    /** Fast feedback (press, toggle). */
    const val SHORT = 160
    /** Most transitions (content swaps, sheets, list items). */
    const val MEDIUM = 320
    /** Screen-level and hero moves. */
    const val LONG = 520
    /** Delay between staggered list items. */
    const val STAGGER = 55

    /** Material "emphasized" curves. */
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    /** A small overshoot, like a hop landing. */
    val Hop = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)

    fun <T> bouncy(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)
    fun <T> gentle(): FiniteAnimationSpec<T> = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
    fun <T> snappy(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium)

    val bouncyOffset = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow, visibilityThreshold = IntOffset(1, 1))
}

/** [spec] when motion is allowed, an instant snap under reduced motion. */
@Composable
@ReadOnlyComposable
fun <T> motionSpec(spec: FiniteAnimationSpec<T>): FiniteAnimationSpec<T> =
    if (HopcrumbTheme.reducedMotion) snap() else spec

/** A tween of [durationMs] that snaps under reduced motion. */
@Composable
@ReadOnlyComposable
fun <T> motionTween(durationMs: Int = Motion.MEDIUM, delayMs: Int = 0, easing: androidx.compose.animation.core.Easing = Motion.Standard): FiniteAnimationSpec<T> =
    if (HopcrumbTheme.reducedMotion) snap() else tween(durationMs, delayMs, easing)
