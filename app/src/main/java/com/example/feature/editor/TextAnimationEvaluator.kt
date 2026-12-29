package com.example.feature.editor

import com.example.domain.model.TextAnimDirection
import com.example.domain.model.TextAnimGranularity
import com.example.domain.model.TextAnimModifier
import com.example.domain.model.TextAnimPhase
import com.example.domain.model.TextAnimPreset
import com.example.domain.model.TextAnimSlot
import com.example.domain.model.TextAnimationConfig
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

enum class TextAnimOverlayStyle {
    NONE,
    CURSOR_BLINK,
    HIGHLIGHT_SWEEP,
    MARKER_HIGHLIGHT,
    UNDERLINE,
    STRIKETHROUGH,
    COLOR_WIPE,
    GRADIENT_SWEEP,
    GLINT_SHINE,
    BG_EXPAND,
    BORDER_DRAW,
    CIRCULAR_REVEAL,
    SPOTLIGHT_REVEAL,
    SPOTLIGHT_FOLLOW,
    NEON_GLOW,
    CHROME_METALLIC,
    FIRE_GLOW,
    SMOKE_MIST,
    PARTICLES,
    REFLECTION,
    EXTRUDE_3D,
    SHATTER_LINES,
    OUTLINE_DRAW,
    SHADOW_POP
}

data class TextUnitState(
    val txPx: Float = 0f,
    val tyPx: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotZ: Float = 0f,
    val rotY: Float = 0f,
    val rotX: Float = 0f,
    val alpha: Float = 1f,
    val blurSigma: Float = 0f,
    val isHighlighted: Boolean = false,
    val showUnderline: Boolean = false,
    val colorShift: Float = 0f,
    val visible: Boolean = true
)

data class TextFrameState(
    val granularity: TextAnimGranularity = TextAnimGranularity.FULL,
    val txPx: Float = 0f,
    val tyPx: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotZ: Float = 0f,
    val rotY: Float = 0f,
    val rotX: Float = 0f,
    val alpha: Float = 1f,
    val blurSigma: Float = 0f,
    val trackingExtraSp: Float = 0f,
    val overlayStyle: TextAnimOverlayStyle = TextAnimOverlayStyle.NONE,
    val overlayProgress: Float = 0f,
    val glowIntensity: Float = 0f,
    val cursorVisible: Boolean = false,
    val showShadowPop: Boolean = false,
    val isOutlineMode: Boolean = false,
    val isTypewriterClip: Boolean = false,
    val revealFraction: Float = 1f,
    val activeSlot: TextAnimSlot? = null,
    val activePhase: TextAnimPhase = TextAnimPhase.IN,
    val activeProgress: Float = 1f,
    val localTimeMs: Long = 0L,
    val totalDurationMs: Long = 3000L
) {
    fun evaluateUnit(index: Int, count: Int, fontSizePx: Float = 42f): TextUnitState {
        val slot = activeSlot ?: return TextUnitState()
        if (slot.preset == TextAnimPreset.NONE || count <= 0) return TextUnitState()
        return TextAnimationEvaluator.evaluateUnit(
            slot = slot,
            phase = activePhase,
            baseProgress = activeProgress,
            localTimeMs = localTimeMs,
            index = index,
            count = count,
            fontSizePx = fontSizePx
        )
    }
}

/**
 * Pure Kotlin motion, stagger, direction, and modifier evaluator for all 148 text animations.
 * Shared across live Compose Preview, preset preview tiles, and Media3 Export Canvas.
 */
object TextAnimationEvaluator {

    fun evaluateFrame(
        config: TextAnimationConfig,
        localTimeMs: Long,
        totalDurationMs: Long,
        isPlaying: Boolean = true,
        fontSizePx: Float = 42f
    ): TextFrameState {
        val safeTotal = totalDurationMs.coerceAtLeast(300L)
        val t = localTimeMs.coerceIn(0L, safeTotal)

        // When paused right at frame 0, show readable settled state for convenient editing
        val holdVisibleAtZero = !isPlaying && t < 40L

        var granularity = TextAnimGranularity.FULL
        var tx = 0f
        var ty = 0f
        var sx = 1f
        var sy = 1f
        var rz = 0f
        var ry = 0f
        var rx = 0f
        var alpha = 1f
        var blur = 0f
        var tracking = 0f
        var overlay = TextAnimOverlayStyle.NONE
        var overlayP = 0f
        var glow = 0f
        var cursor = false
        var shadowPop = false
        var outlineMode = false
        var typewriter = false
        var revealFrac = 1f

        var dominantSlot: TextAnimSlot? = null
        var dominantPhase = TextAnimPhase.IN
        var dominantP = 1f

        fun applySlot(slot: TextAnimSlot, phase: TextAnimPhase, rawP: Float) {
            if (slot.preset == TextAnimPreset.NONE) return
            val p = rawP.coerceIn(0f, 1f)
            val shapedP = shapeProgress(p, slot.modifiers)
            if (slot.preset.granularity.ordinal > granularity.ordinal) {
                granularity = slot.preset.granularity
            }
            if (dominantSlot == null || phase != TextAnimPhase.COMBO || dominantSlot?.preset == TextAnimPreset.NONE) {
                dominantSlot = slot
                dominantPhase = phase
                dominantP = p
            }

            val unitSample = evaluateBaseTransform(slot.preset, phase, shapedP, t, slot.speed, slot.direction, fontSizePx)
            tx += unitSample.txPx
            ty += unitSample.tyPx
            sx *= unitSample.scaleX
            sy *= unitSample.scaleY
            rz += unitSample.rotZ
            ry += unitSample.rotY
            rx += unitSample.rotX
            alpha *= unitSample.alpha
            blur = maxOf(blur, unitSample.blurSigma)
            tracking += unitSample.trackingExtraSp
            glow = maxOf(glow, unitSample.glowIntensity)
            if (unitSample.overlayStyle != TextAnimOverlayStyle.NONE) {
                overlay = unitSample.overlayStyle
                overlayP = unitSample.overlayProgress
            }
            if (unitSample.cursorVisible) cursor = true
            if (unitSample.showShadowPop) shadowPop = true
            if (unitSample.isOutlineMode) outlineMode = true
            if (unitSample.isTypewriterClip) {
                typewriter = true
                revealFrac = minOf(revealFrac, unitSample.revealFraction)
            }

            // Stackable style modifiers
            val modDelta = evaluateStyleModifiers(slot.modifiers, phase, p, t, fontSizePx)
            tx += modDelta.txPx
            ty += modDelta.tyPx
            sx *= modDelta.scaleX
            sy *= modDelta.scaleY
            rz += modDelta.rotZ
            ry += modDelta.rotY
            rx += modDelta.rotX
            alpha *= modDelta.alpha
            blur = maxOf(blur, modDelta.blurSigma)
        }

        // 1. COMBO (continuous)
        if (config.comboAnim.preset != TextAnimPreset.NONE) {
            val spd = config.comboAnim.speed.coerceIn(0.4f, 2.5f)
            val loopP = ((t / 1400f) * spd) % 1f
            applySlot(config.comboAnim, TextAnimPhase.COMBO, loopP)
        }

        // 2. IN (0..inDur)
        if (config.inAnim.preset != TextAnimPreset.NONE) {
            val inDur = config.inAnim.durationMs.coerceIn(150L, safeTotal)
            if (t < inDur) {
                val rawP = if (holdVisibleAtZero) 0.92f else (t.toFloat() / inDur.toFloat())
                applySlot(config.inAnim, TextAnimPhase.IN, rawP)
            } else if (config.inAnim.preset == TextAnimPreset.COMBO_TYPEWRITER_CURSOR) {
                cursor = ((t / 380L) % 2L) == 0L
                overlay = TextAnimOverlayStyle.CURSOR_BLINK
            } else {
                val persistedOverlay = resolvePersistentOverlay(config.inAnim.preset)
                if (persistedOverlay != TextAnimOverlayStyle.NONE && overlay == TextAnimOverlayStyle.NONE) {
                    overlay = persistedOverlay
                    overlayP = 1f
                }
            }
        }

        // 3. OUT (safeTotal - outDur .. safeTotal)
        if (config.outAnim.preset != TextAnimPreset.NONE) {
            val outDur = config.outAnim.durationMs.coerceIn(150L, safeTotal)
            val rem = safeTotal - t
            if (rem <= outDur && !holdVisibleAtZero) {
                val rawP = 1f - (rem.toFloat() / outDur.toFloat())
                applySlot(config.outAnim, TextAnimPhase.OUT, rawP)
            }
        }

        return TextFrameState(
            granularity = granularity,
            txPx = tx,
            tyPx = ty,
            scaleX = sx.coerceIn(0.05f, 3.8f),
            scaleY = sy.coerceIn(0.05f, 3.8f),
            rotZ = rz,
            rotY = ry,
            rotX = rx,
            alpha = alpha.coerceIn(0f, 1f),
            blurSigma = blur.coerceIn(0f, 24f),
            trackingExtraSp = tracking.coerceIn(-4f, 18f),
            overlayStyle = overlay,
            overlayProgress = overlayP.coerceIn(0f, 1f),
            glowIntensity = glow.coerceIn(0f, 1.5f),
            cursorVisible = cursor,
            showShadowPop = shadowPop,
            isOutlineMode = outlineMode,
            isTypewriterClip = typewriter,
            revealFraction = revealFrac.coerceIn(0f, 1f),
            activeSlot = dominantSlot,
            activePhase = dominantPhase,
            activeProgress = dominantP,
            localTimeMs = t,
            totalDurationMs = safeTotal
        )
    }

