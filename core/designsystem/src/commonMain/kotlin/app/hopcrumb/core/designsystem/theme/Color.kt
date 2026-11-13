package app.hopcrumb.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/*
 * Hopcrumb brand palette (branding/BRAND-GUIDE.md): Ink, Coral, Peach, Butter, Cream, Sage.
 *
 * Contrast rules kept from plan §7.1 and the brand guide:
 * - Body text ≥ 4.5:1 on every surface; outlines, icons, the timer ring and check marks ≥ 3:1.
 * - Brand Coral (#FF7A50) is a FILL colour: it is only 2.4:1 on Cream, so it never carries text on light
 *   surfaces. Coral buttons carry Ink text (5.1:1). Text-coloured accents on light surfaces use [Palette.CoralText].
 * - White on Coral fails AA and is never used.
 * - Red (`error`) is reserved for destructive buttons. Nothing about progress, time or skipping is ever red.
 */
object Palette {
    // Brand
    val Ink = Color(0xFF17324A)
    val InkDeep = Color(0xFF132A3D)
    val InkSoft = Color(0xFF1E3D57)
    val Coral = Color(0xFFFF7A50)
    val CoralDark = Color(0xFFE2603A) // 3.3:1 on Cream: rings, check boxes, focus outlines
    val CoralText = Color(0xFFB8431C) // 5.1:1 on Cream: links, text buttons
    val Peach = Color(0xFFFFB08A)
    val PeachSoft = Color(0xFFFFE3D4)
    val Butter = Color(0xFFFFD166)
    val ButterSoft = Color(0xFFFFF0C7)
    val ButterText = Color(0xFF7A5600) // 6:1 on Cream
    val Cream = Color(0xFFFFF6EC)
    val Sage = Color(0xFF8FBFA3)
    val SageSoft = Color(0xFFDDEEE3)
    val SageText = Color(0xFF2F6E4C) // 5.6:1 on Cream
    val White = Color(0xFFFFFFFF)

    // Light neutrals (warm, derived from Cream)
    val Cream96 = Color(0xFFFFF0E2)
    val Cream93 = Color(0xFFFCEAD9)
    val Cream90 = Color(0xFFF7E3D0)
    val Cream87 = Color(0xFFF2DCC7)
    val Line = Color(0xFFE9D7C4)
    val InkMuted = Color(0xFF4A5E70) // 6.3:1 on Cream
    val InkOutline = Color(0xFF6F7F8C) // 3.9:1 on Cream

    // Dark neutrals (derived from Ink)
    val Night = Color(0xFF0E1F2E)
    val Night10 = Color(0xFF122636)
    val Night14 = Color(0xFF162D40)
    val Night18 = Color(0xFF1B354B)
    val Night22 = Color(0xFF213E56)
    val Night26 = Color(0xFF284862)
    val Mist = Color(0xFFC9D5DF) // 11:1 on Night
    val MistOutline = Color(0xFF8599AA) // 5.6:1 on Night
    val NightLine = Color(0xFF2E4C66)

    val Red40 = Color(0xFFB3261E)
    val Red80 = Color(0xFFFFB4A9)
}

internal val LightColors: ColorScheme = lightColorScheme(
    primary = Palette.CoralText,
    onPrimary = Palette.White,
    primaryContainer = Palette.Coral,
    onPrimaryContainer = Palette.Ink,
    secondary = Palette.Ink,
    onSecondary = Palette.Cream,
    secondaryContainer = Color(0xFFE2EBF2),
    onSecondaryContainer = Palette.Ink,
    tertiary = Palette.ButterText,
    onTertiary = Palette.White,
    tertiaryContainer = Palette.Butter,
    onTertiaryContainer = Palette.Ink,
    background = Palette.Cream,
    onBackground = Palette.Ink,
    surface = Palette.Cream,
    onSurface = Palette.Ink,
    surfaceVariant = Palette.Cream90,
    onSurfaceVariant = Palette.InkMuted,
    surfaceTint = Palette.Coral,
    surfaceContainerLowest = Palette.White,
    surfaceContainerLow = Palette.Cream96,
    surfaceContainer = Palette.Cream93,
    surfaceContainerHigh = Palette.Cream90,
    surfaceContainerHighest = Palette.Cream87,
    outline = Palette.InkOutline,
    outlineVariant = Palette.Line,
    error = Palette.Red40,
    onError = Palette.White,
    errorContainer = Color(0xFFFFDAD5),
    onErrorContainer = Color(0xFF410001),
    inverseSurface = Palette.Ink,
    inverseOnSurface = Palette.Cream,
    inversePrimary = Palette.Coral,
    scrim = Color.Black,
)

