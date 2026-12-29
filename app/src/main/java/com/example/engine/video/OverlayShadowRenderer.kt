package com.example.engine.video

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import com.example.domain.model.ImageOverlayItem
import com.example.domain.model.OverlayShadowAnimation
import com.example.domain.model.OverlayShadowMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Shared hardware-accelerated Canvas renderer for overlay solid shadows, static gradient shadows,
 * animated gradient shadows (Rotate, Pulse, Shimmer, Breathe Glow), and object borders.
 *
 * Uses multi-pass layered alpha rounded rectangles rather than `BlurMaskFilter` so preview
 * rendering works smoothly on every GPU (including Android 11 / PowerVR IMG8322) and matches
 * Media3 `CanvasOverlay` MP4 export pixel-for-pixel.
 */
object OverlayShadowRenderer {

    private const val SOFT_LAYERS = 12

    fun computeCornerRadiusPx(widthPx: Float, heightPx: Float, radiusFraction: Float): Float {
        val minDim = min(widthPx, heightPx).coerceAtLeast(1f)
        return (minDim * radiusFraction.coerceIn(0f, 0.5f))
    }

    /**
     * Evaluates deterministic animated shadow parameters so JVM tests, live preview, and
     * exported frames share identical math.
     */
    data class ShadowAnimState(
        val angleDeg: Float,
        val spreadScale: Float,
        val opacityScale: Float,
        val shimmerOffsetNorm: Float
    )

    fun evaluateShadowAnimation(
        mode: OverlayShadowMode,
        style: OverlayShadowAnimation,
        baseAngleDeg: Float,
        speed: Float,
        localTimeMs: Long
    ): ShadowAnimState {
        if (mode != OverlayShadowMode.ANIMATED_GRADIENT) {
            return ShadowAnimState(
                angleDeg = ((baseAngleDeg % 360f) + 360f) % 360f,
                spreadScale = 1f,
                opacityScale = 1f,
                shimmerOffsetNorm = 0f
            )
        }
        val tSec = (localTimeMs.coerceAtLeast(0L) / 1000f) * speed.coerceIn(0.25f, 3.0f)
        val wave = sin(tSec * 2f * PI.toFloat())
        val wavePos = 0.5f + 0.5f * wave
        return when (style) {
            OverlayShadowAnimation.ROTATE -> ShadowAnimState(
                angleDeg = ((baseAngleDeg + tSec * 120f) % 360f + 360f) % 360f,
                spreadScale = 1f + 0.06f * wave,
                opacityScale = 0.94f + 0.06f * wavePos,
                shimmerOffsetNorm = 0f
            )
            OverlayShadowAnimation.PULSE -> ShadowAnimState(
                angleDeg = ((baseAngleDeg + tSec * 18f) % 360f + 360f) % 360f,
                spreadScale = 0.72f + 0.58f * wavePos,
                opacityScale = 0.60f + 0.40f * wavePos,
                shimmerOffsetNorm = 0f
            )
            OverlayShadowAnimation.SHIMMER -> ShadowAnimState(
                angleDeg = ((baseAngleDeg % 360f) + 360f) % 360f,
                spreadScale = 1.05f,
                opacityScale = 0.92f + 0.08f * wavePos,
                shimmerOffsetNorm = (tSec * 0.85f) % 2f - 1f
            )
            OverlayShadowAnimation.BREATHE_GLOW -> ShadowAnimState(
                angleDeg = ((baseAngleDeg + tSec * 45f) % 360f + 360f) % 360f,
                spreadScale = 0.82f + 0.46f * wavePos,
                opacityScale = 0.48f + 0.52f * wavePos,
                shimmerOffsetNorm = 0f
            )
        }
    }

