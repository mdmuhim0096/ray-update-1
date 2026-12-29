package com.example.feature.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.TextAnimGranularity
import com.example.domain.model.TextOverlayItem
import kotlin.math.cos
import kotlin.math.sin

/**
 * Renders animated text layers driven by [TextAnimationEvaluator] in live Compose Preview,
 * supporting per-letter, per-word, per-line, full-text, kinetic, and creative emphasis overlays.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnimatedTextPreviewContent(
    item: TextOverlayItem,
    frame: TextFrameState,
    baseStyle: TextStyle,
    textAlign: TextAlign,
    isNeonStroke: Boolean
) {
    val overlay = frame.overlayStyle
    val overlayP = frame.overlayProgress.coerceIn(0f, 1f)
    val accentColor = Color(item.colorArgb.toInt())
    val effectiveStyle = baseStyle.copy(
        letterSpacing = (item.letterSpacing + frame.trackingExtraSp).sp,
        shadow = when {
            overlay == TextAnimOverlayStyle.NEON_GLOW || frame.glowIntensity > 0.1f ->
                Shadow(
                    color = Color(0xFF22D3EE).copy(alpha = frame.glowIntensity.coerceIn(0.35f, 1f)),
                    offset = Offset.Zero,
                    blurRadius = 18f * frame.glowIntensity.coerceAtLeast(0.6f)
                )
            overlay == TextAnimOverlayStyle.FIRE_GLOW ->
                Shadow(color = Color(0xFFFF6B35), offset = Offset(0f, -2f), blurRadius = 16f)
            overlay == TextAnimOverlayStyle.CHROME_METALLIC ->
                Shadow(color = Color(0xFF38BDF8).copy(alpha = 0.7f), offset = Offset(1f, 2f), blurRadius = 8f)
            frame.showShadowPop ->
                Shadow(color = Color.Black.copy(alpha = 0.9f), offset = Offset(4f, 6f), blurRadius = 2f)
            overlay == TextAnimOverlayStyle.EXTRUDE_3D ->
                Shadow(color = Color(0xFF0F172A), offset = Offset(4f, 4f), blurRadius = 0f)
            else -> baseStyle.shadow
        },
        color = when (overlay) {
            TextAnimOverlayStyle.CHROME_METALLIC -> Color(0xFFE2E8F0)
            TextAnimOverlayStyle.FIRE_GLOW -> Color(0xFFFDE047)
            TextAnimOverlayStyle.NEON_GLOW -> if (frame.isOutlineMode) Color(0xFF22D3EE) else accentColor
            else -> accentColor
        }
    )

    val cursorText = if (frame.cursorVisible && overlay == TextAnimOverlayStyle.CURSOR_BLINK) "|" else ""
    val displayText = if (frame.isTypewriterClip) {
        val count = (item.text.length * frame.revealFraction).toInt().coerceIn(0, item.text.length)
        item.text.take(count) + cursorText
    } else {
        item.text + cursorText
    }

    val overlayBehind = Modifier.drawBehind {
        val w = size.width
        val h = size.height
        when (overlay) {
            TextAnimOverlayStyle.MARKER_HIGHLIGHT -> {
                drawRoundRect(
                    color = Color(0xFFFACC15).copy(alpha = 0.55f),
                    topLeft = Offset(0f, h * 0.14f),
                    size = Size(w * overlayP, h * 0.74f),
                    cornerRadius = CornerRadius(6f, 6f)
                )
            }
            TextAnimOverlayStyle.HIGHLIGHT_SWEEP -> {
                val sw = w * 0.34f
                val sx = (w + sw) * overlayP - sw
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, Color(0xFFFACC15).copy(alpha = 0.65f), Color.Transparent),
                        startX = sx.coerceAtLeast(0f),
                        endX = (sx + sw).coerceAtLeast(sx + 1f)
                    )
                )
            }
            TextAnimOverlayStyle.BG_EXPAND -> {
                val bw = w * overlayP
                drawRoundRect(
                    color = (if (item.backgroundAlpha > 0.05f) Color(item.backgroundColorArgb.toInt()) else Color(0xFF4F46E5)).copy(alpha = 0.78f),
                    topLeft = Offset((w - bw) / 2f, 0f),
                    size = Size(bw, h),
                    cornerRadius = CornerRadius(10f, 10f)
                )
            }
            TextAnimOverlayStyle.SMOKE_MIST -> {
                val r = (size.maxDimension * (0.4f + overlayP * 0.3f)).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFE2E8F0).copy(alpha = 0.42f * (1f - overlayP * 0.5f)), Color.Transparent),
                        center = center,
                        radius = r
                    ),
                    radius = r,
                    center = center
                )
            }
            TextAnimOverlayStyle.SPOTLIGHT_REVEAL,
            TextAnimOverlayStyle.SPOTLIGHT_FOLLOW -> {
                val cx = if (overlay == TextAnimOverlayStyle.SPOTLIGHT_FOLLOW) w * (0.15f + overlayP * 0.7f) else center.x
                val r = (size.maxDimension * 0.45f).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.45f), Color.Transparent),
                        center = Offset(cx, center.y),
                        radius = r
                    ),
                    radius = r,
                    center = Offset(cx, center.y)
                )
            }
            TextAnimOverlayStyle.CIRCULAR_REVEAL -> {
                drawCircle(
                    color = Color(0xFF22D3EE).copy(alpha = 0.35f * (1f - overlayP * 0.6f)),
                    radius = (size.maxDimension * 0.55f * overlayP).coerceAtLeast(1f),
                    center = center,
                    style = Stroke(width = 3f)
                )
            }
            else -> Unit
        }
    }

    val overlayFront = Modifier.drawWithContent {
        drawContent()
        val w = size.width
        val h = size.height
        when (overlay) {
            TextAnimOverlayStyle.UNDERLINE -> {
                drawLine(
                    color = Color(0xFF22D3EE),
                    start = Offset(0f, h - 3f),
                    end = Offset(w * overlayP, h - 3f),
                    strokeWidth = 4f
                )
            }
            TextAnimOverlayStyle.STRIKETHROUGH -> {
                drawLine(
                    color = Color(0xFFFF5A6E),
                    start = Offset(0f, h * 0.52f),
                    end = Offset(w * overlayP, h * 0.52f),
                    strokeWidth = 4f
                )
            }
            TextAnimOverlayStyle.BORDER_DRAW -> {
                val p2 = overlayP.coerceIn(0f, 1f)
                drawRoundRect(
                    color = Color(0xFF22D3EE).copy(alpha = 0.9f),
                    topLeft = Offset.Zero,
                    size = Size(w * p2, h),
                    cornerRadius = CornerRadius(8f, 8f),
                    style = Stroke(width = 3f)
                )
            }
            TextAnimOverlayStyle.GLINT_SHINE -> {
                val sx = -w * 0.2f + w * 1.4f * overlayP
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.65f), Color.Transparent),
                        startX = (sx - 24f).coerceAtLeast(0f),
                        endX = (sx + 24f).coerceAtLeast(1f)
                    )
                )
            }
            TextAnimOverlayStyle.GRADIENT_SWEEP,
            TextAnimOverlayStyle.COLOR_WIPE -> {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color(0xFF22D3EE).copy(alpha = 0.35f), Color(0xFFEC4899).copy(alpha = 0.35f), Color.Transparent),
                        startX = 0f,
                        endX = (w * overlayP).coerceAtLeast(1f)
                    )
                )
            }
            TextAnimOverlayStyle.PARTICLES -> {
                for (i in 0..9) {
                    val a = i * 0.628f + overlayP * 2.4f
                    val dist = size.maxDimension * (0.1f + overlayP * 0.48f)
                    val px = center.x + cos(a) * dist
                    val py = center.y + sin(a) * dist
                    drawCircle(
                        color = if (i % 2 == 0) Color(0xFFFDE047) else Color.White,
                        radius = (3f * (1f - overlayP * 0.4f)).coerceAtLeast(1f),
                        center = Offset(px, py),
                        alpha = (1f - overlayP * 0.6f).coerceIn(0f, 1f)
                    )
                }
            }
            TextAnimOverlayStyle.SHATTER_LINES -> {
                for (i in 0..5) {
                    val y = h * (i / 5f)
                    drawLine(
                        color = Color.White.copy(alpha = 0.45f * overlayP),
                        start = Offset(0f, y),
                        end = Offset(w, h - y),
                        strokeWidth = 2f
                    )
                }
            }
            else -> Unit
        }
    }

    val blurMod = RenderEffectCompat.blurModifier(frame.blurSigma)

    Box(
        modifier = Modifier
            .then(overlayBehind)
            .then(overlayFront)
            .clip(RoundedCornerShape(8.dp))
            .then(blurMod)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        val strokeNeeded = item.outlineWidth > 0.2f || isNeonStroke || frame.isOutlineMode
        val strokeW = maxOf(item.outlineWidth, if (isNeonStroke || frame.isOutlineMode) 2.5f else 0f)
        val strokeColor = if (isNeonStroke || frame.isOutlineMode) Color(0xFF22D3EE) else Color(item.outlineColorArgb.toInt())

        val canSplitLetters = frame.granularity == TextAnimGranularity.LETTER && item.text.length in 1..48 && !frame.isTypewriterClip
        val words = item.text.split(" ").filter { it.isNotEmpty() }
        val canSplitWords = frame.granularity == TextAnimGranularity.WORD && words.size in 1..24
        val lines = item.text.split("\n")
        val canSplitLines = frame.granularity == TextAnimGranularity.LINE && lines.size in 1..12

        when {
            canSplitLetters -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    var charCursor = 0
                    val totalChars = item.text.length
                    lines.forEach { line ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            line.forEach { ch ->
                                val unit = frame.evaluateUnit(charCursor, totalChars, item.fontSizeSp * 1.4f)
                                charCursor++
                                val chStr = ch.toString()
                                val chStyle = effectiveStyle.copy(
                                    color = if (unit.colorShift > 0.4f) Color(0xFF22D3EE) else effectiveStyle.color
                                )
                                Box(
                                    modifier = Modifier.graphicsLayer {
                                        translationX = unit.txPx
                                        translationY = unit.tyPx
                                        scaleX = unit.scaleX
                                        scaleY = unit.scaleY
                                        rotationZ = unit.rotZ
                                        rotationY = unit.rotY
                                        rotationX = unit.rotX
                                        alpha = if (unit.visible) unit.alpha else 0f
                                    }
                                ) {
                                    if (strokeNeeded) {
                                        Text(chStr, style = chStyle.copy(color = strokeColor, shadow = null, drawStyle = Stroke(width = strokeW * 2.4f)))
                                    }
                                    Text(chStr, style = chStyle)
                                }
                            }
                            charCursor++
                        }
                    }
                }
            }
            canSplitWords -> {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy((item.fontSizeSp * 0.25f).dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.Center
                ) {
                    words.forEachIndexed { idx, word ->
                        val unit = frame.evaluateUnit(idx, words.size, item.fontSizeSp * 1.4f)
                        val wStyle = effectiveStyle.copy(
                            color = if (unit.isHighlighted || unit.colorShift > 0.6f) Color(0xFFFACC15) else effectiveStyle.color
                        )
                        Box(
                            modifier = Modifier
                                .drawBehind {
                                    if (unit.isHighlighted) {
                                        drawRoundRect(
                                            color = Color(0xFFFACC15).copy(alpha = 0.28f),
                                            cornerRadius = CornerRadius(6f, 6f)
                                        )
                                    }
                                    if (unit.showUnderline) {
                                        drawLine(Color(0xFF22D3EE), Offset(0f, size.height - 2f), Offset(size.width, size.height - 2f), 3f)
                                    }
                                }
                                .graphicsLayer {
                                    translationX = unit.txPx
                                    translationY = unit.tyPx
                                    scaleX = unit.scaleX
                                    scaleY = unit.scaleY
                                    rotationZ = unit.rotZ
                                    rotationY = unit.rotY
                                    rotationX = unit.rotX
                                    alpha = if (unit.visible) unit.alpha else 0f
                                }
                        ) {
                            if (strokeNeeded) {
                                Text(word, style = wStyle.copy(color = strokeColor, shadow = null, drawStyle = Stroke(width = strokeW * 2.4f)))
                            }
                            Text(word, style = wStyle)
                        }
                    }
                }
            }
            canSplitLines -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    lines.forEachIndexed { idx, line ->
                        val unit = frame.evaluateUnit(idx, lines.size, item.fontSizeSp * 1.4f)
                        Box(
                            modifier = Modifier.graphicsLayer {
                                translationX = unit.txPx
                                translationY = unit.tyPx
                                scaleX = unit.scaleX
                                scaleY = unit.scaleY
                                rotationZ = unit.rotZ
                                rotationY = unit.rotY
                                rotationX = unit.rotX
                                alpha = if (unit.visible) unit.alpha else 0f
                            }
                        ) {
                            if (strokeNeeded) {
                                Text(line, style = effectiveStyle.copy(color = strokeColor, shadow = null, drawStyle = Stroke(width = strokeW * 2.4f)), textAlign = textAlign)
                            }
                            Text(line, style = effectiveStyle, textAlign = textAlign)
                        }
                    }
                }
            }
            else -> {
                if (strokeNeeded) {
                    Text(
                        text = displayText,
                        style = effectiveStyle.copy(
                            color = strokeColor,
                            shadow = null,
                            drawStyle = Stroke(width = strokeW * 2.4f)
                        ),
                        textAlign = textAlign
                    )
                }
                Text(
                    text = displayText,
                    style = effectiveStyle,
                    textAlign = textAlign
                )
            }
        }
    }
}
