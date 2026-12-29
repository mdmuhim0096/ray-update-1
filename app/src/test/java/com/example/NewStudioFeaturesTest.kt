package com.example

import com.example.core.model.MediaType
import com.example.domain.model.AdjustmentSettings
import com.example.domain.model.AudioClipItem
import com.example.domain.model.AudioFilterType
import com.example.domain.model.HslAdjustment
import com.example.domain.model.HslChannel
import com.example.domain.model.MotionTrackPoint
import com.example.domain.model.MotionTrackerItem
import com.example.domain.model.TimelineProjectData
import com.example.domain.model.TrackerCoverType
import com.example.domain.model.VideoClipItem
import com.example.domain.model.VoiceEffectType
import com.example.engine.ai.parseCaptionsJson
import com.example.engine.audio.VoiceFilterDsp
import com.example.engine.video.HslColorMath
import com.example.engine.video.MotionTrackerEngine
import com.example.engine.video.NormalizedBox
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NewStudioFeaturesTest {

    @Test
    fun `hsl rgb round trip preserves representative colors`() {
        val samples = listOf(
            Triple(0.92f, 0.14f, 0.18f),
            Triple(0.15f, 0.80f, 0.28f),
            Triple(0.12f, 0.35f, 0.90f),
            Triple(0.88f, 0.72f, 0.16f),
            Triple(0.50f, 0.50f, 0.50f)
        )
        for ((r, g, b) in samples) {
            val hsl = HslColorMath.rgbToHsl(r, g, b)
            val back = HslColorMath.hslToRgb(hsl.hDeg, hsl.s, hsl.l)
            assertEquals("R mismatch for ($r,$g,$b)", r, back.r, 0.01f)
            assertEquals("G mismatch for ($r,$g,$b)", g, back.g, 0.01f)
            assertEquals("B mismatch for ($r,$g,$b)", b, back.b, 0.01f)
        }
    }

    @Test
    fun `hsl selective green shift modifies green but leaves pure red untouched`() {
        val greenOnlyShift = mapOf(
            HslChannel.GREEN.name to HslAdjustment(hue = 0.8f, saturation = -0.3f, luminance = 0.2f)
        )
        val redOut = HslColorMath.applyHslToRgb(0.9f, 0.05f, 0.05f, greenOnlyShift)
        assertEquals(0.9f, redOut.r, 0.005f)
        assertEquals(0.05f, redOut.g, 0.005f)
        assertEquals(0.05f, redOut.b, 0.005f)

        val greenOut = HslColorMath.applyHslToRgb(0.1f, 0.85f, 0.15f, greenOnlyShift)
        val greenDiff = abs(greenOut.r - 0.1f) + abs(greenOut.g - 0.85f) + abs(greenOut.b - 0.15f)
        assertTrue("Expected selective green shift to alter green pixel, diff=$greenDiff", greenDiff > 0.2f)
    }

    @Test
    fun `hsl default adjustments produce identity color matrix`() {
        val identity = HslColorMath.buildApproximateColorMatrix(emptyMap())
        assertEquals(20, identity.size)
        assertEquals(1f, identity[0], 0.0001f)
        assertEquals(1f, identity[6], 0.0001f)
        assertEquals(1f, identity[12], 0.0001f)
        assertEquals(1f, identity[18], 0.0001f)
        assertEquals(0f, identity[4], 0.0001f)
        assertEquals(0f, identity[9], 0.0001f)
        assertEquals(0f, identity[14], 0.0001f)
    }

    @Test
    fun `motion tracker tracks shifted textured square in grayscale frame`() {
        val w = 120
        val h = 100
        val boxW = 24
        val boxH = 24

        fun renderFrame(left: Int, top: Int): FloatArray {
            val frame = FloatArray(w * h) { 0.12f }
            for (y in top until (top + boxH)) {
                for (x in left until (left + boxW)) {
                    if (x in 0 until w && y in 0 until h) {
                        val lx = x - left
                        val ly = y - top
                        // Distinct bright textured target patch
                        frame[y * w + x] = when {
                            lx < 8 && ly < 8 -> 0.95f
                            lx > 15 && ly > 15 -> 0.85f
                            (lx + ly) % 5 == 0 -> 0.72f
                            else -> 0.45f
                        }
                    }
                }
            }
            return frame
        }

        val startLeft = 36
        val startTop = 30
        val dx = 10
        val dy = 6
        val template = renderFrame(startLeft, startTop)
        val target = renderFrame(startLeft + dx, startTop + dy)
        val prevBox = NormalizedBox(
            centerX = (startLeft + boxW * 0.5f) / w.toFloat(),
            centerY = (startTop + boxH * 0.5f) / h.toFloat(),
            width = boxW.toFloat() / w.toFloat(),
            height = boxH.toFloat() / h.toFloat()
        )

        val (tracked, confidence) = MotionTrackerEngine.trackGrayscaleFrame(
            templateFrame = template,
            targetFrame = target,
            frameW = w,
            frameH = h,
            prevBox = prevBox
        )

        val expectedCx = (startLeft + dx + boxW * 0.5f) / w.toFloat()
        val expectedCy = (startTop + dy + boxH * 0.5f) / h.toFloat()
        assertTrue("Expected high confidence, got $confidence", confidence > 0.7f)
        assertEquals("centerX tracking mismatch", expectedCx, tracked.centerX, 0.03f)
        assertEquals("centerY tracking mismatch", expectedCy, tracked.centerY, 0.03f)
    }

    @Test
    fun `motion tracker item pointAt linearly interpolates between keyframes`() {
        val item = MotionTrackerItem(
            id = "mt1",
            label = "Face",
            coverType = TrackerCoverType.STICKER,
            points = listOf(
                MotionTrackPoint(0L, 0.2f, 0.3f, 0.1f, 0.2f),
                MotionTrackPoint(1_000L, 0.6f, 0.7f, 0.2f, 0.4f)
            )
        )
        val mid = item.pointAt(500L)
        assertNotNull(mid)
        assertEquals(0.4f, mid!!.centerX, 0.001f)
        assertEquals(0.5f, mid.centerY, 0.001f)
        assertEquals(0.15f, mid.width, 0.001f)
        assertEquals(0.3f, mid.height, 0.001f)
    }

    @Test
    fun `voice filter dsp outputs finite modified samples for filters and robot voice`() {
        val configs = listOf(
            VoiceEffectType.NONE to AudioFilterType.TELEPHONE,
            VoiceEffectType.ROBOT to AudioFilterType.NONE,
            VoiceEffectType.NONE to AudioFilterType.UNDERWATER,
            VoiceEffectType.NONE to AudioFilterType.BASS_BOOST,
            VoiceEffectType.NONE to AudioFilterType.CAVE_ECHO
        )
        val sampleRate = 44_100
        val numFrames = 24_000 // ~544ms so echo tail engages
        for ((voice, filter) in configs) {
            val dsp = VoiceFilterDsp(sampleRate = sampleRate, channels = 2).apply {
                voiceEffect = voice
                audioFilter = filter
            }
            var totalDiff = 0.0
            for (i in 0 until numFrames) {
                val base = (0.45 * sin(2.0 * PI * 440.0 * i / sampleRate) +
                    0.25 * sin(2.0 * PI * 2800.0 * i / sampleRate)).toFloat()
                val frame = floatArrayOf(base, base)
                dsp.processFrameInPlace(frame)
                assertTrue("Non-finite output for $voice / $filter", frame[0].isFinite() && frame[1].isFinite())
                assertTrue("Sample out of bounds for $voice / $filter", frame[0] in -1f..1f && frame[1] in -1f..1f)
                totalDiff += abs(frame[0] - base)
            }
            assertTrue(
                "Expected measurable DSP change for $voice / $filter, totalDiff=$totalDiff",
                totalDiff > 10.0
            )
        }
    }

    @Test
    fun `parseCaptionsJson parses multilingual segments sorts clamps and skips blanks`() {
        val raw = """
            {
              "detectedLanguage": "Hindi",
              "segments": [
                { "startMs": 4200, "endMs": 6800, "text": "दूसरी पंक्ति" },
                { "startMs": 1000, "endMs": 2200, "text": "   " },
                { "startMs": 300, "endMs": 2500, "text": "नमस्ते दोस्तों" },
                { "startMs": 7000, "endMs": 9500, "text": "समाप्त" }
              ]
            }
        """.trimIndent()

        val result = parseCaptionsJson(raw, maxDurationMs = 6_000L)
        assertEquals("Hindi", result.detectedLanguage)
        assertEquals(3, result.segments.size)
        assertEquals("नमस्ते दोस्तों", result.segments[0].text)
        assertEquals(300L, result.segments[0].startMs)
        assertEquals("दूसरी पंक्ति", result.segments[1].text)
        assertTrue("Expected sorted startMs", result.segments[0].startMs <= result.segments[1].startMs)
        assertTrue("Expected sorted startMs", result.segments[1].startMs <= result.segments[2].startMs)
        assertTrue("Expected clamped endMs <= maxDurationMs + minDur", result.segments[1].endMs <= 6_000L)
        assertEquals(6_000L, result.segments[2].startMs)

        val empty = parseCaptionsJson("""{"detectedLanguage":"English","segments":[]}""", maxDurationMs = 5_000L)
        assertEquals("English", empty.detectedLanguage)
        assertTrue(empty.segments.isEmpty())
    }

    @Test
    fun `legacy project json without hsl audioFilter or motionTrackers loads safely`() {
        val legacyJson = """
            {
              "videoClips": [
                {
                  "id": "v_old",
                  "assetId": "a_old",
                  "sourceUri": "file:///tmp/old.mp4",
                  "displayName": "Old Clip",
                  "mediaType": "VIDEO",
                  "originalDurationMs": 5000
                }
              ],
              "audioClips": [
                {
                  "id": "au_old",
                  "assetId": "aa_old",
                  "sourceUri": "file:///tmp/old.mp3",
                  "displayName": "Old Audio",
                  "startTimeMs": 0,
                  "originalDurationMs": 4000
                }
              ]
            }
        """.trimIndent()

        val restored = TimelineProjectData.fromJson(legacyJson)
        val clip = restored.videoClips.single()
        val audio = restored.audioClips.single()

        assertFalse(clip.adjustments.hasHslAdjustments())
        assertEquals(AudioFilterType.NONE, clip.audioFilter)
        assertTrue(clip.motionTrackers.isEmpty())
        assertEquals(AudioFilterType.NONE, audio.audioFilter)

        // Round-trip with new fields populated
        val upgraded = restored.copy(
            videoClips = listOf(
                clip.copy(
                    adjustments = AdjustmentSettings(
                        hsl = mapOf(HslChannel.BLUE.name to HslAdjustment(hue = 0.25f, saturation = 0.4f, luminance = -0.1f))
                    ),
                    audioFilter = AudioFilterType.STUDIO,
                    voiceEffect = VoiceEffectType.OLD_MAN,
                    motionTrackers = listOf(
                        MotionTrackerItem(
                            id = "tr1",
                            label = "Face",
                            coverType = TrackerCoverType.MOSAIC,
                            points = listOf(MotionTrackPoint(0L, 0.5f, 0.4f, 0.2f, 0.25f))
                        )
                    )
                )
            ),
            audioClips = listOf(audio.copy(audioFilter = AudioFilterType.VINYL))
        )

        val roundTripped = TimelineProjectData.fromJson(TimelineProjectData.toJson(upgraded))
        assertEquals(upgraded, roundTripped)
    }

    @Test
    fun `overlay supports video looping clamping radius and animated shadow round trip`() {
        val overlay = com.example.domain.model.ImageOverlayItem(
            id = "ov_vid_1",
            sourceUri = "file:///tmp/pip.mp4",
            thumbnailPath = null,
            displayName = "PiP Clip",
            startTimeMs = 1_000L,
            durationMs = 8_000L,
            mediaType = com.example.core.model.MediaType.VIDEO,
            trimStartMs = 500L,
            sourceDurationMs = 3_500L,
            isMuted = false,
            volume = 0.65f,
            loopVideo = true,
            cornerRadius = 0.35f,
            borderWidth = 3f,
            borderColorArgb = 0xFF06B6D4L,
            shadowEnabled = true,
            shadowMode = com.example.domain.model.OverlayShadowMode.ANIMATED_GRADIENT,
            shadowRadius = 32f,
            shadowOffsetX = 6f,
            shadowOffsetY = 12f,
            shadowOpacity = 0.85f,
            shadowColorArgb = 0xFF06B6D4L,
            shadowSecondaryColorArgb = 0xFF8B5CF6L,
            shadowTertiaryColorArgb = 0xFFEC4899L,
            shadowGradientAngleDeg = 90f,
            shadowAnimationStyle = com.example.domain.model.OverlayShadowAnimation.ROTATE,
            shadowAnimationSpeed = 1.5f
        )

        val project = TimelineProjectData(imageOverlays = listOf(overlay))
        val restored = TimelineProjectData.fromJson(TimelineProjectData.toJson(project)).imageOverlays.single()
        assertEquals(overlay, restored)
        assertTrue(restored.isVideo)

        // Loop wraps every (3500 - 500) = 3000ms starting at trimStartMs=500ms
        assertEquals(500L, restored.resolveVideoPositionMs(0L))
        assertEquals(2_000L, restored.resolveVideoPositionMs(1_500L))
        assertEquals(1_000L, restored.resolveVideoPositionMs(3_500L))

        val clamped = restored.copy(loopVideo = false)
        assertEquals(3_499L, clamped.resolveVideoPositionMs(9_000L))

        // Corner radius math
        assertEquals(0f, com.example.engine.video.OverlayShadowRenderer.computeCornerRadiusPx(200f, 100f, 0f), 0.01f)
        assertEquals(50f, com.example.engine.video.OverlayShadowRenderer.computeCornerRadiusPx(200f, 100f, 0.5f), 0.01f)
        assertEquals(50f, com.example.engine.video.OverlayShadowRenderer.computeCornerRadiusPx(200f, 100f, 0.9f), 0.01f)

        // Static shadow ignores time; animated rotate advances angle deterministically
        val staticT0 = com.example.engine.video.OverlayShadowRenderer.evaluateShadowAnimation(
            mode = com.example.domain.model.OverlayShadowMode.GRADIENT,
            style = com.example.domain.model.OverlayShadowAnimation.ROTATE,
            baseAngleDeg = 45f,
            speed = 2f,
            localTimeMs = 0L
        )
        val staticT1 = com.example.engine.video.OverlayShadowRenderer.evaluateShadowAnimation(
            mode = com.example.domain.model.OverlayShadowMode.GRADIENT,
            style = com.example.domain.model.OverlayShadowAnimation.ROTATE,
            baseAngleDeg = 45f,
            speed = 2f,
            localTimeMs = 1_500L
        )
        assertEquals(staticT0, staticT1)

        val animT0 = com.example.engine.video.OverlayShadowRenderer.evaluateShadowAnimation(
            mode = com.example.domain.model.OverlayShadowMode.ANIMATED_GRADIENT,
            style = com.example.domain.model.OverlayShadowAnimation.ROTATE,
            baseAngleDeg = 45f,
            speed = 1f,
            localTimeMs = 0L
        )
        val animT1 = com.example.engine.video.OverlayShadowRenderer.evaluateShadowAnimation(
            mode = com.example.domain.model.OverlayShadowMode.ANIMATED_GRADIENT,
            style = com.example.domain.model.OverlayShadowAnimation.ROTATE,
            baseAngleDeg = 45f,
            speed = 1f,
            localTimeMs = 1_000L
        )
        assertTrue(animT0.angleDeg != animT1.angleDeg)
    }

    @Test
    fun `app check status rejects unregistered auto generated debug secrets without intent marker`() {
        assertFalse(com.example.core.ai.AppCheckStatus.shouldReuseSavedDebugSecret(savedSecret = "random-uuid", fromIntentMarker = false))
        assertFalse(com.example.core.ai.AppCheckStatus.shouldReuseSavedDebugSecret(savedSecret = "", fromIntentMarker = true))
        assertFalse(com.example.core.ai.AppCheckStatus.shouldReuseSavedDebugSecret(savedSecret = null, fromIntentMarker = true))
        assertTrue(com.example.core.ai.AppCheckStatus.shouldReuseSavedDebugSecret(savedSecret = "verified-token", fromIntentMarker = true))
    }

    @Test
    fun `readStreamBytesWithLimit reads valid streams and rejects oversized audio`() {
        val valid = byteArrayOf(1, 2, 3, 4, 5)
        val result = com.example.engine.ai.readStreamBytesWithLimit(valid.inputStream(), maxBytes = 10)
        assertTrue(result.contentEquals(valid))

        var threw = false
        try {
            com.example.engine.ai.readStreamBytesWithLimit(ByteArray(2 * 1024 * 1024).inputStream(), maxBytes = 1024 * 1024)
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test
    fun `formatAppCheckRejectionMessage distinguishes Debug Provider and Play Integrity`() {
        val debugMsg = com.example.engine.ai.formatAppCheckRejectionMessage(
            provider = "Debug Provider",
            isDebugProvider = true,
            detail = "FirebaseException: Error returned from API. code:403 body: App attestation failed"
        )
        assertTrue(debugMsg.contains("Debug build"))
        assertTrue(debugMsg.contains("403"))

        val releaseMsg = com.example.engine.ai.formatAppCheckRejectionMessage(
            provider = "Play Integrity",
            isDebugProvider = false,
            detail = "code:403"
        )
        assertFalse(releaseMsg.contains("Debug build"))
        assertTrue(releaseMsg.contains("Play Integrity"))
        assertTrue(releaseMsg.contains("Google Play"))
    }

    @Test
    fun `planAudioChunks splits long clips cleanly without gaps and merges timestamps`() {
        val shortChunks = com.example.engine.ai.planAudioChunks(trimStartMs = 0L, trimEndMs = 45_000L)
        assertEquals(1, shortChunks.size)
        assertEquals(0L, shortChunks[0].offsetMs)

        // 3m05s song -> 3 chunks (0..60s, 60..120s, 120..185s folding the 5s tail into chunk 3)
        val longChunks = com.example.engine.ai.planAudioChunks(trimStartMs = 10_000L, trimEndMs = 195_000L)
        assertEquals(3, longChunks.size)
        assertEquals(10_000L, longChunks[0].startMs)
        assertEquals(70_000L, longChunks[0].endMs)
        assertEquals(0L, longChunks[0].offsetMs)
        assertEquals(70_000L, longChunks[1].startMs)
        assertEquals(60_000L, longChunks[1].offsetMs)
        assertEquals(195_000L, longChunks[2].endMs)
        assertEquals(120_000L, longChunks[2].offsetMs)

        val merged = com.example.engine.ai.mergeChunkedCaptions(
            listOf(
                0L to com.example.engine.ai.AutoCaptionsResult(
                    "Unknown",
                    emptyList()
                ),
                60_000L to com.example.engine.ai.AutoCaptionsResult(
                    "Hindi",
                    listOf(com.example.engine.ai.GeneratedCaptionSegment(1_000L, 3_500L, "Hello world"))
                ),
                120_000L to com.example.engine.ai.AutoCaptionsResult(
                    "Hindi",
                    listOf(com.example.engine.ai.GeneratedCaptionSegment(500L, 2_000L, "Next line"))
                )
            )
        )
        assertEquals("Hindi", merged.detectedLanguage)
        assertEquals(2, merged.segments.size)
        assertEquals(61_000L, merged.segments[0].startMs)
        assertEquals(120_500L, merged.segments[1].startMs)
    }
}
