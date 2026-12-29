package com.example.feature.editor

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.RoundedCorner
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.util.TimeFormatter
import com.example.domain.model.ImageOverlayItem
import com.example.domain.model.OverlayShadowAnimation
import com.example.domain.model.OverlayShadowMode
import java.util.Locale
import kotlin.math.roundToInt

private enum class OverlayControlTab(val label: String) {
    TRANSFORM("Transform"),
    SHAPE("Radius"),
    SHADOW("Shadow"),
    ANIMATE("Animate")
}

private data class ShadowGradientPreset(
    val label: String,
    val primaryArgb: Long,
    val secondaryArgb: Long,
    val tertiaryArgb: Long,
    val animated: Boolean = true,
    val style: OverlayShadowAnimation = OverlayShadowAnimation.ROTATE
)

private val OverlayShadowPresets = listOf(
    ShadowGradientPreset("Soft Noir", 0xFF000000L, 0xFF1F2937L, 0xFF374151L, animated = false),
    ShadowGradientPreset("Cyber Neon", 0xFF06B6D4L, 0xFF8B5CF6L, 0xFFEC4899L, animated = true, style = OverlayShadowAnimation.ROTATE),
    ShadowGradientPreset("Sunset Glow", 0xFFF97316L, 0xFFEC4899L, 0xFFEF4444L, animated = true, style = OverlayShadowAnimation.BREATHE_GLOW),
    ShadowGradientPreset("Aurora", 0xFF10B981L, 0xFF06B6D4L, 0xFF3B82F6L, animated = true, style = OverlayShadowAnimation.SHIMMER),
    ShadowGradientPreset("Gold Pulse", 0xFFF59E0BL, 0xFFFDE047L, 0xFFEA580CL, animated = true, style = OverlayShadowAnimation.PULSE),
    ShadowGradientPreset("Electric", 0xFF22D3EEL, 0xFF3B82F6L, 0xFFA855F7L, animated = false)
)

private val OverlayColorSwatches = listOf(
    0xFF000000L,
    0xFFFFFFFFL,
    0xFF06B6D4L,
    0xFF3B82F6L,
    0xFF8B5CF6L,
    0xFFEC4899L,
    0xFFEF4444L,
    0xFFF97316L,
    0xFFF59E0BL,
    0xFF10B981L
)

