package com.example.engine.video

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import com.example.domain.model.TextAnimGranularity
import com.example.domain.model.TextOverlayItem
import com.example.feature.editor.TextAnimOverlayStyle
import com.example.feature.editor.TextAnimationEvaluator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Hardware-safe Android Canvas renderer for all 148 text animations during Media3 export,
 * matching [com.example.feature.editor.AnimatedTextPreviewContent].
 */
object TextAnimExportRenderer {

    fun drawAnimatedText(
        canvas: Canvas,
        item: TextOverlayItem,
        typeface: Typeface,
        localTimeMs: Long,
        outputWidth: Int,
        outputHeight: Int,
        scaleFactor: Float,
        layerMotionTxNorm: Float = 0f,
        layerMotionTyNorm: Float = 0f,
        layerMotionScaleX: Float = 1f,
        layerMotionScaleY: Float = 1f,
        layerMotionRotDeg: Float = 0f,
        layerMotionAlpha: Float = 1f
    ) {
        val textSizePx = item.fontSizeSp * scaleFactor * item.scale
        val frame = TextAnimationEvaluator.evaluateFrame(
            config = item.textAnimConfig,
            localTimeMs = localTimeMs,
            totalDurationMs = item.durationMs,
            isPlaying = true,
            fontSizePx = textSizePx
        )

        val baseAlpha = (item.opacity * layerMotionAlpha * frame.alpha).coerceIn(0f, 1f)
        if (baseAlpha <= 0.01f) return

        val cursorStr = if (frame.cursorVisible && frame.overlayStyle == TextAnimOverlayStyle.CURSOR_BLINK) "|" else ""
        val displayText = if (frame.isTypewriterClip) {
            val count = (item.text.length * frame.revealFraction).toInt().coerceIn(0, item.text.length)
            item.text.take(count) + cursorStr
        } else {
            item.text + cursorStr
        }
        if (displayText.isEmpty()) return

        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = textSizePx
            letterSpacing = (item.letterSpacing + frame.trackingExtraSp) * 0.05f
            color = when (frame.overlayStyle) {
                TextAnimOverlayStyle.CHROME_METALLIC -> Color.rgb(226, 232, 240)
                TextAnimOverlayStyle.FIRE_GLOW -> Color.rgb(253, 224, 71)
                TextAnimOverlayStyle.NEON_GLOW -> if (frame.isOutlineMode) Color.rgb(34, 211, 238) else item.colorArgb.toInt()
                else -> item.colorArgb.toInt()
            }
            alpha = (baseAlpha * 255f).toInt().coerceIn(0, 255)
            when {
                frame.overlayStyle == TextAnimOverlayStyle.NEON_GLOW || frame.glowIntensity > 0.1f ->
                    setShadowLayer(12f * scaleFactor, 0f, 0f, Color.argb(220, 34, 211, 238))
                frame.overlayStyle == TextAnimOverlayStyle.FIRE_GLOW ->
                    setShadowLayer(12f * scaleFactor, 0f, -2f * scaleFactor, Color.rgb(255, 107, 53))
                frame.showShadowPop || frame.overlayStyle == TextAnimOverlayStyle.EXTRUDE_3D ->
                    setShadowLayer(2f * scaleFactor, 4f * scaleFactor, 5f * scaleFactor, Color.argb(230, 0, 0, 0))
                item.hasShadow ->
                    setShadowLayer(8f * scaleFactor, 2f * scaleFactor, 3f * scaleFactor, Color.argb(180, 0, 0, 0))
            }
        }

