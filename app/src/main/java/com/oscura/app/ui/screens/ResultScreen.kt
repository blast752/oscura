package com.oscura.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.oscura.app.R
import com.oscura.app.ui.RedactUiState
import com.oscura.app.ui.components.AnimatedCounter
import com.oscura.app.ui.components.CategoryStatRow
import com.oscura.app.ui.components.MorphBadge
import com.oscura.app.ui.components.NoticeBanner
import com.oscura.app.ui.components.NoticeTone
import com.oscura.app.ui.components.SectionCard
import com.oscura.app.ui.icon
import com.oscura.app.ui.labelRes
import com.oscura.app.ui.theme.Dimens
import com.oscura.app.ui.theme.OscuraMotion
import com.oscura.app.ui.tint

/**
 * The payoff: a stamped seal, the count of what was inked out, the per-category
 * breakdown and the ways out (save, share, start over).
 */
@Composable
fun ResultScreen(
    state: RedactUiState.Success,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onNew: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onNew)

    val haptics = LocalHapticFeedback.current
    LaunchedEffect(Unit) { haptics.performHapticFeedback(HapticFeedbackType.Confirm) }

    val entrance = remember { MutableTransitionState(false).apply { targetState = true } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.screenPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(Dimens.spaceXl))
        MorphBadge(
            icon = if (state.redacted) Icons.Rounded.Check else Icons.Rounded.Description,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        )
        Spacer(Modifier.height(Dimens.spaceLg))
        Text(
            stringResource(if (state.redacted) R.string.result_title else R.string.result_title_plain),
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(Modifier.height(Dimens.spaceSm))
        FileNameChip(state.outputName)

        if (state.redacted && !state.summary.isEmpty) {
            Spacer(Modifier.height(Dimens.spaceXl))
            AnimatedVisibility(visibleState = entrance, enter = OscuraMotion.enter(0)) {
                TotalStat(total = state.summary.total)
            }
        }

        state.preview?.let { bitmap ->
            Spacer(Modifier.height(Dimens.spaceXl))
            AnimatedVisibility(visibleState = entrance, enter = OscuraMotion.enter(1)) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                ) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = stringResource(R.string.result_preview_cd),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .padding(Dimens.spaceSm),
                        contentScale = ContentScale.Fit,
                    )
                }
            }
        }

        Spacer(Modifier.height(Dimens.spaceXl))
        AnimatedVisibility(visibleState = entrance, enter = OscuraMotion.enter(2)) {
            when {
                !state.redacted -> NoticeBanner(
                    icon = Icons.Rounded.Visibility,
                    text = stringResource(R.string.result_not_redacted),
                    tone = NoticeTone.Warning,
                    modifier = Modifier.fillMaxWidth(),
                )

                state.summary.isEmpty -> NoticeBanner(
                    icon = Icons.Rounded.VisibilityOff,
                    text = stringResource(R.string.result_nothing_found),
                    modifier = Modifier.fillMaxWidth(),
                )

                else -> SectionCard(title = stringResource(R.string.result_categories_title)) {
                    Spacer(Modifier.height(Dimens.spaceXs))
                    state.summary.entries().forEach { (type, count) ->
                        CategoryStatRow(
                            icon = type.icon,
                            tint = type.tint,
                            label = stringResource(type.labelRes),
                            count = count,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(Dimens.spaceXl))
        Button(onClick = onSave, modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Icon(Icons.Rounded.SaveAlt, contentDescription = null)
            Text(stringResource(R.string.result_save), modifier = Modifier.padding(start = Dimens.spaceSm))
        }
        Spacer(Modifier.height(Dimens.spaceMd))
        FilledTonalButton(onClick = onShare, modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Icon(Icons.Rounded.IosShare, contentDescription = null)
            Text(stringResource(R.string.result_share), modifier = Modifier.padding(start = Dimens.spaceSm))
        }
        Spacer(Modifier.height(Dimens.spaceXs))
        TextButton(onClick = onNew, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.result_new))
        }
        Spacer(Modifier.height(Dimens.spaceXl))
    }
}

@Composable
private fun FileNameChip(name: String) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Text(
            name,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = Dimens.spaceMd, vertical = 6.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TotalStat(total: Int) {
    Row(verticalAlignment = Alignment.Bottom) {
        AnimatedCounter(
            target = total,
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.padding(start = Dimens.spaceSm))
        Text(
            stringResource(R.string.result_total_caption),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 10.dp),
        )
    }
}
