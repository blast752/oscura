package com.oscura.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.oscura.app.ui.theme.OscuraMotion
import com.oscura.app.ui.theme.OscuraTheme
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * The brand motifs: every visual that says "Oscura" — ink bars sweeping over text,
 * a paper document being redacted, counters that tick up — lives here and nowhere else.
 */

/**
 * Renders [text], drawing an ink bar that sweeps over the span marked with `**…**`.
 * The marked words stay in the semantics tree (the bar is decoration, not secrecy),
 * so screen readers read the full sentence.
 */
@Composable
fun RedactedText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    color: Color = Color.Unspecified,
    textAlign: TextAlign? = null,
) {
    val markerStart = text.indexOf(MARKER)
    val markerEnd = if (markerStart >= 0) text.indexOf(MARKER, markerStart + MARKER.length) else -1
    if (markerEnd < 0) {
        Text(text, modifier, color = color, style = style, textAlign = textAlign)
        return
    }

    val clean = buildString {
        append(text, 0, markerStart)
        append(text, markerStart + MARKER.length, markerEnd)
        append(text, markerEnd + MARKER.length, text.length)
    }
    val rangeStart = markerStart
    val rangeEnd = markerEnd - MARKER.length

    val barColor = OscuraTheme.colors.barOnSurface
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(clean) {
        sweep.snapTo(0f)
        delay(SWEEP_DELAY_MILLIS)
        sweep.animateTo(1f, tween(SWEEP_MILLIS, easing = FastOutSlowInEasing))
    }

    Text(
        text = clean,
        modifier = modifier.drawWithContent {
            drawContent()
            val current = layout ?: return@drawWithContent
            val rects = lineRects(current, rangeStart, rangeEnd)
            val total = rects.fold(0f) { acc, r -> acc + r.width }
            if (total <= 0f) return@drawWithContent
            var consumed = 0f
            for (rect in rects) {
                val local = ((sweep.value * total - consumed) / rect.width).coerceIn(0f, 1f)
                if (local > 0f) {
                    val barHeight = rect.height * 0.88f
                    val inset = barHeight * 0.14f
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(rect.left - inset, rect.top + (rect.height - barHeight) / 2),
                        size = Size(rect.width * local + inset * 2, barHeight),
                        cornerRadius = CornerRadius(barHeight / 2),
                    )
                }
                consumed += rect.width
            }
        },
        onTextLayout = { layout = it },
        color = color,
        style = style,
        textAlign = textAlign,
    )
}

/** Bounding boxes of a character range, one rect per wrapped line. */
private fun lineRects(layout: TextLayoutResult, start: Int, end: Int): List<Rect> {
    if (end <= start) return emptyList()
    val firstLine = layout.getLineForOffset(start)
    val lastLine = layout.getLineForOffset(end - 1)
    return (firstLine..lastLine).map { line ->
        val from = maxOf(start, layout.getLineStart(line))
        val to = minOf(end, layout.getLineEnd(line, visibleEnd = true))
        val a = layout.getHorizontalPosition(from, usePrimaryDirection = true)
        val b = layout.getHorizontalPosition(to, usePrimaryDirection = true)
        Rect(minOf(a, b), layout.getLineTop(line), maxOf(a, b), layout.getLineBottom(line))
    }
}

private const val MARKER = "**"
private const val SWEEP_DELAY_MILLIS = 450L
private const val SWEEP_MILLIS = 650

/**
 * A stylised sheet of paper whose sensitive lines get inked out as [progress]
 * advances from 0 to 1, with a scanning beam tracking the current position.
 * The processing screen's centrepiece; reads as "your document, being protected".
 *
 * [progress] is a lambda so per-frame updates stay in the draw phase.
 */
