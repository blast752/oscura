package com.oscura.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * The "Inchiostro" palette. Light mode reads as ink on warm paper, dark mode as a
 * near-black inkwell with a luminous petrol accent; amber is the highlighter used
 * for warnings and the custom-terms identity. Every colour in the app comes from
 * these schemes or from [OscuraColors] — screens never invent hex values.
 */

// Brand anchors.
private val Petrol40 = Color(0xFF00696E)
private val Petrol80 = Color(0xFF81D3D9)
private val Petrol90 = Color(0xFF9DF0F5)
private val Petrol10 = Color(0xFF002022)
private val Petrol30 = Color(0xFF004F54)

val LightColors = lightColorScheme(
    primary = Petrol40,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Petrol90,
    onPrimaryContainer = Petrol10,
    inversePrimary = Petrol80,

    secondary = Color(0xFF466366),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFC9E8EB),
    onSecondaryContainer = Color(0xFF011F22),

    tertiary = Color(0xFF7C5800),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDEA6),
    onTertiaryContainer = Color(0xFF271900),

    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),

    background = Color(0xFFFAF9F4),
    onBackground = Color(0xFF1B1C1A),
    surface = Color(0xFFFAF9F4),
    onSurface = Color(0xFF1B1C1A),
    surfaceVariant = Color(0xFFE1E3DC),
    onSurfaceVariant = Color(0xFF444841),
    outline = Color(0xFF74786E),
    outlineVariant = Color(0xFFC4C8BE),

    surfaceDim = Color(0xFFDBDAD5),
    surfaceBright = Color(0xFFFAF9F4),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF4F3EE),
    surfaceContainer = Color(0xFFEFEEE8),
    surfaceContainerHigh = Color(0xFFE9E8E3),
    surfaceContainerHighest = Color(0xFFE3E2DD),

    inverseSurface = Color(0xFF2F3130),
    inverseOnSurface = Color(0xFFF1F1EB),
    scrim = Color(0xFF000000),
)

val DarkColors = darkColorScheme(
    primary = Petrol80,
    onPrimary = Color(0xFF00373B),
    primaryContainer = Petrol30,
    onPrimaryContainer = Petrol90,
    inversePrimary = Petrol40,

    secondary = Color(0xFFAECCCF),
    onSecondary = Color(0xFF163538),
    secondaryContainer = Color(0xFF2E4A4E),
    onSecondaryContainer = Color(0xFFC9E8EB),

    tertiary = Color(0xFFEFC048),
    onTertiary = Color(0xFF412D00),
    tertiaryContainer = Color(0xFF5E4200),
    onTertiaryContainer = Color(0xFFFFDEA6),

    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),

    background = Color(0xFF101413),
    onBackground = Color(0xFFE2E3DD),
    surface = Color(0xFF101413),
    onSurface = Color(0xFFE2E3DD),
    surfaceVariant = Color(0xFF444841),
    onSurfaceVariant = Color(0xFFC4C8BE),
    outline = Color(0xFF8E9288),
    outlineVariant = Color(0xFF444841),

    surfaceDim = Color(0xFF101413),
    surfaceBright = Color(0xFF363A38),
    surfaceContainerLowest = Color(0xFF0B0F0E),
    surfaceContainerLow = Color(0xFF181C1B),
    surfaceContainer = Color(0xFF1C201F),
    surfaceContainerHigh = Color(0xFF262B29),
    surfaceContainerHighest = Color(0xFF313634),

    inverseSurface = Color(0xFFE2E3DD),
    inverseOnSurface = Color(0xFF2F3130),
    scrim = Color(0xFF000000),
)

/** A muted container colour with its readable content colour, used to tint category badges. */
@Immutable
data class Tint(val container: Color, val content: Color)

/**
 * Brand colours that live outside the Material scheme.
 *
 * [paper], [inkBar] and [inkLine] draw the document motif (a sheet of paper with
 * redaction bars) identically in both themes — a document looks like a document
 * even in dark mode. The named [Tint]s are the harmonised hue family the UI maps
 * onto PII categories; they share one saturation register so a list of badges
 * reads as a set, not a rainbow.
 */
@Immutable
class OscuraColors(
    val paper: Color,
    val inkBar: Color,
    val inkLine: Color,
    /** Redaction bars drawn on app surfaces (not on the paper motif), visible in both themes. */
    val barOnSurface: Color,
    val blue: Tint,
    val violet: Tint,
    val pink: Tint,
    val green: Tint,
    val cyan: Tint,
    val teal: Tint,
    val amber: Tint,
    val slate: Tint,
    val magenta: Tint,
)

// The document motif is theme-invariant by design.
private val Paper = Color(0xFFFBFAF3)
private val InkBar = Color(0xFF15191A)
private val InkLine = Color(0xFFC7CAC3)

val LightOscuraColors = OscuraColors(
    paper = Paper,
    inkBar = InkBar,
    inkLine = InkLine,
    barOnSurface = InkBar,
    blue = Tint(container = Color(0xFFDCE2F9), content = Color(0xFF3A4E8E)),
    violet = Tint(container = Color(0xFFE9DCF9), content = Color(0xFF5F3E8E)),
    pink = Tint(container = Color(0xFFF9DCE7), content = Color(0xFF8E3A5C)),
    green = Tint(container = Color(0xFFD9EED9), content = Color(0xFF2F6B3C)),
    cyan = Tint(container = Color(0xFFD5EAF5), content = Color(0xFF22617E)),
    teal = Tint(container = Color(0xFFD3EEE7), content = Color(0xFF1F6B5C)),
    amber = Tint(container = Color(0xFFF7E4C8), content = Color(0xFF7A5817)),
    slate = Tint(container = Color(0xFFE2E8EC), content = Color(0xFF46626E)),
    magenta = Tint(container = Color(0xFFF5DEF5), content = Color(0xFF7C3D7C)),
)

val DarkOscuraColors = OscuraColors(
    paper = Paper,
    inkBar = InkBar,
    inkLine = InkLine,
    barOnSurface = Petrol30,
    blue = Tint(container = Color(0xFF333F5C), content = Color(0xFFB9C6F5)),
    violet = Tint(container = Color(0xFF46375E), content = Color(0xFFD3BDF2)),
    pink = Tint(container = Color(0xFF5C3645), content = Color(0xFFF2BCCF)),
    green = Tint(container = Color(0xFF32503A), content = Color(0xFFB5E0B8)),
    cyan = Tint(container = Color(0xFF2E4956), content = Color(0xFFAFD9EC)),
    teal = Tint(container = Color(0xFF2D4F48), content = Color(0xFFABE0D3)),
    amber = Tint(container = Color(0xFF554526), content = Color(0xFFEBD3A2)),
    slate = Tint(container = Color(0xFF3A4A52), content = Color(0xFFC2D4DC)),
    magenta = Tint(container = Color(0xFF543C54), content = Color(0xFFE8C4E8)),
)

/** Provided by [OscuraTheme]; read via `OscuraTheme.colors`. */
val LocalOscuraColors = staticCompositionLocalOf { LightOscuraColors }
