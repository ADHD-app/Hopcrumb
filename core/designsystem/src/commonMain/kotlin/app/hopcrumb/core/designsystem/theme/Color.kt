package app.hopcrumb.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/*
 * Palette: calm, low-stimulation, high contrast (plan §7.1).
 * - Warm paper background, a muted teal as the only accent, slate secondary, soft amber tertiary.
 * - Body text ≥ 4.5:1 against every surface; outlines, icons and the timer ring ≥ 3:1.
 * - Red (`error`) is reserved for destructive buttons. Nothing about progress, time or skipping is ever red.
 */
internal object Palette {
    // Light
    val Teal40 = Color(0xFF2B6A64) // 6.1:1 on Paper98
    val Teal90 = Color(0xFFCDE9E4)
    val Teal10 = Color(0xFF062B28)
    val Slate40 = Color(0xFF4C5A70)
    val Slate90 = Color(0xFFDCE3F0)
    val Slate10 = Color(0xFF0E1B2C)
    val Amber40 = Color(0xFF725616)
    val Amber90 = Color(0xFFF7E3B8)
    val Amber10 = Color(0xFF261A00)
    val Paper98 = Color(0xFFF8F6F1)
    val Paper96 = Color(0xFFF2EFE9)
    val Paper94 = Color(0xFFEDEAE3)
    val Paper92 = Color(0xFFE7E4DD)
    val Paper90 = Color(0xFFE1DED6)
    val Ink10 = Color(0xFF1C1C1A)
    val Ink30 = Color(0xFF464540) // 8.9:1 on Paper98
    val Ink50 = Color(0xFF75736B) // 4.6:1 on Paper98 (outline, ≥ 3:1)
    val Ink80 = Color(0xFFCBC7BD)
    val Red40 = Color(0xFFAD2B22)

    // Dark
    val Teal80 = Color(0xFF93D3C9)
    val Teal20 = Color(0xFF003732)
    val Teal30 = Color(0xFF1C4F49)
    val Slate80 = Color(0xFFBAC7DE)
    val Slate20 = Color(0xFF243142)
    val Slate30 = Color(0xFF3A4759)
    val Amber80 = Color(0xFFE6C47A)
    val Amber20 = Color(0xFF3F2E00)
    val Amber30 = Color(0xFF5A4300)
    val Night6 = Color(0xFF121413)
    val Night10 = Color(0xFF1A1C1B)
    val Night12 = Color(0xFF1E201F)
    val Night17 = Color(0xFF292B29)
    val Night22 = Color(0xFF333634)
    val Night24 = Color(0xFF383B39)
    val Fog90 = Color(0xFFE4E2DD) // 13:1 on Night6
    val Fog80 = Color(0xFFC8C6BE) // 10:1 on Night6
    val Fog60 = Color(0xFF928F87) // 5.6:1 on Night6
    val Fog30 = Color(0xFF474641)
    val Red80 = Color(0xFFF2B8B2)
    val Red20 = Color(0xFF601410)
}

internal val LightColors: ColorScheme = lightColorScheme(
    primary = Palette.Teal40,
    onPrimary = Color.White,
    primaryContainer = Palette.Teal90,
    onPrimaryContainer = Palette.Teal10,
    secondary = Palette.Slate40,
    onSecondary = Color.White,
    secondaryContainer = Palette.Slate90,
    onSecondaryContainer = Palette.Slate10,
    tertiary = Palette.Amber40,
    onTertiary = Color.White,
    tertiaryContainer = Palette.Amber90,
    onTertiaryContainer = Palette.Amber10,
    background = Palette.Paper98,
    onBackground = Palette.Ink10,
    surface = Palette.Paper98,
    onSurface = Palette.Ink10,
    surfaceVariant = Palette.Paper92,
    onSurfaceVariant = Palette.Ink30,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Palette.Paper96,
    surfaceContainer = Palette.Paper94,
    surfaceContainerHigh = Palette.Paper92,
    surfaceContainerHighest = Palette.Paper90,
    outline = Palette.Ink50,
    outlineVariant = Palette.Ink80,
    error = Palette.Red40,
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD5),
    onErrorContainer = Color(0xFF410001),
    inverseSurface = Color(0xFF31302D),
    inverseOnSurface = Color(0xFFF3F0EA),
    inversePrimary = Palette.Teal80,
    scrim = Color.Black,
)

internal val DarkColors: ColorScheme = darkColorScheme(
    primary = Palette.Teal80,
    onPrimary = Palette.Teal20,
    primaryContainer = Palette.Teal30,
    onPrimaryContainer = Palette.Teal90,
    secondary = Palette.Slate80,
    onSecondary = Palette.Slate20,
    secondaryContainer = Palette.Slate30,
    onSecondaryContainer = Palette.Slate90,
    tertiary = Palette.Amber80,
    onTertiary = Palette.Amber20,
    tertiaryContainer = Palette.Amber30,
    onTertiaryContainer = Palette.Amber90,
    background = Palette.Night6,
    onBackground = Palette.Fog90,
    surface = Palette.Night6,
    onSurface = Palette.Fog90,
    surfaceVariant = Palette.Night22,
    onSurfaceVariant = Palette.Fog80,
    surfaceContainerLowest = Color(0xFF0D0F0E),
    surfaceContainerLow = Palette.Night10,
    surfaceContainer = Palette.Night12,
    surfaceContainerHigh = Palette.Night17,
    surfaceContainerHighest = Palette.Night22,
    outline = Palette.Fog60,
    outlineVariant = Palette.Fog30,
    error = Palette.Red80,
    onError = Palette.Red20,
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFFFDAD5),
    inverseSurface = Palette.Fog90,
    inverseOnSurface = Color(0xFF31302D),
    inversePrimary = Palette.Teal40,
    scrim = Color.Black,
)

/** Colours Material 3 has no slot for. Read with `HopcrumbTheme.extendedColors`. */
@Immutable
data class HopcrumbExtendedColors(
    /** Track behind the timer ring (≥ 3:1 is required for the ring itself, not the track). */
    val timerTrack: Color,
    /** The ring, in normal time and in overtime alike (AC-F6-6: overtime keeps the same colour). */
    val timerRing: Color,
    /** Skeleton placeholder fill. */
    val skeleton: Color,
    /** Highlight swept over the skeleton when motion is allowed. */
    val skeletonHighlight: Color,
    /** Check mark of a done step. */
    val doneMark: Color,
)

internal val LightExtendedColors = HopcrumbExtendedColors(
    timerTrack = Palette.Paper90,
    timerRing = Palette.Teal40,
    skeleton = Palette.Paper92,
    skeletonHighlight = Palette.Paper96,
    doneMark = Palette.Teal40,
)

internal val DarkExtendedColors = HopcrumbExtendedColors(
    timerTrack = Palette.Night24,
    timerRing = Palette.Teal80,
    skeleton = Palette.Night17,
    skeletonHighlight = Palette.Night24,
    doneMark = Palette.Teal80,
)

internal val LocalHopcrumbExtendedColors = staticCompositionLocalOf { LightExtendedColors }
