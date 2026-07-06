package com.oscura.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.unit.dp

// Generous, expressive corners; the shape story leans round like the redaction bar itself.
private val OscuraShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/**
 * Applies the Inchiostro design language: hand-crafted colour schemes (no dynamic
 * colour — the brand identity is the point), Space Grotesk typography and the
 * extended [OscuraColors]. Motion character comes from [OscuraMotion].
 *
 * System bars stay transparent via Activity.enableEdgeToEdge(), which also adapts
 * bar icon contrast to the system light/dark mode — matching this theme.
 */
@Composable
fun OscuraTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalOscuraColors provides if (darkTheme) DarkOscuraColors else LightOscuraColors,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            shapes = OscuraShapes,
            typography = OscuraTypography,
            content = content,
        )
    }
}

/** Companion accessor for the extended palette, mirroring `MaterialTheme.*`. */
object OscuraTheme {
    val colors: OscuraColors
        @Composable @ReadOnlyComposable get() = LocalOscuraColors.current
}
