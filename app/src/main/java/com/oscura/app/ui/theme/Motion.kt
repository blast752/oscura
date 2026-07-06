package com.oscura.app.ui.theme

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/**
 * The one motion vocabulary for the whole app. Screens and components pick a spring
 * by intent — never by hand-tuned constants scattered around — so everything moves
 * with the same character.
 */
object OscuraMotion {

    /** Immediate and controlled: press feedback, toggles, scrubbing. */
    fun <T> snappy(): SpringSpec<T> = spring(dampingRatio = 0.9f, stiffness = 1100f)

    /** The default settle for layout and value changes. */
    fun <T> smooth(): SpringSpec<T> = spring(dampingRatio = 0.85f, stiffness = 420f)

    /** A playful overshoot reserved for hero moments (success badge, counters). */
    fun <T> expressive(): SpringSpec<T> = spring(dampingRatio = 0.58f, stiffness = 280f)

    private const val EXIT_MILLIS = 90
    private const val ENTER_MILLIS = 240

    /** Material fade-through with a hint of scale, used between top-level screens. */
    fun screenTransition(): ContentTransform =
        (
            fadeIn(tween(ENTER_MILLIS, delayMillis = EXIT_MILLIS, easing = LinearOutSlowInEasing)) +
                scaleIn(
                    initialScale = 0.94f,
                    animationSpec = tween(ENTER_MILLIS, delayMillis = EXIT_MILLIS, easing = LinearOutSlowInEasing),
                )
            ).togetherWith(fadeOut(tween(EXIT_MILLIS, easing = FastOutLinearInEasing)))

    /** Fade + rise entrance; pass an [index] to stagger a group of siblings. */
    fun enter(index: Int = 0): EnterTransition {
        val delay = STAGGER_MILLIS * index
        return fadeIn(tween(ENTER_MILLIS, delayMillis = delay)) +
            slideInVertically(tween(ENTER_MILLIS + 60, delayMillis = delay, easing = LinearOutSlowInEasing)) { it / 6 }
    }

    private const val STAGGER_MILLIS = 45
}

/**
 * Shrinks the element slightly while [interactionSource] reports a press — the shared
 * tactile feel of every big touch surface (hero cards, thumbnails, badges).
 */
@Composable
fun Modifier.pressable(interactionSource: InteractionSource, pressedScale: Float = 0.97f): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = OscuraMotion.snappy(),
        label = "pressScale",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