    /**
     * Evaluates a single unit (character, word, or line) for staggered animations.
     */
    fun evaluateUnit(
        slot: TextAnimSlot,
        phase: TextAnimPhase,
        baseProgress: Float,
        localTimeMs: Long,
        index: Int,
        count: Int,
        fontSizePx: Float
    ): TextUnitState {
        val preset = slot.preset
        if (preset == TextAnimPreset.NONE || count <= 0) return TextUnitState()
        val dir = slot.direction
        val safeCount = count.coerceAtLeast(1)
        val normIdx = if (safeCount == 1) 0f else index.toFloat() / (safeCount - 1).toFloat()

        // Order offset driven by direction
        val staggerOrder = when (dir) {
            TextAnimDirection.FROM_RIGHT -> 1f - normIdx
            TextAnimDirection.FROM_CENTER -> abs(normIdx - 0.5f) * 2f
            TextAnimDirection.TO_CENTER -> 1f - abs(normIdx - 0.5f) * 2f
            TextAnimDirection.RANDOM -> pseudoHash(index * 73 + 19)
            else -> normIdx
        }
        val spread = 0.52f
        val unitWindow = (1f - spread).coerceAtLeast(0.25f)
        val rawUnitP = if (phase == TextAnimPhase.COMBO) {
            baseProgress
        } else {
            ((baseProgress - staggerOrder * spread) / unitWindow).coerceIn(0f, 1f)
        }
        val p = shapeProgress(rawUnitP, slot.modifiers)
        val inv = 1f - p
        val wavePhase = (localTimeMs / 1000f) * 4.5f * slot.speed.coerceIn(0.4f, 2.5f)
        val randX = (pseudoHash(index * 41 + 7) - 0.5f) * 2f
        val randY = (pseudoHash(index * 89 + 13) - 0.5f) * 2f
        val (dxDir, dyDir) = directionVector(dir, index, safeCount)
        val pulse = sin(baseProgress * PI).toFloat().coerceIn(0f, 1f)

        var tx = 0f
        var ty = 0f
        var sx = 1f
        var sy = 1f
        var rz = 0f
        var ry = 0f
        var rx = 0f
        var alpha = 1f
        var blur = 0f
        var highlighted = false
        var underline = false
        var colorShift = 0f
        var visible = true

        val amt = if (phase == TextAnimPhase.OUT) p else inv

        when (preset) {
            // Typewriter / Reveal
            TextAnimPreset.LETTER_TYPEWRITER,
            TextAnimPreset.COMBO_TYPEWRITER_CURSOR -> {
                visible = if (phase == TextAnimPhase.OUT) rawUnitP < 0.5f else rawUnitP > 0.05f
                alpha = if (visible) 1f else 0f
            }
            TextAnimPreset.LETTER_REVEAL,
            TextAnimPreset.WORD_REVEAL,
            TextAnimPreset.LINE_REVEAL,
            TextAnimPreset.WORD_MASK_REVEAL,
            TextAnimPreset.LINE_MASK_REVEAL -> {
                val e = easeOutCubic(rawUnitP)
                alpha = if (phase == TextAnimPhase.OUT) 1f - e else e
                ty = (if (phase == TextAnimPhase.OUT) e else 1f - e) * fontSizePx * 0.45f * dyOrDefault(dyDir, 1f)
            }
            TextAnimPreset.LETTER_POP_UP,
            TextAnimPreset.WORD_POP_UP -> {
                val s = if (phase == TextAnimPhase.OUT) (1f - easeInCubic(rawUnitP) * 0.85f) else (0.15f + 0.85f * easeOutBack(rawUnitP))
                sx = s.coerceAtLeast(0.05f); sy = s.coerceAtLeast(0.05f)
                alpha = if (phase == TextAnimPhase.OUT) (1f - rawUnitP) else (rawUnitP * 2.5f).coerceIn(0f, 1f)
            }
            TextAnimPreset.COMBO_WORD_POP_BOUNCE -> {
                val b = bounceOut(rawUnitP)
                val s = if (phase == TextAnimPhase.OUT) 1f - rawUnitP else (0.25f + 0.75f * easeOutBack(rawUnitP))
                sx = s.coerceAtLeast(0.08f); sy = s.coerceAtLeast(0.08f)
                ty = -abs(sin(rawUnitP * PI * 2f)).toFloat() * (1f - b) * fontSizePx * 0.5f
                alpha = if (phase == TextAnimPhase.OUT) 1f - rawUnitP else (rawUnitP * 2.8f).coerceIn(0f, 1f)
            }
            TextAnimPreset.LETTER_FADE_IN,
            TextAnimPreset.WORD_FADE_IN,
            TextAnimPreset.LINE_FADE_IN -> alpha = easeOutCubic(rawUnitP)
            TextAnimPreset.LETTER_FADE_OUT,
            TextAnimPreset.WORD_FADE_OUT,
            TextAnimPreset.LINE_FADE_OUT -> alpha = 1f - easeInCubic(rawUnitP)
            TextAnimPreset.COMBO_LETTER_FADE_UP -> {
                alpha = easeOutCubic(rawUnitP)
                ty = (1f - easeOutCubic(rawUnitP)) * fontSizePx * 0.65f
            }
            TextAnimPreset.LETTER_DROP,
            TextAnimPreset.WORD_DROP,
            TextAnimPreset.LINE_SLIDE_DOWN -> {
                ty = -amt * fontSizePx * 1.1f
                alpha = if (phase == TextAnimPhase.OUT) 1f - rawUnitP else (rawUnitP * 2.4f).coerceIn(0f, 1f)
            }
            TextAnimPreset.COMBO_LETTER_DROP_BLUR -> {
                ty = -amt * fontSizePx * 1.25f
                blur = amt * 10f
                alpha = if (phase == TextAnimPhase.OUT) 1f - rawUnitP else (rawUnitP * 2.4f).coerceIn(0f, 1f)
            }
            TextAnimPreset.LETTER_RISE,
            TextAnimPreset.WORD_RISE,
            TextAnimPreset.LINE_SLIDE_UP -> {
                ty = amt * fontSizePx * 0.95f
                alpha = if (phase == TextAnimPhase.OUT) 1f - rawUnitP else (rawUnitP * 2.4f).coerceIn(0f, 1f)
            }
            TextAnimPreset.LETTER_BOUNCE,
            TextAnimPreset.WORD_BOUNCE,
            TextAnimPreset.LINE_BOUNCE -> {
                val b = bounceOut(rawUnitP)
                ty = -((1f - b) * fontSizePx * 0.85f)
                sy = 0.82f + 0.18f * b
                alpha = (rawUnitP * 3f).coerceIn(0f, 1f)
            }
            TextAnimPreset.LETTER_ROTATION,
            TextAnimPreset.WORD_ROTATION,
            TextAnimPreset.LINE_ROTATION -> {
                val spinSign = if (dir == TextAnimDirection.COUNTER_CLOCKWISE) -1f else 1f
                rz = amt * 90f * spinSign
                alpha = if (phase == TextAnimPhase.OUT) 1f - rawUnitP else (rawUnitP * 2f).coerceIn(0f, 1f)
            }
            TextAnimPreset.LETTER_FLIP,
            TextAnimPreset.WORD_FLIP -> {
                ry = amt * 90f
                alpha = if (phase == TextAnimPhase.OUT) 1f - rawUnitP else (rawUnitP * 2f).coerceIn(0f, 1f)
            }
            TextAnimPreset.LETTER_3D_ROTATION,
            TextAnimPreset.WORD_3D_ROTATION -> {
                ry = amt * 180f
                rx = amt * 35f
                alpha = if (phase == TextAnimPhase.OUT) 1f - rawUnitP else (rawUnitP * 2f).coerceIn(0f, 1f)
            }
            TextAnimPreset.LETTER_SPIN,
            TextAnimPreset.WORD_SPIN -> {
                val spinSign = if (dir == TextAnimDirection.COUNTER_CLOCKWISE) -1f else 1f
                rz = amt * 360f * spinSign
                sx = (0.35f + 0.65f * (1f - amt)).coerceAtLeast(0.1f)
                sy = sx
                alpha = if (phase == TextAnimPhase.OUT) 1f - rawUnitP else (rawUnitP * 2f).coerceIn(0f, 1f)
            }
            TextAnimPreset.LETTER_ZOOM_IN,
            TextAnimPreset.WORD_ZOOM_IN,
            TextAnimPreset.LINE_ZOOM_IN -> {
                val s = if (phase == TextAnimPhase.OUT) 1f + rawUnitP * 1.1f else 0.15f + 0.85f * easeOutCubic(rawUnitP)
                sx = s; sy = s
                alpha = if (phase == TextAnimPhase.OUT) 1f - rawUnitP else easeOutCubic(rawUnitP)
            }
            TextAnimPreset.COMBO_WORD_ZOOM_SHAKE -> {
                val s = 0.25f + 0.75f * easeOutBack(rawUnitP)
                sx = s; sy = s
                tx = sin(wavePhase * 10f + index) * fontSizePx * 0.14f * (1f - rawUnitP)
                ty = cos(wavePhase * 9f + index) * fontSizePx * 0.1f * (1f - rawUnitP)
                alpha = (rawUnitP * 2.5f).coerceIn(0f, 1f)
            }
            TextAnimPreset.LETTER_ZOOM_OUT,
            TextAnimPreset.WORD_ZOOM_OUT,
            TextAnimPreset.LINE_ZOOM_OUT -> {
                val s = if (phase == TextAnimPhase.OUT) (1f - easeInCubic(rawUnitP) * 0.85f) else (1.85f - 0.85f * easeOutCubic(rawUnitP))
                sx = s.coerceAtLeast(0.08f); sy = sx
                alpha = if (phase == TextAnimPhase.OUT) 1f - rawUnitP else easeOutCubic(rawUnitP)
            }
            TextAnimPreset.LETTER_SLIDE_IN,
            TextAnimPreset.WORD_SLIDE_IN,
            TextAnimPreset.LINE_WIPE_REVEAL -> {
                val dx = if (dxDir == 0f && dyDir == 0f) -1f else dxDir
                tx = amt * dx * fontSizePx * 1.25f
                ty = amt * dyDir * fontSizePx * 0.9f
                alpha = if (phase == TextAnimPhase.OUT) 1f - rawUnitP else (rawUnitP * 2.2f).coerceIn(0f, 1f)
            }
            TextAnimPreset.LETTER_SLIDE_OUT,
            TextAnimPreset.WORD_SLIDE_OUT -> {
                val dx = if (dxDir == 0f && dyDir == 0f) 1f else dxDir
                tx = p * dx * fontSizePx * 1.35f
                ty = p * dyDir * fontSizePx * 0.9f
                alpha = 1f - p
            }
            TextAnimPreset.LINE_SPLIT_REVEAL -> {
                val splitSign = if (index % 2 == 0) -1f else 1f
                tx = amt * splitSign * fontSizePx * 1.6f
                alpha = if (phase == TextAnimPhase.OUT) 1f - rawUnitP else (rawUnitP * 2.2f).coerceIn(0f, 1f)
            }
            TextAnimPreset.LETTER_WAVE,
            TextAnimPreset.WORD_WAVE,
            TextAnimPreset.LIQUID_TYPOGRAPHY,
            TextAnimPreset.LIQUID_MORPH_TEXT -> {
                ty = sin(wavePhase + index * 0.68f) * fontSizePx * 0.24f
                if (preset == TextAnimPreset.LIQUID_TYPOGRAPHY || preset == TextAnimPreset.LIQUID_MORPH_TEXT) {
                    sx = 1f + sin(wavePhase * 1.1f + index) * 0.14f
                    sy = 1f + cos(wavePhase * 1.1f + index) * 0.18f
                }
            }
            TextAnimPreset.LETTER_STAGGER,
            TextAnimPreset.WORD_STAGGER,
            TextAnimPreset.LINE_STAGGER -> {
                ty = amt * fontSizePx * 0.72f
                sx = 0.8f + 0.2f * (1f - amt); sy = sx
                alpha = if (phase == TextAnimPhase.OUT) 1f - rawUnitP else easeOutCubic(rawUnitP)
            }
            TextAnimPreset.LETTER_TRACKING,
            TextAnimPreset.WORD_TRACKING,
            TextAnimPreset.COMBO_TRACKING_GLOW,
            TextAnimPreset.TEXT_TRACKING_EXPAND -> {
                val spreadAmt = (normIdx - 0.5f) * 2f * amt * fontSizePx * 1.2f
                tx = spreadAmt
                alpha = if (phase == TextAnimPhase.OUT) 1f - rawUnitP else easeOutCubic(rawUnitP)
            }
            TextAnimPreset.TEXT_TRACKING_COMPRESS -> {
                val spreadAmt = (normIdx - 0.5f) * 2f * (1f - amt) * fontSizePx * 0.6f
                tx = spreadAmt
                alpha = if (phase == TextAnimPhase.OUT) 1f - rawUnitP else easeOutCubic(rawUnitP)
            }
            TextAnimPreset.LETTER_STRETCH,
            TextAnimPreset.WORD_STRETCH -> {
                sx = 1f + amt * 1.2f
                sy = (1f - amt * 0.45f).coerceAtLeast(0.35f)
                alpha = if (phase == TextAnimPhase.OUT) 1f - rawUnitP else (rawUnitP * 2.2f).coerceIn(0f, 1f)
            }
            TextAnimPreset.LETTER_ELASTIC,
            TextAnimPreset.WORD_ELASTIC -> {
                val el = elasticOut(rawUnitP)
                sx = (0.3f + 0.7f * el).coerceAtLeast(0.1f)
                sy = (1.35f - 0.35f * el).coerceAtLeast(0.2f)
                alpha = (rawUnitP * 2.5f).coerceIn(0f, 1f)
            }
            TextAnimPreset.LETTER_GLITCH,
            TextAnimPreset.WORD_GLITCH,
            TextAnimPreset.LINE_GLITCH -> {
                val gate = if (((localTimeMs / 65L + index * 3L) % 5L) == 0L) 1f else 0.15f
                tx = sin(wavePhase * 12f + index * 4.3f) * fontSizePx * 0.16f * gate
                alpha = if (gate > 0.5f && index % 3 == 0) 0.55f else 1f
                colorShift = gate
            }
            TextAnimPreset.LETTER_FLICKER,
            TextAnimPreset.WORD_FLICKER -> {
                val on = ((localTimeMs / 75L + index * 2L) % 3L) != 0L
                alpha = if (on) 1f else 0.2f
            }
            TextAnimPreset.LETTER_BLUR_REVEAL,
            TextAnimPreset.WORD_BLUR_REVEAL,
            TextAnimPreset.LINE_BLUR_REVEAL -> {
                blur = amt * 12f
                alpha = if (phase == TextAnimPhase.OUT) 1f - rawUnitP else easeOutCubic(rawUnitP)
            }
            TextAnimPreset.LETTER_SCATTER,
            TextAnimPreset.TEXT_SCATTER,
            TextAnimPreset.TEXT_DISINTEGRATION -> {
                val f = if (phase == TextAnimPhase.IN) 1f - rawUnitP else rawUnitP
                tx = randX * f * fontSizePx * 2.6f
                ty = randY * f * fontSizePx * 2.1f
                rz = randX * f * 140f
                alpha = (1f - f).coerceIn(0f, 1f)
            }
            TextAnimPreset.LETTER_ASSEMBLE,
            TextAnimPreset.TEXT_ASSEMBLE,
            TextAnimPreset.PARTICLE_TEXT_REVEAL -> {
                val f = if (phase == TextAnimPhase.OUT) rawUnitP else 1f - easeOutCubic(rawUnitP)
                tx = randX * f * fontSizePx * 2.4f
                ty = randY * f * fontSizePx * 1.9f
                rz = randY * f * 110f
                sx = (1f - f * 0.45f).coerceAtLeast(0.2f); sy = sx
                alpha = (1f - f).coerceIn(0f, 1f)
            }
            TextAnimPreset.COMBO_SCATTER_ASSEMBLE -> {
                val f = pulse
                tx = randX * f * fontSizePx * 2.1f
                ty = randY * f * fontSizePx * 1.7f
                rz = randX * f * 95f
                alpha = (1f - f * 0.45f).coerceIn(0f, 1f)
            }
            TextAnimPreset.LETTER_EXPLOSION,
            TextAnimPreset.TEXT_EXPLOSION,
            TextAnimPreset.TEXT_SHATTER -> {
                val f = if (phase == TextAnimPhase.IN) 1f - rawUnitP else rawUnitP.pow(1.4f)
                tx = randX * f * fontSizePx * 3.2f
                ty = (randY * 1.2f - 0.25f) * f * fontSizePx * 2.6f
                rz = randX * f * 220f
                sx = 1f + f * 0.25f; sy = sx
                alpha = (1f - f * 1.05f).coerceIn(0f, 1f)
            }
            TextAnimPreset.LETTER_SHAKE,
            TextAnimPreset.WORD_SHAKE -> {
                tx = sin(wavePhase * 11f + index * 2.1f) * fontSizePx * 0.1f
                ty = cos(wavePhase * 9f + index * 1.7f) * fontSizePx * 0.08f
            }
            TextAnimPreset.LETTER_SWING -> {
                rz = sin(wavePhase * 1.5f + index * 0.45f) * 14f
            }
            TextAnimPreset.LETTER_LIQUID_REVEAL -> {
                val e = easeOutCubic(rawUnitP)
                ty = (1f - e) * fontSizePx * 0.5f + sin(wavePhase + index) * (1f - e) * 8f
                sy = (0.35f + 0.65f * e)
                alpha = e
            }
            TextAnimPreset.WORD_HIGHLIGHT_REVEAL,
            TextAnimPreset.WORD_HIGHLIGHT_SWEEP,
            TextAnimPreset.COMBO_HIGHLIGHT_COLOR_SWEEP -> {
                val activeIdx = (baseProgress * safeCount).toInt().coerceIn(0, safeCount - 1)
                highlighted = index == activeIdx
                if (highlighted) {
                    sx = 1.12f; sy = 1.12f
                    colorShift = 1f
                }
            }
            TextAnimPreset.WORD_UNDERLINE_REVEAL -> {
                val activeIdx = (baseProgress * safeCount).toInt().coerceIn(0, safeCount - 1)
                underline = index <= activeIdx
            }
            TextAnimPreset.WORD_COLOR_CHANGE,
            TextAnimPreset.WORD_GRADIENT_REVEAL -> {
                val activeIdx = (baseProgress * safeCount).toInt().coerceIn(0, safeCount - 1)
                colorShift = if (index == activeIdx) 1f else if (index < activeIdx) 0.4f else 0f
                if (index == activeIdx) { sx = 1.08f; sy = 1.08f }
            }
            TextAnimPreset.WORD_KINETIC_TYPO,
            TextAnimPreset.KINETIC_TYPOGRAPHY,
            TextAnimPreset.DYNAMIC_TYPOGRAPHY,
            TextAnimPreset.ANIMATED_TYPOGRAPHY -> {
                val phaseIdx = (baseProgress * safeCount).toInt().coerceIn(0, safeCount - 1)
                val active = index == phaseIdx
                val wave = sin(wavePhase * 1.4f + index * 1.1f)
                ty = wave * fontSizePx * 0.14f
                rz = if (active) (if (index % 2 == 0) -6f else 6f) else 0f
                sx = if (active) 1.16f else 0.96f
                sy = sx
                alpha = if (index <= phaseIdx || phase == TextAnimPhase.COMBO) 1f else 0.3f
            }
            else -> Unit
        }

        // Apply modifier micro-effects onto unit if present
        if (TextAnimModifier.ROTATION in slot.modifiers) rz += amt * 24f
        if (TextAnimModifier.SCALE in slot.modifiers) {
            val ms = 0.72f + 0.28f * (1f - amt)
            sx *= ms; sy *= ms
        }
        if (TextAnimModifier.PERSPECTIVE_3D in slot.modifiers) ry += amt * 40f

        return TextUnitState(
            txPx = tx,
            tyPx = ty,
            scaleX = sx.coerceIn(0.05f, 3.2f),
            scaleY = sy.coerceIn(0.05f, 3.2f),
            rotZ = rz,
            rotY = ry,
            rotX = rx,
            alpha = alpha.coerceIn(0f, 1f),
            blurSigma = blur.coerceIn(0f, 20f),
            isHighlighted = highlighted,
            showUnderline = underline,
            colorShift = colorShift.coerceIn(0f, 1f),
            visible = visible
        )
    }

