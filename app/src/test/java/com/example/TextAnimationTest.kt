package com.example

import com.example.domain.model.TextAnimCategory
import com.example.domain.model.TextAnimDirection
import com.example.domain.model.TextAnimModifier
import com.example.domain.model.TextAnimPhase
import com.example.domain.model.TextAnimPreset
import com.example.domain.model.TextAnimSlot
import com.example.domain.model.TextAnimationConfig
import com.example.domain.model.TextOverlayItem
import com.example.domain.model.TimelineProjectData
import com.example.feature.editor.TextAnimOverlayStyle
import com.example.feature.editor.TextAnimationEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextAnimationTest {

    @Test
    fun `all 148 text animations belong to expected categories`() {
        val active = TextAnimPreset.entries.filter { it != TextAnimPreset.NONE }
        assertEquals("Expected 148 active text animations (140 + 8 pro combos)", 148, active.size)
        assertEquals(30, active.count { it.category == TextAnimCategory.LETTER })
        assertEquals(30, active.count { it.category == TextAnimCategory.WORD })
        assertEquals(15, active.count { it.category == TextAnimCategory.LINE })
        assertEquals(25, active.count { it.category == TextAnimCategory.FULL_TEXT })
        assertEquals(20, active.count { it.category == TextAnimCategory.KINETIC })
        assertEquals(20, active.count { it.category == TextAnimCategory.CREATIVE })
        assertEquals(8, active.count { it.category == TextAnimCategory.PRO_COMBO })
    }

    @Test
    fun `every text animation evaluates finite frame and unit transforms across all phases`() {
        val active = TextAnimPreset.entries.filter { it != TextAnimPreset.NONE }
        active.forEach { preset ->
            TextAnimPhase.entries.forEach { phase ->
                val cfg = TextAnimationConfig().withSlot(
                    phase,
                    TextAnimSlot(preset = preset, durationMs = 800L, speed = 1.2f)
                )
                listOf(0L, 200L, 400L, 750L, 1500L, 2600L, 2950L).forEach { tMs ->
                    val frame = TextAnimationEvaluator.evaluateFrame(cfg, tMs, 3000L, isPlaying = true, fontSizePx = 42f)
                    assertTrue("Non-finite txPx for $preset/$phase", frame.txPx.isFinite())
                    assertTrue("Non-finite tyPx for $preset/$phase", frame.tyPx.isFinite())
                    assertTrue("Non-finite scaleX for $preset/$phase", frame.scaleX.isFinite() && frame.scaleX > 0f)
                    assertTrue("Non-finite scaleY for $preset/$phase", frame.scaleY.isFinite() && frame.scaleY > 0f)
                    assertTrue("Non-finite rotZ for $preset/$phase", frame.rotZ.isFinite())
                    assertTrue("Non-finite rotY for $preset/$phase", frame.rotY.isFinite())
                    assertTrue("alpha out of range for $preset/$phase", frame.alpha in 0f..1f)
                    val u = frame.evaluateUnit(0, 5, 42f)
                    assertTrue("Non-finite unit tx for $preset/$phase", u.txPx.isFinite())
                    assertTrue("Non-finite unit ty for $preset/$phase", u.tyPx.isFinite())
                    assertTrue("Unit alpha out of range for $preset/$phase", u.alpha in 0f..1f)
                }
            }
        }
    }

    @Test
    fun `direction and style modifiers measurably alter text animation output`() {
        val leftFrame = TextAnimationEvaluator.evaluateFrame(
            TextAnimationConfig(inAnim = TextAnimSlot(TextAnimPreset.TEXT_SLIDE_IN, 800L, direction = TextAnimDirection.FROM_LEFT)),
            localTimeMs = 150L,
            totalDurationMs = 3000L
        )
        val rightFrame = TextAnimationEvaluator.evaluateFrame(
            TextAnimationConfig(inAnim = TextAnimSlot(TextAnimPreset.TEXT_SLIDE_IN, 800L, direction = TextAnimDirection.FROM_RIGHT)),
            localTimeMs = 150L,
            totalDurationMs = 3000L
        )
        assertTrue("FROM_LEFT and FROM_RIGHT should slide from opposite sides", leftFrame.txPx < 0f && rightFrame.txPx > 0f)

        val base = TextAnimationEvaluator.evaluateFrame(
            TextAnimationConfig(inAnim = TextAnimSlot(TextAnimPreset.TEXT_FADE_IN, 800L)),
            localTimeMs = 200L,
            totalDurationMs = 3000L
        )
        val withBlur = TextAnimationEvaluator.evaluateFrame(
            TextAnimationConfig(inAnim = TextAnimSlot(TextAnimPreset.TEXT_FADE_IN, 800L, modifiers = listOf(TextAnimModifier.GAUSSIAN_BLUR))),
            localTimeMs = 200L,
            totalDurationMs = 3000L
        )
        assertTrue("GAUSSIAN_BLUR modifier should add blurSigma", withBlur.blurSigma > base.blurSigma)

        val typewriterCombo = TextAnimationEvaluator.evaluateFrame(
            TextAnimationConfig(inAnim = TextAnimSlot(TextAnimPreset.COMBO_TYPEWRITER_CURSOR, 1000L)),
            localTimeMs = 300L,
            totalDurationMs = 3000L
        )
        assertTrue(typewriterCombo.isTypewriterClip)
        assertEquals(TextAnimOverlayStyle.CURSOR_BLINK, typewriterCombo.overlayStyle)
    }

    @Test
    fun `timeline serialization roundtrip preserves text animation in out combo modifiers`() {
        val item = TextOverlayItem(
            id = "txt-1",
            text = "Hello Ray",
            textAnimConfig = TextAnimationConfig(
                inAnim = TextAnimSlot(
                    preset = TextAnimPreset.COMBO_LETTER_DROP_BLUR,
                    durationMs = 900L,
                    direction = TextAnimDirection.FROM_TOP,
                    modifiers = listOf(TextAnimModifier.MOTION_BLUR, TextAnimModifier.OVERSHOOT)
                ),
                outAnim = TextAnimSlot(
                    preset = TextAnimPreset.TEXT_DISINTEGRATION,
                    durationMs = 700L,
                    direction = TextAnimDirection.RANDOM
                ),
                comboAnim = TextAnimSlot(
                    preset = TextAnimPreset.WORD_HIGHLIGHT_SWEEP,
                    speed = 1.4f,
                    modifiers = listOf(TextAnimModifier.CAMERA_SHAKE)
                )
            )
        )
        val decoded = TimelineProjectData.fromJson(
            TimelineProjectData.toJson(TimelineProjectData(textLayers = listOf(item)))
        )
        val restored = decoded.textLayers.single().textAnimConfig
        assertEquals(TextAnimPreset.COMBO_LETTER_DROP_BLUR, restored.inAnim.preset)
        assertEquals(TextAnimDirection.FROM_TOP, restored.inAnim.direction)
        assertEquals(listOf(TextAnimModifier.MOTION_BLUR, TextAnimModifier.OVERSHOOT), restored.inAnim.modifiers)
        assertEquals(TextAnimPreset.TEXT_DISINTEGRATION, restored.outAnim.preset)
        assertEquals(TextAnimPreset.WORD_HIGHLIGHT_SWEEP, restored.comboAnim.preset)
        assertEquals(1.4f, restored.comboAnim.speed, 0.001f)
    }
}
