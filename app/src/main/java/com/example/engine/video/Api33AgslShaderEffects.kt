package com.example.engine.video

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import com.example.domain.model.ChromaKeySettings
import com.example.domain.model.HslAdjustment
import com.example.domain.model.HslChannel
import com.example.domain.model.MaskSettings
import com.example.domain.model.VideoMaskPreset

/**
 * Isolated API 33+ AGSL shader helpers so ART on Android 8–12 never resolves
 * [RuntimeShader] or [RenderEffect] when loading [VideoEffectProcessor].
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal object Api33AgslShaderEffects {

    private const val HSL_AGSL = """
        uniform shader inputShader;
        uniform float4 uCh0;
        uniform float4 uCh1;
        uniform float4 uCh2;
        uniform float4 uCh3;
        uniform float4 uCh4;
        uniform float4 uCh5;
        uniform float4 uCh6;
        uniform float4 uCh7;

        float3 rgbToHsl(float3 c) {
            float maxC = max(c.r, max(c.g, c.b));
            float minC = min(c.r, min(c.g, c.b));
            float delta = maxC - minC;
            float l = (maxC + minC) * 0.5;
            if (delta < 0.0001) return float3(0.0, 0.0, l);
            float s = (l < 0.5) ? delta / max(maxC + minC, 0.0001) : delta / max(2.0 - maxC - minC, 0.0001);
            float h;
            if (maxC <= c.r + 0.00001 && maxC >= c.g && maxC >= c.b) {
                h = mod((c.g - c.b) / delta + 6.0, 6.0);
            } else if (maxC >= c.b) {
                h = ((c.b - c.r) / delta) + 2.0;
            } else {
                h = ((c.r - c.g) / delta) + 4.0;
            }
            h = mod(h * 60.0 + 360.0, 360.0);
            return float3(h, clamp(s, 0.0, 1.0), clamp(l, 0.0, 1.0));
        }

        float hue2rgb(float p, float q, float t) {
            float tt = t;
            if (tt < 0.0) tt += 1.0;
            if (tt > 1.0) tt -= 1.0;
            if (tt < 0.1666667) return p + (q - p) * 6.0 * tt;
            if (tt < 0.5) return q;
            if (tt < 0.6666667) return p + (q - p) * (0.6666667 - tt) * 6.0;
            return p;
        }

        float3 hslToRgb(float3 hsl) {
            float h = mod(mod(hsl.x, 360.0) + 360.0, 360.0) / 360.0;
            float s = clamp(hsl.y, 0.0, 1.0);
            float l = clamp(hsl.z, 0.0, 1.0);
            if (s < 0.0001) return float3(l, l, l);
            float q = (l < 0.5) ? (l * (1.0 + s)) : (l + s - l * s);
            float p = 2.0 * l - q;
            return float3(hue2rgb(p, q, h + 0.3333333), hue2rgb(p, q, h), hue2rgb(p, q, h - 0.3333333));
        }

        float chWeight(float hueDeg, float centerDeg, float chromaGate) {
            float d = abs(hueDeg - centerDeg);
            float dist = min(d, 360.0 - d);
            if (dist >= 38.0) return 0.0;
            float t = 1.0 - (dist / 38.0);
            return t * t * (3.0 - 2.0 * t) * chromaGate;
        }

        half4 main(float2 fragCoord) {
            half4 src = inputShader.eval(fragCoord);
            float3 rgb = src.a > 0.001 ? float3(src.rgb) / float(src.a) : float3(0.0);
            float3 hsl = rgbToHsl(clamp(rgb, 0.0, 1.0));
            float chromaGate = clamp(hsl.y / 0.14, 0.0, 1.0);

            float w0 = chWeight(hsl.x, uCh0.w, chromaGate);
            float w1 = chWeight(hsl.x, uCh1.w, chromaGate);
            float w2 = chWeight(hsl.x, uCh2.w, chromaGate);
            float w3 = chWeight(hsl.x, uCh3.w, chromaGate);
            float w4 = chWeight(hsl.x, uCh4.w, chromaGate);
            float w5 = chWeight(hsl.x, uCh5.w, chromaGate);
            float w6 = chWeight(hsl.x, uCh6.w, chromaGate);
            float w7 = chWeight(hsl.x, uCh7.w, chromaGate);

            float dHue = w0 * uCh0.x + w1 * uCh1.x + w2 * uCh2.x + w3 * uCh3.x
                       + w4 * uCh4.x + w5 * uCh5.x + w6 * uCh6.x + w7 * uCh7.x;
            float dSat = w0 * uCh0.y + w1 * uCh1.y + w2 * uCh2.y + w3 * uCh3.y
                       + w4 * uCh4.y + w5 * uCh5.y + w6 * uCh6.y + w7 * uCh7.y;
            float dLum = w0 * uCh0.z + w1 * uCh1.z + w2 * uCh2.z + w3 * uCh3.z
                       + w4 * uCh4.z + w5 * uCh5.z + w6 * uCh6.z + w7 * uCh7.z;

            float nextH = mod(mod(hsl.x + dHue, 360.0) + 360.0, 360.0);
            float nextS = (dSat >= 0.0)
                ? hsl.y + (1.0 - hsl.y) * clamp(dSat, 0.0, 1.0)
                : hsl.y * (1.0 + clamp(dSat, -1.0, 0.0));
            float nextL = clamp(hsl.z + dLum, 0.0, 1.0);
            float3 outRgb = hslToRgb(float3(nextH, nextS, nextL)) * float(src.a);
            return half4(outRgb, src.a);
        }
    """

    fun buildHslRenderEffect(hsl: Map<String, HslAdjustment>): RenderEffect? {
        if (hsl.isEmpty() || hsl.values.all { it.isDefault() }) return null
        return runCatching {
            val shader = RuntimeShader(HSL_AGSL).apply {
                HslChannel.entries.forEachIndexed { idx, channel ->
                    val adj = hsl[channel.name] ?: HslAdjustment()
                    setFloatUniform(
                        "uCh$idx",
                        adj.hue.coerceIn(-1f, 1f) * 55f,
                        adj.saturation.coerceIn(-1f, 1f),
                        adj.luminance.coerceIn(-1f, 1f) * 0.45f,
                        channel.hueCenterDeg
                    )
                }
            }
            RenderEffect.createRuntimeShaderEffect(shader, "inputShader")
        }.getOrNull()
    }

    fun buildChromaKeyRenderEffect(chromaKey: ChromaKeySettings): RenderEffect? {
        val tol = chromaKey.tolerance.coerceIn(0f, 1f)
        if (!chromaKey.enabled || tol <= 0.005f) return null
        return runCatching {
            val argb = chromaKey.keyColorArgb.toInt()
            val kr = ((argb shr 16) and 0xFF) / 255f
            val kg = ((argb shr 8) and 0xFF) / 255f
            val kb = (argb and 0xFF) / 255f
            val shader = RuntimeShader(VideoEffectProcessor.CHROMA_KEY_AGSL).apply {
                setFloatUniform("uKeyColor", kr, kg, kb)
                setFloatUniform("uIntensity", tol)
                setFloatUniform("uShadow", chromaKey.softness.coerceIn(0f, 1f))
            }
            RenderEffect.createRuntimeShaderEffect(shader, "inputShader")
        }.getOrNull()
    }

    fun buildMaskRenderEffect(
        mask: MaskSettings,
        timeSec: Float,
        widthPx: Float,
        heightPx: Float
    ): RenderEffect? {
        if (mask.preset == VideoMaskPreset.NONE) return null
        return runCatching {
            val spec = VideoMaskMath.resolveSpec(mask.preset)
            val effectiveInv = mask.inverted xor (mask.preset == VideoMaskPreset.INVERTED)
            val shader = RuntimeShader(VideoEffectProcessor.VIDEO_MASK_AGSL).apply {
                setFloatUniform("uCenter", mask.centerX.coerceIn(0f, 1f), mask.centerY.coerceIn(0f, 1f))
                setFloatUniform("uScale", mask.scaleX.coerceIn(0.1f, 2f), mask.scaleY.coerceIn(0.1f, 2f))
                setFloatUniform("uRotationRad", Math.toRadians(mask.rotationDeg.toDouble()).toFloat())
                setFloatUniform(
                    "uFeather",
                    (mask.feather.coerceIn(0f, 0.8f) + spec.baseFeather * 0.35f).coerceAtLeast(0.004f)
                )
                setFloatUniform("uCornerRadius", mask.cornerRadius.coerceIn(0f, 0.48f))
                setFloatUniform("uInverted", if (effectiveInv) 1f else 0f)
                setFloatUniform("uIntensity", mask.intensity.coerceIn(0f, 1f))
                setFloatUniform("uFamily", spec.family.toFloat())
                setFloatUniform("uVariant", spec.variant.toFloat())
                setFloatUniform("uAnimate", if (mask.animateMotion) 1f else 0f)
                setFloatUniform("uTime", timeSec.coerceAtLeast(0f))
                setFloatUniform("uResolution", widthPx.coerceAtLeast(1f), heightPx.coerceAtLeast(1f))
            }
            RenderEffect.createRuntimeShaderEffect(shader, "inputShader")
        }.getOrNull()
    }
}