    private data class BaseSample(
        val txPx: Float = 0f,
        val tyPx: Float = 0f,
        val scaleX: Float = 1f,
        val scaleY: Float = 1f,
        val rotZ: Float = 0f,
        val rotY: Float = 0f,
        val rotX: Float = 0f,
        val alpha: Float = 1f,
        val blurSigma: Float = 0f,
        val trackingExtraSp: Float = 0f,
        val overlayStyle: TextAnimOverlayStyle = TextAnimOverlayStyle.NONE,
        val overlayProgress: Float = 0f,
        val glowIntensity: Float = 0f,
        val cursorVisible: Boolean = false,
        val showShadowPop: Boolean = false,
        val isOutlineMode: Boolean = false,
        val isTypewriterClip: Boolean = false,
        val revealFraction: Float = 1f
    )

    private fun evaluateBaseTransform(
        preset: TextAnimPreset,
        phase: TextAnimPhase,
        p: Float,
        localTimeMs: Long,
        speed: Float,
        dir: TextAnimDirection,
        fontSizePx: Float
    ): BaseSample {
        val tSec = (localTimeMs / 1000f) * speed.coerceIn(0.4f, 2.5f)
        val amt = if (phase == TextAnimPhase.OUT) p else 1f - p
        val (dxDir, dyDir) = directionVector(dir, 0, 1)
        val pulse = sin(p * PI).toFloat().coerceIn(0f, 1f)

        return when (preset) {
            // Letter / Word / Line unit presets mostly animate per-unit; supply light whole-layer FX + overlays
            TextAnimPreset.COMBO_TYPEWRITER_CURSOR -> BaseSample(
                overlayStyle = TextAnimOverlayStyle.CURSOR_BLINK,
                overlayProgress = p,
                cursorVisible = ((localTimeMs / 360L) % 2L) == 0L,
                isTypewriterClip = true,
                revealFraction = if (phase == TextAnimPhase.OUT) 1f - p else p
            )
            TextAnimPreset.LETTER_TYPEWRITER -> BaseSample(
                isTypewriterClip = true,
                revealFraction = if (phase == TextAnimPhase.OUT) 1f - p else p
            )
            TextAnimPreset.COMBO_TRACKING_GLOW -> BaseSample(
                trackingExtraSp = amt * 14f,
                glowIntensity = 0.85f + pulse * 0.4f,
                overlayStyle = TextAnimOverlayStyle.NEON_GLOW,
                overlayProgress = p,
                alpha = if (phase == TextAnimPhase.OUT) 1f - p else easeOutCubic(p)
            )
            TextAnimPreset.TEXT_TRACKING_EXPAND -> BaseSample(
                trackingExtraSp = amt * 16f,
                alpha = if (phase == TextAnimPhase.OUT) 1f - p else easeOutCubic(p)
            )
            TextAnimPreset.TEXT_TRACKING_COMPRESS -> BaseSample(
                trackingExtraSp = (1f - amt) * 10f - 2f,
                alpha = if (phase == TextAnimPhase.OUT) 1f - p else easeOutCubic(p)
            )
            TextAnimPreset.COMBO_HIGHLIGHT_COLOR_SWEEP,
            TextAnimPreset.WORD_HIGHLIGHT_SWEEP -> BaseSample(
                overlayStyle = TextAnimOverlayStyle.HIGHLIGHT_SWEEP,
                overlayProgress = p
            )
            TextAnimPreset.LETTER_TRACKING,
            TextAnimPreset.WORD_TRACKING -> BaseSample(trackingExtraSp = amt * 10f)

            // Full-text presets (76–100)
            TextAnimPreset.TEXT_FADE_IN -> BaseSample(alpha = easeOutCubic(p))
            TextAnimPreset.TEXT_FADE_OUT -> BaseSample(alpha = 1f - easeInCubic(p))
            TextAnimPreset.TEXT_ZOOM_IN -> {
                val s = if (phase == TextAnimPhase.OUT) 1f + p * 0.9f else 0.35f + 0.65f * easeOutCubic(p)
                BaseSample(scaleX = s, scaleY = s, alpha = if (phase == TextAnimPhase.OUT) 1f - p else easeOutCubic(p))
            }
            TextAnimPreset.TEXT_ZOOM_OUT -> {
                val s = if (phase == TextAnimPhase.OUT) (1f - easeInCubic(p) * 0.82f).coerceAtLeast(0.08f) else 1.75f - 0.75f * easeOutCubic(p)
                BaseSample(scaleX = s, scaleY = s, alpha = if (phase == TextAnimPhase.OUT) 1f - p else easeOutCubic(p))
            }
            TextAnimPreset.TEXT_SLIDE_IN -> {
                val dx = if (dxDir == 0f && dyDir == 0f) -1f else dxDir
                BaseSample(txPx = amt * dx * fontSizePx * 2.2f, tyPx = amt * dyDir * fontSizePx * 1.6f, alpha = if (phase == TextAnimPhase.OUT) 1f - p else (p * 2f).coerceIn(0f, 1f))
            }
            TextAnimPreset.TEXT_SLIDE_OUT -> {
                val dx = if (dxDir == 0f && dyDir == 0f) 1f else dxDir
                BaseSample(txPx = p * dx * fontSizePx * 2.2f, tyPx = p * dyDir * fontSizePx * 1.6f, alpha = 1f - p)
            }
            TextAnimPreset.TEXT_ROTATE_IN -> {
                val sgn = if (dir == TextAnimDirection.COUNTER_CLOCKWISE) -1f else 1f
                BaseSample(rotZ = amt * 180f * sgn, scaleX = 0.45f + 0.55f * (1f - amt), scaleY = 0.45f + 0.55f * (1f - amt), alpha = if (phase == TextAnimPhase.OUT) 1f - p else p)
            }
            TextAnimPreset.TEXT_FLIP_IN -> BaseSample(rotY = amt * 90f, alpha = if (phase == TextAnimPhase.OUT) 1f - p else (p * 2f).coerceIn(0f, 1f))
            TextAnimPreset.TEXT_BOUNCE_IN -> {
                val b = bounceOut(p)
                BaseSample(tyPx = -(1f - b) * fontSizePx * 1.25f, scaleX = 0.85f + 0.15f * b, scaleY = 1.12f - 0.12f * b, alpha = (p * 2.8f).coerceIn(0f, 1f))
            }
            TextAnimPreset.TEXT_ELASTIC_IN -> {
                val el = elasticOut(p)
                BaseSample(scaleX = (0.3f + 0.7f * el).coerceAtLeast(0.1f), scaleY = (1.28f - 0.28f * el).coerceAtLeast(0.2f), alpha = (p * 2.5f).coerceIn(0f, 1f))
            }
            TextAnimPreset.TEXT_SHAKE -> BaseSample(
                txPx = sin(tSec * 42f) * fontSizePx * 0.16f,
                tyPx = cos(tSec * 34f) * fontSizePx * 0.11f
            )
            TextAnimPreset.TEXT_SWING -> BaseSample(rotZ = sin(tSec * 3.4f) * 10f)
            TextAnimPreset.TEXT_PULSE -> {
                val s = 1f + sin(tSec * 5.2f) * 0.1f
                BaseSample(scaleX = s, scaleY = s)
            }
            TextAnimPreset.TEXT_WAVE -> BaseSample(tyPx = sin(tSec * 4.6f) * fontSizePx * 0.26f)
            TextAnimPreset.TEXT_GLITCH -> {
                val j = if (((localTimeMs / 60L) % 4L) == 0L) 1f else 0.1f
                BaseSample(txPx = sin(tSec * 55f) * fontSizePx * 0.2f * j, alpha = if (j > 0.5f) 0.72f else 1f)
            }
            TextAnimPreset.TEXT_FLICKER -> BaseSample(alpha = if (((localTimeMs / 65L) % 2L) == 0L) 1f else 0.18f)
            TextAnimPreset.TEXT_BLUR_IN -> BaseSample(blurSigma = amt * 16f, alpha = if (phase == TextAnimPhase.OUT) 1f - p else easeOutCubic(p))
            TextAnimPreset.TEXT_BLUR_OUT -> BaseSample(blurSigma = p * 16f, alpha = 1f - easeInCubic(p))
            TextAnimPreset.TEXT_REVEAL,
            TextAnimPreset.TEXT_MASK_REVEAL,
            TextAnimPreset.TEXT_WIPE_REVEAL -> BaseSample(
                isTypewriterClip = true,
                revealFraction = if (phase == TextAnimPhase.OUT) 1f - p else easeOutCubic(p),
                tyPx = amt * fontSizePx * 0.35f * dyOrDefault(dyDir, 0f)
            )
            TextAnimPreset.TEXT_3D_ROTATION -> BaseSample(rotY = amt * 360f, rotX = sin(p * PI).toFloat() * 18f, alpha = if (phase == TextAnimPhase.OUT) 1f - p else (p * 2f).coerceIn(0f, 1f))
            TextAnimPreset.TEXT_PERSPECTIVE_REVEAL -> BaseSample(rotX = amt * 78f, scaleY = 0.6f + 0.4f * (1f - amt), alpha = if (phase == TextAnimPhase.OUT) 1f - p else easeOutCubic(p))
            TextAnimPreset.TEXT_STRETCH -> BaseSample(scaleX = 1f + amt * 1.15f, scaleY = (1f - amt * 0.4f).coerceAtLeast(0.4f), alpha = if (phase == TextAnimPhase.OUT) 1f - p else easeOutCubic(p))
            TextAnimPreset.TEXT_MORPHING -> BaseSample(
                scaleX = 1f + sin(tSec * 3.8f) * 0.18f,
                scaleY = 1f + cos(tSec * 3.8f) * 0.16f,
                rotZ = sin(tSec * 2.2f) * 4f
            )

            // Advanced Kinetic (101–120)
            TextAnimPreset.EXTRUDED_3D_TEXT -> BaseSample(overlayStyle = TextAnimOverlayStyle.EXTRUDE_3D, overlayProgress = p, rotY = sin(tSec * 2f) * 14f)
            TextAnimPreset.PARTICLE_TEXT_REVEAL -> BaseSample(overlayStyle = TextAnimOverlayStyle.PARTICLES, overlayProgress = p, alpha = if (phase == TextAnimPhase.OUT) 1f - p else (p * 1.8f).coerceIn(0f, 1f))
            TextAnimPreset.SMOKE_TEXT_REVEAL -> BaseSample(overlayStyle = TextAnimOverlayStyle.SMOKE_MIST, overlayProgress = p, blurSigma = amt * 10f, alpha = if (phase == TextAnimPhase.OUT) 1f - p else easeOutCubic(p))
            TextAnimPreset.FIRE_TEXT_REVEAL -> BaseSample(overlayStyle = TextAnimOverlayStyle.FIRE_GLOW, overlayProgress = p, glowIntensity = 0.9f, alpha = if (phase == TextAnimPhase.OUT) 1f - p else (p * 2f).coerceIn(0f, 1f))
            TextAnimPreset.NEON_TEXT_REVEAL -> BaseSample(overlayStyle = TextAnimOverlayStyle.NEON_GLOW, overlayProgress = p, glowIntensity = 1.15f, alpha = if (p > 0.7f || ((localTimeMs / 65L) % 2L) == 0L) 1f else 0.35f)
            TextAnimPreset.GLOWING_TEXT -> BaseSample(overlayStyle = TextAnimOverlayStyle.NEON_GLOW, overlayProgress = p, glowIntensity = 0.8f + sin(tSec * 4f) * 0.4f)
            TextAnimPreset.CHROME_TEXT,
            TextAnimPreset.METALLIC_TEXT_REVEAL -> BaseSample(overlayStyle = TextAnimOverlayStyle.CHROME_METALLIC, overlayProgress = p, alpha = if (phase == TextAnimPhase.OUT) 1f - p else (p * 2.2f).coerceIn(0f, 1f))
            TextAnimPreset.TEXT_SHATTER,
            TextAnimPreset.TEXT_EXPLOSION -> BaseSample(overlayStyle = TextAnimOverlayStyle.SHATTER_LINES, overlayProgress = p)

            // Creative Emphasis (121–140)
            TextAnimPreset.MARKER_HIGHLIGHT -> BaseSample(overlayStyle = TextAnimOverlayStyle.MARKER_HIGHLIGHT, overlayProgress = if (phase == TextAnimPhase.OUT) 1f - p else easeOutCubic(p))
            TextAnimPreset.ANIMATED_UNDERLINE -> BaseSample(overlayStyle = TextAnimOverlayStyle.UNDERLINE, overlayProgress = if (phase == TextAnimPhase.OUT) 1f - p else easeOutCubic(p))
            TextAnimPreset.ANIMATED_STRIKETHROUGH -> BaseSample(overlayStyle = TextAnimOverlayStyle.STRIKETHROUGH, overlayProgress = if (phase == TextAnimPhase.OUT) 1f - p else easeOutCubic(p))
            TextAnimPreset.TEXT_COLOR_WIPE -> BaseSample(overlayStyle = TextAnimOverlayStyle.COLOR_WIPE, overlayProgress = p)
            TextAnimPreset.GRADIENT_COLOR_SWEEP -> BaseSample(overlayStyle = TextAnimOverlayStyle.GRADIENT_SWEEP, overlayProgress = p)
            TextAnimPreset.TEXT_SHADOW_REVEAL -> BaseSample(showShadowPop = true, alpha = if (phase == TextAnimPhase.OUT) 1f - p else easeOutCubic(p))
            TextAnimPreset.TEXT_OUTLINE_REVEAL,
            TextAnimPreset.TEXT_STROKE_ANIMATION -> BaseSample(overlayStyle = TextAnimOverlayStyle.OUTLINE_DRAW, overlayProgress = p, isOutlineMode = true)
            TextAnimPreset.TEXT_GLOW_PULSE -> BaseSample(overlayStyle = TextAnimOverlayStyle.NEON_GLOW, overlayProgress = p, glowIntensity = 0.55f + abs(sin(tSec * 4.2f)) * 0.75f, scaleX = 1f + sin(tSec * 4.2f) * 0.05f, scaleY = 1f + sin(tSec * 4.2f) * 0.05f)
            TextAnimPreset.TEXT_NEON_FLICKER -> BaseSample(overlayStyle = TextAnimOverlayStyle.NEON_GLOW, overlayProgress = p, glowIntensity = 1.2f, alpha = if (((localTimeMs / 70L) % 5L) == 0L) 0.28f else 1f)
            TextAnimPreset.TEXT_GLINT_SHINE -> BaseSample(overlayStyle = TextAnimOverlayStyle.GLINT_SHINE, overlayProgress = p)
            TextAnimPreset.TEXT_REFLECTION -> BaseSample(overlayStyle = TextAnimOverlayStyle.REFLECTION, overlayProgress = p)
            TextAnimPreset.TEXT_SHADOW_POP -> BaseSample(overlayStyle = TextAnimOverlayStyle.SHADOW_POP, overlayProgress = p, showShadowPop = true, scaleX = 1f + pulse * 0.08f, scaleY = 1f + pulse * 0.08f)
            TextAnimPreset.TEXT_BACKGROUND_EXPAND,
            TextAnimPreset.TEXT_BOX_REVEAL -> BaseSample(overlayStyle = TextAnimOverlayStyle.BG_EXPAND, overlayProgress = if (phase == TextAnimPhase.OUT) 1f - p else easeOutCubic(p))
            TextAnimPreset.TEXT_BORDER_DRAW -> BaseSample(overlayStyle = TextAnimOverlayStyle.BORDER_DRAW, overlayProgress = if (phase == TextAnimPhase.OUT) 1f - p else easeOutCubic(p))
            TextAnimPreset.TEXT_CIRCULAR_REVEAL -> BaseSample(overlayStyle = TextAnimOverlayStyle.CIRCULAR_REVEAL, overlayProgress = if (phase == TextAnimPhase.OUT) 1f - p else easeOutCubic(p))
            TextAnimPreset.TEXT_SPOTLIGHT_REVEAL -> BaseSample(overlayStyle = TextAnimOverlayStyle.SPOTLIGHT_REVEAL, overlayProgress = if (phase == TextAnimPhase.OUT) 1f - p else easeOutCubic(p))
            TextAnimPreset.TEXT_SPOTLIGHT_FOLLOW -> BaseSample(overlayStyle = TextAnimOverlayStyle.SPOTLIGHT_FOLLOW, overlayProgress = p)

            else -> BaseSample()
        }
    }

