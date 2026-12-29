package com.example.feature.editor

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.unit.sp
import com.example.domain.model.MotionTrackerItem
import com.example.domain.model.TrackerCoverType
import com.example.domain.model.VideoClipItem
import com.example.engine.video.NormalizedBox
import kotlin.math.hypot
import kotlin.math.min

private val TRACKER_EMOJI_OPTIONS = listOf("😎", "😂", "🙈", "⭐", "❤️", "🔥", "🤖", "🎭", "blur", "😀", "👑", "🚫").filter { it != "blur" }
private val TRACKER_BADGE_COLORS = listOf(0xFF0F172AL, 0xFFEF4444L, 0xFF3B82F6L, 0xFF10B981L, 0xFFF59E0BL, 0xFF8B5CF6L, 0xFFFFFFFFL)

private enum class TrackerDragMode { MOVE, RESIZE_BR, NONE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MotionTrackerSheet(
    clip: VideoClipItem,
    isTracking: Boolean,
    trackingProgress: Float,
    onLoadFrame: suspend (VideoClipItem) -> Bitmap?,
    onImportCoverImage: (Uri, (String?) -> Unit) -> Unit,
    onStartTracking: (
        label: String,
        initialBox: NormalizedBox,
        coverType: TrackerCoverType,
        stickerEmoji: String,
        coverImagePath: String?,
        badgeColorArgb: Long,
        blurStrength: Float,
        scaleMultiplier: Float
    ) -> Unit,
    onCancelTracking: () -> Unit,
    onToggleTracker: (String) -> Unit,
    onDeleteTracker: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var frameBitmap by remember(clip.id) { mutableStateOf<Bitmap?>(null) }
    var isLoadingFrame by remember(clip.id) { mutableStateOf(true) }

    var label by remember(clip.id) { mutableStateOf("Face") }
    var centerX by remember(clip.id) { mutableStateOf(0.5f) }
    var centerY by remember(clip.id) { mutableStateOf(0.42f) }
    var boxW by remember(clip.id) { mutableStateOf(0.26f) }
    var boxH by remember(clip.id) { mutableStateOf(0.28f) }

    var coverType by remember(clip.id) { mutableStateOf(TrackerCoverType.BLUR) }
    var selectedEmoji by remember(clip.id) { mutableStateOf("😎") }
    var selectedImagePath by remember(clip.id) { mutableStateOf<String?>(null) }
    var selectedBadgeColor by remember(clip.id) { mutableStateOf(0xFF0F172AL) }
    var blurStrength by remember(clip.id) { mutableStateOf(0.75f) }
    var scaleMultiplier by remember(clip.id) { mutableStateOf(1.18f) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            onImportCoverImage(uri) { savedPath ->
                if (!savedPath.isNullOrBlank()) {
                    selectedImagePath = savedPath
                    coverType = TrackerCoverType.IMAGE
                }
            }
        }
    }

    LaunchedEffect(clip.id) {
        isLoadingFrame = true
        frameBitmap = runCatching { onLoadFrame(clip) }.getOrNull()
        isLoadingFrame = false
    }

