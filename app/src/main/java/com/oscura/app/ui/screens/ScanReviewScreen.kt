package com.oscura.app.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oscura.app.R
import com.oscura.app.data.scan.ScanOutputFormat
import com.oscura.app.domain.scan.Quad
import com.oscura.app.domain.scan.ScanFilter
import com.oscura.app.ui.RedactUiState
import com.oscura.app.ui.components.InkBarsLoader
import com.oscura.app.ui.components.PillSelector
import com.oscura.app.ui.theme.Dimens
import com.oscura.app.ui.theme.OscuraMotion
import com.oscura.app.ui.theme.OscuraTheme
import kotlin.math.hypot
import kotlin.math.min

/**
 * Review of a scan (camera or gallery): a corner editor over the original photo
 * (drag the four handles), a result toggle showing the warped + enhanced page,
 * filter selection, the pages strip, the export format for single pages, and the
 * final choice — redact or keep.
 */
@Composable
fun ScanReviewScreen(
    state: RedactUiState.ScanReview,
    onQuadCommitted: (Quad) -> Unit,
    onSelectPage: (Int) -> Unit,
    onRotate: () -> Unit,
    onRemoveCurrentPage: () -> Unit,
    onSetFilter: (ScanFilter) -> Unit,
    onSetFormat: (ScanOutputFormat) -> Unit,
    onAddPage: () -> Unit,
    onAddGalleryPage: () -> Unit,
    onConfirm: (redact: Boolean) -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showResult by rememberSaveable { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current

    BackHandler { if (state.pages.size > 1) confirmDiscard = true else onDiscard() }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.scan_discard_title)) },
            text = { Text(stringResource(R.string.scan_discard_message)) },
            confirmButton = {
                TextButton(onClick = { confirmDiscard = false; onDiscard() }) {
                    Text(stringResource(R.string.action_discard))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.padding(start = Dimens.screenPadding, end = Dimens.spaceSm, top = Dimens.spaceSm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.scan_review_title), style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(R.string.scan_page_counter, state.currentIndex + 1, state.pages.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onRotate) {
                Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = stringResource(R.string.scan_rotate_cd))
            }
            IconButton(
                onClick = { if (state.pages.size > 1) onRemoveCurrentPage() else confirmDiscard = true },
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.scan_delete_page_cd))
            }
        }

        // The editor canvas: ink-dark in both themes so the photo is the brightest thing on screen.
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = Dimens.spaceMd, vertical = Dimens.spaceSm)
                .clip(MaterialTheme.shapes.large)
                .background(OscuraTheme.colors.inkBar),
        ) {
            val shown = if (showResult) state.processed else state.original
            if (shown == null) {
                InkBarsLoader(
                    modifier = Modifier.align(Alignment.Center).width(52.dp),
                    color = OscuraTheme.colors.paper,
                )
            } else if (showResult) {
                Image(
                    bitmap = shown.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().padding(Dimens.spaceSm),
                    contentScale = ContentScale.Fit,
                )
            } else {
                CropEditor(
                    bitmap = shown,
                    quad = state.quad,
                    editKey = state.currentId,
                    onCommit = {
                        haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
                        onQuadCommitted(it)
                    },
                    modifier = Modifier.fillMaxSize().padding(Dimens.spaceSm),
                )
            }
            FilledTonalIconButton(
                onClick = { showResult = !showResult },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(Dimens.spaceSm),
            ) {
                Icon(
                    if (showResult) Icons.Rounded.Crop else Icons.Rounded.Visibility,
                    contentDescription = stringResource(
                        if (showResult) R.string.scan_show_crop_cd else R.string.scan_show_result_cd,
                    ),
                )
            }
        }

        PillSelector(
            options = ScanFilter.entries.map { stringResource(it.labelRes) },
            selectedIndex = state.filter.ordinal,
            onSelect = { onSetFilter(ScanFilter.entries[it]) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.screenPadding),
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = Dimens.screenPadding, vertical = Dimens.spaceSm),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spaceSm),
        ) {
            itemsIndexed(state.pages, key = { _, page -> page.id }) { index, page ->
                PageThumbnail(
                    thumbnail = page.thumbnail,
                    selected = index == state.currentIndex,
                    onClick = { onSelectPage(index) },
                )
            }
            item(key = "add-camera") {
                AddPageTile(
                    icon = Icons.Rounded.AddAPhoto,
                    contentDescription = stringResource(R.string.scan_add_page),
                    onClick = onAddPage,
                )
            }
            item(key = "add-gallery") {
                AddPageTile(
                    icon = Icons.Rounded.AddPhotoAlternate,
                    contentDescription = stringResource(R.string.scan_add_gallery),
                    onClick = onAddGalleryPage,
                )
            }
        }

        Column(modifier = Modifier.padding(start = Dimens.screenPadding, end = Dimens.screenPadding, bottom = Dimens.spaceLg)) {
            // One page can leave as JPG or PDF; several pages are a PDF by nature.
            AnimatedVisibility(visible = state.pages.size == 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = Dimens.spaceMd),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.scan_format_label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    PillSelector(
                        options = listOf(
                            stringResource(R.string.scan_format_jpg),
                            stringResource(R.string.scan_format_pdf),
                        ),
                        selectedIndex = state.format.ordinal,
                        onSelect = { onSetFormat(ScanOutputFormat.entries[it]) },
                        modifier = Modifier.width(168.dp),
                    )
                }
            }
            Button(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onConfirm(true)
                },
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                Icon(Icons.Rounded.Shield, contentDescription = null)
                Text(stringResource(R.string.scan_redact), modifier = Modifier.padding(start = Dimens.spaceSm))
            }
            Spacer(Modifier.height(Dimens.spaceSm))
            OutlinedButton(onClick = { onConfirm(false) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.scan_keep))
            }
        }
    }
}

