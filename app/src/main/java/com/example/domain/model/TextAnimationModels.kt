package com.example.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class TextAnimPhase(val label: String) {
    IN("In"),
    OUT("Out"),
    COMBO("Combo")
}

@Serializable
enum class TextAnimGranularity {
    FULL,
    LETTER,
    WORD,
    LINE
}

enum class TextAnimCategory(val label: String) {
    ALL("All"),
    PRO_COMBO("Pro Combos"),
    LETTER("Letter"),
    WORD("Word"),
    LINE("Line"),
    FULL_TEXT("Full Text"),
    KINETIC("Kinetic"),
    CREATIVE("Creative")
}

@Serializable
enum class TextAnimDirection(val label: String) {
    DEFAULT("Auto"),
    FROM_LEFT("From Left"),
    FROM_RIGHT("From Right"),
    FROM_TOP("From Top"),
    FROM_BOTTOM("From Bottom"),
    FROM_CENTER("From Center"),
    TO_CENTER("To Center"),
    RANDOM("Random"),
    DIAGONAL("Diagonal"),
    CLOCKWISE("Clockwise"),
    COUNTER_CLOCKWISE("Counter-CW")
}

@Serializable
enum class TextAnimModifier(val label: String) {
    MOTION_BLUR("Motion Blur"),
    GAUSSIAN_BLUR("Gaussian Blur"),
    BOUNCE("Bounce"),
    OVERSHOOT("Overshoot"),
    ELASTICITY("Elasticity"),
    ROTATION("Rotation"),
    SCALE("Scale"),
    OPACITY("Opacity"),
    PERSPECTIVE_3D("3D Perspective"),
    CAMERA_SHAKE("Camera Shake")
}

