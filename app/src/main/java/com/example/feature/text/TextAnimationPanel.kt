package com.example.feature.text

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.TextAnimCategory
import com.example.domain.model.TextAnimDirection
import com.example.domain.model.TextAnimGranularity
import com.example.domain.model.TextAnimModifier
import com.example.domain.model.TextAnimPhase
import com.example.domain.model.TextAnimPreset
import com.example.domain.model.TextAnimSlot
import com.example.domain.model.TextAnimationConfig
import com.example.feature.editor.RenderEffectCompat
import com.example.feature.editor.TextAnimOverlayStyle
import com.example.feature.editor.TextAnimationEvaluator
import com.example.feature.editor.VisualPresetCardFrame
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private enum class TextAnimStudioTab(val label: String) {
    IN("In"),
    OUT("Out"),
    COMBO("Combo"),
    CLASSIC("Classic")
}

@Composable
fun TextAnimationPanel(
    config: TextAnimationConfig,
    maxDurationMs: Long,
    onUpdateConfig: (TextAnimationConfig) -> Unit,
    onPreviewPhase: (String) -> Unit,
    classicContent: @Composable () -> Unit,
    useGrid: Boolean = true
) {
    var activeTab by remember {
        mutableStateOf(
            when {
                config.inAnim.preset != TextAnimPreset.NONE -> TextAnimStudioTab.IN
                config.comboAnim.preset != TextAnimPreset.NONE -> TextAnimStudioTab.COMBO
                config.outAnim.preset != TextAnimPreset.NONE -> TextAnimStudioTab.OUT
                else -> TextAnimStudioTab.IN
            }
        )
    }
    var selectedCategory by remember { mutableStateOf(TextAnimCategory.ALL) }
    var searchQuery by remember { mutableStateOf("") }

    val safeMaxDur = maxDurationMs.coerceIn(350L, 3000L)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Phase tab bar + Preview trigger
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(TextAnimStudioTab.entries) { tab ->
                    val hasActive = when (tab) {
                        TextAnimStudioTab.IN -> config.inAnim.preset != TextAnimPreset.NONE
                        TextAnimStudioTab.OUT -> config.outAnim.preset != TextAnimPreset.NONE
                        TextAnimStudioTab.COMBO -> config.comboAnim.preset != TextAnimPreset.NONE
                        TextAnimStudioTab.CLASSIC -> false
                    }
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        leadingIcon = if (hasActive) {
                            {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        } else null,
                        label = {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        modifier = Modifier.testTag("text_anim_studio_tab_${tab.name}")
                    )
                }
            }
            FilledTonalButton(
                onClick = {
                    val phase = when (activeTab) {
                        TextAnimStudioTab.OUT -> "OUT"
                        TextAnimStudioTab.COMBO -> "COMBO"
                        else -> "IN"
                    }
                    onPreviewPhase(phase)
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.testTag("text_anim_studio_preview_button")
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Text("Preview", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
            }
        }

        if (activeTab == TextAnimStudioTab.CLASSIC) {
            classicContent()
            return@Column
        }

        val phase = when (activeTab) {
            TextAnimStudioTab.IN -> TextAnimPhase.IN
            TextAnimStudioTab.OUT -> TextAnimPhase.OUT
            TextAnimStudioTab.COMBO -> TextAnimPhase.COMBO
            TextAnimStudioTab.CLASSIC -> TextAnimPhase.IN
        }
        val slot = config.slotFor(phase)

        // Search + Clear slot
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        "Search ${TextAnimPreset.entries.size - 1} ${phase.label} animations",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                },
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.Clear, contentDescription = "Clear search", modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("text_anim_search_field")
            )
            if (slot.preset != TextAnimPreset.NONE) {
                IconButton(
                    onClick = { onUpdateConfig(config.withSlot(phase, TextAnimSlot())) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("text_anim_clear_slot_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Clear ${phase.label} animation",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        // Category chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(TextAnimCategory.entries) { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = {
                        Text(
                            text = cat.label,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    modifier = Modifier.testTag("text_anim_cat_${cat.name}")
                )
            }
        }

        val filtered = remember(selectedCategory, searchQuery) {
            val q = searchQuery.trim()
            TextAnimPreset.entries.filter { preset ->
                val matchesCat = when (selectedCategory) {
                    TextAnimCategory.ALL -> true
                    else -> preset == TextAnimPreset.NONE || preset.category == selectedCategory
                }
                val matchesQuery = q.isEmpty() ||
                    preset.label.contains(q, ignoreCase = true) ||
                    preset.category.label.contains(q, ignoreCase = true)
                matchesCat && matchesQuery
            }
        }

        // Animated visual preset picker
        if (useGrid) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 84.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 150.dp, max = 230.dp)
            ) {
                items(filtered, key = { "${phase.name}_${it.name}" }) { preset ->
                    TextAnimPreviewTile(
                        preset = preset,
                        phase = phase,
                        direction = slot.direction,
                        isSelected = slot.preset == preset,
                        fillWidth = true,
                        onClick = {
                            onUpdateConfig(config.withSlot(phase, slot.copy(preset = preset)))
                            if (preset != TextAnimPreset.NONE) onPreviewPhase(phase.name)
                        }
                    )
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { "${phase.name}_${it.name}" }) { preset ->
                    TextAnimPreviewTile(
                        preset = preset,
                        phase = phase,
                        direction = slot.direction,
                        isSelected = slot.preset == preset,
                        onClick = {
                            onUpdateConfig(config.withSlot(phase, slot.copy(preset = preset)))
                            if (preset != TextAnimPreset.NONE) onPreviewPhase(phase.name)
                        }
                    )
                }
            }
        }

        // Controls for active slot: Duration/Speed, Direction, and Style Modifiers
        if (slot.preset != TextAnimPreset.NONE) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (phase == TextAnimPhase.COMBO) {
                    Text(
                        text = "Speed ${String.format(Locale.US, "%.1fx", slot.speed)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false
                    )
                    Slider(
                        value = slot.speed.coerceIn(0.5f, 2.0f),
                        onValueChange = { sp -> onUpdateConfig(config.withSlot(phase, slot.copy(speed = sp))) },
                        valueRange = 0.5f..2.0f,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("text_anim_speed_slider")
                    )
                } else {
                    Text(
                        text = "${phase.label} ${String.format(Locale.US, "%.1fs", slot.durationMs / 1000f)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false
                    )
                    Slider(
                        value = slot.durationMs.coerceIn(200L, safeMaxDur).toFloat(),
                        onValueChange = { d -> onUpdateConfig(config.withSlot(phase, slot.copy(durationMs = d.toLong()))) },
                        valueRange = 200f..safeMaxDur.toFloat(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("text_anim_duration_slider")
                    )
                }
            }

            // Direction Modifiers
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    Text(
                        text = "Dir:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 2.dp)
                    )
                }
                items(TextAnimDirection.entries) { dir ->
                    FilterChip(
                        selected = slot.direction == dir,
                        onClick = {
                            onUpdateConfig(config.withSlot(phase, slot.copy(direction = dir)))
                            onPreviewPhase(phase.name)
                        },
                        label = {
                            Text(dir.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                        },
                        modifier = Modifier.testTag("text_anim_dir_${dir.name}")
                    )
                }
            }

            // Stackable Style Modifiers
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    Text(
                        text = "FX:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 2.dp)
                    )
                }
                items(TextAnimModifier.entries) { mod ->
                    val enabled = mod in slot.modifiers
                    FilterChip(
                        selected = enabled,
                        onClick = {
                            val next = if (enabled) slot.modifiers - mod else slot.modifiers + mod
                            onUpdateConfig(config.withSlot(phase, slot.copy(modifiers = next)))
                            onPreviewPhase(phase.name)
                        },
                        label = {
                            Text(mod.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                        },
                        modifier = Modifier.testTag("text_anim_mod_${mod.name}")
                    )
                }
            }
        }
    }
}