    private fun resolvePersistentOverlay(preset: TextAnimPreset): TextAnimOverlayStyle = when (preset) {
        TextAnimPreset.MARKER_HIGHLIGHT -> TextAnimOverlayStyle.MARKER_HIGHLIGHT
        TextAnimPreset.ANIMATED_UNDERLINE -> TextAnimOverlayStyle.UNDERLINE
        TextAnimPreset.ANIMATED_STRIKETHROUGH -> TextAnimOverlayStyle.STRIKETHROUGH
        TextAnimPreset.TEXT_BACKGROUND_EXPAND,
        TextAnimPreset.TEXT_BOX_REVEAL -> TextAnimOverlayStyle.BG_EXPAND
        TextAnimPreset.TEXT_BORDER_DRAW -> TextAnimOverlayStyle.BORDER_DRAW
        TextAnimPreset.COMBO_TRACKING_GLOW,
        TextAnimPreset.NEON_TEXT_REVEAL -> TextAnimOverlayStyle.NEON_GLOW
        TextAnimPreset.TEXT_OUTLINE_REVEAL -> TextAnimOverlayStyle.OUTLINE_DRAW
        else -> TextAnimOverlayStyle.NONE
    }

    private fun evaluateStyleModifiers(
        modifiers: List<TextAnimModifier>,
        phase: TextAnimPhase,
        p: Float,
        localTimeMs: Long,
        fontSizePx: Float
    ): BaseSample {
        if (modifiers.isEmpty()) return BaseSample()
        val amt = if (phase == TextAnimPhase.OUT) p else 1f - p
        val pulse = sin(p * PI).toFloat().coerceIn(0f, 1f)
        var tx = 0f
        var ty = 0f
        var sx = 1f
        var sy = 1f
        var rz = 0f
        var ry = 0f
        var alpha = 1f
        var blur = 0f

        for (mod in modifiers) {
            when (mod) {
                TextAnimModifier.MOTION_BLUR -> blur = maxOf(blur, pulse * 14f)
                TextAnimModifier.GAUSSIAN_BLUR -> blur = maxOf(blur, amt * 16f)
                TextAnimModifier.BOUNCE -> ty -= abs(sin(p * PI * 2f)).toFloat() * amt * fontSizePx * 0.45f
                TextAnimModifier.OVERSHOOT -> {
                    val over = 1f + sin(p * PI).toFloat() * 0.16f
                    sx *= over; sy *= over
                }
                TextAnimModifier.ELASTICITY -> {
                    val el = sin(p * PI * 3f).toFloat() * amt * 0.18f
                    sx *= 1f + el; sy *= 1f - el
                }
                TextAnimModifier.ROTATION -> rz += amt * 18f
                TextAnimModifier.SCALE -> {
                    val sc = 0.78f + 0.22f * (1f - amt)
                    sx *= sc; sy *= sc
                }
                TextAnimModifier.OPACITY -> alpha *= (1f - amt * 0.85f).coerceIn(0f, 1f)
                TextAnimModifier.PERSPECTIVE_3D -> ry += amt * 36f
                TextAnimModifier.CAMERA_SHAKE -> {
                    val tSec = localTimeMs / 1000f
                    val shakeDecay = if (phase == TextAnimPhase.COMBO) 0.65f else (0.25f + amt * 0.75f)
                    tx += sin(tSec * 48f) * fontSizePx * 0.16f * shakeDecay
                    ty += cos(tSec * 39f) * fontSizePx * 0.12f * shakeDecay
                }
            }
        }
        return BaseSample(txPx = tx, tyPx = ty, scaleX = sx, scaleY = sy, rotZ = rz, rotY = ry, alpha = alpha, blurSigma = blur)
    }

