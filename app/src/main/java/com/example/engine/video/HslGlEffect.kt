package com.example.engine.video

import android.content.Context
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.example.domain.model.HslAdjustment
import com.example.domain.model.HslChannel

/**
 * True per-pixel 8-channel selective HSL shader effect for Media3 playback (API 26+) and export.
 *
 * Uses 8 unrolled scalar `vec4` uniforms instead of `uniform float[8]` arrays so it compiles and
 * runs identically on older OpenGL ES 2.0 drivers (including PowerVR IMG8322 on Android 11).
 */
@OptIn(UnstableApi::class)
class HslGlEffect(
    private val hsl: Map<String, HslAdjustment>
) : GlEffect {

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        return hsl.isEmpty() || hsl.values.all { it.isDefault() }
    }

    @Throws(VideoFrameProcessingException::class)
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return HslShaderProgram(hsl, useHdr)
    }
}

@OptIn(UnstableApi::class)
private class HslShaderProgram(
    hsl: Map<String, HslAdjustment>,
    useHdr: Boolean
) : BaseGlShaderProgram(useHdr, 1) {

    private val glProgram: GlProgram

    init {
        try {
            glProgram = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            HslChannel.entries.forEachIndexed { idx, channel ->
                val adj = hsl[channel.name] ?: HslAdjustment()
                glProgram.setFloatsUniform(
                    "uCh$idx",
                    floatArrayOf(
                        adj.hue.coerceIn(-1f, 1f) * 55f,
                        adj.saturation.coerceIn(-1f, 1f),
                        adj.luminance.coerceIn(-1f, 1f) * 0.45f,
                        channel.hueCenterDeg
                    )
                )
            }
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size = Size(inputWidth, inputHeight)

    @Throws(VideoFrameProcessingException::class)
    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            glProgram.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
            glProgram.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GlUtil.checkGlError()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    @Throws(VideoFrameProcessingException::class)
    override fun release() {
        super.release()
        try {
            glProgram.delete()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = aFramePosition;
                vTexSamplingCoord = vec2(
                    aFramePosition.x * 0.5 + 0.5,
                    aFramePosition.y * 0.5 + 0.5
                );
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform vec4 uCh0;
            uniform vec4 uCh1;
            uniform vec4 uCh2;
            uniform vec4 uCh3;
            uniform vec4 uCh4;
            uniform vec4 uCh5;
            uniform vec4 uCh6;
            uniform vec4 uCh7;
            varying vec2 vTexSamplingCoord;

            vec3 rgbToHsl(vec3 c) {
                float maxC = max(c.r, max(c.g, c.b));
                float minC = min(c.r, min(c.g, c.b));
                float delta = maxC - minC;
                float l = (maxC + minC) * 0.5;
                if (delta < 0.0001) {
                    return vec3(0.0, 0.0, l);
                }
                float s = (l < 0.5)
                    ? delta / max(maxC + minC, 0.0001)
                    : delta / max(2.0 - maxC - minC, 0.0001);
                float h;
                if (maxC <= c.r + 0.00001 && maxC >= c.g && maxC >= c.b) {
                    h = mod((c.g - c.b) / delta + 6.0, 6.0);
                } else if (maxC >= c.b) {
                    h = ((c.b - c.r) / delta) + 2.0;
                } else {
                    h = ((c.r - c.g) / delta) + 4.0;
                }
                h = mod(h * 60.0 + 360.0, 360.0);
                return vec3(h, clamp(s, 0.0, 1.0), clamp(l, 0.0, 1.0));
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

            vec3 hslToRgb(vec3 hsl) {
                float h = mod(mod(hsl.x, 360.0) + 360.0, 360.0) / 360.0;
                float s = clamp(hsl.y, 0.0, 1.0);
                float l = clamp(hsl.z, 0.0, 1.0);
                if (s < 0.0001) {
                    return vec3(l, l, l);
                }
                float q = (l < 0.5) ? (l * (1.0 + s)) : (l + s - l * s);
                float p = 2.0 * l - q;
                return vec3(
                    hue2rgb(p, q, h + 0.3333333),
                    hue2rgb(p, q, h),
                    hue2rgb(p, q, h - 0.3333333)
                );
            }

            float chWeight(float hueDeg, float centerDeg, float chromaGate) {
                float d = abs(hueDeg - centerDeg);
                float dist = min(d, 360.0 - d);
                if (dist >= 38.0) return 0.0;
                float t = 1.0 - (dist / 38.0);
                return t * t * (3.0 - 2.0 * t) * chromaGate;
            }

            void main() {
                vec4 src = texture2D(uTexSampler, vTexSamplingCoord);
                vec3 hsl = rgbToHsl(src.rgb);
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

                gl_FragColor = vec4(hslToRgb(vec3(nextH, nextS, nextL)), src.a);
            }
        """
    }
}