@Composable
private fun TextAnimPreviewTile(
    preset: TextAnimPreset,
    phase: TextAnimPhase,
    direction: TextAnimDirection,
    isSelected: Boolean,
    onClick: () -> Unit,
    fillWidth: Boolean = false
) {
    val infinite = rememberInfiniteTransition(label = "txt_preset_${preset.name}")
    val p by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "txt_preset_p"
    )

    val slot = remember(preset, direction) {
        TextAnimSlot(preset = preset, durationMs = 1000L, direction = direction)
    }
    val localMs = (p * 1000L).toLong()
    val config = remember(slot, phase) {
        TextAnimationConfig().withSlot(phase, slot)
    }
    val frame = remember(config, localMs) {
        TextAnimationEvaluator.evaluateFrame(
            config = config,
            localTimeMs = localMs,
            totalDurationMs = 1000L,
            isPlaying = true,
            fontSizePx = 15f
        )
    }

    VisualPresetCardFrame(
        label = preset.label,
        isViral = preset.isViral,
        isSelected = isSelected,
        onClick = onClick,
        testTag = "text_anim_preset_tile_${preset.name}",
        fillWidth = fillWidth
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF141A29)),
            contentAlignment = Alignment.Center
        ) {
            if (preset == TextAnimPreset.NONE) {
                Text("None", color = Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                return@Box
            }

            // Creative overlay accent inside tile
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                when (frame.overlayStyle) {
                    TextAnimOverlayStyle.MARKER_HIGHLIGHT,
                    TextAnimOverlayStyle.HIGHLIGHT_SWEEP -> {
                        drawRect(Color(0xFFFACC15).copy(alpha = 0.55f), Offset(w * 0.14f, h * 0.34f), Size(w * 0.72f * frame.overlayProgress.coerceAtLeast(0.15f), h * 0.32f))
                    }
                    TextAnimOverlayStyle.UNDERLINE -> {
                        drawLine(Color(0xFF22D3EE), Offset(w * 0.18f, h * 0.72f), Offset(w * 0.18f + w * 0.64f * frame.overlayProgress, h * 0.72f), 2.5f)
                    }
                    TextAnimOverlayStyle.STRIKETHROUGH -> {
                        drawLine(Color(0xFFFF5A6E), Offset(w * 0.18f, h * 0.5f), Offset(w * 0.18f + w * 0.64f * frame.overlayProgress, h * 0.5f), 2.5f)
                    }
                    TextAnimOverlayStyle.BG_EXPAND -> {
                        val bw = w * 0.76f * frame.overlayProgress
                        drawRect(Color(0xFF4F46E5).copy(alpha = 0.75f), Offset((w - bw) / 2f, h * 0.28f), Size(bw, h * 0.44f))
                    }
                    TextAnimOverlayStyle.BORDER_DRAW -> {
                        drawRect(Color(0xFF22D3EE), Offset(w * 0.12f, h * 0.22f), Size(w * 0.76f, h * 0.56f), style = Stroke(2f))
                    }
                    TextAnimOverlayStyle.NEON_GLOW,
                    TextAnimOverlayStyle.FIRE_GLOW -> {
                        val col = if (frame.overlayStyle == TextAnimOverlayStyle.FIRE_GLOW) Color(0xFFFF6B35) else Color(0xFF22D3EE)
                        drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.48f), Color.Transparent), center, (size.minDimension * 0.48f).coerceAtLeast(1f)), radius = (size.minDimension * 0.48f).coerceAtLeast(1f), center = center)
                    }
                    TextAnimOverlayStyle.PARTICLES -> {
                        for (i in 0..5) {
                            val a = i * 1.05f + p * 2f
                            val d = size.minDimension * 0.35f * p
                            drawCircle(Color(0xFFFDE047), 1.8f, Offset(center.x + cos(a) * d, center.y + sin(a) * d))
                        }
                    }
                    TextAnimOverlayStyle.SPOTLIGHT_REVEAL,
                    TextAnimOverlayStyle.SPOTLIGHT_FOLLOW,
                    TextAnimOverlayStyle.CIRCULAR_REVEAL -> {
                        val cx = if (frame.overlayStyle == TextAnimOverlayStyle.SPOTLIGHT_FOLLOW) w * (0.2f + 0.6f * p) else center.x
                        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.35f), Color.Transparent), Offset(cx, center.y), (size.minDimension * 0.45f).coerceAtLeast(1f)), radius = (size.minDimension * 0.45f).coerceAtLeast(1f), center = Offset(cx, center.y))
                    }
                    else -> Unit
                }
            }

            val sampleText = when (preset.granularity) {
                TextAnimGranularity.LETTER -> "ABC"
                TextAnimGranularity.WORD -> "Hi Yo"
                TextAnimGranularity.LINE -> "Top\nSub"
                TextAnimGranularity.FULL -> "Aa"
            }

            val blurMod = RenderEffectCompat.blurModifier(frame.blurSigma * 0.35f)

            Box(
                modifier = Modifier
                    .graphicsLayer {
                        translationX = frame.txPx
                        translationY = frame.tyPx
                        scaleX = frame.scaleX.coerceIn(0.25f, 1.8f)
                        scaleY = frame.scaleY.coerceIn(0.25f, 1.8f)
                        rotationZ = frame.rotZ
                        rotationY = frame.rotY * 0.5f
                        alpha = frame.alpha.coerceIn(0.15f, 1f)
                    }
                    .then(blurMod),
                contentAlignment = Alignment.Center
            ) {
                when (preset.granularity) {
                    TextAnimGranularity.LETTER -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                            sampleText.forEachIndexed { idx, ch ->
                                val u = frame.evaluateUnit(idx, sampleText.length, 13f)
                                Text(
                                    text = ch.toString(),
                                    color = if (u.colorShift > 0.4f) Color(0xFF22D3EE) else Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.graphicsLayer {
                                        translationX = u.txPx * 0.55f
                                        translationY = u.tyPx * 0.55f
                                        scaleX = u.scaleX.coerceIn(0.15f, 1.8f)
                                        scaleY = u.scaleY.coerceIn(0.15f, 1.8f)
                                        rotationZ = u.rotZ
                                        alpha = if (u.visible) u.alpha else 0f
                                    }
                                )
                            }
                        }
                    }
                    TextAnimGranularity.WORD -> {
                        val words = sampleText.split(" ")
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            words.forEachIndexed { idx, word ->
                                val u = frame.evaluateUnit(idx, words.size, 11f)
                                Text(
                                    text = word,
                                    color = if (u.isHighlighted || u.colorShift > 0.5f) Color(0xFFFACC15) else Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.graphicsLayer {
                                        translationX = u.txPx * 0.5f
                                        translationY = u.tyPx * 0.5f
                                        scaleX = u.scaleX.coerceIn(0.15f, 1.6f)
                                        scaleY = u.scaleY.coerceIn(0.15f, 1.6f)
                                        rotationZ = u.rotZ
                                        alpha = if (u.visible) u.alpha else 0f
                                    }
                                )
                            }
                        }
                    }
                    TextAnimGranularity.LINE -> {
                        val lines = sampleText.split("\n")
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            lines.forEachIndexed { idx, line ->
                                val u = frame.evaluateUnit(idx, lines.size, 9f)
                                Text(
                                    text = line,
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    lineHeight = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.graphicsLayer {
                                        translationX = u.txPx * 0.5f
                                        translationY = u.tyPx * 0.5f
                                        scaleX = u.scaleX.coerceIn(0.2f, 1.6f)
                                        scaleY = u.scaleY.coerceIn(0.2f, 1.6f)
                                        alpha = if (u.visible) u.alpha else 0f
                                    }
                                )
                            }
                        }
                    }
                    TextAnimGranularity.FULL -> {
                        Text(
                            text = if (frame.isTypewriterClip) sampleText.take((sampleText.length * frame.revealFraction).toInt().coerceAtLeast(1)) else sampleText,
                            color = when {
                                frame.overlayStyle == TextAnimOverlayStyle.NEON_GLOW -> Color(0xFF22D3EE)
                                frame.overlayStyle == TextAnimOverlayStyle.FIRE_GLOW -> Color(0xFFFF8228)
                                frame.overlayStyle == TextAnimOverlayStyle.CHROME_METALLIC -> Color(0xFFE2E8F0)
                                else -> Color.White
                            },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
