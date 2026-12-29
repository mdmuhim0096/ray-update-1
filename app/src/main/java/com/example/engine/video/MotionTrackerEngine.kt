package com.example.engine.video

import android.graphics.Bitmap
import android.graphics.Color
import com.example.core.model.MediaType
import com.example.data.media.MediaStorageManager
import com.example.domain.model.MotionTrackPoint
import com.example.domain.model.VideoClipItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class NormalizedBox(
    val centerX: Float, // 0f..1f
    val centerY: Float, // 0f..1f
    val width: Float,   // 0f..1f
    val height: Float   // 0f..1f
) {
    fun clamped(): NormalizedBox {
        val w = width.coerceIn(0.06f, 0.85f)
        val h = height.coerceIn(0.06f, 0.85f)
        val cx = centerX.coerceIn(w * 0.5f, 1f - w * 0.5f)
        val cy = centerY.coerceIn(h * 0.5f, 1f - h * 0.5f)
        return NormalizedBox(cx, cy, w, h)
    }
}

/**
 * On-device grayscale patch normalized cross-correlation (NCC) motion tracker.
 * Works fully offline on Android 8+ (API 26+) without external ML models or broad permissions.
 */
object MotionTrackerEngine {

    /**
     * Converts an Android [Bitmap] into a flat grayscale luminance FloatArray [0..1].
     */
    fun bitmapToGrayscale(bitmap: Bitmap): FloatArray {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val gray = FloatArray(w * h)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
            gray[i] = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
        }
        return gray
    }

    /**
     * Extracts a compact template patch from [gray] centered at [box] (normalized [0..1]).
     * Uses downsampled stride so matching remains fast on mobile CPUs.
     */
    private fun extractPatch(
        gray: FloatArray,
        frameW: Int,
        frameH: Int,
        left: Int,
        top: Int,
        patchW: Int,
        patchH: Int,
        stride: Int
    ): FloatArray {
        val sw = max(1, (patchW + stride - 1) / stride)
        val sh = max(1, (patchH + stride - 1) / stride)
        val patch = FloatArray(sw * sh)
        var outIdx = 0
        for (sy in 0 until sh) {
            val y = (top + sy * stride).coerceIn(0, frameH - 1)
            val rowOff = y * frameW
            for (sx in 0 until sw) {
                val x = (left + sx * stride).coerceIn(0, frameW - 1)
                patch[outIdx++] = gray[rowOff + x]
            }
        }
        return patch
    }

    /**
     * Pure JVM function: tracks a normalized target [prevBox] from [templateFrame]
     * inside [targetFrame] using mean-centered Normalized Cross-Correlation (NCC).
     *
     * Returns the updated [NormalizedBox] and a confidence score in [-1..1].
     */
    fun trackGrayscaleFrame(
        templateFrame: FloatArray,
        targetFrame: FloatArray,
        frameW: Int,
        frameH: Int,
        prevBox: NormalizedBox,
        searchRadiusFraction: Float = 0.24f
    ): Pair<NormalizedBox, Float> {
        if (frameW <= 4 || frameH <= 4 ||
            templateFrame.size < frameW * frameH ||
            targetFrame.size < frameW * frameH
        ) {
            return prevBox.clamped() to 0f
        }

        val box = prevBox.clamped()
        val patchW = (box.width * frameW).roundToInt().coerceIn(8, frameW - 2)
        val patchH = (box.height * frameH).roundToInt().coerceIn(8, frameH - 2)
        val prevLeft = (box.centerX * frameW - patchW * 0.5f).roundToInt().coerceIn(0, frameW - patchW)
        val prevTop = (box.centerY * frameH - patchH * 0.5f).roundToInt().coerceIn(0, frameH - patchH)

        // Subsample patch for fast NCC matching
        val maxSamplesPerAxis = 18
        val stride = max(1, max(patchW, patchH) / maxSamplesPerAxis)
        val sw = max(1, (patchW + stride - 1) / stride)
        val sh = max(1, (patchH + stride - 1) / stride)
        val n = (sw * sh).toFloat()

        val tmpl = extractPatch(templateFrame, frameW, frameH, prevLeft, prevTop, patchW, patchH, stride)
        var tmplMean = 0f
        for (v in tmpl) tmplMean += v
        tmplMean /= n
        var tmplNormSq = 0f
        val tmplZero = FloatArray(tmpl.size)
        for (i in tmpl.indices) {
            val d = tmpl[i] - tmplMean
            tmplZero[i] = d
            tmplNormSq += d * d
        }
        val tmplFlat = tmplNormSq < 1e-5f
        val tmplNorm = sqrt(tmplNormSq.coerceAtLeast(1e-7f))

        fun boxBlur3x3(src: FloatArray): FloatArray {
            val out = FloatArray(frameW * frameH)
            for (y in 0 until frameH) {
                val y0 = (y - 1).coerceAtLeast(0) * frameW
                val y1 = y * frameW
                val y2 = (y + 1).coerceAtMost(frameH - 1) * frameW
                for (x in 0 until frameW) {
                    val x0 = (x - 1).coerceAtLeast(0)
                    val x2 = (x + 1).coerceAtMost(frameW - 1)
                    out[y1 + x] = (
                        src[y0 + x0] + src[y0 + x] + src[y0 + x2] +
                            src[y1 + x0] + src[y1 + x] + src[y1 + x2] +
                            src[y2 + x0] + src[y2 + x] + src[y2 + x2]
                        ) / 9f
                }
            }
            return out
        }

        val radX = (frameW * searchRadiusFraction).roundToInt().coerceAtLeast(10)
        val radY = (frameH * searchRadiusFraction).roundToInt().coerceAtLeast(10)
        val coarseStep = max(2, stride)

        val coarseTmplFrame = boxBlur3x3(templateFrame)
        val coarseTargetFrame = boxBlur3x3(targetFrame)
        val coarseTmpl = extractPatch(coarseTmplFrame, frameW, frameH, prevLeft, prevTop, patchW, patchH, stride)
        var coarseMean = 0f
        for (v in coarseTmpl) coarseMean += v
        coarseMean /= n
        var coarseNormSq = 0f
        val coarseTmplZero = FloatArray(coarseTmpl.size)
        for (i in coarseTmpl.indices) {
            val d = coarseTmpl[i] - coarseMean
            coarseTmplZero[i] = d
            coarseNormSq += d * d
        }
        val coarseTmplFlat = coarseNormSq < 1e-5f
        val coarseTmplNorm = sqrt(coarseNormSq.coerceAtLeast(1e-7f))

        fun coarseSearchWindow(radXLocal: Int, radYLocal: Int, stepPx: Int): Triple<Int, Int, Float> {
            val minL = (prevLeft - radXLocal).coerceIn(0, frameW - patchW)
            val maxL = (prevLeft + radXLocal).coerceIn(0, frameW - patchW)
            val minT = (prevTop - radYLocal).coerceIn(0, frameH - patchH)
            val maxT = (prevTop + radYLocal).coerceIn(0, frameH - patchH)

            var bL = prevLeft
            var bT = prevTop
            var bScore = -2f

            var y = minT
            while (y <= maxT) {
                var x = minL
                while (x <= maxL) {
                    val score = if (coarseTmplFlat) {
                        var sad = 0f
                        var idx = 0
                        for (sy in 0 until sh) {
                            val py = (y + sy * stride).coerceIn(0, frameH - 1)
                            val rowOff = py * frameW
                            for (sx in 0 until sw) {
                                val px = (x + sx * stride).coerceIn(0, frameW - 1)
                                sad += abs(coarseTargetFrame[rowOff + px] - coarseTmpl[idx++])
                            }
                        }
                        1f - (sad / n)
                    } else {
                        var sum = 0f
                        for (sy in 0 until sh) {
                            val py = (y + sy * stride).coerceIn(0, frameH - 1)
                            val rowOff = py * frameW
                            for (sx in 0 until sw) {
                                val px = (x + sx * stride).coerceIn(0, frameW - 1)
                                sum += coarseTargetFrame[rowOff + px]
                            }
                        }
                        val candMean = sum / n
                        var dot = 0f
                        var candNormSq = 0f
                        var idx = 0
                        for (sy in 0 until sh) {
                            val py = (y + sy * stride).coerceIn(0, frameH - 1)
                            val rowOff = py * frameW
                            for (sx in 0 until sw) {
                                val px = (x + sx * stride).coerceIn(0, frameW - 1)
                                val cd = coarseTargetFrame[rowOff + px] - candMean
                                dot += coarseTmplZero[idx++] * cd
                                candNormSq += cd * cd
                            }
                        }
                        if (candNormSq < 1e-6f) 0f else dot / (coarseTmplNorm * sqrt(candNormSq))
                    }
                    val dispNorm = (abs(x - prevLeft) + abs(y - prevTop)).toFloat() / max(1, frameW + frameH)
                    val adjusted = score - dispNorm * 0.04f
                    if (adjusted > bScore) {
                        bScore = adjusted
                        bL = x
                        bT = y
                    }
                    x += stepPx
                }
                y += stepPx
            }
            return Triple(bL, bT, bScore.coerceIn(-1f, 1f))
        }

        var (bestL, bestT, bestScore) = coarseSearchWindow(radX, radY, coarseStep)

        // If confidence is weak, widen search once
        if (bestScore < 0.42f) {
            val wideX = (frameW * 0.40f).roundToInt().coerceAtLeast(radX)
            val wideY = (frameH * 0.40f).roundToInt().coerceAtLeast(radY)
            val wide = coarseSearchWindow(wideX, wideY, max(3, coarseStep + 1))
            if (wide.third > bestScore + 0.08f) {
                bestL = wide.first
                bestT = wide.second
                bestScore = wide.third
            }
        }

        // Local 1-px refinement on the sharp original grayscale frame around coarse peak
        val refineRadius = max(2, coarseStep)
        val refineMinL = (bestL - refineRadius).coerceIn(0, frameW - patchW)
        val refineMaxL = (bestL + refineRadius).coerceIn(0, frameW - patchW)
        val refineMinT = (bestT - refineRadius).coerceIn(0, frameH - patchH)
        val refineMaxT = (bestT + refineRadius).coerceIn(0, frameH - patchH)
        var refL = bestL
        var refT = bestT
        var refScore = -2f
        for (ry in refineMinT..refineMaxT) {
            for (rx in refineMinL..refineMaxL) {
                val s = if (tmplFlat) {
                    var sad = 0f
                    var idx = 0
                    for (sy in 0 until sh) {
                        val rowOff = (ry + sy * stride).coerceIn(0, frameH - 1) * frameW
                        for (sx in 0 until sw) {
                            sad += abs(targetFrame[rowOff + (rx + sx * stride).coerceIn(0, frameW - 1)] - tmpl[idx++])
                        }
                    }
                    1f - (sad / n)
                } else {
                    var sum = 0f
                    for (sy in 0 until sh) {
                        val rowOff = (ry + sy * stride).coerceIn(0, frameH - 1) * frameW
                        for (sx in 0 until sw) {
                            sum += targetFrame[rowOff + (rx + sx * stride).coerceIn(0, frameW - 1)]
                        }
                    }
                    val mean = sum / n
                    var dot = 0f
                    var candSq = 0f
                    var idx = 0
                    for (sy in 0 until sh) {
                        val rowOff = (ry + sy * stride).coerceIn(0, frameH - 1) * frameW
                        for (sx in 0 until sw) {
                            val cd = targetFrame[rowOff + (rx + sx * stride).coerceIn(0, frameW - 1)] - mean
                            dot += tmplZero[idx++] * cd
                            candSq += cd * cd
                        }
                    }
                    if (candSq < 1e-6f) 0f else dot / (tmplNorm * sqrt(candSq))
                }
                if (s > refScore) {
                    refScore = s
                    refL = rx
                    refT = ry
                }
            }
        }

        val rawCx = (refL + patchW * 0.5f) / frameW.toFloat()
        val rawCy = (refT + patchH * 0.5f) / frameH.toFloat()
        val smooth = NormalizedBox(
            centerX = box.centerX + (rawCx - box.centerX) * 0.85f,
            centerY = box.centerY + (rawCy - box.centerY) * 0.85f,
            width = box.width,
            height = box.height
        ).clamped()
        return smooth to refScore.coerceIn(-1f, 1f)
    }

    /**
     * Tracks [initialBox] forward (and optionally backward) across the active clip duration
     * by sampling downsampled frames from [mediaStorageManager].
     */
    suspend fun trackClipRegion(
        mediaStorageManager: MediaStorageManager,
        clip: VideoClipItem,
        startLocalMs: Long,
        initialBox: NormalizedBox,
        sampleStepMs: Long = 280L,
        onProgress: (Float) -> Unit = {}
    ): List<MotionTrackPoint> = withContext(Dispatchers.Default) {
        val safeInitial = initialBox.clamped()
        val clipDur = clip.effectiveDurationMs.coerceAtLeast(300L)
        val anchorLocalMs = startLocalMs.coerceIn(0L, clipDur)

        if (clip.mediaType == MediaType.IMAGE || clip.isFrozen) {
            onProgress(1f)
            return@withContext listOf(
                MotionTrackPoint(0L, safeInitial.centerX, safeInitial.centerY, safeInitial.width, safeInitial.height),
                MotionTrackPoint(clipDur, safeInitial.centerX, safeInitial.centerY, safeInitial.width, safeInitial.height)
            )
        }

        val speed = clip.speed.coerceIn(0.25f, 4f)
        val sourceUri = clip.reversedFilePath?.takeIf { clip.isReversed && it.isNotBlank() } ?: clip.sourceUri
        val step = when {
            clipDur > 45_000L -> max(sampleStepMs, 380L)
            clipDur > 20_000L -> max(sampleStepMs, 260L)
            else -> sampleStepMs.coerceIn(140L, 260L)
        }

        fun localToSourceMs(localMs: Long): Long {
            val offset = (localMs.coerceIn(0L, clipDur) * speed).toLong()
            return (clip.trimStartMs + offset).coerceIn(
                clip.trimStartMs,
                clip.trimEndMs.coerceAtLeast(clip.trimStartMs + 100L)
            )
        }

        val trackedPoints = mediaStorageManager.withFrameRetriever(sourceUri) { frameAt ->
            val anchorBmp = frameAt(localToSourceMs(anchorLocalMs), 220, true)
                ?: return@withFrameRetriever null

            val frameW = anchorBmp.width
            val frameH = anchorBmp.height
            val anchorGray = bitmapToGrayscale(anchorBmp)
            anchorBmp.recycle()

            val forwardTimes = mutableListOf<Long>()
            var t = anchorLocalMs + step
            while (t < clipDur) {
                forwardTimes.add(t)
                t += step
            }
            if (forwardTimes.isEmpty() || forwardTimes.last() < clipDur - 120L) {
                if (anchorLocalMs < clipDur) forwardTimes.add(clipDur)
            }

            val backwardTimes = mutableListOf<Long>()
            var tb = anchorLocalMs - step
            while (tb > 0L) {
                backwardTimes.add(tb)
                tb -= step
            }
            if (anchorLocalMs > 120L && (backwardTimes.isEmpty() || backwardTimes.last() > 120L)) {
                backwardTimes.add(0L)
            }

            val totalSteps = (forwardTimes.size + backwardTimes.size).coerceAtLeast(1)
            var completed = 0
            val points = mutableListOf<MotionTrackPoint>()
            points.add(
                MotionTrackPoint(
                    timeOffsetMs = anchorLocalMs,
                    centerX = safeInitial.centerX,
                    centerY = safeInitial.centerY,
                    width = safeInitial.width,
                    height = safeInitial.height
                )
            )

            suspend fun runDirection(times: List<Long>) {
                var refGray = anchorGray
                var currentBox = safeInitial
                for (localMs in times) {
                    currentCoroutineContext().ensureActive()
                    val bmp = try {
                        frameAt(localToSourceMs(localMs), 220, true)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        null
                    }
                    if (bmp != null && bmp.width == frameW && bmp.height == frameH) {
                        val gray = bitmapToGrayscale(bmp)
                        bmp.recycle()
                        val (nextBox, confidence) = trackGrayscaleFrame(
                            templateFrame = refGray,
                            targetFrame = gray,
                            frameW = frameW,
                            frameH = frameH,
                            prevBox = currentBox,
                            searchRadiusFraction = 0.28f
                        )
                        if (confidence >= 0.28f) {
                            currentBox = nextBox
                            if (confidence >= 0.62f) {
                                refGray = gray
                            }
                        }
                    } else {
                        bmp?.recycle()
                    }
                    points.add(
                        MotionTrackPoint(
                            timeOffsetMs = localMs,
                            centerX = currentBox.centerX,
                            centerY = currentBox.centerY,
                            width = currentBox.width,
                            height = currentBox.height
                        )
                    )
                    completed++
                    onProgress((completed.toFloat() / totalSteps.toFloat()).coerceIn(0f, 1f))
                }
            }

            runDirection(forwardTimes)
            runDirection(backwardTimes)

            points.sortBy { it.timeOffsetMs }
            points.distinctBy { it.timeOffsetMs }
        }

        onProgress(1f)
        trackedPoints ?: listOf(
            MotionTrackPoint(0L, safeInitial.centerX, safeInitial.centerY, safeInitial.width, safeInitial.height),
            MotionTrackPoint(clipDur, safeInitial.centerX, safeInitial.centerY, safeInitial.width, safeInitial.height)
        )
    }
}