internal val DarkColors: ColorScheme = darkColorScheme(
    primary = Palette.Coral, // 6.2:1 on Night
    onPrimary = Palette.Ink,
    primaryContainer = Palette.Coral,
    onPrimaryContainer = Palette.Ink,
    secondary = Color(0xFFBFD4E6),
    onSecondary = Palette.Ink,
    secondaryContainer = Palette.Night26,
    onSecondaryContainer = Palette.Cream,
    tertiary = Palette.Butter,
    onTertiary = Palette.Ink,
    tertiaryContainer = Palette.Butter,
    onTertiaryContainer = Palette.Ink,
    background = Palette.Night,
    onBackground = Palette.Cream,
    surface = Palette.Night,
    onSurface = Palette.Cream,
    surfaceVariant = Palette.Night22,
    onSurfaceVariant = Palette.Mist,
    surfaceTint = Palette.Coral,
    surfaceContainerLowest = Color(0xFF0A1824),
    surfaceContainerLow = Palette.Night10,
    surfaceContainer = Palette.Night14,
    surfaceContainerHigh = Palette.Night18,
    surfaceContainerHighest = Palette.Night22,
    outline = Palette.MistOutline,
    outlineVariant = Palette.NightLine,
    error = Palette.Red80,
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD5),
    inverseSurface = Palette.Cream,
    inverseOnSurface = Palette.Ink,
    inversePrimary = Palette.CoralText,
    scrim = Color.Black,
)

/** Colours Material 3 has no slot for. Read with `HopcrumbTheme.extendedColors`. */
@Immutable
data class HopcrumbExtendedColors(
    /** Track behind the timer ring (≥ 3:1 is required for the ring itself, not the track). */
    val timerTrack: Color,
    /** The ring, in normal time and in overtime alike (AC-F6-6: overtime keeps the same colour). */
    val timerRing: Color,
    /** Second stop of the ring's sweep gradient (decorative; the ring stays ≥ 3:1 at both ends). */
    val timerRingEnd: Color,
    /** Skeleton placeholder fill. */
    val skeleton: Color,
    /** Highlight swept over the skeleton when motion is allowed. */
    val skeletonHighlight: Color,
    /** Check mark of a done step. */
    val doneMark: Color,
    /** Calm/success fill (Sage) and the text that sits on it. */
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    /** Butter "step" accent: crumbs, badges, counters. */
    val crumb: Color,
    val onCrumb: Color,
    /** Soft peach wash behind hero areas. */
    val heroWash: Color,
    /** Card surface that floats above the background. */
    val card: Color,
    /** Hairline border of cards. */
    val cardBorder: Color,
    /** Brand gradient stops for hero headers and the onboarding backdrop. */
    val gradientTop: Color,
    val gradientBottom: Color,
    /** Confetti colours for celebrations (decorative only). */
    val confetti: List<Color>,
    /** `true` in the dark theme (for components that swap mascot or loader variants). */
    val isDark: Boolean,
) {
    /** Vertical brand backdrop: a soft wash that fades into the background. */
    val heroBrush: Brush get() = Brush.verticalGradient(listOf(gradientTop, gradientBottom))
}

private val ConfettiColors = listOf(Palette.Coral, Palette.Butter, Palette.Peach, Palette.Sage, Palette.CoralDark)

internal val LightExtendedColors = HopcrumbExtendedColors(
    timerTrack = Palette.Cream87,
    timerRing = Palette.CoralDark,
    timerRingEnd = Palette.CoralText,
    skeleton = Palette.Cream90,
    skeletonHighlight = Palette.Cream96,
    doneMark = Palette.SageText,
    success = Palette.Sage,
    successContainer = Palette.SageSoft,
    onSuccessContainer = Palette.Ink,
    crumb = Palette.Butter,
    onCrumb = Palette.Ink,
    heroWash = Palette.PeachSoft,
    card = Palette.White,
    cardBorder = Palette.Line,
    gradientTop = Palette.PeachSoft,
    gradientBottom = Palette.Cream,
    confetti = ConfettiColors,
    isDark = false,
)

internal val DarkExtendedColors = HopcrumbExtendedColors(
    timerTrack = Palette.Night26,
    timerRing = Palette.Coral,
    timerRingEnd = Palette.Butter,
    skeleton = Palette.Night18,
    skeletonHighlight = Palette.Night26,
    doneMark = Palette.Sage,
    success = Palette.Sage,
    successContainer = Color(0xFF1F4A37),
    onSuccessContainer = Palette.Cream,
    crumb = Palette.Butter,
    onCrumb = Palette.Ink,
    heroWash = Palette.Night18,
    card = Palette.Night14,
    cardBorder = Palette.NightLine,
    gradientTop = Palette.InkSoft,
    gradientBottom = Palette.Night,
    confetti = ConfettiColors,
    isDark = true,
)

internal val LocalHopcrumbExtendedColors = staticCompositionLocalOf { LightExtendedColors }