private val ScanFilter.labelRes: Int
    get() = when (this) {
        ScanFilter.ORIGINAL -> R.string.scan_filter_original
        ScanFilter.DOCUMENT -> R.string.scan_filter_document
        ScanFilter.MONO -> R.string.scan_filter_mono
    }

/**
 * Drag state with an identity that outlives recomposition. The gesture coroutine in
 * `pointerInput` does NOT restart when the composable recomposes, so everything it
 * touches must be stable: this holder is remembered once per page and never replaced.
 * A `remember(quad)`-keyed state would be recreated on every commit, stranding the
 * running gesture writing to a dead snapshot object — frozen handles.
 */
private class QuadEditState(initial: Quad) {
    /** The quad being edited; drawn every frame. */
    var quad by mutableStateOf(initial)

    /** Latest committed quad — the revert target for invalid edits. */
    var committed = initial

    /** True while a handle is held, blocking external overwrites of [quad]. */
    var dragging = false
}

/**
 * The photo with the four draggable corner handles. Dragging updates a local copy for
 * immediate feedback; the quad is committed on release — non-convex edits snap back.
 */
@Composable
private fun CropEditor(
    bitmap: Bitmap,
    quad: Quad,
    editKey: Long,
    onCommit: (Quad) -> Unit,
    modifier: Modifier = Modifier,
) {
    val edit = remember(editKey) { QuadEditState(quad) }
    val currentOnCommit by rememberUpdatedState(onCommit)
    // External quad changes (rotation, page data refresh) flow in between drags.
    LaunchedEffect(quad) {
        edit.committed = quad
        if (!edit.dragging) edit.quad = quad
    }

    val handleColor = MaterialTheme.colorScheme.primary
    val touchRadius = with(LocalDensity.current) { 32.dp.toPx() }

    BoxWithConstraints(modifier) {
        val containerWidth = constraints.maxWidth.toFloat()
        val containerHeight = constraints.maxHeight.toFloat()
        val drawn = remember(bitmap, containerWidth, containerHeight) {
            fitRect(bitmap.width.toFloat(), bitmap.height.toFloat(), containerWidth, containerHeight)
        }

        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
        )

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(editKey, drawn) {
                    var active = -1
                    detectDragGestures(
                        onDragStart = { position ->
                            active = nearestCorner(edit.quad, drawn, position, touchRadius)
                            edit.dragging = active >= 0
                        },
                        onDrag = { change, _ ->
                            if (active >= 0) {
                                change.consume()
                                edit.quad = edit.quad.withCorner(
                                    active,
                                    (change.position.x - drawn.left) / drawn.width,
                                    (change.position.y - drawn.top) / drawn.height,
                                )
                            }
                        },
                        onDragEnd = {
                            if (active >= 0) {
                                if (edit.quad.isConvex()) currentOnCommit(edit.quad) else edit.quad = edit.committed
                            }
                            edit.dragging = false
                            active = -1
                        },
                        onDragCancel = {
                            edit.quad = edit.committed
                            edit.dragging = false
                            active = -1
                        },
                    )
                },
        ) {
            val corners = edit.quad.toPixels(drawn.width, drawn.height)
            val quadPath = Path().apply {
                moveTo(drawn.left + corners[0], drawn.top + corners[1])
                for (i in 1 until 4) lineTo(drawn.left + corners[i * 2], drawn.top + corners[i * 2 + 1])
                close()
            }
            // Dim everything outside the selection.
            val scrim = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(drawn)
                addPath(quadPath)
            }
            drawPath(scrim, color = Color.Black.copy(alpha = 0.55f))
            drawPath(quadPath, color = Color.White, style = Stroke(width = 2.dp.toPx()))
            for (i in 0 until 4) {
                val center = Offset(drawn.left + corners[i * 2], drawn.top + corners[i * 2 + 1])
                drawCircle(Color.Black.copy(alpha = 0.25f), radius = 11.dp.toPx(), center = center)
                drawCircle(Color.White, radius = 10.dp.toPx(), center = center)
                drawCircle(handleColor, radius = 5.5.dp.toPx(), center = center)
            }
        }
    }
}