@Composable
fun InkDocument(
    progress: () -> Float,
    modifier: Modifier = Modifier,
) {
    val colors = OscuraTheme.colors
    val beamColor = MaterialTheme.colorScheme.primary
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = colors.paper,
        shadowElevation = 6.dp,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val padX = size.width * 0.14f
            val padY = size.height * 0.13f
            val innerWidth = size.width - padX * 2
            val innerHeight = size.height - padY * 2
            val thickness = innerHeight * 0.052f
            val step = (innerHeight - thickness) / (DOC_LINES.size - 1)
            val fraction = progress().coerceIn(0f, 1f)

            // Plain text lines.
            DOC_LINES.forEachIndexed { index, line ->
                drawRoundRect(
                    color = colors.inkLine,
                    topLeft = Offset(padX, padY + step * index),
                    size = Size(innerWidth * line.width, thickness),
                    cornerRadius = CornerRadius(thickness / 2),
                )
            }

            // Sensitive spans, inked out one after the other across REDACT_WINDOW.
            val spans = DOC_LINES.withIndex().filter { it.value.redact != null }
            spans.forEachIndexed { order, (index, line) ->
                val span = line.redact ?: return@forEachIndexed
                val slot = (REDACT_END - REDACT_START) / spans.size
                val local = ((fraction - (REDACT_START + slot * order)) / slot).coerceIn(0f, 1f)
                if (local > 0f) {
                    val eased = FastOutSlowInEasing.transform(local)
                    val barHeight = thickness * 2.1f
                    val left = padX + innerWidth * span.start
                    val fullWidth = innerWidth * (span.endInclusive - span.start)
                    drawRoundRect(
                        color = colors.inkBar,
                        topLeft = Offset(left, padY + step * index + thickness / 2 - barHeight / 2),
                        size = Size(fullWidth * eased, barHeight),
                        cornerRadius = CornerRadius(barHeight / 2),
                    )
                }
            }

            // Scanning beam riding the overall progress.
            if (fraction > 0f && fraction < 1f) {
                val y = padY / 2 + (size.height - padY) * fraction
                val glow = thickness * 4f
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, beamColor.copy(alpha = 0.30f), Color.Transparent),
                        startY = y - glow,
                        endY = y + glow,
                    ),
                    topLeft = Offset(0f, y - glow),
                    size = Size(size.width, glow * 2),
                )
                drawLine(
                    color = beamColor,
                    start = Offset(size.width * 0.04f, y),
                    end = Offset(size.width * 0.96f, y),
                    strokeWidth = 2.dp.toPx(),
                )
            }
        }
    }
}

/** One line of the mock document; [redact] marks the sensitive span, as width fractions. */
private data class DocLine(val width: Float, val redact: ClosedFloatingPointRange<Float>? = null)

private val DOC_LINES = listOf(
    DocLine(0.58f),
    DocLine(0.94f, redact = 0.04f..0.52f),
    DocLine(0.86f),
    DocLine(0.90f, redact = 0.38f..0.90f),
    DocLine(0.52f, redact = 0.00f..0.44f),
    DocLine(0.88f),
    DocLine(0.76f, redact = 0.22f..0.74f),
    DocLine(0.42f),
)

// Redactions play out inside this window of the overall progress.
private const val REDACT_START = 0.18f
private const val REDACT_END = 0.96f

/** A number that counts up to [target] with an eased sweep — the result screen's headline. */
@Composable
fun AnimatedCounter(
    target: Int,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.displayMedium,
    color: Color = Color.Unspecified,
) {
    val animated = remember { Animatable(0f) }
    LaunchedEffect(target) {
        animated.animateTo(target.toFloat(), tween(COUNT_MILLIS, easing = FastOutSlowInEasing))
    }
    Text(
        text = animated.value.roundToInt().toString(),
        modifier = modifier,
        // Tabular numerals keep the width stable while the value sweeps.
        style = style.copy(fontFeatureSettings = "tnum"),
        color = color,
    )
}

private const val COUNT_MILLIS = 850

/**
 * The app's segmented control: a full-pill track with a sliding thumb. Used for the
 * redaction mode on Home and the scan filters — one look for every either/or choice.
 */
