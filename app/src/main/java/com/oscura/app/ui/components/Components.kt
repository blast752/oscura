package com.oscura.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.oscura.app.ui.theme.Dimens
import com.oscura.app.ui.theme.OscuraMotion
import com.oscura.app.ui.theme.Tint
import com.oscura.app.ui.theme.pressable
import kotlinx.coroutines.launch

/** Icon on a tinted container — the one badge used everywhere. */
@Composable
fun IconBadge(
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    badgeSize: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    shape: Shape = CircleShape,
) {
    Box(
        modifier = modifier
            .size(badgeSize)
            .clip(shape)
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(iconSize))
    }
}

/**
 * A hero badge cut into a scalloped seal, springing in with a small rotation —
 * the emotional anchor of the result and failure screens.
 */
@Composable
fun MorphBadge(
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    shape: Shape = ScallopShape(lobes = 12, depth = 0.05f),
    size: Dp = 96.dp,
    iconSize: Dp = 44.dp,
) {
    val scale = remember { Animatable(0.4f) }
    val rotation = remember { Animatable(-24f) }
    LaunchedEffect(Unit) {
        launch { scale.animateTo(1f, OscuraMotion.expressive()) }
        launch { rotation.animateTo(0f, OscuraMotion.expressive()) }
    }
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                rotationZ = rotation.value
                alpha = scale.value.coerceIn(0f, 1f)
            }
            .clip(shape)
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(iconSize))
    }
}

/**
 * Large tappable entry point: tonal gradient, icon badge, title, supporting line and
 * a forward affordance. Scales down under the finger via [pressable].
 */
@Composable
fun HeroActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        modifier = modifier
            .pressable(interaction)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f },
        enabled = enabled,
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        contentColor = contentColor,
        interactionSource = interaction,
    ) {
        Box(
            Modifier.background(
                Brush.linearGradient(listOf(Color.Transparent, lerp(containerColor, contentColor, 0.10f))),
            ),
        ) {
            Row(
                modifier = Modifier.padding(Dimens.spaceXl),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconBadge(
                    icon = icon,
                    containerColor = contentColor.copy(alpha = 0.12f),
                    contentColor = contentColor,
                    badgeSize = 54.dp,
                    iconSize = 26.dp,
                    shape = MaterialTheme.shapes.medium,
                )
                Spacer(Modifier.width(Dimens.spaceLg))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = contentColor.copy(alpha = 0.78f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(Dimens.spaceSm))
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = contentColor.copy(alpha = 0.75f),
                )
            }
        }
    }
}

/** The one sheet every content section sits on: hairline border, soft container tone. */
@Composable
fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Column(Modifier.padding(Dimens.cardPadding)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    if (subtitle != null) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                trailing?.invoke()
            }
            content()
        }
    }
}

/**
 * One PII category with its tinted badge and a switch; the whole row toggles.
 * The badge greys out when unchecked so the active set is readable at a glance.
 */
@Composable
fun CategoryToggleRow(
    icon: ImageVector,
    tint: Tint,
    label: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val container by animateColorAsState(
        targetValue = if (checked) tint.container else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        label = "badgeContainer",
    )
    val content by animateColorAsState(
        targetValue = if (checked) tint.content else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
        label = "badgeContent",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .toggleable(value = checked, role = Role.Switch) { checkedNow ->
                haptics.performHapticFeedback(
                    if (checkedNow) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff,
                )
                onCheckedChange(checkedNow)
            }
            .padding(vertical = Dimens.spaceSm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(
            icon = icon,
            containerColor = container,
            contentColor = content,
            shape = RoundedCornerShape(12.dp),
        )
        Spacer(Modifier.width(Dimens.spaceMd))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(Dimens.spaceSm))
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** A redacted-count line on the result screen: tinted badge, label, count pill. */
@Composable
fun CategoryStatRow(
    icon: ImageVector,
    tint: Tint,
    label: String,
    count: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.padding(vertical = Dimens.spaceSm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(
            icon = icon,
            containerColor = tint.container,
            contentColor = tint.content,
            shape = RoundedCornerShape(12.dp),
        )
        Spacer(Modifier.width(Dimens.spaceMd))
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(Dimens.spaceSm))
        Surface(color = tint.container, contentColor = tint.content, shape = CircleShape) {
            Text(
                count.toString(),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = Dimens.spaceMd, vertical = Dimens.spaceXs),
            )
        }
    }
}

/** Visual register of a [NoticeBanner]. */
enum class NoticeTone { Info, Warning }

/** Low-emphasis message with a leading icon; [NoticeTone.Warning] switches to amber. */
@Composable
fun NoticeBanner(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    tone: NoticeTone = NoticeTone.Info,
) {
    val container = when (tone) {
        NoticeTone.Info -> MaterialTheme.colorScheme.surfaceContainerHigh
        NoticeTone.Warning -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val iconTint = when (tone) {
        NoticeTone.Info -> MaterialTheme.colorScheme.primary
        NoticeTone.Warning -> MaterialTheme.colorScheme.onTertiaryContainer
    }
    val textColor = when (tone) {
        NoticeTone.Info -> MaterialTheme.colorScheme.onSurfaceVariant
        NoticeTone.Warning -> MaterialTheme.colorScheme.onTertiaryContainer
    }
    Surface(modifier = modifier, color = container, shape = MaterialTheme.shapes.medium) {
        Row(
            modifier = Modifier.padding(Dimens.cardPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spaceMd),
        ) {
            Icon(icon, contentDescription = null, tint = iconTint)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = textColor)
        }
    }
}