@Serializable
enum class TextAnimPreset(
    val label: String,
    val category: TextAnimCategory,
    val granularity: TextAnimGranularity = TextAnimGranularity.FULL,
    val defaultPhase: TextAnimPhase = TextAnimPhase.IN,
    val isViral: Boolean = false
) {
    NONE("None", TextAnimCategory.ALL, TextAnimGranularity.FULL, TextAnimPhase.IN),

    // ── 1. Letter-wise (Character-by-character) Animations (1–30) ──
    LETTER_TYPEWRITER("Typewriter", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.IN, true),
    LETTER_REVEAL("Letter Reveal", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.IN, true),
    LETTER_POP_UP("Char Pop-up", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.IN, true),
    LETTER_FADE_IN("Char Fade In", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.IN),
    LETTER_FADE_OUT("Char Fade Out", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.OUT),
    LETTER_DROP("Letter Drop", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.IN, true),
    LETTER_RISE("Letter Rise", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.IN),
    LETTER_BOUNCE("Letter Bounce", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.IN, true),
    LETTER_ROTATION("Letter Rotate", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.IN),
    LETTER_FLIP("Letter Flip", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.IN, true),
    LETTER_ZOOM_IN("Letter Zoom In", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.IN),
    LETTER_ZOOM_OUT("Letter Zoom Out", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.OUT),
    LETTER_SLIDE_IN("Letter Slide In", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.IN),
    LETTER_SLIDE_OUT("Letter Slide Out", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.OUT),
    LETTER_WAVE("Letter Wave", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.COMBO, true),
    LETTER_STAGGER("Letter Stagger", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.IN),
    LETTER_TRACKING("Letter Tracking", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.IN, true),
    LETTER_STRETCH("Letter Stretch", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.IN),
    LETTER_ELASTIC("Letter Elastic", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.IN, true),
    LETTER_GLITCH("Letter Glitch", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.COMBO, true),
    LETTER_FLICKER("Letter Flicker", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.COMBO),
    LETTER_BLUR_REVEAL("Letter Blur Reveal", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.IN, true),
    LETTER_3D_ROTATION("Letter 3D Rotate", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.IN, true),
    LETTER_SPIN("Letter Spin", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.IN),
    LETTER_SCATTER("Letter Scatter", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.OUT, true),
    LETTER_ASSEMBLE("Letter Assemble", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.IN, true),
    LETTER_EXPLOSION("Letter Explosion", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.OUT, true),
    LETTER_SHAKE("Letter Shake", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.COMBO),
    LETTER_SWING("Letter Swing", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.COMBO),
    LETTER_LIQUID_REVEAL("Letter Liquid", TextAnimCategory.LETTER, TextAnimGranularity.LETTER, TextAnimPhase.IN, true),

    // ── 2. Word-wise (Word-by-word) Animations (31–60) ──
    WORD_REVEAL("Word Reveal", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.IN, true),
    WORD_POP_UP("Word Pop-up", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.IN, true),
    WORD_FADE_IN("Word Fade In", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.IN),
    WORD_FADE_OUT("Word Fade Out", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.OUT),
    WORD_SLIDE_IN("Word Slide In", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.IN),
    WORD_SLIDE_OUT("Word Slide Out", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.OUT),
    WORD_ZOOM_IN("Word Zoom In", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.IN, true),
    WORD_ZOOM_OUT("Word Zoom Out", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.OUT),
    WORD_BOUNCE("Word Bounce", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.IN, true),
    WORD_DROP("Word Drop", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.IN),
    WORD_RISE("Word Rise", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.IN),
    WORD_ROTATION("Word Rotate", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.IN),
    WORD_FLIP("Word Flip", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.IN, true),
    WORD_WAVE("Word Wave", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.COMBO, true),
    WORD_STAGGER("Word Stagger", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.IN),
    WORD_BLUR_REVEAL("Word Blur Reveal", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.IN),
    WORD_GLITCH("Word Glitch", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.COMBO, true),
    WORD_FLICKER("Word Flicker", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.COMBO),
    WORD_SHAKE("Word Shake", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.COMBO),
    WORD_ELASTIC("Word Elastic", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.IN, true),
    WORD_TRACKING("Word Tracking", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.IN),
    WORD_STRETCH("Word Stretch", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.IN),
    WORD_SPIN("Word Spin", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.IN),
    WORD_3D_ROTATION("Word 3D Rotate", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.IN, true),
    WORD_MASK_REVEAL("Word Mask Reveal", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.IN, true),
    WORD_HIGHLIGHT_REVEAL("Word Highlight", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.COMBO, true),
    WORD_UNDERLINE_REVEAL("Word Underline", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.COMBO),
    WORD_COLOR_CHANGE("Word Color Shift", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.COMBO, true),
    WORD_GRADIENT_REVEAL("Word Gradient", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.IN, true),
    WORD_KINETIC_TYPO("Word Kinetic", TextAnimCategory.WORD, TextAnimGranularity.WORD, TextAnimPhase.COMBO, true),

    // ── 3. Line-wise Text Animations (61–75) ──
    LINE_REVEAL("Line Reveal", TextAnimCategory.LINE, TextAnimGranularity.LINE, TextAnimPhase.IN, true),
    LINE_SLIDE_UP("Line Slide Up", TextAnimCategory.LINE, TextAnimGranularity.LINE, TextAnimPhase.IN, true),
    LINE_SLIDE_DOWN("Line Slide Down", TextAnimCategory.LINE, TextAnimGranularity.LINE, TextAnimPhase.IN),
    LINE_FADE_IN("Line Fade In", TextAnimCategory.LINE, TextAnimGranularity.LINE, TextAnimPhase.IN),
    LINE_FADE_OUT("Line Fade Out", TextAnimCategory.LINE, TextAnimGranularity.LINE, TextAnimPhase.OUT),
    LINE_WIPE_REVEAL("Line Wipe Reveal", TextAnimCategory.LINE, TextAnimGranularity.LINE, TextAnimPhase.IN),
    LINE_MASK_REVEAL("Line Mask Reveal", TextAnimCategory.LINE, TextAnimGranularity.LINE, TextAnimPhase.IN, true),
    LINE_ZOOM_IN("Line Zoom In", TextAnimCategory.LINE, TextAnimGranularity.LINE, TextAnimPhase.IN),
    LINE_ZOOM_OUT("Line Zoom Out", TextAnimCategory.LINE, TextAnimGranularity.LINE, TextAnimPhase.OUT),
    LINE_STAGGER("Line Stagger", TextAnimCategory.LINE, TextAnimGranularity.LINE, TextAnimPhase.IN),
    LINE_BOUNCE("Line Bounce", TextAnimCategory.LINE, TextAnimGranularity.LINE, TextAnimPhase.IN),
    LINE_BLUR_REVEAL("Line Blur Reveal", TextAnimCategory.LINE, TextAnimGranularity.LINE, TextAnimPhase.IN),
    LINE_ROTATION("Line Rotate", TextAnimCategory.LINE, TextAnimGranularity.LINE, TextAnimPhase.IN),
    LINE_SPLIT_REVEAL("Line Split Reveal", TextAnimCategory.LINE, TextAnimGranularity.LINE, TextAnimPhase.IN, true),
    LINE_GLITCH("Line Glitch", TextAnimCategory.LINE, TextAnimGranularity.LINE, TextAnimPhase.COMBO),

    // ── 4. Full-text Animations (76–100) ──
    TEXT_FADE_IN("Text Fade In", TextAnimCategory.FULL_TEXT, TextAnimGranularity.FULL, TextAnimPhase.IN),
    TEXT_FADE_OUT("Text Fade Out", TextAnimCategory.FULL_TEXT, TextAnimGranularity.FULL, TextAnimPhase.OUT),
    TEXT_ZOOM_IN("Text Zoom In", TextAnimCategory.FULL_TEXT, TextAnimGranularity.FULL, TextAnimPhase.IN, true),
    TEXT_ZOOM_OUT("Text Zoom Out", TextAnimCategory.FULL_TEXT, TextAnimGranularity.FULL, TextAnimPhase.OUT),
    TEXT_SLIDE_IN("Text Slide In", TextAnimCategory.FULL_TEXT, TextAnimGranularity.FULL, TextAnimPhase.IN),
    TEXT_SLIDE_OUT("Text Slide Out", TextAnimCategory.FULL_TEXT, TextAnimGranularity.FULL, TextAnimPhase.OUT),
    TEXT_ROTATE_IN("Text Rotate In", TextAnimCategory.FULL_TEXT, TextAnimGranularity.FULL, TextAnimPhase.IN),
    TEXT_FLIP_IN("Text Flip In", TextAnimCategory.FULL_TEXT, TextAnimGranularity.FULL, TextAnimPhase.IN, true),
    TEXT_BOUNCE_IN("Text Bounce In", TextAnimCategory.FULL_TEXT, TextAnimGranularity.FULL, TextAnimPhase.IN, true),
    TEXT_ELASTIC_IN("Text Elastic In", TextAnimCategory.FULL_TEXT, TextAnimGranularity.FULL, TextAnimPhase.IN, true),
    TEXT_SHAKE("Text Shake", TextAnimCategory.FULL_TEXT, TextAnimGranularity.FULL, TextAnimPhase.COMBO, true),
    TEXT_SWING("Text Swing", TextAnimCategory.FULL_TEXT, TextAnimGranularity.FULL, TextAnimPhase.COMBO),
    TEXT_PULSE("Text Pulse", TextAnimCategory.FULL_TEXT, TextAnimGranularity.FULL, TextAnimPhase.COMBO, true),
    TEXT_WAVE("Text Wave", TextAnimCategory.FULL_TEXT, TextAnimGranularity.FULL, TextAnimPhase.COMBO),
    TEXT_GLITCH("Text Glitch", TextAnimCategory.FULL_TEXT, TextAnimGranularity.FULL, TextAnimPhase.COMBO, true),
    TEXT_FLICKER("Text Flicker", TextAnimCategory.FULL_TEXT, TextAnimGranularity.FULL, TextAnimPhase.COMBO),
    TEXT_BLUR_IN("Text Blur In", TextAnimCategory.FULL_TEXT, TextAnimGranularity.FULL, TextAnimPhase.IN),
    TEXT_BLUR_OUT("Text Blur Out", TextAnimCategory.FULL_TEXT, TextAnimGranularity.FULL, TextAnimPhase.OUT),
    TEXT_REVEAL("Text Reveal", TextAnimCategory.FULL_TEXT, TextAnimGranularity.FULL, TextAnimPhase.IN),
    TEXT_MASK_REVEAL("Text Mask Reveal", TextAnimCategory.FULL_TEXT, TextAnimGranularity.FULL, TextAnimPhase.IN, true),
    TEXT_WIPE_REVEAL("Text Wipe Reveal", TextAnimCategory.FULL_TEXT, TextAnimGranularity.FULL, TextAnimPhase.IN),
    TEXT_3D_ROTATION("Text 3D Rotate", TextAnimCategory.FULL_TEXT, TextAnimGranularity.FULL, TextAnimPhase.IN, true),
    TEXT_PERSPECTIVE_REVEAL("Perspective Reveal", TextAnimCategory.FULL_TEXT, TextAnimGranularity.FULL, TextAnimPhase.IN, true),
    TEXT_STRETCH("Text Stretch", TextAnimCategory.FULL_TEXT, TextAnimGranularity.FULL, TextAnimPhase.IN),
    TEXT_MORPHING("Text Morphing", TextAnimCategory.FULL_TEXT, TextAnimGranularity.FULL, TextAnimPhase.COMBO, true),

    // ── 5. Advanced Kinetic Typography Animations (101–120) ──
    KINETIC_TYPOGRAPHY("Kinetic Type", TextAnimCategory.KINETIC, TextAnimGranularity.WORD, TextAnimPhase.COMBO, true),
    DYNAMIC_TYPOGRAPHY("Dynamic Type", TextAnimCategory.KINETIC, TextAnimGranularity.WORD, TextAnimPhase.COMBO, true),
    ANIMATED_TYPOGRAPHY("Animated Type", TextAnimCategory.KINETIC, TextAnimGranularity.WORD, TextAnimPhase.COMBO),
    EXTRUDED_3D_TEXT("3D Extruded", TextAnimCategory.KINETIC, TextAnimGranularity.FULL, TextAnimPhase.COMBO, true),
    LIQUID_TYPOGRAPHY("Liquid Type", TextAnimCategory.KINETIC, TextAnimGranularity.LETTER, TextAnimPhase.COMBO, true),
    PARTICLE_TEXT_REVEAL("Particle Reveal", TextAnimCategory.KINETIC, TextAnimGranularity.LETTER, TextAnimPhase.IN, true),
    SMOKE_TEXT_REVEAL("Smoke Reveal", TextAnimCategory.KINETIC, TextAnimGranularity.FULL, TextAnimPhase.IN, true),
    FIRE_TEXT_REVEAL("Fire Reveal", TextAnimCategory.KINETIC, TextAnimGranularity.FULL, TextAnimPhase.IN, true),
    NEON_TEXT_REVEAL("Neon Reveal", TextAnimCategory.KINETIC, TextAnimGranularity.FULL, TextAnimPhase.IN, true),
    GLOWING_TEXT("Glowing Text", TextAnimCategory.KINETIC, TextAnimGranularity.FULL, TextAnimPhase.COMBO, true),
    CHROME_TEXT("Chrome Text", TextAnimCategory.KINETIC, TextAnimGranularity.FULL, TextAnimPhase.COMBO, true),
    METALLIC_TEXT_REVEAL("Metallic Reveal", TextAnimCategory.KINETIC, TextAnimGranularity.FULL, TextAnimPhase.IN),
    LIQUID_MORPH_TEXT("Liquid Morph", TextAnimCategory.KINETIC, TextAnimGranularity.LETTER, TextAnimPhase.COMBO, true),
    TEXT_SHATTER("Text Shatter", TextAnimCategory.KINETIC, TextAnimGranularity.LETTER, TextAnimPhase.OUT, true),
    TEXT_EXPLOSION("Text Explosion", TextAnimCategory.KINETIC, TextAnimGranularity.LETTER, TextAnimPhase.OUT, true),
    TEXT_DISINTEGRATION("Disintegration", TextAnimCategory.KINETIC, TextAnimGranularity.LETTER, TextAnimPhase.OUT, true),
    TEXT_ASSEMBLE("Text Assemble", TextAnimCategory.KINETIC, TextAnimGranularity.LETTER, TextAnimPhase.IN, true),
    TEXT_SCATTER("Text Scatter", TextAnimCategory.KINETIC, TextAnimGranularity.LETTER, TextAnimPhase.OUT),
    TEXT_TRACKING_EXPAND("Tracking Expand", TextAnimCategory.KINETIC, TextAnimGranularity.LETTER, TextAnimPhase.IN, true),
    TEXT_TRACKING_COMPRESS("Tracking Compress", TextAnimCategory.KINETIC, TextAnimGranularity.LETTER, TextAnimPhase.IN),

    // ── 6. Creative Text Emphasis Animations (121–140) ──
    WORD_HIGHLIGHT_SWEEP("Highlight Sweep", TextAnimCategory.CREATIVE, TextAnimGranularity.WORD, TextAnimPhase.COMBO, true),
    MARKER_HIGHLIGHT("Marker Highlight", TextAnimCategory.CREATIVE, TextAnimGranularity.FULL, TextAnimPhase.IN, true),
    ANIMATED_UNDERLINE("Anim Underline", TextAnimCategory.CREATIVE, TextAnimGranularity.FULL, TextAnimPhase.IN, true),
    ANIMATED_STRIKETHROUGH("Strikethrough", TextAnimCategory.CREATIVE, TextAnimGranularity.FULL, TextAnimPhase.IN),
    TEXT_COLOR_WIPE("Color Wipe", TextAnimCategory.CREATIVE, TextAnimGranularity.FULL, TextAnimPhase.IN, true),
    GRADIENT_COLOR_SWEEP("Gradient Sweep", TextAnimCategory.CREATIVE, TextAnimGranularity.FULL, TextAnimPhase.COMBO, true),
    TEXT_SHADOW_REVEAL("Shadow Reveal", TextAnimCategory.CREATIVE, TextAnimGranularity.FULL, TextAnimPhase.IN),
    TEXT_OUTLINE_REVEAL("Outline Reveal", TextAnimCategory.CREATIVE, TextAnimGranularity.FULL, TextAnimPhase.IN, true),
    TEXT_STROKE_ANIMATION("Stroke Animation", TextAnimCategory.CREATIVE, TextAnimGranularity.FULL, TextAnimPhase.COMBO),
    TEXT_GLOW_PULSE("Glow Pulse", TextAnimCategory.CREATIVE, TextAnimGranularity.FULL, TextAnimPhase.COMBO, true),
    TEXT_NEON_FLICKER("Neon Flicker", TextAnimCategory.CREATIVE, TextAnimGranularity.FULL, TextAnimPhase.COMBO, true),
    TEXT_GLINT_SHINE("Glint / Shine", TextAnimCategory.CREATIVE, TextAnimGranularity.FULL, TextAnimPhase.COMBO, true),
    TEXT_REFLECTION("Reflection", TextAnimCategory.CREATIVE, TextAnimGranularity.FULL, TextAnimPhase.COMBO),
    TEXT_SHADOW_POP("Shadow Pop", TextAnimCategory.CREATIVE, TextAnimGranularity.FULL, TextAnimPhase.COMBO, true),
    TEXT_BACKGROUND_EXPAND("BG Expand", TextAnimCategory.CREATIVE, TextAnimGranularity.FULL, TextAnimPhase.IN, true),
    TEXT_BOX_REVEAL("Box Reveal", TextAnimCategory.CREATIVE, TextAnimGranularity.FULL, TextAnimPhase.IN),
    TEXT_BORDER_DRAW("Border Draw", TextAnimCategory.CREATIVE, TextAnimGranularity.FULL, TextAnimPhase.IN, true),
    TEXT_CIRCULAR_REVEAL("Circular Reveal", TextAnimCategory.CREATIVE, TextAnimGranularity.FULL, TextAnimPhase.IN, true),
    TEXT_SPOTLIGHT_REVEAL("Spotlight Reveal", TextAnimCategory.CREATIVE, TextAnimGranularity.FULL, TextAnimPhase.IN, true),
    TEXT_SPOTLIGHT_FOLLOW("Spotlight Follow", TextAnimCategory.CREATIVE, TextAnimGranularity.FULL, TextAnimPhase.COMBO, true),

    // ── 7. Pro Combination Presets ──
    COMBO_LETTER_FADE_UP("Letter Fade + Up", TextAnimCategory.PRO_COMBO, TextAnimGranularity.LETTER, TextAnimPhase.IN, true),
    COMBO_WORD_POP_BOUNCE("Word Pop + Bounce", TextAnimCategory.PRO_COMBO, TextAnimGranularity.WORD, TextAnimPhase.IN, true),
    COMBO_LETTER_DROP_BLUR("Drop + Motion Blur", TextAnimCategory.PRO_COMBO, TextAnimGranularity.LETTER, TextAnimPhase.IN, true),
    COMBO_WORD_ZOOM_SHAKE("Zoom + Cam Shake", TextAnimCategory.PRO_COMBO, TextAnimGranularity.WORD, TextAnimPhase.IN, true),
    COMBO_TYPEWRITER_CURSOR("Typewriter + Cursor", TextAnimCategory.PRO_COMBO, TextAnimGranularity.LETTER, TextAnimPhase.IN, true),
    COMBO_TRACKING_GLOW("Tracking + Glow", TextAnimCategory.PRO_COMBO, TextAnimGranularity.LETTER, TextAnimPhase.IN, true),
    COMBO_HIGHLIGHT_COLOR_SWEEP("Highlight + Sweep", TextAnimCategory.PRO_COMBO, TextAnimGranularity.WORD, TextAnimPhase.COMBO, true),
    COMBO_SCATTER_ASSEMBLE("Scatter + Assemble", TextAnimCategory.PRO_COMBO, TextAnimGranularity.LETTER, TextAnimPhase.COMBO, true)
}

