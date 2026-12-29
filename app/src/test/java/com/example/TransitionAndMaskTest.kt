package com.example

import com.example.core.model.MediaType
import com.example.domain.model.MaskCategory
import com.example.domain.model.MaskSettings
import com.example.domain.model.TimelineProjectData
import com.example.domain.model.TransitionCategory
import com.example.domain.model.TransitionPreset
import com.example.domain.model.TransitionSettings
import com.example.domain.model.VideoClipItem
import com.example.domain.model.VideoMaskPreset
import com.example.engine.video.VideoMaskMath
import com.example.feature.editor.TransitionMotionEvaluator
import com.example.feature.editor.TransitionOverlayStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class TransitionAndMaskTest {

    @Test
    fun `every non-none transition produces non-default motion or overlay`() {
        val activePresets = TransitionPreset.entries.filter { it != TransitionPreset.NONE }
        assertTrue("Expected at least 120 transitions", activePresets.size >= 120)

        activePresets.forEach { preset ->
            val samples = listOf(0.25f, 0.5f, 0.75f, 0.95f)
            val hasEffect = samples.any { p ->
                val m = TransitionMotionEvaluator.evaluateMotionAtProgress(preset, p)
                val o = TransitionMotionEvaluator.resolveOverlayEffect(preset, p)
                m.scaleX != 1f ||
                    m.scaleY != 1f ||
                    m.txNorm != 0f ||
                    m.tyNorm != 0f ||
                    m.rotationDeg != 0f ||
                    m.alphaMult != 1f ||
                    m.blurSigma != 0f ||
                    m.flashLift != 0f ||
                    o.style != TransitionOverlayStyle.NONE
            }
            assertTrue("Transition $preset has no observable effect", hasEffect)
            assertTrue("Transition $preset must belong to a specific category", preset.category != TransitionCategory.ALL)
        }
    }

    @Test
    fun `all 100 video masks belong to valid categories and evaluate valid alpha`() {
        val masks = VideoMaskPreset.entries.filter { it != VideoMaskPreset.NONE }
        assertEquals("Expected exact 100 video masks", 100, masks.size)

        MaskCategory.entries.filter { it != MaskCategory.ALL }.forEach { category ->
            val count = masks.count { it.category == category }
            assertTrue("Category $category should contain masks", count >= 10)
        }

        masks.forEach { preset ->
            val spec = VideoMaskMath.resolveSpec(preset)
            assertTrue("Spec variant for $preset should be >= 0", spec.variant >= 0)
            val settings = MaskSettings(preset = preset, intensity = 1f, feather = 0.05f)
            val centerAlpha = VideoMaskMath.evaluateMaskAlpha(0.5f, 0.5f, settings, timeSec = 0.4f)
            val cornerAlpha = VideoMaskMath.evaluateMaskAlpha(0.02f, 0.02f, settings, timeSec = 0.4f)
            assertTrue("Center alpha out of range for $preset: $centerAlpha", centerAlpha in 0f..1f)
            assertTrue("Corner alpha out of range for $preset: $cornerAlpha", cornerAlpha in 0f..1f)
        }
    }

    @Test
    fun `mask inversion flips evaluated alpha`() {
        val normal = MaskSettings(preset = VideoMaskPreset.CIRCLE, intensity = 1f, inverted = false)
        val inverted = normal.copy(inverted = true)
        val aNormal = VideoMaskMath.evaluateMaskAlpha(0.5f, 0.5f, normal)
        val aInverted = VideoMaskMath.evaluateMaskAlpha(0.5f, 0.5f, inverted)
        assertTrue(aNormal > 0.9f)
        assertTrue(aInverted < 0.1f)
        assertTrue(abs((aNormal + aInverted) - 1f) < 0.01f)
    }

    @Test
    fun `timeline serialization roundtrip preserves new transitions and mask settings`() {
        val clip = VideoClipItem(
            id = "clip-1",
            assetId = "asset-1",
            sourceUri = "file:///tmp/demo.mp4",
            mediaType = MediaType.VIDEO,
            displayName = "demo.mp4",
            originalDurationMs = 5000L,
            trimStartMs = 0L,
            trimEndMs = 5000L,
            transitionOut = TransitionSettings(preset = TransitionPreset.DOLLY_ZOOM, durationMs = 850L),
            mask = MaskSettings(
                preset = VideoMaskPreset.HEADLIGHT_REVEAL,
                centerX = 0.42f,
                centerY = 0.58f,
                scaleX = 0.9f,
                scaleY = 0.9f,
                rotationDeg = 15f,
                feather = 0.12f,
                inverted = true
            )
        )
        val json = TimelineProjectData.toJson(TimelineProjectData(videoClips = listOf(clip)))
        val decoded = TimelineProjectData.fromJson(json)
        val restored = decoded.videoClips.single()
        assertEquals(TransitionPreset.DOLLY_ZOOM, restored.transitionOut.preset)
        assertEquals(850L, restored.transitionOut.durationMs)
        assertEquals(VideoMaskPreset.HEADLIGHT_REVEAL, restored.mask.preset)
        assertEquals(0.42f, restored.mask.centerX, 0.001f)
        assertTrue(restored.mask.inverted)
        assertFalse(restored.mask.preset == VideoMaskPreset.NONE)
    }

    @Test
    fun `exclusive whip pan and combo transitions are registered with distinct finite motion`() {
        val exclusives = TransitionPreset.entries.filter { it.isExclusive }
        assertTrue("Expected at least 50 exclusive transitions, got ${exclusives.size}", exclusives.size >= 50)
        assertTrue(TransitionPreset.entries.size - 1 >= 180)

        exclusives.forEach { preset ->
            assertTrue("Exclusive preset $preset should be in a specific category", preset.category != TransitionCategory.ALL)
            assertTrue("Exclusive category should exist", TransitionCategory.EXCLUSIVE in TransitionCategory.entries)
            listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { p ->
                val m = TransitionMotionEvaluator.evaluateMotionAtProgress(preset, p)
                assertTrue("Non-finite scaleX for $preset at $p", m.scaleX.isFinite() && m.scaleX > 0f)
                assertTrue("Non-finite scaleY for $preset at $p", m.scaleY.isFinite() && m.scaleY > 0f)
                assertTrue("Non-finite txNorm for $preset at $p", m.txNorm.isFinite())
                assertTrue("Non-finite tyNorm for $preset at $p", m.tyNorm.isFinite())
                assertTrue("Non-finite rotationDeg for $preset at $p", m.rotationDeg.isFinite())
                assertTrue("Non-finite blurSigma for $preset at $p", m.blurSigma.isFinite())
                assertTrue("alphaMult out of range for $preset at $p", m.alphaMult in 0f..1f)
            }
        }

        val zoomBlurWhip = TransitionMotionEvaluator.evaluateMotionAtProgress(
            TransitionPreset.WHIP_PAN_ZOOM_MOTION_BLUR,
            0.25f
        )
        val blurZoomWhip = TransitionMotionEvaluator.evaluateMotionAtProgress(
            TransitionPreset.WHIP_PAN_MOTION_BLUR_ZOOM,
            0.25f
        )
        // Zoom-led Whip Pan leads with scale surge; Motion-Blur-led leads with stronger smear/blur and opposite whip sweep
        assertTrue("Expected distinct horizontal whip direction", zoomBlurWhip.txNorm > blurZoomWhip.txNorm)
        assertTrue("Expected zoom-led Whip Pan to scale faster early", zoomBlurWhip.scaleX > blurZoomWhip.scaleX)
        assertTrue("Expected blur-led Whip Pan to blur stronger early", blurZoomWhip.blurSigma > zoomBlurWhip.blurSigma)
        assertEquals(
            TransitionOverlayStyle.MOTION_STREAKS,
            TransitionMotionEvaluator.resolveOverlayEffect(TransitionPreset.WHIP_PAN_ZOOM_MOTION_BLUR, 0.5f).style
        )
        assertEquals(
            TransitionOverlayStyle.MOTION_STREAKS,
            TransitionMotionEvaluator.resolveOverlayEffect(TransitionPreset.WHIP_PAN_MOTION_BLUR_ZOOM, 0.5f).style
        )
    }

    @Test
    fun `serialization roundtrip preserves featured exclusive whip pan presets`() {
        val clip1 = VideoClipItem(
            id = "c1",
            assetId = "a1",
            sourceUri = "file:///tmp/1.mp4",
            mediaType = MediaType.VIDEO,
            displayName = "1.mp4",
            originalDurationMs = 4000L,
            trimStartMs = 0L,
            trimEndMs = 4000L,
            transitionOut = TransitionSettings(TransitionPreset.WHIP_PAN_ZOOM_MOTION_BLUR, 550L)
        )
        val clip2 = clip1.copy(
            id = "c2",
            transitionOut = TransitionSettings(TransitionPreset.WHIP_PAN_MOTION_BLUR_ZOOM, 650L)
        )
        val decoded = TimelineProjectData.fromJson(
            TimelineProjectData.toJson(TimelineProjectData(videoClips = listOf(clip1, clip2)))
        )
        assertEquals(TransitionPreset.WHIP_PAN_ZOOM_MOTION_BLUR, decoded.videoClips[0].transitionOut.preset)
        assertEquals(550L, decoded.videoClips[0].transitionOut.durationMs)
        assertEquals(TransitionPreset.WHIP_PAN_MOTION_BLUR_ZOOM, decoded.videoClips[1].transitionOut.preset)
        assertEquals(650L, decoded.videoClips[1].transitionOut.durationMs)
    }
}