    private fun shapeProgress(rawP: Float, modifiers: List<TextAnimModifier>): Float {
        if (TextAnimModifier.ELASTICITY in modifiers) return elasticOut(rawP).coerceIn(0f, 1.35f).coerceAtMost(1f)
        if (TextAnimModifier.OVERSHOOT in modifiers) return easeOutBack(rawP).coerceIn(0f, 1.25f).coerceAtMost(1f)
        if (TextAnimModifier.BOUNCE in modifiers) return bounceOut(rawP)
        return rawP
    }

    private fun directionVector(dir: TextAnimDirection, index: Int, count: Int): Pair<Float, Float> = when (dir) {
        TextAnimDirection.DEFAULT -> 0f to 0f
        TextAnimDirection.FROM_LEFT -> -1f to 0f
        TextAnimDirection.FROM_RIGHT -> 1f to 0f
        TextAnimDirection.FROM_TOP -> 0f to -1f
        TextAnimDirection.FROM_BOTTOM -> 0f to 1f
        TextAnimDirection.FROM_CENTER -> ((if (count <= 1) 0f else (index - (count - 1) / 2f) / count.coerceAtLeast(1))) to 0f
        TextAnimDirection.TO_CENTER -> ((if (count <= 1) 0f else ((count - 1) / 2f - index) / count.coerceAtLeast(1))) to 0f
        TextAnimDirection.RANDOM -> ((pseudoHash(index * 19 + 5) - 0.5f) * 2f) to ((pseudoHash(index * 37 + 11) - 0.5f) * 2f)
        TextAnimDirection.DIAGONAL -> -0.78f to 0.78f
        TextAnimDirection.CLOCKWISE -> cos(index * 0.8f) to sin(index * 0.8f)
        TextAnimDirection.COUNTER_CLOCKWISE -> cos(-index * 0.8f) to sin(-index * 0.8f)
    }