@Serializable
data class TextAnimSlot(
    val preset: TextAnimPreset = TextAnimPreset.NONE,
    val durationMs: Long = 750L,
    val speed: Float = 1.0f,
    val direction: TextAnimDirection = TextAnimDirection.DEFAULT,
    val modifiers: List<TextAnimModifier> = emptyList()
)

@Serializable
data class TextAnimationConfig(
    val inAnim: TextAnimSlot = TextAnimSlot(),
    val outAnim: TextAnimSlot = TextAnimSlot(),
    val comboAnim: TextAnimSlot = TextAnimSlot()
) {
    fun isActive(): Boolean =
        inAnim.preset != TextAnimPreset.NONE ||
            outAnim.preset != TextAnimPreset.NONE ||
            comboAnim.preset != TextAnimPreset.NONE

    fun slotFor(phase: TextAnimPhase): TextAnimSlot = when (phase) {
        TextAnimPhase.IN -> inAnim
        TextAnimPhase.OUT -> outAnim
        TextAnimPhase.COMBO -> comboAnim
    }

    fun withSlot(phase: TextAnimPhase, slot: TextAnimSlot): TextAnimationConfig = when (phase) {
        TextAnimPhase.IN -> copy(inAnim = slot)
        TextAnimPhase.OUT -> copy(outAnim = slot)
        TextAnimPhase.COMBO -> copy(comboAnim = slot)
    }
}
