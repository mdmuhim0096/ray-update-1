package com.example.feature.filters

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.example.core.util.TimeFormatter
import com.example.domain.model.AdjustmentSettings
import com.example.domain.model.FilterSettings
import com.example.domain.model.HslAdjustment
import com.example.domain.model.HslChannel
import com.example.domain.model.VideoClipItem
import com.example.domain.model.VideoFilterPreset
import com.example.feature.editor.VisualFilterTile
import kotlin.math.roundToInt

private enum class AdjustParam(val label: String, val isBipolar: Boolean) {
    BRIGHTNESS("Brightness", true),
    CONTRAST("Contrast", true),
    SATURATION("Saturation", true),
    EXPOSURE("Exposure", true),
    TEMPERATURE("Temperature", true),
    TINT("Tint", true),
    HIGHLIGHTS("Highlights", true),
    SHADOWS("Shadows", true),
    SHARPEN("Sharpen", false),
    FADE("Fade", false),
    VIGNETTE("Vignette", false)
}

@Composable
fun FiltersPanel(
    selectedClip: VideoClipItem?,
    selectedFilter: FilterSettings? = null,
    isEditMode: Boolean = false,
    playheadMillis: Long = 0L,
    onSelectFilterLayer: (String) -> Unit = {},
    onAddNewFilterLayer: () -> Unit = {},
    onSelectFilter: (VideoFilterPreset, Float) -> Unit,
    onUpdateFilterIntensity: (Float) -> Unit = {},
    onDeleteFilterLayer: (String) -> Unit = { onSelectFilter(VideoFilterPreset.NONE, 1f) },
    useGrid: Boolean = true
) {
    if (selectedClip == null) {
        Text(
            text = "Select a video or image clip to apply filters.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
        return
    }

    val existingFilters = selectedClip.effectiveFilters
    val activeFilter = selectedFilter
    val currentIntensity = if (isEditMode && activeFilter != null) activeFilter.intensity else 1f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (existingFilters.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item(key = "add_new_filter_chip") {
                    FilterChip(
                        selected = !isEditMode,
                        onClick = onAddNewFilterLayer,
                        leadingIcon = {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                        },
                        label = {
                            Text("New", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                        },
                        modifier = Modifier.testTag("filter_add_new_chip")
                    )
                }
                items(existingFilters, key = { it.id }) { layer ->
                    FilterChip(
                        selected = isEditMode && activeFilter?.id == layer.id,
                        onClick = { onSelectFilterLayer(layer.id) },
                        label = {
                            Text(
                                text = "${layer.preset.label} • ${TimeFormatter.formatDuration(layer.startOffsetMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        modifier = Modifier.testTag("filter_layer_chip_${layer.id}")
                    )
                }
            }
        }

        Text(
            text = if (!isEditMode) {
                "Tap any filter to add a new layer at ${TimeFormatter.formatDuration(playheadMillis)}."
            } else {
                "Editing ${activeFilter?.preset?.label ?: "filter"} • Tap a preset to replace it, or + New to stack."
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp)
        )

        if (useGrid) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 84.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 320.dp)
            ) {
                items(VideoFilterPreset.entries, key = { it.name }) { preset ->
                    VisualFilterTile(
                        preset = preset,
                        isSelected = isEditMode && activeFilter != null && activeFilter.preset == preset,
                        fillWidth = true,
                        onClick = {
                            if (preset == VideoFilterPreset.NONE) {
                                if (activeFilter != null) onDeleteFilterLayer(activeFilter.id)
                            } else {
                                onSelectFilter(preset, currentIntensity)
                            }
                        }
                    )
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(VideoFilterPreset.entries) { preset ->
                    VisualFilterTile(
                        preset = preset,
                        isSelected = isEditMode && activeFilter != null && activeFilter.preset == preset,
                        onClick = {
                            if (preset == VideoFilterPreset.NONE) {
                                if (activeFilter != null) onDeleteFilterLayer(activeFilter.id)
                            } else {
                                onSelectFilter(preset, currentIntensity)
                            }
                        }
                    )
                }
            }
        }

        if (activeFilter != null && activeFilter.preset != VideoFilterPreset.NONE) {
            Text(
                text = "Adjusting: ${activeFilter.preset.label} • ${TimeFormatter.formatDuration(activeFilter.startOffsetMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Intensity",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
                Slider(
                    value = activeFilter.intensity.coerceIn(0f, 1f),
                    onValueChange = onUpdateFilterIntensity,
                    valueRange = 0f..1f,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${(activeFilter.intensity * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    softWrap = false
                )
                IconButton(
                    onClick = { onDeleteFilterLayer(activeFilter.id) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("delete_filter_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Clear filter",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

private enum class AdjustMode(val label: String) {
    BASIC("Basic"),
    HSL("HSL")
}

@Composable
fun AdjustmentsPanel(
    selectedClip: VideoClipItem?,
    onUpdateAdjustments: ((AdjustmentSettings) -> AdjustmentSettings) -> Unit,
    onReset: () -> Unit
) {
    if (selectedClip == null) {
        Text(
            text = "Select a clip to adjust color and lighting.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
        return
    }

    var adjustMode by remember { mutableStateOf(AdjustMode.BASIC) }
    var activeParam by remember { mutableStateOf(AdjustParam.BRIGHTNESS) }
    var activeHslChannel by remember { mutableStateOf(HslChannel.RED) }
    val adj = selectedClip.adjustments

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AdjustMode.entries.forEach { mode ->
                FilterChip(
                    selected = adjustMode == mode,
                    onClick = { adjustMode = mode },
                    label = {
                        Text(
                            text = if (mode == AdjustMode.HSL && adj.hasHslAdjustments()) "HSL •" else mode.label,
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    modifier = Modifier.testTag("adjust_mode_${mode.name.lowercase()}")
                )
            }
        }

        if (adjustMode == AdjustMode.BASIC) {
            val currentValue = when (activeParam) {
                AdjustParam.BRIGHTNESS -> adj.brightness
                AdjustParam.CONTRAST -> adj.contrast
                AdjustParam.SATURATION -> adj.saturation
                AdjustParam.EXPOSURE -> adj.exposure
                AdjustParam.TEMPERATURE -> adj.temperature
                AdjustParam.TINT -> adj.tint
                AdjustParam.HIGHLIGHTS -> adj.highlights
                AdjustParam.SHADOWS -> adj.shadows
                AdjustParam.SHARPEN -> adj.sharpen
                AdjustParam.FADE -> adj.fade
                AdjustParam.VIGNETTE -> adj.vignette
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(AdjustParam.entries) { param ->
                    FilterChip(
                        selected = activeParam == param,
                        onClick = { activeParam = param },
                        label = { Text(param.label, maxLines = 1, softWrap = false) }
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${(currentValue * 100).toInt()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false
                )
                val adjRange = if (activeParam.isBipolar) -1f..1f else 0f..1f
                Slider(
                    value = currentValue.coerceIn(adjRange.start, adjRange.endInclusive),
                    onValueChange = { v ->
                        onUpdateAdjustments { old ->
                            when (activeParam) {
                                AdjustParam.BRIGHTNESS -> old.copy(brightness = v)
                                AdjustParam.CONTRAST -> old.copy(contrast = v)
                                AdjustParam.SATURATION -> old.copy(saturation = v)
                                AdjustParam.EXPOSURE -> old.copy(exposure = v)
                                AdjustParam.TEMPERATURE -> old.copy(temperature = v)
                                AdjustParam.TINT -> old.copy(tint = v)
                                AdjustParam.HIGHLIGHTS -> old.copy(highlights = v)
                                AdjustParam.SHADOWS -> old.copy(shadows = v)
                                AdjustParam.SHARPEN -> old.copy(sharpen = v)
                                AdjustParam.FADE -> old.copy(fade = v)
                                AdjustParam.VIGNETTE -> old.copy(vignette = v)
                            }
                        }
                    },
                    valueRange = adjRange,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onReset) {
                    Text("Reset", maxLines = 1, softWrap = false)
                }
            }
        } else {
            val chAdj = adj.hslFor(activeHslChannel)

            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(HslChannel.entries, key = { it.name }) { channel ->
                    val isSelected = activeHslChannel == channel
                    val isModified = !adj.hslFor(channel).isDefault()
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable { activeHslChannel = channel }
                            .padding(2.dp)
                            .testTag("hsl_channel_${channel.name.lowercase()}")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(channel.swatchArgb))
                                .border(
                                    width = if (isSelected) 3.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.25f),
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isModified) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                )
                            }
                        }
                        Text(
                            text = channel.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Hue
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Hue", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(0.28f))
                    Slider(
                        value = chAdj.hue.coerceIn(-1f, 1f),
                        onValueChange = { v ->
                            onUpdateAdjustments { old ->
                                old.withHsl(activeHslChannel, old.hslFor(activeHslChannel).copy(hue = v))
                            }
                        },
                        valueRange = -1f..1f,
                        modifier = Modifier
                            .weight(0.57f)
                            .testTag("hsl_hue_slider")
                    )
                    Text(
                        text = "${(chAdj.hue * 180f).roundToInt()}°",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(0.15f),
                        maxLines = 1,
                        softWrap = false
                    )
                }

                // Saturation
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Sat", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(0.28f))
                    Slider(
                        value = chAdj.saturation.coerceIn(-1f, 1f),
                        onValueChange = { v ->
                            onUpdateAdjustments { old ->
                                old.withHsl(activeHslChannel, old.hslFor(activeHslChannel).copy(saturation = v))
                            }
                        },
                        valueRange = -1f..1f,
                        modifier = Modifier
                            .weight(0.57f)
                            .testTag("hsl_sat_slider")
                    )
                    Text(
                        text = "${(chAdj.saturation * 100f).roundToInt()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(0.15f),
                        maxLines = 1,
                        softWrap = false
                    )
                }

                // Luminance
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Lum", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(0.28f))
                    Slider(
                        value = chAdj.luminance.coerceIn(-1f, 1f),
                        onValueChange = { v ->
                            onUpdateAdjustments { old ->
                                old.withHsl(activeHslChannel, old.hslFor(activeHslChannel).copy(luminance = v))
                            }
                        },
                        valueRange = -1f..1f,
                        modifier = Modifier
                            .weight(0.57f)
                            .testTag("hsl_lum_slider")
                    )
                    Text(
                        text = "${(chAdj.luminance * 100f).roundToInt()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(0.15f),
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(
                        onClick = {
                            onUpdateAdjustments { old -> old.withHsl(activeHslChannel, HslAdjustment()) }
                        },
                        modifier = Modifier.testTag("hsl_reset_channel_button")
                    ) {
                        Text("Reset ${activeHslChannel.label}", maxLines = 1, softWrap = false)
                    }
                    TextButton(
                        onClick = {
                            onUpdateAdjustments { old -> old.copy(hsl = emptyMap()) }
                        },
                        modifier = Modifier.testTag("hsl_reset_all_button")
                    ) {
                        Text("Reset All HSL", maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}
