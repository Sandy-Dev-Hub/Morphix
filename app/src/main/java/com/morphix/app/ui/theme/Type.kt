package com.morphix.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.morphix.app.R

/** Google Sans (SIL Open Font License 1.1, see assets/licenses), Latin subset. */
val MorphixFont = FontFamily(
    Font(R.font.google_sans_regular, FontWeight.Normal),
    Font(R.font.google_sans_medium, FontWeight.Medium),
    Font(R.font.google_sans_semibold, FontWeight.SemiBold)
)

private fun appStyle(size: Int, line: Int, weight: FontWeight) = TextStyle(
    fontFamily = MorphixFont,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp
)

/** Text styles of the app screens. */
object AppText {
    val ScreenTitle = appStyle(28, 34, FontWeight.SemiBold)
    val ScreenSubtitle = appStyle(15, 20, FontWeight.Normal)
    val Headline = appStyle(24, 31, FontWeight.SemiBold)
    val Section = appStyle(17, 22, FontWeight.SemiBold)
    val CardTitle = appStyle(16, 21, FontWeight.Medium)
    val CardBody = appStyle(13, 18, FontWeight.Normal)
    val Tile = appStyle(14, 20, FontWeight.Medium)
    val Badge = appStyle(13, 16, FontWeight.Medium)
    val Nav = appStyle(12, 16, FontWeight.Medium)
}

val MorphixTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = MorphixFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = MorphixFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.25).sp
    ),
    titleLarge = TextStyle(
        fontFamily = MorphixFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = MorphixFont,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = MorphixFont,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = MorphixFont,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = MorphixFont,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = MorphixFont,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelSmall = TextStyle(
        fontFamily = MorphixFont,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp
    )
)