@Composable
fun MediaOverlayControlsPanel(
    overlays: List<ImageOverlayItem>,
    selectedOverlay: ImageOverlayItem?,
    onSelectOverlay: (String?) -> Unit,
    onImportImageOverlay: (Uri) -> Unit,
    onImportVideoOverlay: (Uri) -> Unit,
    onUpdateOverlay: ((ImageOverlayItem) -> ImageOverlayItem) -> Unit,
    onDuplicateOverlay: () -> Unit,
    onDeleteOverlay: () -> Unit,
    onDeleteOverlayById: (String) -> Unit,
    onPreviewLayerAnimation: (Long, Long, Long, String) -> Unit = { _, _, _, _ -> }
) {
    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onImportImageOverlay(uri)
    }
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onImportVideoOverlay(uri)
    }

    var activeTab by remember { mutableStateOf(OverlayControlTab.TRANSFORM) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Add Image / Add Video + layer actions
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilledTonalButton(
                    onClick = {
                        imagePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.testTag("overlay_add_image_button")
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Image", maxLines = 1, softWrap = false)
                }
            }
            item {
                FilledTonalButton(
                    onClick = {
                        videoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    modifier = Modifier.testTag("overlay_add_video_button")
                ) {
                    Icon(Icons.Filled.VideoCall, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Video", maxLines = 1, softWrap = false)
                }
            }
            if (selectedOverlay != null) {
                item {
                    IconButton(
                        onClick = onDuplicateOverlay,
                        modifier = Modifier.testTag("duplicate_overlay_button")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Duplicate overlay")
                    }
                }
                item {
                    IconButton(
                        onClick = onDeleteOverlay,
                        modifier = Modifier.testTag("delete_image_overlay_button")
                    ) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = "Delete overlay",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        // Existing overlays selector row
        if (overlays.isEmpty()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Add a video or image overlay to customize corner radius, border, and animated gradient shadows.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(overlays, key = { it.id }) { item ->
                    val badge = if (item.isVideo) "VID" else "IMG"
                    FilterChip(
                        selected = item.id == selectedOverlay?.id,
                        onClick = { onSelectOverlay(item.id) },
                        label = {
                            Text(
                                text = "$badge • ${item.displayName}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        trailingIcon = {
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .clickable { onDeleteOverlayById(item.id) }
                                    .testTag("delete_overlay_chip_${item.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Delete ${item.displayName}",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    )
                }
            }
        }

        if (selectedOverlay != null) {
            // Segmented control tabs
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(OverlayControlTab.entries) { tab ->
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        label = { Text(tab.label, maxLines = 1, softWrap = false) },
                        modifier = Modifier.testTag("overlay_tab_${tab.name.lowercase(Locale.US)}")
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            AnimatedContent(
                targetState = activeTab,
                label = "overlay_control_tab_content"
            ) { tab ->
                when (tab) {
                    OverlayControlTab.TRANSFORM -> OverlayTransformSection(
                        overlay = selectedOverlay,
                        onUpdateOverlay = onUpdateOverlay
                    )
                    OverlayControlTab.SHAPE -> OverlayShapeRadiusSection(
                        overlay = selectedOverlay,
                        onUpdateOverlay = onUpdateOverlay
                    )
                    OverlayControlTab.SHADOW -> OverlayShadowSection(
                        overlay = selectedOverlay,
                        onUpdateOverlay = onUpdateOverlay
                    )
                    OverlayControlTab.ANIMATE -> LayerAnimationControlsPanel(
                        settings = selectedOverlay.layerAnimation,
                        maxDurationMs = selectedOverlay.durationMs,
                        onUpdate = { next -> onUpdateOverlay { it.copy(layerAnimation = next) } },
                        onPreviewPhase = { phase ->
                            onPreviewLayerAnimation(
                                selectedOverlay.startTimeMs,
                                selectedOverlay.durationMs,
                                selectedOverlay.layerAnimation.outDurationMs,
                                phase
                            )
                        },
                        testTagPrefix = "image_anim"
                    )
                }
            }
        }
    }
}

@Composable
private fun OverlayTransformSection(
    overlay: ImageOverlayItem,
    onUpdateOverlay: ((ImageOverlayItem) -> ImageOverlayItem) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        LabeledOverlaySlider(
            label = "Scale",
            valueText = "${(overlay.scale * 100f).roundToInt()}%",
            value = overlay.scale.coerceIn(0.15f, 1.8f),
            range = 0.15f..1.8f,
            testTag = "overlay_scale_slider",
            onValueChange = { s -> onUpdateOverlay { it.copy(scale = s) } }
        )
        LabeledOverlaySlider(
            label = "Opacity",
            valueText = "${(overlay.opacity * 100f).roundToInt()}%",
            value = overlay.opacity.coerceIn(0.1f, 1f),
            range = 0.1f..1f,
            testTag = "overlay_opacity_slider",
            onValueChange = { op -> onUpdateOverlay { it.copy(opacity = op) } }
        )
        LabeledOverlaySlider(
            label = "Rotation",
            valueText = "${overlay.rotationDegrees.roundToInt()}°",
            value = overlay.rotationDegrees.coerceIn(-180f, 180f),
            range = -180f..180f,
            testTag = "overlay_rotation_slider",
            onValueChange = { r -> onUpdateOverlay { it.copy(rotationDegrees = r) } }
        )

        // Duration row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "Dur ${TimeFormatter.formatDuration(overlay.durationMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false
            )
            IconButton(
                onClick = {
                    onUpdateOverlay { it.copy(durationMs = (it.durationMs - 500L).coerceAtLeast(300L)) }
                },
                modifier = Modifier.testTag("overlay_duration_decrease_button")
            ) {
                Icon(Icons.Filled.Remove, contentDescription = "Decrease overlay duration")
            }
            Slider(
                value = overlay.durationMs.coerceIn(300L, 60_000L).toFloat(),
                onValueChange = { d -> onUpdateOverlay { it.copy(durationMs = d.toLong()) } },
                valueRange = 300f..60_000f,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = {
                    onUpdateOverlay { it.copy(durationMs = (it.durationMs + 500L).coerceAtMost(60_000L)) }
                },
                modifier = Modifier.testTag("overlay_duration_increase_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Increase overlay duration")
            }
        }

        // Video overlay playback options
        if (overlay.isVideo) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Loop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("Loop Video Overlay", style = MaterialTheme.typography.labelMedium)
                        }
                        Switch(
                            checked = overlay.loopVideo,
                            onCheckedChange = { loop -> onUpdateOverlay { it.copy(loopVideo = loop) } },
                            modifier = Modifier.testTag("overlay_loop_video_switch")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = { onUpdateOverlay { it.copy(isMuted = !it.isMuted) } },
                            modifier = Modifier.testTag("overlay_mute_video_button")
                        ) {
                            Icon(
                                imageVector = if (overlay.isMuted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                                contentDescription = if (overlay.isMuted) "Unmute overlay video" else "Mute overlay video"
                            )
                        }
                        Slider(
                            value = if (overlay.isMuted) 0f else overlay.volume.coerceIn(0f, 1f),
                            onValueChange = { v -> onUpdateOverlay { it.copy(isMuted = v <= 0.01f, volume = v) } },
                            valueRange = 0f..1f,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (overlay.isMuted) "Muted" else "${(overlay.volume * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OverlayShapeRadiusSection(
    overlay: ImageOverlayItem,
    onUpdateOverlay: ((ImageOverlayItem) -> ImageOverlayItem) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Filled.RoundedCorner, contentDescription = null, modifier = Modifier.size(16.dp))
            Text("Object Corner Radius", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val presets = listOf(
                "Sharp" to 0f,
                "Soft" to 0.10f,
                "Card" to 0.20f,
                "Pill" to 0.36f,
                "Circle" to 0.50f
            )
            items(presets) { (label, frac) ->
                FilterChip(
                    selected = kotlin.math.abs(overlay.cornerRadius - frac) < 0.025f,
                    onClick = { onUpdateOverlay { it.copy(cornerRadius = frac) } },
                    label = { Text(label, maxLines = 1, softWrap = false) },
                    modifier = Modifier.testTag("overlay_radius_preset_${label.lowercase(Locale.US)}")
                )
            }
        }
        LabeledOverlaySlider(
            label = "Radius",
            valueText = "${(overlay.cornerRadius.coerceIn(0f, 0.5f) * 200f).roundToInt()}%",
            value = overlay.cornerRadius.coerceIn(0f, 0.5f),
            range = 0f..0.5f,
            testTag = "overlay_corner_radius_slider",
            onValueChange = { r -> onUpdateOverlay { it.copy(cornerRadius = r) } }
        )
        LabeledOverlaySlider(
            label = "Border",
            valueText = "${overlay.borderWidth.roundToInt()} dp",
            value = overlay.borderWidth.coerceIn(0f, 16f),
            range = 0f..16f,
            testTag = "overlay_border_width_slider",
            onValueChange = { bw -> onUpdateOverlay { it.copy(borderWidth = bw) } }
        )
        if (overlay.borderWidth > 0.2f) {
            OverlayColorSwatchRow(
                label = "Border Color",
                selectedArgb = overlay.borderColorArgb,
                onSelect = { c -> onUpdateOverlay { it.copy(borderColorArgb = c) } }
            )
        }
    }
}

@Composable
private fun OverlayShadowSection(
    overlay: ImageOverlayItem,
    onUpdateOverlay: ((ImageOverlayItem) -> ImageOverlayItem) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Shadow & Gradient Glow",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = {
                        onUpdateOverlay {
                            it.copy(
                                shadowEnabled = false,
                                shadowMode = OverlayShadowMode.SOLID,
                                shadowRadius = 24f,
                                shadowOffsetX = 0f,
                                shadowOffsetY = 10f,
                                shadowOpacity = 0.72f,
                                shadowColorArgb = 0xFF000000L,
                                shadowSecondaryColorArgb = 0xFF06B6D4L,
                                shadowTertiaryColorArgb = 0xFFEC4899L,
                                shadowGradientAngleDeg = 45f,
                                shadowAnimationStyle = OverlayShadowAnimation.ROTATE,
                                shadowAnimationSpeed = 1f
                            )
                        }
                    },
                    modifier = Modifier.testTag("overlay_shadow_reset_button")
                ) {
                    Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset")
                }
                Switch(
                    checked = overlay.shadowEnabled,
                    onCheckedChange = { enabled -> onUpdateOverlay { it.copy(shadowEnabled = enabled) } },
                    modifier = Modifier.testTag("overlay_shadow_enable_switch")
                )
            }
        }

        // Quick shadow style presets (enables shadow automatically on tap)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(OverlayShadowPresets) { preset ->
                val brush = Brush.linearGradient(
                    colors = listOf(
                        Color(preset.primaryArgb.toInt()),
                        Color(preset.secondaryArgb.toInt()),
                        Color(preset.tertiaryArgb.toInt())
                    )
                )
                Surface(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onUpdateOverlay {
                                it.copy(
                                    shadowEnabled = true,
                                    shadowMode = if (preset.animated) OverlayShadowMode.ANIMATED_GRADIENT else if (preset.primaryArgb == 0xFF000000L) OverlayShadowMode.SOLID else OverlayShadowMode.GRADIENT,
                                    shadowColorArgb = preset.primaryArgb,
                                    shadowSecondaryColorArgb = preset.secondaryArgb,
                                    shadowTertiaryColorArgb = preset.tertiaryArgb,
                                    shadowAnimationStyle = preset.style,
                                    shadowRadius = if (preset.animated) 28f else 22f,
                                    shadowOpacity = if (preset.animated) 0.85f else 0.72f
                                )
                            }
                        },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(brush)
                        )
                        Text(preset.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        if (overlay.shadowEnabled) {
            // Mode selector: Solid / Gradient / Animated
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OverlayShadowMode.entries.forEach { mode ->
                    FilterChip(
                        selected = overlay.shadowMode == mode,
                        onClick = { onUpdateOverlay { it.copy(shadowMode = mode) } },
                        label = { Text(mode.label, maxLines = 1, softWrap = false) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("overlay_shadow_mode_${mode.name.lowercase(Locale.US)}")
                    )
                }
            }

            if (overlay.shadowMode == OverlayShadowMode.ANIMATED_GRADIENT) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(OverlayShadowAnimation.entries) { animStyle ->
                        FilterChip(
                            selected = overlay.shadowAnimationStyle == animStyle,
                            onClick = { onUpdateOverlay { it.copy(shadowAnimationStyle = animStyle) } },
                            label = { Text(animStyle.label, maxLines = 1, softWrap = false) },
                            modifier = Modifier.testTag("overlay_shadow_anim_${animStyle.name.lowercase(Locale.US)}")
                        )
                    }
                }
                LabeledOverlaySlider(
                    label = "Speed",
                    valueText = "${String.format(Locale.US, "%.2f", overlay.shadowAnimationSpeed)}x",
                    value = overlay.shadowAnimationSpeed.coerceIn(0.25f, 3f),
                    range = 0.25f..3f,
                    testTag = "overlay_shadow_speed_slider",
                    onValueChange = { sp -> onUpdateOverlay { it.copy(shadowAnimationSpeed = sp) } }
                )
            }

            OverlayColorSwatchRow(
                label = if (overlay.shadowMode == OverlayShadowMode.SOLID) "Shadow Color" else "Start Color",
                selectedArgb = overlay.shadowColorArgb,
                onSelect = { c -> onUpdateOverlay { it.copy(shadowColorArgb = c) } }
            )
            if (overlay.shadowMode != OverlayShadowMode.SOLID) {
                OverlayColorSwatchRow(
                    label = "End Color",
                    selectedArgb = overlay.shadowSecondaryColorArgb,
                    onSelect = { c -> onUpdateOverlay { it.copy(shadowSecondaryColorArgb = c) } }
                )
            }
            if (overlay.shadowMode == OverlayShadowMode.ANIMATED_GRADIENT) {
                OverlayColorSwatchRow(
                    label = "Accent Color",
                    selectedArgb = overlay.shadowTertiaryColorArgb,
                    onSelect = { c -> onUpdateOverlay { it.copy(shadowTertiaryColorArgb = c) } }
                )
            }

            LabeledOverlaySlider(
                label = "Size / Blur",
                valueText = "${overlay.shadowRadius.roundToInt()}",
                value = overlay.shadowRadius.coerceIn(0f, 64f),
                range = 0f..64f,
                testTag = "overlay_shadow_radius_slider",
                onValueChange = { r -> onUpdateOverlay { it.copy(shadowRadius = r) } }
            )
            LabeledOverlaySlider(
                label = "Opacity",
                valueText = "${(overlay.shadowOpacity * 100f).roundToInt()}%",
                value = overlay.shadowOpacity.coerceIn(0f, 1f),
                range = 0f..1f,
                testTag = "overlay_shadow_opacity_slider",
                onValueChange = { op -> onUpdateOverlay { it.copy(shadowOpacity = op) } }
            )
            if (overlay.shadowMode != OverlayShadowMode.SOLID) {
                LabeledOverlaySlider(
                    label = "Angle",
                    valueText = "${overlay.shadowGradientAngleDeg.roundToInt()}°",
                    value = overlay.shadowGradientAngleDeg.coerceIn(0f, 360f),
                    range = 0f..360f,
                    testTag = "overlay_shadow_angle_slider",
                    onValueChange = { deg -> onUpdateOverlay { it.copy(shadowGradientAngleDeg = deg) } }
                )
            }
            LabeledOverlaySlider(
                label = "Offset X",
                valueText = "${overlay.shadowOffsetX.roundToInt()}",
                value = overlay.shadowOffsetX.coerceIn(-40f, 40f),
                range = -40f..40f,
                testTag = "overlay_shadow_offset_x_slider",
                onValueChange = { ox -> onUpdateOverlay { it.copy(shadowOffsetX = ox) } }
            )
            LabeledOverlaySlider(
                label = "Offset Y",
                valueText = "${overlay.shadowOffsetY.roundToInt()}",
                value = overlay.shadowOffsetY.coerceIn(-40f, 40f),
                range = -40f..40f,
                testTag = "overlay_shadow_offset_y_slider",
                onValueChange = { oy -> onUpdateOverlay { it.copy(shadowOffsetY = oy) } }
            )
        }
    }
}

@Composable
private fun LabeledOverlaySlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    testTag: String,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(64.dp)
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier
                .weight(1f)
                .testTag(testTag)
        )
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(44.dp)
        )
    }
}

@Composable
private fun OverlayColorSwatchRow(
    label: String,
    selectedArgb: Long,
    onSelect: (Long) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(OverlayColorSwatches) { argb ->
                val isSelected = (argb and 0x00FFFFFFL) == (selectedArgb and 0x00FFFFFFL)
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(argb.toInt()))
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            shape = CircleShape
                        )
                        .clickable { onSelect(argb) }
                )
            }
        }
    }
}