    /**
     * Draws the configured overlay shadow centered around [objectRect].
     * [unitScale] converts dp-like slider units (radius, offsetX, offsetY) into target canvas pixels.
     */
    fun drawOverlayShadow(
        canvas: Canvas,
        objectRect: RectF,
        overlay: ImageOverlayItem,
        localTimeMs: Long,
        unitScale: Float,
        alphaMultiplier: Float = 1f
    ) {
        if (!overlay.shadowEnabled || overlay.shadowOpacity <= 0.01f || alphaMultiplier <= 0.01f) return
        val w = objectRect.width()
        val h = objectRect.height()
        if (w <= 1f || h <= 1f) return

        val anim = evaluateShadowAnimation(
            mode = overlay.shadowMode,
            style = overlay.shadowAnimationStyle,
            baseAngleDeg = overlay.shadowGradientAngleDeg,
            speed = overlay.shadowAnimationSpeed,
            localTimeMs = localTimeMs
        )

        val baseRadiusPx = overlay.shadowRadius.coerceIn(0f, 64f) * unitScale * anim.spreadScale
        val offX = overlay.shadowOffsetX.coerceIn(-40f, 40f) * unitScale
        val offY = overlay.shadowOffsetY.coerceIn(-40f, 40f) * unitScale
        val baseCornerPx = computeCornerRadiusPx(w, h, overlay.cornerRadius)
        val masterAlpha = (overlay.shadowOpacity.coerceIn(0f, 1f) * anim.opacityScale * alphaMultiplier).coerceIn(0f, 1f)

        val cx = objectRect.centerX() + offX
        val cy = objectRect.centerY() + offY
        val shaderRect = RectF(
            objectRect.left + offX - baseRadiusPx,
            objectRect.top + offY - baseRadiusPx,
            objectRect.right + offX + baseRadiusPx,
            objectRect.bottom + offY + baseRadiusPx
        )

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        val c1 = overlay.shadowColorArgb.toInt() or -0x1000000
        val c2 = overlay.shadowSecondaryColorArgb.toInt() or -0x1000000
        val c3 = overlay.shadowTertiaryColorArgb.toInt() or -0x1000000

        val shader: Shader? = when (overlay.shadowMode) {
            OverlayShadowMode.SOLID -> null
            OverlayShadowMode.GRADIENT -> buildLinearShader(shaderRect, anim.angleDeg, intArrayOf(c1, c2), 0f)
            OverlayShadowMode.ANIMATED_GRADIENT -> when (overlay.shadowAnimationStyle) {
                OverlayShadowAnimation.ROTATE -> {
                    val sweep = SweepGradient(cx, cy, intArrayOf(c1, c2, c3, c1), null)
                    val m = Matrix()
                    m.setRotate(anim.angleDeg, cx, cy)
                    sweep.setLocalMatrix(m)
                    sweep
                }
                OverlayShadowAnimation.SHIMMER -> {
                    buildLinearShader(
                        shaderRect,
                        anim.angleDeg,
                        intArrayOf(c1, c2, c3, c2, c1),
                        anim.shimmerOffsetNorm
                    )
                }
                OverlayShadowAnimation.PULSE,
                OverlayShadowAnimation.BREATHE_GLOW -> {
                    buildLinearShader(shaderRect, anim.angleDeg, intArrayOf(c1, c2, c3), 0f)
                }
            }
        }

        if (shader == null) {
            paint.color = c1
        } else {
            paint.shader = shader
        }

        val rect = RectF()
        val effectiveLayers = if (baseRadiusPx < 1f) 1 else SOFT_LAYERS
        for (i in effectiveLayers downTo 1) {
            val t = i.toFloat() / effectiveLayers.toFloat() // 1.0 (outermost) -> near 0 (innermost)
            val spread = baseRadiusPx * t
            // Smooth quadratic falloff creates a rich feathered glow without banding
            val falloff = (1f - t * 0.88f)
            val layerAlphaNorm = if (effectiveLayers == 1) {
                masterAlpha
            } else {
                (masterAlpha * (0.28f * falloff * falloff + 0.055f * (1f - t))).coerceIn(0f, 1f)
            }
            val alphaByte = (layerAlphaNorm * 255f).toInt().coerceIn(0, 255)
            if (alphaByte <= 0) continue

            paint.alpha = alphaByte
            rect.set(
                objectRect.left + offX - spread,
                objectRect.top + offY - spread,
                objectRect.right + offX + spread,
                objectRect.bottom + offY + spread
            )
            val layerCorner = (baseCornerPx + spread * 0.82f)
                .coerceAtMost(min(rect.width(), rect.height()) * 0.5f)
            canvas.drawRoundRect(rect, layerCorner, layerCorner, paint)
        }
    }

    /**
     * Draws an optional crisp rounded border around [objectRect].
     */
    fun drawOverlayBorder(
        canvas: Canvas,
        objectRect: RectF,
        overlay: ImageOverlayItem,
        unitScale: Float,
        alphaMultiplier: Float = 1f
    ) {
        val strokePx = overlay.borderWidth.coerceIn(0f, 16f) * unitScale
        if (strokePx <= 0.3f || alphaMultiplier <= 0.01f) return
        val cornerPx = computeCornerRadiusPx(objectRect.width(), objectRect.height(), overlay.cornerRadius)
        val borderColor = overlay.borderColorArgb.toInt()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokePx
            color = Color.argb(
                ((Color.alpha(borderColor) / 255f) * alphaMultiplier * 255f).toInt().coerceIn(0, 255),
                Color.red(borderColor),
                Color.green(borderColor),
                Color.blue(borderColor)
            )
        }
        val half = strokePx * 0.5f
        val insetRect = RectF(
            objectRect.left + half,
            objectRect.top + half,
            objectRect.right - half,
            objectRect.bottom - half
        )
        val insetCorner = (cornerPx - half).coerceAtLeast(0f)
        canvas.drawRoundRect(insetRect, insetCorner, insetCorner, paint)
    }

    private fun buildLinearShader(
        rect: RectF,
        angleDeg: Float,
        colors: IntArray,
        shiftNorm: Float
    ): LinearGradient {
        val rad = angleDeg * (PI.toFloat() / 180f)
        val dx = cos(rad)
        val dy = sin(rad)
        val halfLen = min(rect.width(), rect.height()) * 0.65f +
            (rect.width() + rect.height()) * 0.25f
        val cx = rect.centerX() + dx * halfLen * shiftNorm
        val cy = rect.centerY() + dy * halfLen * shiftNorm
        return LinearGradient(
            cx - dx * halfLen,
            cy - dy * halfLen,
            cx + dx * halfLen,
            cy + dy * halfLen,
            colors,
            null,
            Shader.TileMode.MIRROR
        )
    }
}
