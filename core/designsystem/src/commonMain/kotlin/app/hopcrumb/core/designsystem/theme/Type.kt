package app.hopcrumb.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import app.hopcrumb.core.designsystem.resources.Res
import app.hopcrumb.core.designsystem.resources.fredoka_bold
import app.hopcrumb.core.designsystem.resources.fredoka_medium
import app.hopcrumb.core.designsystem.resources.fredoka_semibold
import app.hopcrumb.core.designsystem.resources.nunito_bold
import app.hopcrumb.core.designsystem.resources.nunito_extrabold
import app.hopcrumb.core.designsystem.resources.nunito_regular
import app.hopcrumb.core.designsystem.resources.nunito_semibold
import org.jetbrains.compose.resources.Font

/*
 * Typography (branding/BRAND-GUIDE.md): Fredoka for headings, Nunito for body and UI. Both SIL OFL, bundled in
 * composeResources/font. Sentence case, line height ≥ 1.4 × size (plan §7.1), nothing below 12 sp. Sizes are in sp
 * so they follow the system font scale up to 200 %.
 */

/** Fredoka, the rounded heading face. */
@Composable
fun fredokaFamily(): FontFamily = FontFamily(
    Font(Res.font.fredoka_medium, FontWeight.Medium),
    Font(Res.font.fredoka_semibold, FontWeight.SemiBold),
    Font(Res.font.fredoka_bold, FontWeight.Bold),
)

/** Nunito, the body and UI face. */
@Composable
fun nunitoFamily(): FontFamily = FontFamily(
    Font(Res.font.nunito_regular, FontWeight.Normal),
    Font(Res.font.nunito_semibold, FontWeight.SemiBold),
    Font(Res.font.nunito_bold, FontWeight.Bold),
    Font(Res.font.nunito_extrabold, FontWeight.ExtraBold),
)

private fun style(
    family: FontFamily,
    size: Int,
    weight: FontWeight,
    lineHeightFactor: Float = 1.45f,
    letterSpacing: TextUnit = 0.sp,
) = TextStyle(
    fontFamily = family,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = (size * lineHeightFactor).sp,
    letterSpacing = letterSpacing,
)

@Composable
internal fun hopcrumbTypography(): Typography {
    val heading = fredokaFamily()
    val body = nunitoFamily()
    return Typography(
        displayLarge = style(heading, 48, FontWeight.SemiBold, 1.4f),
        displayMedium = style(heading, 40, FontWeight.SemiBold, 1.4f),
        displaySmall = style(heading, 34, FontWeight.SemiBold, 1.4f),
        headlineLarge = style(heading, 30, FontWeight.SemiBold, 1.4f),
        // Focus step text (F6) uses headlineMedium.
        headlineMedium = style(heading, 26, FontWeight.SemiBold, 1.4f),
        headlineSmall = style(heading, 23, FontWeight.SemiBold, 1.4f),
        titleLarge = style(heading, 21, FontWeight.SemiBold, 1.4f),
        titleMedium = style(body, 17, FontWeight.Bold),
        titleSmall = style(body, 15, FontWeight.Bold),
        bodyLarge = style(body, 17, FontWeight.Normal, 1.5f),
        bodyMedium = style(body, 15, FontWeight.Normal, 1.5f),
        bodySmall = style(body, 13, FontWeight.Normal, 1.5f),
        labelLarge = style(body, 16, FontWeight.ExtraBold, 1.4f),
        labelMedium = style(body, 14, FontWeight.Bold, 1.4f),
        labelSmall = style(body, 12, FontWeight.Bold, 1.4f, 0.2.sp),
    )
}

/** Digits of the focus timer: Fredoka, heavy and round; still scales with the font size. */
@Composable
internal fun timerDigitsStyle(): TextStyle = style(fredokaFamily(), 44, FontWeight.SemiBold, 1.25f)