@Composable
private fun PageThumbnail(thumbnail: Bitmap?, selected: Boolean, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.small
    val borderColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        label = "thumbBorder",
    )
    val emphasis by animateFloatAsState(
        targetValue = if (selected) 1f else 0.82f,
        animationSpec = OscuraMotion.smooth(),
        label = "thumbEmphasis",
    )
    Box(
        modifier = Modifier
            .size(width = 62.dp, height = 82.dp)
            .graphicsLayer {
                alpha = 0.6f + 0.4f * emphasis
                scaleX = 0.94f + 0.06f * emphasis
                scaleY = 0.94f + 0.06f * emphasis
            }
            .border(width = if (selected) 2.dp else 1.dp, color = borderColor, shape = shape)
            .padding(3.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (thumbnail != null) {
            Image(
                bitmap = thumbnail.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        }
    }
}

@Composable
private fun AddPageTile(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val shape = MaterialTheme.shapes.small
    Box(
        modifier = Modifier
            .size(width = 62.dp, height = 82.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

/** Where a bitmap of `w`×`h` lands inside a `cw`×`ch` container under ContentScale.Fit. */
private fun fitRect(w: Float, h: Float, cw: Float, ch: Float): Rect {
    val scale = min(cw / w, ch / h)
    val drawnWidth = w * scale
    val drawnHeight = h * scale
    val left = (cw - drawnWidth) / 2f
    val top = (ch - drawnHeight) / 2f
    return Rect(left, top, left + drawnWidth, top + drawnHeight)
}

private fun nearestCorner(quad: Quad, drawn: Rect, position: Offset, radius: Float): Int {
    var best = -1
    var bestDistance = radius
    for (i in 0 until 4) {
        val x = drawn.left + quad.x(i) * drawn.width
        val y = drawn.top + quad.y(i) * drawn.height
        val distance = hypot(position.x - x, position.y - y)
        if (distance <= bestDistance) {
            bestDistance = distance
            best = i
        }
    }
    return best
}
