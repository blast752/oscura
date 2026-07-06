package com.oscura.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.oscura.app.R

/**
 * Space Grotesk carries the brand voice on display text, titles, buttons and the
 * big result numbers; body copy stays on the system font for maximum legibility.
 * The font ships in the APK (a single variable file) because the app declares no
 * INTERNET permission — downloadable fonts are not an option.
 */
private val SpaceGrotesk = FontFamily(
    grotesk(FontWeight.Normal),
    grotesk(FontWeight.Medium),
    grotesk(FontWeight.SemiBold),
    grotesk(FontWeight.Bold),
)

@OptIn(ExperimentalTextApi::class)
private fun grotesk(weight: FontWeight) = Font(
    resId = R.font.space_grotesk,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

private val default = Typography()

val OscuraTypography = default.copy(
    displayLarge = default.displayLarge.copy(
        fontFamily = SpaceGrotesk,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
    ),
    displayMedium = default.displayMedium.copy(
        fontFamily = SpaceGrotesk,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
    ),
    displaySmall = default.displaySmall.copy(
        fontFamily = SpaceGrotesk,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.25).sp,
    ),
    headlineLarge = default.headlineLarge.copy(
        fontFamily = SpaceGrotesk,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.25).sp,
    ),
    headlineMedium = default.headlineMedium.copy(
        fontFamily = SpaceGrotesk,
        fontWeight = FontWeight.Bold,
    ),
    headlineSmall = default.headlineSmall.copy(
        fontFamily = SpaceGrotesk,
        fontWeight = FontWeight.Bold,
    ),
    titleLarge = default.titleLarge.copy(
        fontFamily = SpaceGrotesk,
        fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = default.titleMedium.copy(
        fontFamily = SpaceGrotesk,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.1.sp,
    ),
    titleSmall = default.titleSmall.copy(
        fontFamily = SpaceGrotesk,
        fontWeight = FontWeight.SemiBold,
    ),
    labelLarge = default.labelLarge.copy(
        fontFamily = SpaceGrotesk,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        letterSpacing = 0.2.sp,
    ),
    labelMedium = default.labelMedium.copy(
        fontFamily = SpaceGrotesk,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.3.sp,
    ),
)