@Composable
fun PillSelector(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    BoxWithConstraints(
        modifier = modifier
            .height(44.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        val cellWidth = maxWidth / options.size
        val thumbOffset by animateDpAsState(
            targetValue = cellWidth * selectedIndex,
            animationSpec = OscuraMotion.smooth(),
            label = "pillThumb",
        )
        Box(
            Modifier
                .offset { IntOffset(thumbOffset.roundToPx(), 0) }
                .width(cellWidth)
                .fillMaxHeight()
                .padding(4.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape),
        )
        Row(Modifier.fillMaxSize().selectableGroup()) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                val labelColor by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = tween(200),
                    label = "pillLabel",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected = selected,
                            role = Role.RadioButton,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            if (!selected) {
                                haptics.performHapticFeedback(HapticFeedbackType.ToggleOn)
                                onSelect(index)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, style = MaterialTheme.typography.labelLarge, color = labelColor, maxLines = 1)
                }
            }
        }
    }
}

/**
 * Hand-drawn wavy determinate progress: a sine wave that settles flat as the work
 * completes, with the end-stop dot. Drawn in-house so the look is ours end to end.
 */
@Composable
fun WavyProgressBar(
    progress: () -> Float,
    modifier: Modifier = Modifier,
) {
    val phase by rememberInfiniteTransition(label = "wave").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing)),
        label = "wavePhase",
    )
    val active = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Canvas(modifier.height(16.dp)) {
        val stroke = 4.dp.toPx()
        val wavelength = 26.dp.toPx()
        val gap = 6.dp.toPx()
        val stopRadius = 2.5.dp.toPx()
        val fraction = progress().coerceIn(0f, 1f)
        val midY = size.height / 2
        val split = (size.width - stopRadius * 2) * fraction
        // The wave flattens over the last stretch: motion reads as "almost done".
        val amplitude = (size.height - stroke) / 2 * (1f - ((fraction - 0.90f) / 0.10f).coerceIn(0f, 1f))

        if (fraction > 0f) {
            val path = Path()
            path.moveTo(0f, midY + amplitude * sin(-phase * 2f * PI.toFloat()))
            var x = 2.5f
            while (x <= split) {
                path.lineTo(x, midY + amplitude * sin((x / wavelength - phase) * 2f * PI.toFloat()))
                x += 2.5f
            }
            drawPath(path, active, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        val trackStart = split + gap
        val trackEnd = size.width - stopRadius * 4
        if (trackStart < trackEnd) {
            drawLine(track, Offset(trackStart, midY), Offset(trackEnd, midY), stroke, StrokeCap.Round)
        }
        drawCircle(active, stopRadius, Offset(size.width - stopRadius, midY))
    }
}

/**
 * The loading state as the brand glyph: three redaction bars breathing in sequence.
 * Size it with the modifier; bars scale to the given width.
 */
@Composable
fun InkBarsLoader(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    val transition = rememberInfiniteTransition(label = "inkLoader")
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        LOADER_WIDTHS.forEachIndexed { index, widthFraction ->
            val pulse by transition.animateFloat(
                initialValue = 0.35f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(600, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                    initialStartOffset = StartOffset(index * 140),
                ),
                label = "inkLoaderBar$index",
            )
            Box(
                Modifier
                    .fillMaxWidth(widthFraction)
                    .height(7.dp)
                    .graphicsLayer {
                        alpha = pulse
                        scaleX = 0.75f + 0.25f * pulse
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                    .background(color, CircleShape),
            )
        }
    }
}

private val LOADER_WIDTHS = listOf(1f, 0.68f, 0.84f)

/**
 * A scalloped seal: a circle with [lobes] soft lobes cut at [depth] (fraction of the
 * radius). Stands in for an expressive "cookie" shape without extra dependencies.
 */
class ScallopShape(private val lobes: Int, private val depth: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val base = min(cx, cy) / (1f + depth)
        val path = Path()
        val steps = lobes * 24
        for (i in 0..steps) {
            val theta = i.toFloat() / steps * 2f * PI.toFloat()
            val radius = base * (1f + depth * cos(lobes * theta))
            val x = cx + radius * cos(theta)
            val y = cy + radius * sin(theta)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}