        val lines = displayText.split("\n")
        val lineHeight = textSizePx * item.lineHeightMultiplier
        val maxLineW = lines.maxOfOrNull { paint.measureText(it) } ?: 0f
        val blockH = lineHeight * lines.size
        val cx = outputWidth * (0.5f + item.positionX * 0.4f + layerMotionTxNorm * 0.45f) + frame.txPx
        val cy = outputHeight * (0.5f + item.positionY * 0.4f + layerMotionTyNorm * 0.45f) + frame.tyPx
        val foreshortenX = cos(frame.rotY * PI / 180.0).toFloat().let { if (kotlin.math.abs(it) < 0.08f) 0.08f else it }
        val foreshortenY = cos(frame.rotX * PI / 180.0).toFloat().let { if (kotlin.math.abs(it) < 0.08f) 0.08f else it }

        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(item.rotationDegrees + layerMotionRotDeg + frame.rotZ)
        canvas.scale(layerMotionScaleX * frame.scaleX * foreshortenX, layerMotionScaleY * frame.scaleY * foreshortenY)

        val padX = 12f * scaleFactor
        val padY = 8f * scaleFactor
        val boxRect = RectF(-maxLineW / 2f - padX, -blockH / 2f - padY, maxLineW / 2f + padX, blockH / 2f + padY)
        val pOverlay = frame.overlayProgress.coerceIn(0f, 1f)