    private fun dyOrDefault(dy: Float, fallback: Float): Float = if (dy == 0f) fallback else dy

    private fun pseudoHash(seed: Int): Float {
        val x = sin(seed * 12.9898f) * 43758.5453f
        return abs(x - kotlin.math.floor(x))
    }

    private fun easeOutCubic(t: Float): Float {
        val inv = 1f - t.coerceIn(0f, 1f)
        return 1f - inv * inv * inv
    }

    private fun easeInCubic(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * c
    }

    private fun easeOutBack(t: Float): Float {
        val c1 = 1.70158f
        val c3 = c1 + 1f
        val x = t.coerceIn(0f, 1f) - 1f
        return 1f + c3 * x * x * x + c1 * x * x
    }

    private fun elasticOut(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        if (x == 0f || x == 1f) return x
        val c4 = (2f * PI.toFloat()) / 3f
        return 2.0.pow(-10.0 * x).toFloat() * sin((x * 10f - 0.75f) * c4) + 1f
    }

    private fun bounceOut(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        val n1 = 7.5625f
        val d1 = 2.75f
        return when {
            x < 1f / d1 -> n1 * x * x
            x < 2f / d1 -> { val x2 = x - 1.5f / d1; n1 * x2 * x2 + 0.75f }
            x < 2.5f / d1 -> { val x2 = x - 2.25f / d1; n1 * x2 * x2 + 0.9375f }
            else -> { val x2 = x - 2.625f / d1; n1 * x2 * x2 + 0.984375f }
        }
    }
}
