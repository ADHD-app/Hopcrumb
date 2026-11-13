package app.hopcrumb.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/*
 * Typography: the system font (no bundled fonts), sentence case, line height ≥ 1.4 × size (plan §7.1),
 * nothing below 12 sp. Sizes are in sp so they follow the system font scale up to 200 %.
 */
private fun style(size: Int, weight: FontWeight, lineHeightFactor: Float = 1.45f, letterSpacing: TextUnit = 0.sp) =
    TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = (size * lineHeightFactor).sp,
        letterSpacing = letterSpacing,
    )

internal val HopcrumbTypography = Typography(
    displayLarge = style(48, FontWeight.Normal, 1.4f),
    displayMedium = style(40, FontWeight.Normal, 1.4f),
    displaySmall = style(34, FontWeight.Normal, 1.4f),
    headlineLarge = style(30, FontWeight.Medium, 1.4f),
    // Focus step text (F6) uses headlineMedium.
    headlineMedium = style(26, FontWeight.Medium, 1.4f),
    headlineSmall = style(23, FontWeight.Medium, 1.4f),
    titleLarge = style(21, FontWeight.Medium, 1.4f),
    titleMedium = style(17, FontWeight.Medium),
    titleSmall = style(15, FontWeight.Medium),
    bodyLarge = style(17, FontWeight.Normal, 1.5f),
    bodyMedium = style(15, FontWeight.Normal, 1.5f),
    bodySmall = style(13, FontWeight.Normal, 1.5f),
    labelLarge = style(16, FontWeight.Medium, 1.4f),
    labelMedium = style(14, FontWeight.Medium, 1.4f),
    labelSmall = style(12, FontWeight.Medium, 1.4f),
)

/** Digits of the focus timer: tabular feel through a heavier weight; still scales with the font size. */
internal val TimerDigitsStyle = style(40, FontWeight.Medium, 1.3f)