        // Background box / overlay behind text
        if (item.backgroundAlpha > 0.02f && frame.overlayStyle != TextAnimOverlayStyle.BG_EXPAND) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = item.backgroundColorArgb.toInt()
                alpha = (item.backgroundAlpha * baseAlpha * 255f).toInt().coerceIn(0, 255)
            }
            canvas.drawRoundRect(boxRect, 10f * scaleFactor, 10f * scaleFactor, bgPaint)
        }
        drawOverlayBehind(canvas, boxRect, frame.overlayStyle, pOverlay, item, baseAlpha, scaleFactor)

        val strokePaint = if (item.outlineWidth > 0.2f || frame.isOutlineMode || frame.overlayStyle == TextAnimOverlayStyle.NEON_GLOW) {
            TextPaint(paint).apply {
                style = Paint.Style.STROKE
                strokeWidth = maxOf(item.outlineWidth, 2.2f) * scaleFactor * 1.5f
                color = if (frame.isOutlineMode || frame.overlayStyle == TextAnimOverlayStyle.NEON_GLOW) Color.rgb(34, 211, 238) else item.outlineColorArgb.toInt()
                clearShadowLayer()
            }
        } else null

        val fm = paint.fontMetrics
        val baselineOffset = -(fm.ascent + fm.descent) / 2f

        when {
            frame.granularity == TextAnimGranularity.LETTER && item.text.length <= 48 && !frame.isTypewriterClip -> {
                var globalIdx = 0
                val totalChars = item.text.length
                lines.forEachIndexed { lineIdx, line ->
                    val lineW = paint.measureText(line)
                    var x = -lineW / 2f
                    val y = -blockH / 2f + (lineIdx + 0.5f) * lineHeight + baselineOffset
                    line.forEach { ch ->
                        val chStr = ch.toString()
                        val chW = paint.measureText(chStr)
                        val u = frame.evaluateUnit(globalIdx++, totalChars, textSizePx)
                        if (u.visible && u.alpha > 0.01f) {
                            canvas.save()
                            canvas.translate(x + chW / 2f + u.txPx, y + u.tyPx)
                            canvas.rotate(u.rotZ)
                            val fx = cos(u.rotY * PI / 180.0).toFloat().let { if (kotlin.math.abs(it) < 0.08f) 0.08f else it }
                            canvas.scale(u.scaleX * fx, u.scaleY)
                            val oldAlpha = paint.alpha
                            paint.alpha = (oldAlpha * u.alpha).toInt().coerceIn(0, 255)
                            strokePaint?.let { sp ->
                                sp.alpha = paint.alpha
                                canvas.drawText(chStr, -chW / 2f, 0f, sp)
                            }
                            canvas.drawText(chStr, -chW / 2f, 0f, paint)
                            paint.alpha = oldAlpha
                            canvas.restore()
                        }
                        x += chW
                    }
                    globalIdx++
                }
            }
            frame.granularity == TextAnimGranularity.WORD && item.text.split(" ").size <= 24 -> {
                val words = displayText.split(" ").filter { it.isNotEmpty() }
                val spaceW = paint.measureText(" ")
                val totalW = words.sumOf { paint.measureText(it).toDouble() }.toFloat() + spaceW * (words.size - 1).coerceAtLeast(0)
                var x = -totalW / 2f
                val y = baselineOffset
                words.forEachIndexed { idx, word ->
                    val ww = paint.measureText(word)
                    val u = frame.evaluateUnit(idx, words.size, textSizePx)
                    if (u.visible && u.alpha > 0.01f) {
                        canvas.save()
                        canvas.translate(x + ww / 2f + u.txPx, y + u.tyPx)
                        canvas.rotate(u.rotZ)
                        val fx = cos(u.rotY * PI / 180.0).toFloat().let { if (kotlin.math.abs(it) < 0.08f) 0.08f else it }
                        canvas.scale(u.scaleX * fx, u.scaleY)
                        if (u.isHighlighted) {
                            val hp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(90, 250, 204, 21) }
                            canvas.drawRoundRect(-ww / 2f - 4f, fm.ascent, ww / 2f + 4f, fm.descent, 6f, 6f, hp)
                        }
                        val oldColor = paint.color
                        val oldAlpha = paint.alpha
                        if (u.isHighlighted || u.colorShift > 0.6f) paint.color = Color.rgb(250, 204, 21)
                        paint.alpha = (oldAlpha * u.alpha).toInt().coerceIn(0, 255)
                        strokePaint?.let { sp ->
                            sp.alpha = paint.alpha
                            canvas.drawText(word, -ww / 2f, 0f, sp)
                        }
                        canvas.drawText(word, -ww / 2f, 0f, paint)
                        if (u.showUnderline) {
                            val up = Paint().apply { color = Color.rgb(34, 211, 238); strokeWidth = 3f * scaleFactor }
                            canvas.drawLine(-ww / 2f, fm.descent + 2f, ww / 2f, fm.descent + 2f, up)
                        }
                        paint.color = oldColor
                        paint.alpha = oldAlpha
                        canvas.restore()
                    }
                    x += ww + spaceW
                }
            }
            else -> {
                lines.forEachIndexed { idx, line ->
                    val lw = paint.measureText(line)
                    val y = -blockH / 2f + (idx + 0.5f) * lineHeight + baselineOffset
                    val u = if (frame.granularity == TextAnimGranularity.LINE) {
                        frame.evaluateUnit(idx, lines.size, textSizePx)
                    } else null
                    canvas.save()
                    if (u != null) {
                        canvas.translate(u.txPx, y + u.tyPx)
                        canvas.rotate(u.rotZ)
                        canvas.scale(u.scaleX, u.scaleY)
                        paint.alpha = (baseAlpha * u.alpha * 255f).toInt().coerceIn(0, 255)
                    } else {
                        canvas.translate(0f, y)
                    }
                    strokePaint?.let { sp ->
                        sp.alpha = paint.alpha
                        canvas.drawText(line, -lw / 2f, 0f, sp)
                    }
                    canvas.drawText(line, -lw / 2f, 0f, paint)
                    canvas.restore()
                }
            }
        }

        drawOverlayFront(canvas, boxRect, frame.overlayStyle, pOverlay, baseAlpha, scaleFactor)
        canvas.restore()
    }

    private fun drawOverlayBehind(
        canvas: Canvas,
        rect: RectF,
        style: TextAnimOverlayStyle,
        p: Float,
        item: TextOverlayItem,
        alpha: Float,
        scaleFactor: Float
    ) {
        when (style) {
            TextAnimOverlayStyle.MARKER_HIGHLIGHT -> {
                val pnt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb((145 * alpha).toInt().coerceIn(0, 255), 250, 204, 21) }
                canvas.drawRoundRect(rect.left, rect.top + rect.height() * 0.14f, rect.left + rect.width() * p, rect.bottom - rect.height() * 0.12f, 6f, 6f, pnt)
            }
            TextAnimOverlayStyle.HIGHLIGHT_SWEEP -> {
                val sw = rect.width() * 0.34f
                val sx = rect.left + (rect.width() + sw) * p - sw
                val pnt = Paint().apply {
                    shader = LinearGradient(sx, 0f, sx + sw, 0f, intArrayOf(Color.TRANSPARENT, Color.argb((165 * alpha).toInt(), 250, 204, 21), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
                }
                canvas.drawRect(rect, pnt)
            }
            TextAnimOverlayStyle.BG_EXPAND -> {
                val bw = rect.width() * p
                val bgColor = if (item.backgroundAlpha > 0.05f) item.backgroundColorArgb.toInt() else Color.rgb(79, 70, 229)
                val pnt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = bgColor
                    this.alpha = (200 * alpha).toInt().coerceIn(0, 255)
                }
                canvas.drawRoundRect(rect.centerX() - bw / 2f, rect.top, rect.centerX() + bw / 2f, rect.bottom, 10f * scaleFactor, 10f * scaleFactor, pnt)
            }
            TextAnimOverlayStyle.SMOKE_MIST -> {
                val r = maxOf(rect.width(), rect.height()) * (0.4f + p * 0.3f)
                val pnt = Paint().apply {
                    shader = RadialGradient(rect.centerX(), rect.centerY(), r.coerceAtLeast(1f), intArrayOf(Color.argb((110 * alpha).toInt(), 226, 232, 240), Color.TRANSPARENT), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
                }
                canvas.drawCircle(rect.centerX(), rect.centerY(), r, pnt)
            }
            else -> Unit
        }
    }

    private fun drawOverlayFront(
        canvas: Canvas,
        rect: RectF,
        style: TextAnimOverlayStyle,
        p: Float,
        alpha: Float,
        scaleFactor: Float
    ) {
        when (style) {
            TextAnimOverlayStyle.UNDERLINE -> {
                val pnt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb((255 * alpha).toInt(), 34, 211, 238); strokeWidth = 4f * scaleFactor }
                canvas.drawLine(rect.left, rect.bottom - 3f, rect.left + rect.width() * p, rect.bottom - 3f, pnt)
            }
            TextAnimOverlayStyle.STRIKETHROUGH -> {
                val pnt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb((255 * alpha).toInt(), 255, 90, 110); strokeWidth = 4f * scaleFactor }
                canvas.drawLine(rect.left, rect.centerY(), rect.left + rect.width() * p, rect.centerY(), pnt)
            }
            TextAnimOverlayStyle.BORDER_DRAW -> {
                val pnt = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.STROKE; strokeWidth = 3f * scaleFactor; color = Color.argb((225 * alpha).toInt(), 34, 211, 238) }
                canvas.drawRoundRect(rect.left, rect.top, rect.left + rect.width() * p, rect.bottom, 8f * scaleFactor, 8f * scaleFactor, pnt)
            }
            TextAnimOverlayStyle.GLINT_SHINE -> {
                val sx = rect.left - rect.width() * 0.2f + rect.width() * 1.4f * p
                val pnt = Paint().apply {
                    shader = LinearGradient(sx - 24f * scaleFactor, 0f, sx + 24f * scaleFactor, 0f, intArrayOf(Color.TRANSPARENT, Color.argb((165 * alpha).toInt(), 255, 255, 255), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
                }
                canvas.drawRect(rect, pnt)
            }
            TextAnimOverlayStyle.PARTICLES -> {
                val reach = maxOf(rect.width(), rect.height()) * (0.12f + p * 0.45f)
                for (i in 0..9) {
                    val a = i * 0.628f + p * 2.4f
                    val pnt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = if (i % 2 == 0) Color.argb((210 * alpha * (1f - p * 0.5f)).toInt(), 253, 224, 71) else Color.argb((200 * alpha * (1f - p * 0.5f)).toInt(), 255, 255, 255)
                    }
                    canvas.drawCircle(rect.centerX() + cos(a) * reach, rect.centerY() + sin(a) * reach, (3.5f * scaleFactor).coerceAtLeast(1f), pnt)
                }
            }
            else -> Unit
        }
    }
}
