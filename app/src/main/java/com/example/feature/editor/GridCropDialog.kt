package com.example.feature.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.model.CropRectData
import com.example.domain.model.VideoClipItem
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

private enum class CropAspectPreset(val label: String, val ratio: Float?) {
    FREE("Free", null),
    SQUARE("1:1", 1f),
    VERTICAL("9:16", 9f / 16f),
    HORIZONTAL("16:9", 16f / 9f),
    PORTRAIT("4:5", 4f / 5f),
    CLASSIC("4:3", 4f / 3f)
}

private enum class CropDragHandle {
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    TOP,
    BOTTOM,
    LEFT,
    RIGHT,
    MOVE,
    NONE
}

private const val MIN_CROP_SIZE = 0.12f

@Composable
fun GridCropDialog(
    clip: VideoClipItem,
    initialFrameBitmap: Bitmap? = null,
    onLoadFrame: (suspend (VideoClipItem) -> Bitmap?)? = null,
    onApply: (CropRectData) -> Unit,
    onDismiss: () -> Unit
) {
    var left by remember(clip.id) { mutableStateOf(clip.cropRect.left.coerceIn(0f, 1f - MIN_CROP_SIZE)) }
    var top by remember(clip.id) { mutableStateOf(clip.cropRect.top.coerceIn(0f, 1f - MIN_CROP_SIZE)) }
    var right by remember(clip.id) { mutableStateOf(clip.cropRect.right.coerceIn(left + MIN_CROP_SIZE, 1f)) }
    var bottom by remember(clip.id) { mutableStateOf(clip.cropRect.bottom.coerceIn(top + MIN_CROP_SIZE, 1f)) }
    var selectedAspect by remember(clip.id) { mutableStateOf(CropAspectPreset.FREE) }

    var loadedBitmap by remember(clip.id, initialFrameBitmap) { mutableStateOf(initialFrameBitmap) }
    var isLoadingFrame by remember(clip.id) { mutableStateOf(initialFrameBitmap == null && onLoadFrame != null) }

    LaunchedEffect(clip.id, onLoadFrame) {
        if (loadedBitmap == null && onLoadFrame != null) {
            isLoadingFrame = true
            loadedBitmap = runCatching { onLoadFrame(clip) }.getOrNull()
            isLoadingFrame = false
        }
    }

    val frameAspect = remember(loadedBitmap) {
        val bmp = loadedBitmap
        if (bmp != null && bmp.width > 0 && bmp.height > 0) {
            (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.35f, 3.0f)
        } else {
            16f / 9f
        }
    }

    fun applyAspectPreset(preset: CropAspectPreset) {
        selectedAspect = preset
        val targetRatio = preset.ratio ?: return
        // targetRatio is visual width / height in pixels; convert to normalized box relative to frameAspect.
        val normalizedWOverH = targetRatio / frameAspect
        val cx = (left + right) * 0.5f
        val cy = (top + bottom) * 0.5f
        var newW: Float
        var newH: Float
        if (normalizedWOverH >= 1f) {
            newW = 0.92f
            newH = newW / normalizedWOverH
            if (newH > 0.92f) {
                newH = 0.92f
                newW = newH * normalizedWOverH
            }
        } else {
            newH = 0.92f
            newW = newH * normalizedWOverH
            if (newW > 0.92f) {
                newW = 0.92f
                newH = newW / normalizedWOverH
            }
        }
        newW = newW.coerceIn(MIN_CROP_SIZE, 1f)
        newH = newH.coerceIn(MIN_CROP_SIZE, 1f)
        var nl = cx - newW * 0.5f
        var nt = cy - newH * 0.5f
        if (nl < 0f) nl = 0f
        if (nl + newW > 1f) nl = 1f - newW
        if (nt < 0f) nt = 0f
        if (nt + newH > 1f) nt = 1f - newH
        left = nl
        top = nt
        right = (nl + newW).coerceIn(nl + MIN_CROP_SIZE, 1f)
        bottom = (nt + newH).coerceIn(nt + MIN_CROP_SIZE, 1f)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .testTag("grid_crop_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Crop,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Grid Crop Cutter",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            val wPct = ((right - left) * 100f).roundToInt()
                            val hPct = ((bottom - top) * 100f).roundToInt()
                            Text(
                                text = "Drag grid corners, edges, or frame • ${wPct}% × ${hPct}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("grid_crop_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close crop dialog"
                        )
                    }
                }

                // Aspect ratio preset strip
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp)
                ) {
                    items(CropAspectPreset.entries, key = { it.name }) { preset ->
                        FilterChip(
                            selected = selectedAspect == preset,
                            onClick = { applyAspectPreset(preset) },
                            label = {
                                Text(
                                    text = preset.label,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            modifier = Modifier.testTag("crop_aspect_${preset.name.lowercase()}")
                        )
                    }
                }

                // Interactive Grid Frame Stage
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0A0D14))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    val containerW = maxWidth
                    val containerH = maxHeight
                    val containerAspect = containerW / containerH
                    val stageW = if (frameAspect > containerAspect) containerW else containerH * frameAspect
                    val stageH = if (frameAspect > containerAspect) containerW / frameAspect else containerH

                    val currentLeft by rememberUpdatedState(left)
                    val currentTop by rememberUpdatedState(top)
                    val currentRight by rememberUpdatedState(right)
                    val currentBottom by rememberUpdatedState(bottom)
                    val currentAspect by rememberUpdatedState(selectedAspect)
                    val currentFrameAspect by rememberUpdatedState(frameAspect)

                    val density = LocalDensity.current
                    val handleHitPx = with(density) { 28.dp.toPx() }
                    val accentColor = MaterialTheme.colorScheme.primary

                    Box(
                        modifier = Modifier
                            .size(width = stageW, height = stageH)
                            .testTag("grid_crop_canvas_area")
                    ) {
                        val bmp = loadedBitmap
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Video frame preview for cropping",
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else if (isLoadingFrame) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xFF141A24)),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(28.dp))
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xFF161D29)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = clip.displayName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.7f),
                                    maxLines = 1
                                )
                            }
                        }

                        var activeHandle by remember { mutableStateOf(CropDragHandle.NONE) }

                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(clip.id) {
                                    detectDragGestures(
                                        onDragStart = { startOffset ->
                                            val w = size.width.toFloat().coerceAtLeast(1f)
                                            val h = size.height.toFloat().coerceAtLeast(1f)
                                            val lPx = currentLeft * w
                                            val tPx = currentTop * h
                                            val rPx = currentRight * w
                                            val bPx = currentBottom * h
                                            activeHandle = hitTestCropHandle(
                                                pos = startOffset,
                                                rect = Rect(lPx, tPx, rPx, bPx),
                                                hitRadiusPx = handleHitPx
                                            )
                                        },
                                        onDragEnd = { activeHandle = CropDragHandle.NONE },
                                        onDragCancel = { activeHandle = CropDragHandle.NONE },
                                        onDrag = { change, dragAmount ->
                                            if (activeHandle == CropDragHandle.NONE) return@detectDragGestures
                                            change.consume()
                                            val w = size.width.toFloat().coerceAtLeast(1f)
                                            val h = size.height.toFloat().coerceAtLeast(1f)
                                            val dx = dragAmount.x / w
                                            val dy = dragAmount.y / h

                                            var l = currentLeft
                                            var t = currentTop
                                            var r = currentRight
                                            var b = currentBottom
                                            val lockedNormRatio = currentAspect.ratio?.let { it / currentFrameAspect }

                                            when (activeHandle) {
                                                CropDragHandle.MOVE -> {
                                                    val boxW = r - l
                                                    val boxH = b - t
                                                    l = (l + dx).coerceIn(0f, 1f - boxW)
                                                    t = (t + dy).coerceIn(0f, 1f - boxH)
                                                    r = l + boxW
                                                    b = t + boxH
                                                }
                                                CropDragHandle.TOP_LEFT -> {
                                                    l = (l + dx).coerceIn(0f, r - MIN_CROP_SIZE)
                                                    t = (t + dy).coerceIn(0f, b - MIN_CROP_SIZE)
                                                    if (lockedNormRatio != null) {
                                                        val candW = r - l
                                                        val neededH = (candW / lockedNormRatio).coerceIn(MIN_CROP_SIZE, b)
                                                        t = (b - neededH).coerceIn(0f, b - MIN_CROP_SIZE)
                                                        val actualW = ((b - t) * lockedNormRatio).coerceIn(MIN_CROP_SIZE, r)
                                                        l = (r - actualW).coerceIn(0f, r - MIN_CROP_SIZE)
                                                    }
                                                }
                                                CropDragHandle.TOP_RIGHT -> {
                                                    r = (r + dx).coerceIn(l + MIN_CROP_SIZE, 1f)
                                                    t = (t + dy).coerceIn(0f, b - MIN_CROP_SIZE)
                                                    if (lockedNormRatio != null) {
                                                        val candW = r - l
                                                        val neededH = (candW / lockedNormRatio).coerceIn(MIN_CROP_SIZE, b)
                                                        t = (b - neededH).coerceIn(0f, b - MIN_CROP_SIZE)
                                                        val actualW = ((b - t) * lockedNormRatio).coerceIn(MIN_CROP_SIZE, 1f - l)
                                                        r = (l + actualW).coerceIn(l + MIN_CROP_SIZE, 1f)
                                                    }
                                                }
                                                CropDragHandle.BOTTOM_LEFT -> {
                                                    l = (l + dx).coerceIn(0f, r - MIN_CROP_SIZE)
                                                    b = (b + dy).coerceIn(t + MIN_CROP_SIZE, 1f)
                                                    if (lockedNormRatio != null) {
                                                        val candW = r - l
                                                        val neededH = (candW / lockedNormRatio).coerceIn(MIN_CROP_SIZE, 1f - t)
                                                        b = (t + neededH).coerceIn(t + MIN_CROP_SIZE, 1f)
                                                        val actualW = ((b - t) * lockedNormRatio).coerceIn(MIN_CROP_SIZE, r)
                                                        l = (r - actualW).coerceIn(0f, r - MIN_CROP_SIZE)
                                                    }
                                                }
                                                CropDragHandle.BOTTOM_RIGHT -> {
                                                    r = (r + dx).coerceIn(l + MIN_CROP_SIZE, 1f)
                                                    b = (b + dy).coerceIn(t + MIN_CROP_SIZE, 1f)
                                                    if (lockedNormRatio != null) {
                                                        val candW = r - l
                                                        val neededH = (candW / lockedNormRatio).coerceIn(MIN_CROP_SIZE, 1f - t)
                                                        b = (t + neededH).coerceIn(t + MIN_CROP_SIZE, 1f)
                                                        val actualW = ((b - t) * lockedNormRatio).coerceIn(MIN_CROP_SIZE, 1f - l)
                                                        r = (l + actualW).coerceIn(l + MIN_CROP_SIZE, 1f)
                                                    }
                                                }
                                                CropDragHandle.LEFT -> {
                                                    l = (l + dx).coerceIn(0f, r - MIN_CROP_SIZE)
                                                    if (lockedNormRatio != null) {
                                                        val desiredH = ((r - l) / lockedNormRatio).coerceIn(MIN_CROP_SIZE, 1f)
                                                        val cy = (t + b) * 0.5f
                                                        t = (cy - desiredH * 0.5f).coerceIn(0f, 1f - desiredH)
                                                        b = t + desiredH
                                                        l = (r - (b - t) * lockedNormRatio).coerceIn(0f, r - MIN_CROP_SIZE)
                                                    }
                                                }
                                                CropDragHandle.RIGHT -> {
                                                    r = (r + dx).coerceIn(l + MIN_CROP_SIZE, 1f)
                                                    if (lockedNormRatio != null) {
                                                        val desiredH = ((r - l) / lockedNormRatio).coerceIn(MIN_CROP_SIZE, 1f)
                                                        val cy = (t + b) * 0.5f
                                                        t = (cy - desiredH * 0.5f).coerceIn(0f, 1f - desiredH)
                                                        b = t + desiredH
                                                        r = (l + (b - t) * lockedNormRatio).coerceIn(l + MIN_CROP_SIZE, 1f)
                                                    }
                                                }
                                                CropDragHandle.TOP -> {
                                                    t = (t + dy).coerceIn(0f, b - MIN_CROP_SIZE)
                                                    if (lockedNormRatio != null) {
                                                        val desiredW = ((b - t) * lockedNormRatio).coerceIn(MIN_CROP_SIZE, 1f)
                                                        val cx = (l + r) * 0.5f
                                                        l = (cx - desiredW * 0.5f).coerceIn(0f, 1f - desiredW)
                                                        r = l + desiredW
                                                        t = (b - (r - l) / lockedNormRatio).coerceIn(0f, b - MIN_CROP_SIZE)
                                                    }
                                                }
                                                CropDragHandle.BOTTOM -> {
                                                    b = (b + dy).coerceIn(t + MIN_CROP_SIZE, 1f)
                                                    if (lockedNormRatio != null) {
                                                        val desiredW = ((b - t) * lockedNormRatio).coerceIn(MIN_CROP_SIZE, 1f)
                                                        val cx = (l + r) * 0.5f
                                                        l = (cx - desiredW * 0.5f).coerceIn(0f, 1f - desiredW)
                                                        r = l + desiredW
                                                        b = (t + (r - l) / lockedNormRatio).coerceIn(t + MIN_CROP_SIZE, 1f)
                                                    }
                                                }
                                                CropDragHandle.NONE -> Unit
                                            }
                                            left = l
                                            top = t
                                            right = r
                                            bottom = b
                                        }
                                    )
                                }
                        ) {
                            val w = size.width
                            val h = size.height
                            val lPx = left * w
                            val tPx = top * h
                            val rPx = right * w
                            val bPx = bottom * h
                            val boxW = (rPx - lPx).coerceAtLeast(1f)
                            val boxH = (bPx - tPx).coerceAtLeast(1f)

                            // Darkened scrim outside crop area
                            val scrim = Color.Black.copy(alpha = 0.62f)
                            if (tPx > 0f) {
                                drawRect(color = scrim, topLeft = Offset.Zero, size = Size(w, tPx))
                            }
                            if (bPx < h) {
                                drawRect(color = scrim, topLeft = Offset(0f, bPx), size = Size(w, h - bPx))
                            }
                            if (lPx > 0f) {
                                drawRect(color = scrim, topLeft = Offset(0f, tPx), size = Size(lPx, boxH))
                            }
                            if (rPx < w) {
                                drawRect(color = scrim, topLeft = Offset(rPx, tPx), size = Size(w - rPx, boxH))
                            }

                            // Rule-of-thirds inner grid lines
                            val gridColor = Color.White.copy(alpha = 0.52f)
                            val gridStroke = 1.dp.toPx()
                            for (i in 1..2) {
                                val gx = lPx + boxW * (i / 3f)
                                drawLine(
                                    color = gridColor,
                                    start = Offset(gx, tPx),
                                    end = Offset(gx, bPx),
                                    strokeWidth = gridStroke
                                )
                                val gy = tPx + boxH * (i / 3f)
                                drawLine(
                                    color = gridColor,
                                    start = Offset(lPx, gy),
                                    end = Offset(rPx, gy),
                                    strokeWidth = gridStroke
                                )
                            }

                            // Main crop frame border
                            drawRect(
                                color = Color.White,
                                topLeft = Offset(lPx, tPx),
                                size = Size(boxW, boxH),
                                style = Stroke(width = 1.8.dp.toPx())
                            )

                            // Bold L-shaped corner handles
                            val cornerLen = min(22.dp.toPx(), min(boxW, boxH) * 0.3f)
                            val cornerStroke = 4.dp.toPx()
                            val handleColor = accentColor

                            // Top-left
                            drawLine(handleColor, Offset(lPx, tPx), Offset(lPx + cornerLen, tPx), cornerStroke, StrokeCap.Round)
                            drawLine(handleColor, Offset(lPx, tPx), Offset(lPx, tPx + cornerLen), cornerStroke, StrokeCap.Round)
                            // Top-right
                            drawLine(handleColor, Offset(rPx, tPx), Offset(rPx - cornerLen, tPx), cornerStroke, StrokeCap.Round)
                            drawLine(handleColor, Offset(rPx, tPx), Offset(rPx, tPx + cornerLen), cornerStroke, StrokeCap.Round)
                            // Bottom-left
                            drawLine(handleColor, Offset(lPx, bPx), Offset(lPx + cornerLen, bPx), cornerStroke, StrokeCap.Round)
                            drawLine(handleColor, Offset(lPx, bPx), Offset(lPx, bPx - cornerLen), cornerStroke, StrokeCap.Round)
                            // Bottom-right
                            drawLine(handleColor, Offset(rPx, bPx), Offset(rPx - cornerLen, bPx), cornerStroke, StrokeCap.Round)
                            drawLine(handleColor, Offset(rPx, bPx), Offset(rPx, bPx - cornerLen), cornerStroke, StrokeCap.Round)

                            // Mid-edge pill handles
                            val pillLong = min(24.dp.toPx(), min(boxW, boxH) * 0.35f)
                            val pillShort = 4.dp.toPx()
                            val midX = (lPx + rPx) * 0.5f
                            val midY = (tPx + bPx) * 0.5f
                            val cr = CornerRadius(pillShort, pillShort)
                            drawRoundRect(
                                color = Color.White,
                                topLeft = Offset(midX - pillLong * 0.5f, tPx - pillShort * 0.5f),
                                size = Size(pillLong, pillShort),
                                cornerRadius = cr
                            )
                            drawRoundRect(
                                color = Color.White,
                                topLeft = Offset(midX - pillLong * 0.5f, bPx - pillShort * 0.5f),
                                size = Size(pillLong, pillShort),
                                cornerRadius = cr
                            )
                            drawRoundRect(
                                color = Color.White,
                                topLeft = Offset(lPx - pillShort * 0.5f, midY - pillLong * 0.5f),
                                size = Size(pillShort, pillLong),
                                cornerRadius = cr
                            )
                            drawRoundRect(
                                color = Color.White,
                                topLeft = Offset(rPx - pillShort * 0.5f, midY - pillLong * 0.5f),
                                size = Size(pillShort, pillLong),
                                cornerRadius = cr
                            )
                        }
                    }
                }

                // Bottom action row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(
                        onClick = {
                            left = 0f
                            top = 0f
                            right = 1f
                            bottom = 1f
                            selectedAspect = CropAspectPreset.FREE
                        },
                        modifier = Modifier.testTag("grid_crop_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Reset", maxLines = 1, softWrap = false)
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("grid_crop_cancel_button")
                        ) {
                            Text("Cancel", maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = {
                                onApply(
                                    CropRectData(
                                        left = left.coerceIn(0f, 1f - MIN_CROP_SIZE),
                                        top = top.coerceIn(0f, 1f - MIN_CROP_SIZE),
                                        right = right.coerceIn(left + MIN_CROP_SIZE, 1f),
                                        bottom = bottom.coerceIn(top + MIN_CROP_SIZE, 1f)
                                    )
                                )
                            },
                            modifier = Modifier.testTag("grid_crop_apply_button")
                        ) {
                            Text("Apply Crop", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

private fun hitTestCropHandle(
    pos: Offset,
    rect: Rect,
    hitRadiusPx: Float
): CropDragHandle {
    val corners = listOf(
        CropDragHandle.TOP_LEFT to Offset(rect.left, rect.top),
        CropDragHandle.TOP_RIGHT to Offset(rect.right, rect.top),
        CropDragHandle.BOTTOM_LEFT to Offset(rect.left, rect.bottom),
        CropDragHandle.BOTTOM_RIGHT to Offset(rect.right, rect.bottom)
    )
    corners.minByOrNull { hypot(pos.x - it.second.x, pos.y - it.second.y) }?.let { (handle, pt) ->
        if (hypot(pos.x - pt.x, pos.y - pt.y) <= hitRadiusPx) {
            return handle
        }
    }

    val withinV = pos.y in (rect.top - hitRadiusPx)..(rect.bottom + hitRadiusPx)
    val withinH = pos.x in (rect.left - hitRadiusPx)..(rect.right + hitRadiusPx)
    if (withinV && abs(pos.x - rect.left) <= hitRadiusPx) return CropDragHandle.LEFT
    if (withinV && abs(pos.x - rect.right) <= hitRadiusPx) return CropDragHandle.RIGHT
    if (withinH && abs(pos.y - rect.top) <= hitRadiusPx) return CropDragHandle.TOP
    if (withinH && abs(pos.y - rect.bottom) <= hitRadiusPx) return CropDragHandle.BOTTOM

    if (pos.x in rect.left..rect.right && pos.y in rect.top..rect.bottom) {
        return CropDragHandle.MOVE
    }
    return CropDragHandle.NONE
}
