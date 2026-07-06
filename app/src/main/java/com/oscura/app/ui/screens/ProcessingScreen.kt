package com.oscura.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.oscura.app.R
import com.oscura.app.data.processing.ProcessingStage
import com.oscura.app.ui.RedactUiState
import com.oscura.app.ui.components.InkDocument
import com.oscura.app.ui.components.WavyProgressBar
import com.oscura.app.ui.theme.Dimens
import com.oscura.app.ui.theme.OscuraMotion
import kotlin.math.roundToInt

/**
 * While the engine works, the user watches their document being protected: a paper
 * sheet whose sensitive lines get inked out in step with the real progress, a wavy
 * progress track and the four pipeline stages.
 */
@Composable
fun ProcessingScreen(
    state: RedactUiState.Processing,
    modifier: Modifier = Modifier,
) {
    val animatedFraction by animateFloatAsState(
        targetValue = state.fraction.coerceIn(0f, 1f),
        animationSpec = OscuraMotion.smooth(),
        label = "progress",
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = Dimens.spaceXxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        InkDocument(
            progress = { animatedFraction },
            modifier = Modifier.size(width = 176.dp, height = 234.dp),
        )

        Spacer(Modifier.height(Dimens.spaceXxl))
        StageLabel(stage = state.stage)
        Spacer(Modifier.height(Dimens.spaceXs))
        Text(
            state.fileName,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(Modifier.height(Dimens.spaceXl))
        ProgressTrack(fraction = animatedFraction)

        Spacer(Modifier.height(Dimens.spaceXl))
        StageStepper(current = state.stage)

        Spacer(Modifier.height(Dimens.spaceXxl))
        Text(
            stringResource(R.string.home_privacy_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun StageLabel(stage: ProcessingStage) {
    AnimatedContent(
        targetState = stage,
        transitionSpec = {
            (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut())
        },
        label = "stageLabel",
    ) { current ->
        Text(stringResource(current.labelRes), style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun ProgressTrack(fraction: Float) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WavyProgressBar(
            progress = { fraction },
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(Dimens.spaceLg))
        Text(
            "${(fraction * 100).roundToInt()}%",
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/** The four pipeline stages as dots: done → check, active → pulsing, next → waiting. */
@Composable
private fun StageStepper(current: ProcessingStage, modifier: Modifier = Modifier) {
    val stages = ProcessingStage.entries
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        stages.forEachIndexed { index, stage ->
            if (index > 0) {
                StepConnector(done = index <= current.ordinal)
            }
            StepDot(
                icon = stage.stepIcon,
                state = when {
                    index < current.ordinal -> StepState.Done
                    index == current.ordinal -> StepState.Active
                    else -> StepState.Pending
                },
                description = stringResource(
                    R.string.processing_step_cd, index + 1, stages.size, stringResource(stage.labelRes),
                ),
            )
        }
    }
}

private enum class StepState { Done, Active, Pending }

@Composable
private fun StepDot(icon: ImageVector, state: StepState, description: String) {
    val pulse by rememberInfiniteTransition(label = "stepPulse").animateFloat(
        initialValue = 1f,
        targetValue = if (state == StepState.Active) 1.12f else 1f,
        animationSpec = infiniteRepeatable(animation = tween(650), repeatMode = RepeatMode.Reverse),
        label = "stepPulseScale",
    )
    val colors = MaterialTheme.colorScheme
    val (container, content) = when (state) {
        StepState.Done -> colors.primaryContainer to colors.onPrimaryContainer
        StepState.Active -> colors.primary to colors.onPrimary
        StepState.Pending -> colors.surfaceContainerHigh to colors.onSurfaceVariant.copy(alpha = 0.55f)
    }
    Surface(
        modifier = Modifier
            .size(38.dp)
            .graphicsLayer {
                scaleX = pulse
                scaleY = pulse
            }
            .semantics { contentDescription = description },
        shape = CircleShape,
        color = container,
        contentColor = content,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(
                if (state == StepState.Done) Icons.Rounded.Check else icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun StepConnector(done: Boolean) {
    Box(
        Modifier
            .width(22.dp)
            .padding(horizontal = 3.dp)
            .height(2.dp)
            .background(if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
    )
}

private val ProcessingStage.stepIcon: ImageVector
    get() = when (this) {
        ProcessingStage.READING -> Icons.Rounded.FileOpen
        ProcessingStage.DETECTING -> Icons.Rounded.PersonSearch
        ProcessingStage.REDACTING -> Icons.Rounded.BorderColor
        ProcessingStage.WRITING -> Icons.Rounded.SaveAlt
    }
