package com.example.engine.video

import com.example.domain.model.HslAdjustment
import com.example.domain.model.HslChannel
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Pure RGB <-> HSL math and 8-channel selective HSL adjustment helpers
 * shared by [HslGlEffect], Compose preview ColorMatrix approximations, and unit tests.
 */
object HslColorMath {

    data class Rgb(val r: Float, val g: Float, val b: Float)
    data class Hsl(val hDeg: Float, val s: Float, val l: Float)

    private const val HUE_BAND_HALF_WIDTH_DEG = 38f

    fun rgbToHsl(r: Float, g: Float, b: Float): Hsl {
        val rc = r.coerceIn(0f, 1f)
        val gc = g.coerceIn(0f, 1f)
        val bc = b.coerceIn(0f, 1f)
        val maxC = max(rc, max(gc, bc))
        val minC = min(rc, min(gc, bc))
        val delta = maxC - minC
        val l = (maxC + minC) * 0.5f

        if (delta < 1e-5f) {
            return Hsl(0f, 0f, l)
        }
        val s = if (l < 0.5f) {
            delta / (maxC + minC).coerceAtLeast(1e-5f)
        } else {
            delta / (2f - maxC - minC).coerceAtLeast(1e-5f)
        }
        var h = when (maxC) {
            rc -> ((gc - bc) / delta) % 6f
            gc -> ((bc - rc) / delta) + 2f
            else -> ((rc - gc) / delta) + 4f
        } * 60f
        if (h < 0f) h += 360f
        return Hsl(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
    }

    fun hslToRgb(hDeg: Float, s: Float, l: Float): Rgb {
        val h = ((hDeg % 360f) + 360f) % 360f
        val sc = s.coerceIn(0f, 1f)
        val lc = l.coerceIn(0f, 1f)
        if (sc < 1e-5f) return Rgb(lc, lc, lc)

        val c = (1f - abs(2f * lc - 1f)) * sc
        val x = c * (1f - abs(((h / 60f) % 2f) - 1f))
        val m = lc - c * 0.5f
        val (rp, gp, bp) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return Rgb(
            r = (rp + m).coerceIn(0f, 1f),
            g = (gp + m).coerceIn(0f, 1f),
            b = (bp + m).coerceIn(0f, 1f)
        )
    }

    fun circularHueDistanceDeg(a: Float, b: Float): Float {
        val diff = abs(((a - b) % 360f + 540f) % 360f - 180f)
        return diff
    }

    fun channelWeight(hueDeg: Float, centerDeg: Float, bandHalfWidthDeg: Float = HUE_BAND_HALF_WIDTH_DEG): Float {
        val dist = circularHueDistanceDeg(hueDeg, centerDeg)
        if (dist >= bandHalfWidthDeg) return 0f
        val t = 1f - (dist / bandHalfWidthDeg)
        return t * t * (3f - 2f * t)
    }

    fun applyHslToRgb(
        r: Float,
        g: Float,
        b: Float,
        adjustments: Map<String, HslAdjustment>
    ): Rgb {
        if (adjustments.isEmpty() || adjustments.values.all { it.isDefault() }) {
            return Rgb(r.coerceIn(0f, 1f), g.coerceIn(0f, 1f), b.coerceIn(0f, 1f))
        }
        val hsl = rgbToHsl(r, g, b)
        // Gate selective hue edits softly near neutrals so grays/whites do not tint unexpectedly.
        val chromaGate = (hsl.s / 0.14f).coerceIn(0f, 1f)
        var dHue = 0f
        var dSat = 0f
        var dLum = 0f
        for (channel in HslChannel.entries) {
            val adj = adjustments[channel.name] ?: continue
            if (adj.isDefault()) continue
            val w = channelWeight(hsl.hDeg, channel.hueCenterDeg) * chromaGate
            if (w <= 0f) continue
            dHue += w * adj.hue * 55f
            dSat += w * adj.saturation
            dLum += w * adj.luminance * 0.45f
        }
        val nextH = ((hsl.hDeg + dHue) % 360f + 360f) % 360f
        val nextS = if (dSat >= 0f) {
            hsl.s + (1f - hsl.s) * dSat.coerceIn(0f, 1f)
        } else {
            hsl.s * (1f + dSat.coerceIn(-1f, 0f))
        }
        val nextL = (hsl.l + dLum).coerceIn(0f, 1f)
        return hslToRgb(nextH, nextS, nextL)
    }

    /**
     * Builds a lightweight global 4x5 ColorMatrix approximation for API 30 Image/AsyncImage previews.
     * True per-channel pixel grading runs in [HslGlEffect] for ExoPlayer video & export.
     */
    fun buildApproximateColorMatrix(adjustments: Map<String, HslAdjustment>): FloatArray {
        val active = HslChannel.entries.mapNotNull { ch ->
            adjustments[ch.name]?.takeIf { !it.isDefault() }?.let { ch to it }
        }
        if (active.isEmpty()) {
            return floatArrayOf(
                1f, 0f, 0f, 0f, 0f,
                0f, 1f, 0f, 0f, 0f,
                0f, 0f, 1f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        }
        val count = active.size.toFloat()
        val avgHue = active.sumOf { it.second.hue.toDouble() }.toFloat() / count
        val avgSat = active.sumOf { it.second.saturation.toDouble() }.toFloat() / count
        val avgLum = active.sumOf { it.second.luminance.toDouble() }.toFloat() / count

        // Global hue rotation matrix around (1,1,1)
        val angleRad = (avgHue * 30f) * (Math.PI.toFloat() / 180f)
        val cosA = cos(angleRad)
        val sinA = sin(angleRad)
        val lumR = 0.213f
        val lumG = 0.715f
        val lumB = 0.072f
        val hueMat = floatArrayOf(
            lumR + cosA * (1f - lumR) + sinA * (-lumR),
            lumG + cosA * (-lumG) + sinA * (-lumG),
            lumB + cosA * (-lumB) + sinA * (1f - lumB),
            0f, 0f,
            lumR + cosA * (-lumR) + sinA * 0.143f,
            lumG + cosA * (1f - lumG) + sinA * 0.140f,
            lumB + cosA * (-lumB) + sinA * (-0.283f),
            0f, 0f,
            lumR + cosA * (-lumR) + sinA * (-(1f - lumR)),
            lumG + cosA * (-lumG) + sinA * lumG,
            lumB + cosA * (1f - lumB) + sinA * lumB,
            0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )

        val satScale = (1f + avgSat * 0.55f).coerceIn(0.25f, 1.8f)
        val invSat = 1f - satScale
        val lumShift = avgLum * 36f
        val satMat = floatArrayOf(
            invSat * lumR + satScale, invSat * lumG, invSat * lumB, 0f, lumShift,
            invSat * lumR, invSat * lumG + satScale, invSat * lumB, 0f, lumShift,
            invSat * lumR, invSat * lumG, invSat * lumB + satScale, 0f, lumShift,
            0f, 0f, 0f, 1f, 0f
        )
        return multiplyColorMatrices(satMat, hueMat)
    }

    private fun multiplyColorMatrices(a: FloatArray, b: FloatArray): FloatArray {
        val out = FloatArray(20)
        for (row in 0 until 4) {
            val rOff = row * 5
            for (col in 0 until 4) {
                out[rOff + col] =
                    a[rOff + 0] * b[0 + col] +
                        a[rOff + 1] * b[5 + col] +
                        a[rOff + 2] * b[10 + col] +
                        a[rOff + 3] * b[15 + col]
            }
            out[rOff + 4] =
                a[rOff + 0] * b[4] +
                    a[rOff + 1] * b[9] +
                    a[rOff + 2] * b[14] +
                    a[rOff + 3] * b[19] +
                    a[rOff + 4]
        }
        return out
    }
}