    val frameAspect = remember(frameBitmap) {
        val bmp = frameBitmap
        if (bmp != null && bmp.width > 0 && bmp.height > 0) {
            (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.4f, 2.8f)
        } else {
            16f / 9f
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            if (!isTracking) onDismiss()
        },
        sheetState = sheetState,
        sheetMaxWidth = 640.dp,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.GpsFixed,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "Motion Tracker",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Place box on face, hand, leg, or object to track & hide",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("motion_tracker_close_button")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close motion tracker")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Frame target selector
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(230.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0A0D14))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                val containerAspect = maxWidth / maxHeight
                val stageW = if (frameAspect > containerAspect) maxWidth else maxHeight * frameAspect
                val stageH = if (frameAspect > containerAspect) maxWidth / frameAspect else maxHeight

                val curCx by rememberUpdatedState(centerX)
                val curCy by rememberUpdatedState(centerY)
                val curW by rememberUpdatedState(boxW)
                val curH by rememberUpdatedState(boxH)
                val handleRadiusPx = with(LocalDensity.current) { 26.dp.toPx() }
                val accent = MaterialTheme.colorScheme.primary

                Box(
                    modifier = Modifier
                        .size(width = stageW, height = stageH)
                        .testTag("motion_tracker_frame_box")
                ) {
                    val bmp = frameBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Frame for selecting motion tracker target",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (isLoadingFrame) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(26.dp))
                        }
                    }

                    var dragMode by remember { mutableStateOf(TrackerDragMode.NONE) }
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(clip.id) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        val w = size.width.toFloat().coerceAtLeast(1f)
                                        val h = size.height.toFloat().coerceAtLeast(1f)
                                        val rect = Rect(
                                            (curCx - curW * 0.5f) * w,
                                            (curCy - curH * 0.5f) * h,
                                            (curCx + curW * 0.5f) * w,
                                            (curCy + curH * 0.5f) * h
                                        )
                                        val br = Offset(rect.right, rect.bottom)
                                        dragMode = when {
                                            hypot(start.x - br.x, start.y - br.y) <= handleRadiusPx -> TrackerDragMode.RESIZE_BR
                                            start.x in (rect.left - 18f)..(rect.right + 18f) &&
                                                start.y in (rect.top - 18f)..(rect.bottom + 18f) -> TrackerDragMode.MOVE
                                            else -> {
                                                // Tapping outside re-centers box directly on target
                                                val nw = curW
                                                val nh = curH
                                                centerX = (start.x / w).coerceIn(nw * 0.5f, 1f - nw * 0.5f)
                                                centerY = (start.y / h).coerceIn(nh * 0.5f, 1f - nh * 0.5f)
                                                TrackerDragMode.MOVE
                                            }
                                        }
                                    },
                                    onDragEnd = { dragMode = TrackerDragMode.NONE },
                                    onDragCancel = { dragMode = TrackerDragMode.NONE },
                                    onDrag = { change, dragAmount ->
                                        if (dragMode == TrackerDragMode.NONE) return@detectDragGestures
                                        change.consume()
                                        val w = size.width.toFloat().coerceAtLeast(1f)
                                        val h = size.height.toFloat().coerceAtLeast(1f)
                                        val dx = dragAmount.x / w
                                        val dy = dragAmount.y / h
                                        if (dragMode == TrackerDragMode.MOVE) {
                                            centerX = (curCx + dx).coerceIn(curW * 0.5f, 1f - curW * 0.5f)
                                            centerY = (curCy + dy).coerceIn(curH * 0.5f, 1f - curH * 0.5f)
                                        } else {
                                            val nextW = (curW + dx * 2f).coerceIn(0.08f, 0.85f)
                                            val nextH = (curH + dy * 2f).coerceIn(0.08f, 0.85f)
                                            boxW = nextW
                                            boxH = nextH
                                            centerX = curCx.coerceIn(nextW * 0.5f, 1f - nextW * 0.5f)
                                            centerY = curCy.coerceIn(nextH * 0.5f, 1f - nextH * 0.5f)
                                        }
                                    }
                                )
                            }
                    ) {
                        val w = size.width
                        val h = size.height
                        val bw = boxW * w
                        val bh = boxH * h
                        val left = centerX * w - bw * 0.5f
                        val top = centerY * h - bh * 0.5f
                        val rectSize = Size(bw, bh)

                        drawRoundRect(
                            color = accent.copy(alpha = 0.22f),
                            topLeft = Offset(left, top),
                            size = rectSize,
                            cornerRadius = CornerRadius(12f, 12f)
                        )
                        drawRoundRect(
                            color = accent,
                            topLeft = Offset(left, top),
                            size = rectSize,
                            cornerRadius = CornerRadius(12f, 12f),
                            style = Stroke(width = 2.5.dp.toPx())
                        )

                        // Center crosshair
                        val cx = centerX * w
                        val cy = centerY * h
                        val chLen = min(bw, bh) * 0.18f
                        drawLine(Color.White, Offset(cx - chLen, cy), Offset(cx + chLen, cy), 1.5.dp.toPx(), StrokeCap.Round)
                        drawLine(Color.White, Offset(cx, cy - chLen), Offset(cx, cy + chLen), 1.5.dp.toPx(), StrokeCap.Round)

                        // Resize handle dot (bottom-right)
                        drawCircle(Color.White, radius = 8.dp.toPx(), center = Offset(left + bw, top + bh))
                        drawCircle(accent, radius = 5.dp.toPx(), center = Offset(left + bw, top + bh))
                    }
                }
            }

            // Label & quick presets
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it.take(20) },
                        label = { Text("Target Label") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("motion_tracker_label_input")
                    )
                    listOf("Face", "Hand", "Leg", "Logo").forEach { quick ->
                        FilterChip(
                            selected = label == quick,
                            onClick = { label = quick },
                            label = { Text(quick, maxLines = 1, softWrap = false) }
                        )
                    }
                }

                // Cover style chips
                Text(
                    text = "Hide / Cover With",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(TrackerCoverType.entries, key = { it.name }) { type ->
                        FilterChip(
                            selected = coverType == type,
                            onClick = {
                                coverType = type
                                if (type == TrackerCoverType.IMAGE && selectedImagePath == null) {
                                    imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                            },
                            label = { Text(type.label, maxLines = 1, softWrap = false) },
                            modifier = Modifier.testTag("tracker_cover_${type.name.lowercase()}")
                        )
                    }
                }

                when (coverType) {
                    TrackerCoverType.STICKER -> {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(TRACKER_EMOJI_OPTIONS) { emoji ->
                                val selected = selectedEmoji == emoji
                                Surface(
                                    shape = CircleShape,
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(CircleShape)
                                        .border(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                            shape = CircleShape
                                        )
                                        .clickable { selectedEmoji = emoji }
                                ) {
                                    Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                                        Text(emoji, fontSize = 22.sp)
                                    }
                                }
                            }
                        }
                    }
                    TrackerCoverType.IMAGE -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                modifier = Modifier.testTag("tracker_pick_image_button")
                            ) {
                                Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(if (selectedImagePath == null) "Choose Cover Image" else "Change Image", maxLines = 1)
                            }
                            if (!selectedImagePath.isNullOrBlank()) {
                                Text(
                                    text = "Image ready",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    TrackerCoverType.SOLID_BADGE -> {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(TRACKER_BADGE_COLORS) { colorLong ->
                                val selected = selectedBadgeColor == colorLong
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color(colorLong))
                                        .border(
                                            width = if (selected) 3.dp else 1.dp,
                                            color = if (selected) MaterialTheme.colorScheme.primary else Color.Gray,
                                            shape = CircleShape
                                        )
                                        .clickable { selectedBadgeColor = colorLong }
                                )
                            }
                        }
                    }
                    TrackerCoverType.BLUR, TrackerCoverType.MOSAIC -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Strength", style = MaterialTheme.typography.labelSmall)
                            Slider(
                                value = blurStrength,
                                onValueChange = { blurStrength = it },
                                valueRange = 0.25f..1f,
                                modifier = Modifier.weight(1f)
                            )
                            Text("${(blurStrength * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                // Cover size multiplier
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Cover Size", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = scaleMultiplier,
                        onValueChange = { scaleMultiplier = it },
                        valueRange = 0.8f..2.0f,
                        modifier = Modifier.weight(1f)
                    )
                    Text("${(scaleMultiplier * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                }

                if (isTracking) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Tracking motion across video frames... ${(trackingProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        LinearProgressIndicator(
                            progress = { trackingProgress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = onCancelTracking,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("motion_tracker_cancel_button")
                        ) {
                            Text("Cancel Tracking")
                        }
                    }
                } else {
                    Button(
                        onClick = {
                            onStartTracking(
                                label.ifBlank { "Object" },
                                NormalizedBox(centerX, centerY, boxW, boxH),
                                coverType,
                                selectedEmoji,
                                selectedImagePath,
                                selectedBadgeColor,
                                blurStrength,
                                scaleMultiplier
                            )
                        },
                        enabled = coverType != TrackerCoverType.IMAGE || !selectedImagePath.isNullOrBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("motion_tracker_start_button")
                    ) {
                        Icon(Icons.Filled.GpsFixed, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("Start Motion Tracking & Hide", maxLines = 1)
                    }
                }

                // Existing trackers on this clip
                if (clip.motionTrackers.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = "Active Trackers (${clip.motionTrackers.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    clip.motionTrackers.forEach { tracker ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${tracker.label} • ${tracker.coverType.label}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "${tracker.points.size} tracked keyframes",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row {
                                    IconButton(
                                        onClick = { onToggleTracker(tracker.id) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = if (tracker.enabled) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                            contentDescription = if (tracker.enabled) "Hide tracker" else "Show tracker",
                                            tint = if (tracker.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteTracker(tracker.id) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Delete tracker",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
