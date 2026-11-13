package app.hopcrumb.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import app.hopcrumb.core.domain.model.ThemeMode

/**
 * `true` when the system asks for no motion (Android: animator duration scale 0; iOS: Reduce Motion).
 * Every animation in the app checks it (plan §7.1: "no motion when system animations are off").
 * Tests and previews can override it with `CompositionLocalProvider(LocalReducedMotion provides true)`.
 */
val LocalReducedMotion = staticCompositionLocalOf { false }

internal val LocalTimerDigits = staticCompositionLocalOf { TextStyle.Default }

/** Reads the platform's reduced-motion setting. */
@Composable
internal expect fun systemReducedMotion(): Boolean

/**
 * App theme: Material 3 with the Hopcrumb brand palette (Ink, Coral, Butter, Cream), Fredoka + Nunito, rounded
 * shapes, the extended colours and the reduced-motion flag. Light and dark; `ThemeMode.SYSTEM` follows the system.
 *
 * @param reducedMotion override for tests and previews; `null` reads the system setting.
 */
@Composable
fun HopcrumbTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    reducedMotion: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val motionOff = reducedMotion ?: systemReducedMotion()
    CompositionLocalProvider(
        LocalHopcrumbExtendedColors provides if (dark) DarkExtendedColors else LightExtendedColors,
        LocalReducedMotion provides motionOff,
        LocalTimerDigits provides timerDigitsStyle(),
    ) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = hopcrumbTypography(),
            shapes = HopcrumbShapes,
            content = content,
        )
    }
}

/** Accessors for the parts of the theme Material 3 does not hold. */
object HopcrumbTheme {
    val extendedColors: HopcrumbExtendedColors
        @Composable @ReadOnlyComposable get() = LocalHopcrumbExtendedColors.current

    val reducedMotion: Boolean
        @Composable @ReadOnlyComposable get() = LocalReducedMotion.current

    val timerDigits: TextStyle
        @Composable @ReadOnlyComposable get() = LocalTimerDigits.current
}
