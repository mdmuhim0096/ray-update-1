package com.example.feature.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.view.LayoutInflater
import android.view.TextureView
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.runtime.DisposableEffect
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.core.model.AspectRatioPreset
import com.example.core.model.MediaType
import com.example.domain.model.CanvasBackgroundMode
import com.example.domain.model.CanvasFitMode
import com.example.domain.model.ComboAnimationPreset
import com.example.domain.model.InAnimationPreset
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.OutAnimationPreset
import com.example.domain.model.FilterSettings
import com.example.domain.model.MaskSettings
import com.example.domain.model.TextAlignOption
import com.example.domain.model.TextAnimationType
import com.example.domain.model.TextFontOption
import com.example.domain.model.TextOverlayItem
import com.example.domain.model.TimelineRangeGuards
import com.example.domain.model.TransitionPreset
import com.example.domain.model.VideoClipItem
import com.example.domain.model.VideoEffectPreset
import com.example.domain.model.VideoFilterPreset
import com.example.domain.model.VideoMaskPreset
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.media3.common.MediaItem
import com.example.domain.model.ImageOverlayItem
import com.example.domain.model.OverlayShadowMode
import com.example.engine.video.HslColorMath
import com.example.engine.video.OverlayShadowRenderer
import com.example.engine.video.VideoEffectProcessor
import com.example.engine.video.VideoMaskMath
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(UnstableApi::class)
@Composable
fun EditorPreviewStage(
    uiState: EditorUiState,
    exoPlayer: ExoPlayer,
    onAddMedia: () -> Unit,
    onSelectText: (String) -> Unit,
    onDragText: (String, Float, Float) -> Unit,
    onResizeTextSize: (String, Float) -> Unit,
    onSelectSticker: (String) -> Unit,
    onDragSticker: (String, Float, Float) -> Unit,
    onSelectImageOverlay: (String) -> Unit,
    onDragImageOverlay: (String, Float, Float) -> Unit,
    onPickChromaColor: (Long) -> Unit = {},
    onFinishChromaPicker: () -> Unit = {},
    onSampleVideoFrame: (suspend (VideoClipItem, Long) -> Bitmap?)? = null,
    onRegisterFrameCapturer: ((() -> Bitmap?)?) -> Unit = {},
    onDragMaskCenter: (Float, Float) -> Unit = { _, _ -> },
    onStageBackgroundTap: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val timeline = uiState.timeline
    val canvas = timeline.canvas
    val ratio = canvas.aspectRatio
    val frameRatio = if (ratio == AspectRatioPreset.ORIGINAL) {
        16f / 9f
    } else {
        (ratio.widthRatio / ratio.heightRatio).coerceIn(0.45f, 2.2f)
    }

    val playhead = uiState.playheadMillis
    val clipOffsets = timeline.clipStartOffsets()
    val activePair = clipOffsets.firstOrNull { (clip, start) ->
        playhead >= start && playhead <= start + clip.effectiveDurationMs
    } ?: clipOffsets.firstOrNull()

    val activeClip = activePair?.first
    val activeClipStart = activePair?.second ?: 0L
    val localClipTime = (playhead - activeClipStart).coerceAtLeast(0L)

    val canvasBgColor = when (canvas.backgroundMode) {
        CanvasBackgroundMode.BLACK -> Color.Black
        CanvasBackgroundMode.WHITE -> Color.White
        CanvasBackgroundMode.CUSTOM -> Color(canvas.customColorArgb.toInt())
        CanvasBackgroundMode.BLUR -> Color(0xFF10131C)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds(),
        contentAlignment = Alignment.Center
    ) {
        val safeW = maxWidth.coerceAtLeast(1.dp)
        val safeH = maxHeight.coerceAtLeast(1.dp)
        val (fitW, fitH) = if (safeW.value / safeH.value > frameRatio) {
            val h = safeH
            val w = (h * frameRatio).coerceAtMost(safeW)
            w to h
        } else {
            val w = safeW
            val h = (w / frameRatio).coerceAtMost(safeH)
            w to h
        }

        Surface(
            modifier = Modifier.size(fitW, fitH),
            shape = MaterialTheme.shapes.medium,
            color = canvasBgColor,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = timeline.videoClips.isNotEmpty() && !uiState.isChromaColorPickerActive
                    ) {
                        onStageBackgroundTap()
                    }
            ) {
                val stageW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val stageH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                var activeTextureView by remember { mutableStateOf<TextureView?>(null) }
                var playerVideoAspect by remember { mutableStateOf<Float?>(null) }

                DisposableEffect(exoPlayer) {
                    val updateSize: (VideoSize) -> Unit = { vs ->
                        if (vs.width > 0 && vs.height > 0) {
                            val par = vs.pixelWidthHeightRatio.takeIf { it > 0f } ?: 1f
                            playerVideoAspect = ((vs.width * par) / vs.height).coerceIn(0.25f, 4f)
                        }
                    }
                    updateSize(exoPlayer.videoSize)
                    val listener = object : Player.Listener {
                        override fun onVideoSizeChanged(videoSize: VideoSize) {
                            updateSize(videoSize)
                        }
                    }
                    exoPlayer.addListener(listener)
                    onDispose { exoPlayer.removeListener(listener) }
                }

                if (timeline.videoClips.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Movie,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(38.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = "Add videos or photos to start",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (canvas.backgroundMode == CanvasBackgroundMode.WHITE) Color.Black else Color.White
                        )
                        Spacer(modifier = Modifier.size(10.dp))
                        Button(
                            onClick = onAddMedia,
                            modifier = Modifier.testTag("editor_add_media_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Text("Add Media")
                        }
                    }
                } else if (activeClip != null) {
                    // Blurred background if BLUR canvas mode
                    if (canvas.backgroundMode == CanvasBackgroundMode.BLUR && !activeClip.thumbnailPath.isNullOrBlank()) {
                        val blurModifier = remember { RenderEffectCompat.blurModifier(25f) }
                        AsyncImage(
                            model = File(activeClip.thumbnailPath),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(0.55f)
                                .then(blurModifier)
                        )
                    }

                    // VFX Replacement background image behind keyed-out foreground pixels
                    if (activeClip.chromaKey.enabled &&
                        activeClip.chromaKey.hasBackgroundImage &&
                        !uiState.isChromaColorPickerActive
                    ) {
                        val bgModel: Any? = activeClip.chromaKey.backgroundImagePath
                            ?.takeIf { it.isNotBlank() }
                            ?.let { File(it.removePrefix("file://")) }
                            ?.takeIf { it.exists() }
                            ?: activeClip.chromaKey.backgroundImageUri?.takeIf { it.isNotBlank() }
                        if (bgModel != null) {
                            AsyncImage(
                                model = bgModel,
                                contentDescription = "Chroma key VFX background",
                                contentScale = if (activeClip.chromaKey.backgroundFitMode == CanvasFitMode.FIT) {
                                    ContentScale.Fit
                                } else {
                                    ContentScale.Crop
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    // Evaluate Keyframes + Clip In/Out/Combo Animation + Effect Motion + Transition Motion
                    val evalPosX = KeyframeEvaluator.evaluate(
                        activeClip.keyframes, KeyframeProperty.POSITION_X, localClipTime, activeClip.positionX
                    )
                    val evalPosY = KeyframeEvaluator.evaluate(
                        activeClip.keyframes, KeyframeProperty.POSITION_Y, localClipTime, activeClip.positionY
                    )
                    val evalScale = KeyframeEvaluator.evaluate(
                        activeClip.keyframes, KeyframeProperty.SCALE, localClipTime, activeClip.scale
                    )
                    val evalRot = KeyframeEvaluator.evaluate(
                        activeClip.keyframes, KeyframeProperty.ROTATION, localClipTime, activeClip.rotationDegrees
                    )
                    val evalOpacity = KeyframeEvaluator.evaluate(
                        activeClip.keyframes, KeyframeProperty.OPACITY, localClipTime, activeClip.opacity
                    )

                    val clipAnimMotion = MotionAnimationEvaluator.evaluateLayerAnimation(
                        settings = activeClip.clipAnimation,
                        localTimeMs = localClipTime,
                        totalDurationMs = activeClip.effectiveDurationMs
                    )
                    val fxMotion = MotionAnimationEvaluator.evaluateVideoEffectMotions(
                        effects = activeClip.effectiveEffects,
                        localTimeMs = localClipTime
                    )
                    val trMotion = MotionAnimationEvaluator.evaluateTransitionOut(
                        transition = activeClip.transitionOut,
                        clipDurationMs = activeClip.effectiveDurationMs,
                        localTimeMs = localClipTime
                    )

                    // Keep frame 0 visible while paused so user still sees the clip when configuring an In preset
                    val effectiveAnimAlpha = if (!uiState.isPlaying && localClipTime < 30L && clipAnimMotion.alphaMult < 0.2f) {
                        0.35f
                    } else {
                        clipAnimMotion.alphaMult
                    }

                    val flipScaleX = if (activeClip.flipHorizontal) -1f else 1f
                    val flipScaleY = if (activeClip.flipVertical) -1f else 1f
                    val motionScaleX = clipAnimMotion.scaleX * fxMotion.scaleX * trMotion.scaleX
                    val motionScaleY = clipAnimMotion.scaleY * fxMotion.scaleY * trMotion.scaleY
                    val combinedBlur = maxOf(clipAnimMotion.blurSigma, fxMotion.blurSigma, trMotion.blurSigma)
                    val combinedFlash = (clipAnimMotion.flashLift + fxMotion.flashLift + trMotion.flashLift).coerceIn(0f, 1f)

                    val layerModifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = (evalPosX * 0.45f) * stageW +
                                (clipAnimMotion.txNorm + fxMotion.txNorm + trMotion.txNorm) * stageW * 0.5f
                            translationY = (evalPosY * 0.45f) * stageH +
                                (clipAnimMotion.tyNorm + fxMotion.tyNorm + trMotion.tyNorm) * stageH * 0.5f
                            scaleX = evalScale * flipScaleX * motionScaleX
                            scaleY = evalScale * flipScaleY * motionScaleY
                            rotationZ = evalRot + clipAnimMotion.rotationDeg + fxMotion.rotationDeg + trMotion.rotationDeg
                            alpha = (evalOpacity * effectiveAnimAlpha * fxMotion.alphaMult * trMotion.alphaMult).coerceIn(0f, 1f)
                        }

                    val activeFilters = activeClip.activeFiltersAt(localClipTime)
                    val activeMasks = activeClip.activeMasksAt(localClipTime)
                    val selectedActiveMask = activeMasks.firstOrNull { it.id == uiState.selectedMaskLayerId }
                        ?: activeMasks.lastOrNull()

                    if (activeClip.mediaType == MediaType.IMAGE || activeClip.isFrozen) {
                        val useAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                        val hasHsl = activeClip.adjustments.hasHslAdjustments()
                        val matrixValues = VideoEffectProcessor.buildAndroidColorMatrixValues(
                            filters = activeFilters,
                            adj = activeClip.adjustments,
                            chromaKey = activeClip.chromaKey,
                            includeChromaFallbackMatrix = !useAgsl && !uiState.isChromaColorPickerActive,
                            includeHslApproxMatrix = false
                        )
                        val isIdentityMatrix = VideoEffectProcessor.isIdentityColorMatrix(matrixValues)
                        val imageFxMod = RenderEffectCompat.imageEffectsModifier(
                            chromaKey = activeClip.chromaKey,
                            masks = activeMasks,
                            blurRadiusPx = combinedBlur,
                            timeSec = localClipTime / 1000f,
                            widthPx = stageW,
                            heightPx = stageH,
                            bypassChromaKey = uiState.isChromaColorPickerActive,
                            hsl = if (useAgsl) activeClip.adjustments.hsl else emptyMap()
                        )
                        val ctx = LocalContext.current
                        val modelData: Any? = activeClip.thumbnailPath
                            ?.let { File(it) }
                            ?.takeIf { it.exists() && it.length() > 128L }
                            ?: uiState.filmstrips[activeClip.id]
                                ?.firstOrNull()
                                ?.let { File(it) }
                                ?.takeIf { it.exists() && it.length() > 128L }
                            ?: if (activeClip.mediaType == MediaType.IMAGE) activeClip.sourceUri else null
                        if (modelData != null) {
                            val req = remember(modelData, ctx) {
                                ImageRequest.Builder(ctx)
                                    .data(modelData)
                                    .allowHardware(false)
                                    .crossfade(false)
                                    .build()
                            }
                            AsyncImage(
                                model = req,
                                contentDescription = activeClip.displayName,
                                contentScale = if (canvas.fitMode == CanvasFitMode.FILL) ContentScale.Crop else ContentScale.Fit,
                                colorFilter = if (isIdentityMatrix) null else ColorFilter.colorMatrix(
                                    androidx.compose.ui.graphics.ColorMatrix(matrixValues)
                                ),
                                modifier = layerModifier.then(imageFxMod)
                            )
                            if (!useAgsl && hasHsl) {
                                HslBitmapPreviewOverlay(
                                    clip = activeClip,
                                    localClipTimeMs = localClipTime,
                                    filters = activeFilters,
                                    contentScale = if (canvas.fitMode == CanvasFitMode.FILL) ContentScale.Crop else ContentScale.Fit,
                                    onSampleVideoFrame = onSampleVideoFrame,
                                    modifier = layerModifier
                                )
                            }
                        }
                    } else {
                        val maskAnimated = activeMasks.any { it.animateMotion }
                        val maskTimeBucket = if (maskAnimated) (localClipTime / 70L) else 0L
                        val blurBucket = if (combinedBlur > 0.5f) (combinedBlur * 4f).roundToInt() else 0
                        var surfaceDims by remember { mutableStateOf(stageW.roundToInt() to stageH.roundToInt()) }
                        val fxKey = remember(
                            activeFilters,
                            activeClip.adjustments,
                            activeClip.chromaKey,
                            activeMasks,
                            blurBucket,
                            maskTimeBucket,
                            surfaceDims.first / 8,
                            surfaceDims.second / 8,
                            uiState.isChromaColorPickerActive
                        ) {
                            listOf(
                                activeFilters,
                                activeClip.adjustments,
                                activeClip.chromaKey,
                                activeMasks,
                                blurBucket,
                                maskTimeBucket,
                                surfaceDims.first / 8,
                                surfaceDims.second / 8,
                                uiState.isChromaColorPickerActive
                            )
                        }
                        val previewRenderEffect: Any? = remember(fxKey) {
                            RenderEffectCompat.buildVideoPreviewEffect(
                                filters = activeFilters,
                                adjustments = activeClip.adjustments,
                                chromaKey = activeClip.chromaKey,
                                masks = activeMasks,
                                blurRadiusPx = combinedBlur,
                                timeSec = maskTimeBucket * 0.07f,
                                widthPx = surfaceDims.first.toFloat().coerceAtLeast(1f),
                                heightPx = surfaceDims.second.toFloat().coerceAtLeast(1f),
                                bypassChromaKey = uiState.isChromaColorPickerActive
                            )
                        }
                        var lastAppliedFxKey by remember { mutableStateOf<Any?>(Unit) }
                        var lastSurfaceRef by remember { mutableStateOf<android.view.View?>(null) }
                        var hasAppliedNonNullRenderEffect by remember { mutableStateOf(false) }

                        AndroidView(
                            factory = { ctx ->
                                runCatching {
                                    val tempParent = FrameLayout(ctx)
                                    (LayoutInflater.from(ctx).inflate(
                                        R.layout.ray_texture_player_view,
                                        tempParent,
                                        false
                                    ) as PlayerView).apply {
                                        layoutParams = FrameLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                        useController = false
                                        setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                                        player = exoPlayer
                                        (videoSurfaceView as? TextureView)?.let { tv ->
                                            if (tv.isOpaque) tv.isOpaque = false
                                            activeTextureView = tv
                                            onRegisterFrameCapturer {
                                                if (tv.isAvailable && tv.width > 4 && tv.height > 4) {
                                                    runCatching { tv.bitmap }.getOrNull()
                                                } else null
                                            }
                                        }
                                    }
                                }.getOrElse {
                                    runCatching {
                                        PlayerView(ctx).apply {
                                            layoutParams = FrameLayout.LayoutParams(
                                                ViewGroup.LayoutParams.MATCH_PARENT,
                                                ViewGroup.LayoutParams.MATCH_PARENT
                                            )
                                            useController = false
                                            setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                                            player = exoPlayer
                                            (videoSurfaceView as? TextureView)?.let { tv ->
                                                if (tv.isOpaque) tv.isOpaque = false
                                                activeTextureView = tv
                                            }
                                        }
                                    }.getOrElse {
                                        FrameLayout(ctx)
                                    }
                                }
                            },
                            update = { view ->
                                val playerView = view as? PlayerView ?: return@AndroidView
                                runCatching {
                                    val targetResize = if (canvas.fitMode == CanvasFitMode.FILL) {
                                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                    } else {
                                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    }
                                    if (playerView.resizeMode != targetResize) {
                                        playerView.resizeMode = targetResize
                                    }
                                    if (playerView.player !== exoPlayer) {
                                        playerView.player = exoPlayer
                                    }
                                    val surfaceView = playerView.videoSurfaceView
                                    if (surfaceView is TextureView) {
                                        if (surfaceView.isOpaque) {
                                            surfaceView.isOpaque = false
                                        }
                                        if (activeTextureView !== surfaceView) {
                                            activeTextureView = surfaceView
                                            onRegisterFrameCapturer {
                                                if (surfaceView.isAvailable && surfaceView.width > 4 && surfaceView.height > 4) {
                                                    runCatching { surfaceView.bitmap }.getOrNull()
                                                } else null
                                            }
                                        }
                                        val w = surfaceView.width
                                        val h = surfaceView.height
                                        if (w > 4 && h > 4 && (w != surfaceDims.first || h != surfaceDims.second)) {
                                            surfaceView.post {
                                                if (surfaceDims.first != w || surfaceDims.second != h) {
                                                    surfaceDims = w to h
                                                }
                                            }
                                        }
                                    }
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                                        surfaceView != null &&
                                        surfaceView.isAttachedToWindow &&
                                        (lastAppliedFxKey != fxKey || lastSurfaceRef !== surfaceView)
                                    ) {
                                        lastAppliedFxKey = fxKey
                                        lastSurfaceRef = surfaceView
                                        if (previewRenderEffect != null || hasAppliedNonNullRenderEffect) {
                                            val applied = RenderEffectCompat.applyToView(surfaceView, previewRenderEffect)
                                            if (applied) {
                                                hasAppliedNonNullRenderEffect = previewRenderEffect != null
                                            }
                                        }
                                    }
                                }
                            },
                            onRelease = { view ->
                                val playerView = view as? PlayerView ?: return@AndroidView
                                runCatching {
                                    val surfaceView = playerView.videoSurfaceView
                                    if (hasAppliedNonNullRenderEffect) {
                                        RenderEffectCompat.clearFromView(surfaceView)
                                    }
                                    if (activeTextureView === surfaceView) {
                                        activeTextureView = null
                                    }
                                    if (playerView.player === exoPlayer) {
                                        playerView.player = null
                                    }
                                }
                                hasAppliedNonNullRenderEffect = false
                                lastSurfaceRef = null
                            },
                            modifier = layerModifier
                        )

                        // Instant selective 8-channel HSL preview while paused on Android 8–12 (SDK < 33)
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU &&
                            !uiState.isPlaying &&
                            activeClip.adjustments.hasHslAdjustments() &&
                            !uiState.isChromaColorPickerActive
                        ) {
                            HslBitmapPreviewOverlay(
                                clip = activeClip,
                                localClipTimeMs = localClipTime,
                                filters = activeFilters,
                                contentScale = if (canvas.fitMode == CanvasFitMode.FILL) ContentScale.Crop else ContentScale.Fit,
                                onSampleVideoFrame = onSampleVideoFrame,
                                modifier = layerModifier
                            )
                        }
                    }

                    // Real-time Video Mask cutout preview on API < 33 (Android 8–12, including Android 11)
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU &&
                        activeMasks.isNotEmpty() &&
                        !uiState.isChromaColorPickerActive
                    ) {
                        val maskAnimated = activeMasks.any { it.animateMotion }
                        val maskTimeBucket = if (maskAnimated) (localClipTime / 66L) else 0L
                        MaskCutoutPreviewOverlay(
                            masks = activeMasks,
                            bgColor = canvasBgColor,
                            timeSec = maskTimeBucket * 0.066f,
                            modifier = layerModifier
                        )
                    }

                    // Visual FX Overlay (Vignette, Viral Effects, Flash Lift, Transition Overlays)
                    VisualEffectOverlayCanvas(
                        clip = activeClip,
                        localTimeMs = localClipTime,
                        flashLift = combinedFlash
                    )

                    // Live Motion Tracker Covers aligned to the actual rendered video rect inside layerModifier
                    val activeTrackers = activeClip.motionTrackers.filter { it.enabled && it.points.isNotEmpty() }
                    if (activeTrackers.isNotEmpty()) {
                        val clipMediaAspect = remember(activeClip.id, activeClip.thumbnailPath, playerVideoAspect, frameRatio) {
                            if (activeClip.mediaType == MediaType.VIDEO && !activeClip.isFrozen && playerVideoAspect != null) {
                                playerVideoAspect!!
                            } else {
                                val thumbPath = activeClip.thumbnailPath?.removePrefix("file://")
                                if (!thumbPath.isNullOrBlank()) {
                                    runCatching {
                                        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                        BitmapFactory.decodeFile(thumbPath, opts)
                                        if (opts.outWidth > 0 && opts.outHeight > 0) {
                                            (opts.outWidth.toFloat() / opts.outHeight.toFloat()).coerceIn(0.25f, 4f)
                                        } else null
                                    }.getOrNull() ?: playerVideoAspect ?: frameRatio
                                } else {
                                    playerVideoAspect ?: frameRatio
                                }
                            }
                        }
                        val stageAspect = stageW / stageH
                        val isFill = canvas.fitMode == CanvasFitMode.FILL
                        val mediaW: Float
                        val mediaH: Float
                        if (isFill) {
                            if (clipMediaAspect > stageAspect) {
                                mediaH = stageH
                                mediaW = stageH * clipMediaAspect
                            } else {
                                mediaW = stageW
                                mediaH = stageW / clipMediaAspect
                            }
                        } else {
                            if (clipMediaAspect > stageAspect) {
                                mediaW = stageW
                                mediaH = stageW / clipMediaAspect
                            } else {
                                mediaH = stageH
                                mediaW = stageH * clipMediaAspect
                            }
                        }
                        val mediaLeft = (stageW - mediaW) * 0.5f
                        val mediaTop = (stageH - mediaH) * 0.5f

                        val density = LocalDensity.current
                        Box(modifier = layerModifier) {
                            activeTrackers.forEach { tracker ->
                                val pt = tracker.pointAt(localClipTime) ?: return@forEach
                                val scaleMult = tracker.scaleMultiplier.coerceIn(0.6f, 2.5f)
                                val wPx = (pt.width * mediaW * scaleMult).coerceAtLeast(20f)
                                val hPx = (pt.height * mediaH * scaleMult).coerceAtLeast(20f)
                                val xPx = (mediaLeft + pt.centerX * mediaW - wPx * 0.5f).roundToInt()
                                val yPx = (mediaTop + pt.centerY * mediaH - hPx * 0.5f).roundToInt()
                                val wDp = with(density) { wPx.toDp() }
                                val hDp = with(density) { hPx.toDp() }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .offset { IntOffset(xPx, yPx) }
                                        .size(width = wDp, height = hDp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    when (tracker.coverType) {
                                        com.example.domain.model.TrackerCoverType.BLUR -> {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(androidx.compose.foundation.shape.CircleShape)
                                                    .background(
                                                        Color(0xFF18202E).copy(alpha = (0.72f + tracker.blurStrength * 0.22f).coerceIn(0.55f, 0.96f))
                                                    )
                                                    .border(
                                                        width = 1.dp,
                                                        color = Color.White.copy(alpha = 0.28f),
                                                        shape = androidx.compose.foundation.shape.CircleShape
                                                    )
                                            )
                                        }
                                        com.example.domain.model.TrackerCoverType.MOSAIC -> {
                                            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                                                val cols = 5
                                                val rows = 5
                                                val cw = size.width / cols
                                                val ch = size.height / rows
                                                for (r in 0 until rows) {
                                                    for (c in 0 until cols) {
                                                        val lum = (52 + ((r * 37 + c * 73) % 130)) / 255f
                                                        drawRect(
                                                            color = Color(lum, (lum + 0.05f).coerceAtMost(1f), (lum + 0.1f).coerceAtMost(1f), 0.94f),
                                                            topLeft = Offset(c * cw, r * ch),
                                                            size = Size(cw + 0.5f, ch + 0.5f)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        com.example.domain.model.TrackerCoverType.STICKER -> {
                                            Text(
                                                text = tracker.stickerEmoji,
                                                fontSize = with(density) { (minOf(wPx, hPx) * 0.78f).toSp() },
                                                maxLines = 1
                                            )
                                        }
                                        com.example.domain.model.TrackerCoverType.IMAGE -> {
                                            val model = tracker.coverImagePath?.takeIf { it.isNotBlank() }?.let { File(it) }
                                                ?: tracker.coverImageUri
                                            if (model != null) {
                                                AsyncImage(
                                                    model = model,
                                                    contentDescription = "Motion tracker cover image",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clip(RoundedCornerShape(8.dp))
                                                )
                                            }
                                        }
                                        com.example.domain.model.TrackerCoverType.SOLID_BADGE -> {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(Color(tracker.badgeColorArgb))
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (uiState.isChromaColorPickerActive) {
                        ChromaColorPickerOverlay(
                            activeClip = activeClip,
                            localClipTimeMs = localClipTime,
                            textureView = activeTextureView,
                            stageW = stageW,
                            stageH = stageH,
                            initialColorArgb = activeClip.chromaKey.keyColorArgb,
                            onSampleVideoFrame = onSampleVideoFrame,
                            onColorSampled = onPickChromaColor,
                            onDone = onFinishChromaPicker
                        )
                    } else if (uiState.activeTarget == ActiveLayerTarget.MASK && selectedActiveMask != null) {
                        MaskStageGuideOverlay(
                            mask = selectedActiveMask,
                            stageW = stageW,
                            stageH = stageH,
                            onDragCenter = onDragMaskCenter
                        )
                    }
                }

                // Media Overlays Layer (Images & Videos with Radius, Border, Shadows & In/Out/Combo animations)
                val hasVisibleAnimatedShadow = timeline.imageOverlays.any { ov ->
                    playhead in ov.startTimeMs..(ov.startTimeMs + ov.durationMs) &&
                        ov.shadowEnabled && ov.shadowMode == OverlayShadowMode.ANIMATED_GRADIENT
                }
                var shadowAnimClockMs by remember { mutableLongStateOf(0L) }
                LaunchedEffect(hasVisibleAnimatedShadow, uiState.isPlaying) {
                    if (!hasVisibleAnimatedShadow) return@LaunchedEffect
                    val startNanos = withFrameNanos { it }
                    while (true) {
                        val nowNanos = withFrameNanos { it }
                        shadowAnimClockMs = ((nowNanos - startNanos) / 1_000_000L).coerceAtLeast(0L)
                    }
                }

                timeline.imageOverlays.forEach { img ->
                    if (playhead in img.startTimeMs..(img.startTimeMs + img.durationMs)) {
                        val isSelected = uiState.activeTarget == ActiveLayerTarget.IMAGE_OVERLAY &&
                            img.id == uiState.selectedImageOverlayId
                        val imgLocalMs = (playhead - img.startTimeMs).coerceAtLeast(0L)
                        val shadowTimeMs = if (uiState.isPlaying) imgLocalMs else shadowAnimClockMs
                        val imgAnim = MotionAnimationEvaluator.evaluateLayerAnimation(
                            settings = img.layerAnimation,
                            localTimeMs = imgLocalMs,
                            totalDurationMs = img.durationMs
                        )
                        val visibleAlpha = if (!uiState.isPlaying && imgLocalMs < 30L && imgAnim.alphaMult < 0.2f) {
                            0.35f
                        } else imgAnim.alphaMult
                        val effectiveAlpha = (img.opacity * visibleAlpha).coerceIn(0f, 1f)
                        val imgBlurMod = RenderEffectCompat.blurModifier(imgAnim.blurSigma)
                        val cornerPercent = (img.cornerRadius.coerceIn(0f, 0.5f) * 100f).roundToInt()
                        val overlayShape = RoundedCornerShape(percent = cornerPercent)
                        val unitDensity = LocalDensity.current.density
                        val borderDp = img.borderWidth.coerceIn(0f, 16f).dp

                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size((150f * img.scale).coerceIn(24f, 380f).dp)
                                .offset {
                                    IntOffset(
                                        ((img.positionX * 0.4f + imgAnim.txNorm * 0.45f) * stageW).roundToInt(),
                                        ((img.positionY * 0.4f + imgAnim.tyNorm * 0.45f) * stageH).roundToInt()
                                    )
                                }
                                .graphicsLayer {
                                    scaleX = imgAnim.scaleX
                                    scaleY = imgAnim.scaleY
                                    rotationZ = img.rotationDegrees + imgAnim.rotationDeg
                                    alpha = effectiveAlpha
                                }
                                .drawBehind {
                                    if (img.shadowEnabled) {
                                        drawIntoCanvas { canvas ->
                                            val rect = android.graphics.RectF(0f, 0f, size.width, size.height)
                                            OverlayShadowRenderer.drawOverlayShadow(
                                                canvas = canvas.nativeCanvas,
                                                objectRect = rect,
                                                overlay = img,
                                                localTimeMs = shadowTimeMs,
                                                unitScale = unitDensity,
                                                alphaMultiplier = 1f
                                            )
                                        }
                                    }
                                }
                                .pointerInput(img.id) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        onSelectImageOverlay(img.id)
                                        onDragImageOverlay(
                                            img.id,
                                            dragAmount.x / (stageW * 0.4f),
                                            dragAmount.y / (stageH * 0.4f)
                                        )
                                    }
                                }
                                .clickable { onSelectImageOverlay(img.id) }
                                .testTag("preview_overlay_${img.id}")
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(overlayShape)
                                    .then(imgBlurMod)
                            ) {
                                if (img.isVideo) {
                                    val thumbModel: Any? = img.thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
                                    if (thumbModel != null) {
                                        AsyncImage(
                                            model = thumbModel,
                                            contentDescription = img.displayName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    OverlayVideoPlayerBox(
                                        overlay = img,
                                        localTimeMs = imgLocalMs,
                                        isPlaying = uiState.isPlaying,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    val model: Any = img.thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
                                        ?: img.sourceUri
                                    AsyncImage(
                                        model = model,
                                        contentDescription = img.displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            if (img.borderWidth > 0.2f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .border(borderDp, Color(img.borderColorArgb.toInt()), overlayShape)
                                )
                            }
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .border(
                                            1.5.dp,
                                            MaterialTheme.colorScheme.primary,
                                            overlayShape
                                        )
                                )
                            }
                        }
                    }
                }

                // Stickers Layer (with In / Out / Combo animations)
                timeline.stickerLayers.forEach { sticker ->
                    if (playhead in sticker.startTimeMs..(sticker.startTimeMs + sticker.durationMs)) {
                        val isSelected = uiState.activeTarget == ActiveLayerTarget.STICKER_LAYER &&
                            sticker.id == uiState.selectedStickerId
                        val stLocalMs = (playhead - sticker.startTimeMs).coerceAtLeast(0L)
                        val stAnim = MotionAnimationEvaluator.evaluateLayerAnimation(
                            settings = sticker.layerAnimation,
                            localTimeMs = stLocalMs,
                            totalDurationMs = sticker.durationMs
                        )
                        val visibleAlpha = if (!uiState.isPlaying && stLocalMs < 30L && stAnim.alphaMult < 0.2f) {
                            0.35f
                        } else stAnim.alphaMult
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .offset {
                                    IntOffset(
                                        ((sticker.positionX * 0.4f + stAnim.txNorm * 0.45f) * stageW).roundToInt(),
                                        ((sticker.positionY * 0.4f + stAnim.tyNorm * 0.45f) * stageH).roundToInt()
                                    )
                                }
                                .graphicsLayer {
                                    scaleX = sticker.scale * stAnim.scaleX
                                    scaleY = sticker.scale * stAnim.scaleY
                                    rotationZ = sticker.rotationDegrees + stAnim.rotationDeg
                                    alpha = (sticker.opacity * visibleAlpha).coerceIn(0f, 1f)
                                }
                                .then(
                                    if (isSelected) Modifier.border(
                                        1.5.dp,
                                        MaterialTheme.colorScheme.primary,
                                        RoundedCornerShape(8.dp)
                                    ) else Modifier
                                )
                                .pointerInput(sticker.id) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        onSelectSticker(sticker.id)
                                        onDragSticker(
                                            sticker.id,
                                            dragAmount.x / (stageW * 0.4f),
                                            dragAmount.y / (stageH * 0.4f)
                                        )
                                    }
                                }
                                .clickable { onSelectSticker(sticker.id) }
                                .padding(6.dp)
                        ) {
                            Text(
                                text = sticker.emojiOrCode,
                                fontSize = 42.sp
                            )
                        }
                    }
                }

                // Text Overlays Layer
                timeline.textLayers.forEach { textItem ->
                    if (playhead in textItem.startTimeMs..(textItem.startTimeMs + textItem.durationMs)) {
                        TextOverlayStageItem(
                            item = textItem,
                            localTimeMs = playhead - textItem.startTimeMs,
                            isPlaying = uiState.isPlaying,
                            isSelected = uiState.activeTarget == ActiveLayerTarget.TEXT_LAYER &&
                                textItem.id == uiState.selectedTextId,
                            stageW = stageW,
                            stageH = stageH,
                            onSelect = { onSelectText(textItem.id) },
                            onDrag = { dx, dy -> onDragText(textItem.id, dx, dy) },
                            onResizeDeltaSp = { deltaSp -> onResizeTextSize(textItem.id, deltaSp) },
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TextOverlayStageItem(
    item: TextOverlayItem,
    localTimeMs: Long,
    isPlaying: Boolean,
    isSelected: Boolean,
    stageW: Float,
    stageH: Float,
    onSelect: () -> Unit,
    onDrag: (Float, Float) -> Unit,
    onResizeDeltaSp: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val animDuration = 550f
    val rawInProgress = (localTimeMs / animDuration).coerceIn(0f, 1f)
    // While paused at frame 0, keep text visible for real-time editing
    val animProgress = if (!isPlaying && localTimeMs < 40L) 1f else rawInProgress
    val outProgress = ((item.durationMs - localTimeMs) / animDuration).coerceIn(0f, 1f)

    val layerMotion = MotionAnimationEvaluator.evaluateLayerAnimation(
        settings = item.layerAnimation,
        localTimeMs = localTimeMs,
        totalDurationMs = item.durationMs
    )
    val layerAlpha = if (!isPlaying && localTimeMs < 30L && layerMotion.alphaMult < 0.2f) {
        0.35f
    } else layerMotion.alphaMult

    var animAlpha = item.opacity * layerAlpha
    var animScaleX = item.scale * layerMotion.scaleX
    var animScaleY = item.scale * layerMotion.scaleY
    var animOffsetY = 0f
    var animRot = item.rotationDegrees + layerMotion.rotationDeg
    var visibleText = item.text

    when (item.animation) {
        TextAnimationType.NONE -> Unit
        TextAnimationType.POP_UP -> {
            val inv = animProgress - 1f
            val back = 1f + 2.7f * inv * inv * inv + 1.7f * inv * inv
            val s = (0.3f + 0.7f * back).coerceAtLeast(0.2f)
            animScaleX *= s
            animScaleY *= s
            animAlpha *= (animProgress * 2.2f).coerceIn(0f, 1f)
        }
        TextAnimationType.FLICKER_HOOK -> {
            animAlpha *= if (animProgress > 0.85f || ((localTimeMs / 60L) % 2L) == 0L) 1f else 0.15f
        }
        TextAnimationType.KARAOKE_POP -> {
            val words = item.text.split(" ").filter { it.isNotEmpty() }
            if (words.isNotEmpty()) {
                val wordP = (localTimeMs.toFloat() / item.durationMs.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                val idx = if (!isPlaying && localTimeMs < 40L) {
                    words.lastIndex
                } else {
                    (wordP * words.size).toInt().coerceIn(0, words.lastIndex)
                }
                visibleText = words.take(idx + 1).joinToString(" ")
            }
        }
        TextAnimationType.OUTLINE_GLOW -> {
            val pulse = 1f + sin(localTimeMs / 1000f * 3f) * 0.06f
            animScaleX *= pulse
            animScaleY *= pulse
        }
        TextAnimationType.PENDULUM -> {
            animRot += sin(localTimeMs / 1000f * 3.0f) * 7f
        }
        TextAnimationType.WAVE -> {
            animOffsetY += sin(localTimeMs / 1000f * 4.5f) * 14f
        }
        TextAnimationType.SPRING_DROP -> {
            animOffsetY -= (1f - animProgress) * (1f - animProgress) * 65f
            animAlpha *= (animProgress * 2f).coerceIn(0f, 1f)
        }
        TextAnimationType.FADE_IN -> animAlpha *= animProgress
        TextAnimationType.FADE_OUT -> animAlpha *= if (!isPlaying && outProgress < 0.25f) 0.75f else outProgress
        TextAnimationType.SLIDE_IN -> {
            animOffsetY += (1f - animProgress) * 40f
            animAlpha *= animProgress
        }
        TextAnimationType.SLIDE_OUT -> {
            animOffsetY -= (1f - outProgress) * 40f
            animAlpha *= if (!isPlaying && outProgress < 0.25f) 0.75f else outProgress
        }
        TextAnimationType.ZOOM_IN -> {
            val s = 0.4f + 0.6f * animProgress
            animScaleX *= s; animScaleY *= s
        }
        TextAnimationType.ZOOM_OUT -> {
            val s = 0.4f + 0.6f * outProgress
            animScaleX *= s; animScaleY *= s
        }
        TextAnimationType.BOUNCE -> {
            val bounce = abs(sin(animProgress * Math.PI * 2.5)).toFloat() * (1f - animProgress)
            animOffsetY -= bounce * 30f
        }
        TextAnimationType.TYPEWRITER -> {
            val count = ((item.text.length * animProgress).toInt()).coerceIn(0, item.text.length)
            visibleText = item.text.take(count)
        }
    }

    val family = when (item.fontOption) {
        TextFontOption.SANS, TextFontOption.BOLD_DISPLAY, TextFontOption.CONDENSED -> FontFamily.SansSerif
        TextFontOption.SERIF -> FontFamily.Serif
        TextFontOption.MONO -> FontFamily.Monospace
    }

    val textAlign = when (item.alignment) {
        TextAlignOption.LEFT -> TextAlign.Start
        TextAlignOption.CENTER -> TextAlign.Center
        TextAlignOption.RIGHT -> TextAlign.End
    }

    val isNeonGlow = item.animation == TextAnimationType.OUTLINE_GLOW
    val baseStyle = TextStyle(
        fontFamily = family,
        fontSize = item.fontSizeSp.sp,
        fontWeight = if (item.isBold) FontWeight.Bold else FontWeight.Normal,
        fontStyle = if (item.isItalic) FontStyle.Italic else FontStyle.Normal,
        color = Color(item.colorArgb.toInt()),
        letterSpacing = item.letterSpacing.sp,
        lineHeight = (item.fontSizeSp * item.lineHeightMultiplier).sp,
        shadow = when {
            isNeonGlow -> Shadow(color = Color(0xFF22D3EE), offset = Offset.Zero, blurRadius = 16f)
            item.hasShadow -> Shadow(color = Color.Black.copy(alpha = 0.75f), offset = Offset(2f, 3f), blurRadius = 6f)
            else -> null
        }
    )

    val blurMod = RenderEffectCompat.blurModifier(layerMotion.blurSigma)
    val studioFrame = if (item.textAnimConfig.isActive()) {
        TextAnimationEvaluator.evaluateFrame(
            config = item.textAnimConfig,
            localTimeMs = localTimeMs,
            totalDurationMs = item.durationMs,
            isPlaying = isPlaying,
            fontSizePx = item.fontSizeSp * 1.4f
        )
    } else null

    Box(
        modifier = modifier
            .offset {
                IntOffset(
                    ((item.positionX * 0.4f + layerMotion.txNorm * 0.45f) * stageW + (studioFrame?.txPx ?: 0f)).roundToInt(),
                    ((item.positionY * 0.4f + layerMotion.tyNorm * 0.45f) * stageH + animOffsetY + (studioFrame?.tyPx ?: 0f)).roundToInt()
                )
            }
            .graphicsLayer {
                scaleX = animScaleX * (studioFrame?.scaleX ?: 1f)
                scaleY = animScaleY * (studioFrame?.scaleY ?: 1f)
                rotationZ = animRot + (studioFrame?.rotZ ?: 0f)
                rotationY = studioFrame?.rotY ?: 0f
                rotationX = studioFrame?.rotX ?: 0f
                alpha = (animAlpha * (studioFrame?.alpha ?: 1f)).coerceIn(0f, 1f)
            }
            .then(blurMod)
            .then(
                if (isSelected) Modifier.border(
                    1.5.dp,
                    MaterialTheme.colorScheme.primary,
                    RoundedCornerShape(8.dp)
                ) else Modifier
            )
            .pointerInput(item.id) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onSelect()
                    onDrag(
                        dragAmount.x / (stageW * 0.4f),
                        dragAmount.y / (stageH * 0.4f)
                    )
                }
            }
            .clickable(onClick = onSelect)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(
                    if (item.backgroundAlpha > 0.02f) {
                        Color(item.backgroundColorArgb.toInt()).copy(alpha = item.backgroundAlpha)
                    } else Color.Transparent
                )
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            if (studioFrame != null) {
                AnimatedTextPreviewContent(
                    item = item,
                    frame = studioFrame,
                    baseStyle = baseStyle,
                    textAlign = textAlign,
                    isNeonStroke = isNeonGlow
                )
            } else {
                if (item.outlineWidth > 0.2f || isNeonGlow) {
                    val strokeW = maxOf(item.outlineWidth, if (isNeonGlow) 2.5f else 0f)
                    val strokeColor = if (isNeonGlow) Color(0xFF22D3EE) else Color(item.outlineColorArgb.toInt())
                    Text(
                        text = visibleText,
                        style = baseStyle.copy(
                            color = strokeColor,
                            shadow = null,
                            drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeW * 2.4f)
                        ),
                        textAlign = textAlign
                    )
                }
                Text(
                    text = visibleText,
                    style = baseStyle,
                    textAlign = textAlign
                )
            }
        }

        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .pointerInput(item.id) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            onSelect()
                            onResizeDeltaSp((dragAmount.x + dragAmount.y) * 0.16f)
                        }
                    }
                    .testTag("preview_text_resize_handle"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.OpenInFull,
                    contentDescription = "Drag to resize text",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

@Composable
private fun VisualEffectOverlayCanvas(
    clip: VideoClipItem,
    localTimeMs: Long,
    flashLift: Float = 0f
) {
    val vignette = clip.adjustments.vignette
    val activeEffects = clip.activeEffectsAt(localTimeMs)

    val tr = clip.transitionOut
    val remaining = clip.effectiveDurationMs - localTimeMs
    val trActive = tr.preset != TransitionPreset.NONE && remaining in 0L..tr.durationMs

    if (vignette <= 0.02f && activeEffects.isEmpty() && !trActive && flashLift <= 0.01f) return

    Canvas(modifier = Modifier.fillMaxSize()) {
        if (size.width <= 2f || size.height <= 2f) return@Canvas
        if (vignette > 0.02f) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Black.copy(alpha = (vignette * 0.85f).coerceIn(0f, 0.9f))
                    ),
                    center = center,
                    radius = (size.maxDimension * 0.72f).coerceAtLeast(1f)
                )
            )
        }

        activeEffects.forEach { fx ->
            val intensity = fx.intensity.coerceIn(0f, 1f)
            val t = ((localTimeMs - fx.startOffsetMs).coerceAtLeast(0L) % 1000L) / 1000f
            when (fx.preset) {
                VideoEffectPreset.VHS, VideoEffectPreset.RETRO_DV -> {
                    val lines = 28
                    val step = size.height / lines
                    for (i in 0 until lines) {
                        val y = (i * step + t * step * 2f) % size.height
                        drawLine(
                            color = Color.White.copy(alpha = 0.09f * intensity),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.5f
                        )
                    }
                    if (fx.preset == VideoEffectPreset.RETRO_DV) {
                        drawCircle(
                            color = Color(0xFFFF4444).copy(alpha = 0.85f * intensity),
                            radius = 6.dp.toPx(),
                            center = Offset(size.width * 0.08f, size.height * 0.08f)
                        )
                    } else {
                        drawRect(Color(0x33FF0055).copy(alpha = 0.14f * intensity))
                    }
                }
                VideoEffectPreset.GLITCH -> {
                    val bandY = ((sin(t * 18f) * 0.5f + 0.5f) * size.height)
                    drawRect(
                        color = Color(0xFF22D3EE).copy(alpha = 0.28f * intensity),
                        topLeft = Offset(0f, bandY),
                        size = Size(size.width, 16f + 22f * intensity)
                    )
                    drawRect(
                        color = Color(0xFFFF5A6E).copy(alpha = 0.24f * intensity),
                        topLeft = Offset(0f, (bandY + 40f) % size.height),
                        size = Size(size.width, 12f)
                    )
                }
                VideoEffectPreset.FILM_GRAIN -> {
                    for (i in 0..70) {
                        val gx = ((i * 73 + (localTimeMs / 40L) * 19) % 100) / 100f * size.width
                        val gy = ((i * 41 + (localTimeMs / 40L) * 37) % 100) / 100f * size.height
                        drawCircle(
                            color = Color.White.copy(alpha = 0.18f * intensity),
                            radius = 1.6f,
                            center = Offset(gx, gy)
                        )
                    }
                }
                VideoEffectPreset.GLOW, VideoEffectPreset.DREAMY -> {
                    val tint = if (fx.preset == VideoEffectPreset.DREAMY) Color(0xFFFFE0B2) else Color.White
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(tint.copy(alpha = 0.34f * intensity), Color.Transparent),
                            center = center,
                            radius = (size.maxDimension * 0.65f).coerceAtLeast(1f)
                        )
                    )
                }
                VideoEffectPreset.HALO_BLUR -> {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.42f * intensity)),
                            center = center,
                            radius = (size.maxDimension * 0.65f).coerceAtLeast(1f)
                        )
                    )
                }
                VideoEffectPreset.NEON_AURA -> {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF22D3EE).copy(alpha = 0.85f * intensity),
                                Color(0xFFEC4899).copy(alpha = 0.85f * intensity)
                            )
                        ),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 12f * intensity)
                    )
                }
                VideoEffectPreset.SCAN_PULSE -> {
                    val scanY = t * size.height
                    val sy = (scanY - 26f).coerceAtLeast(0f)
                    val ey = (scanY + 26f).coerceAtMost(size.height).coerceAtLeast(sy + 1f)
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xFF22D3EE).copy(alpha = 0.55f * intensity), Color.Transparent),
                            startY = sy,
                            endY = ey
                        ),
                        topLeft = Offset(0f, sy),
                        size = Size(size.width, (ey - sy).coerceAtLeast(1f))
                    )
                }
                VideoEffectPreset.LIGHT_LEAK -> {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color(0xFFFF6B35).copy(alpha = 0.48f * intensity),
                                Color(0xFFFFBE0B).copy(alpha = 0.24f * intensity),
                                Color.Transparent
                            ),
                            start = Offset.Zero,
                            end = Offset(size.width * 0.8f, size.height * 0.7f)
                        )
                    )
                }
                VideoEffectPreset.RGB_SPLIT, VideoEffectPreset.CHROMATIC -> {
                    val alphaVal = if (fx.preset == VideoEffectPreset.CHROMATIC) 0.18f else 0.12f
                    drawRect(Color(0xFF00FFFF).copy(alpha = alphaVal * intensity), topLeft = Offset(-8f * intensity, 0f))
                    drawRect(Color(0xFFFF0055).copy(alpha = alphaVal * intensity), topLeft = Offset(8f * intensity, 0f))
                }
                VideoEffectPreset.PIXELATE -> {
                    val cell = (16f + 16f * intensity)
                    var x = 0f
                    while (x < size.width) {
                        drawLine(Color.Black.copy(alpha = 0.14f * intensity), Offset(x, 0f), Offset(x, size.height), 1f)
                        x += cell
                    }
                }
                else -> Unit
            }
        }

        if (trActive) {
            val p = (1f - (remaining.toFloat() / tr.durationMs.toFloat().coerceAtLeast(1f))).coerceIn(0f, 1f)
            val overlay = TransitionMotionEvaluator.resolveOverlayEffect(tr.preset, p)
            val pulse = sin(p * PI).toFloat().coerceIn(0f, 1f)
            when (overlay.style) {
                TransitionOverlayStyle.BLACK_CURTAIN -> {
                    drawRect(Color.Black.copy(alpha = 0.92f * pulse))
                }
                TransitionOverlayStyle.WHITE_FLASH -> {
                    drawRect(Color.White.copy(alpha = 0.92f * pulse))
                }
                TransitionOverlayStyle.COLOR_WASH -> {
                    drawRect(
                        brush = Brush.linearGradient(listOf(Color(0xFF22D3EE), Color(0xFFA855F7))),
                        alpha = 0.72f * pulse
                    )
                }
                TransitionOverlayStyle.LIGHT_LEAK -> {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color(0xFFFF8228).copy(alpha = 0.75f * pulse),
                                Color(0xFFFFD25A).copy(alpha = 0.45f * pulse),
                                Color.Transparent
                            )
                        )
                    )
                }
                TransitionOverlayStyle.LENS_FLARE -> {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White, Color(0xFFFDE047), Color.Transparent),
                            center = Offset(size.width * (0.25f + p * 0.5f), size.height * 0.4f),
                            radius = (size.maxDimension * 0.45f).coerceAtLeast(1f)
                        ),
                        alpha = pulse
                    )
                }
                TransitionOverlayStyle.FILM_BURN -> {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFFFF6B35), Color(0xFFDC2626), Color.Transparent),
                            center = Offset(size.width * (1f - p * 0.5f), size.height * 0.45f),
                            radius = (size.maxDimension * 0.6f).coerceAtLeast(1f)
                        ),
                        alpha = pulse
                    )
                }
                TransitionOverlayStyle.LIGHT_SWEEP -> {
                    val sx = -size.width * 0.3f + p * size.width * 1.6f
                    val sweepStart = (sx - size.width * 0.2f).coerceAtLeast(0f)
                    val sweepEnd = (sx + size.width * 0.2f).coerceAtLeast(sweepStart + 1f)
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.85f * pulse), Color.Transparent),
                            startX = sweepStart,
                            endX = sweepEnd
                        )
                    )
                }
                TransitionOverlayStyle.GLITCH_RGB -> {
                    drawRect(Color(0xFF22D3EE).copy(alpha = 0.55f * pulse), Offset(0f, size.height * 0.2f), Size(size.width, size.height * 0.14f))
                    drawRect(Color(0xFFFF0055).copy(alpha = 0.55f * pulse), Offset(0f, size.height * 0.62f), Size(size.width, size.height * 0.14f))
                }
                TransitionOverlayStyle.VHS_NOISE -> {
                    val step = (size.height / 18f).coerceAtLeast(10f)
                    var y = (p * step * 3f) % step
                    while (y < size.height) {
                        drawLine(Color.White.copy(alpha = 0.35f * pulse), Offset(0f, y), Offset(size.width, y), 2f)
                        y += step
                    }
                }
                TransitionOverlayStyle.PIXEL_SORT -> {
                    for (i in 0..7) {
                        val px = size.width * (i / 8f)
                        val bh = size.height * (0.3f + 0.5f * sin(p * 6f + i).coerceIn(0f, 1f))
                        drawRect(Color(0xFF38BDF8).copy(alpha = 0.65f * pulse), Offset(px, 0f), Size(size.width * 0.08f, bh))
                    }
                }
                TransitionOverlayStyle.NEON_GLOW -> {
                    drawRect(
                        brush = Brush.linearGradient(listOf(Color(0xFF22D3EE), Color(0xFFEC4899))),
                        style = Stroke(width = 18f * pulse)
                    )
                }
                TransitionOverlayStyle.WIPE_HORIZONTAL -> {
                    drawRect(Color.Black, Offset(size.width * (1f - p), 0f), Size(size.width * p, size.height))
                }
                TransitionOverlayStyle.WIPE_VERTICAL -> {
                    drawRect(Color.Black, Offset(0f, size.height * (1f - p)), Size(size.width, size.height * p))
                }
                TransitionOverlayStyle.WIPE_DIAGONAL -> {
                    val path = Path().apply {
                        val cut = (size.width + size.height) * p
                        moveTo(size.width, size.height)
                        lineTo((size.width - cut).coerceAtLeast(0f), size.height)
                        lineTo(size.width, (size.height - cut).coerceAtLeast(0f))
                        close()
                    }
                    drawPath(path, Color.Black)
                }
                TransitionOverlayStyle.WIPE_CIRCULAR -> {
                    drawCircle(
                        color = Color.Black,
                        radius = (size.maxDimension * 0.55f).coerceAtLeast(1f),
                        style = Stroke(width = (size.maxDimension * p).coerceAtLeast(1f))
                    )
                }
                TransitionOverlayStyle.WIPE_SPLIT_V -> {
                    val sliceW = size.width * 0.5f * p
                    drawRect(Color.Black, Offset(size.width * 0.5f - sliceW, 0f), Size(sliceW * 2f, size.height))
                }
                TransitionOverlayStyle.WIPE_SPLIT_H -> {
                    val sliceH = size.height * 0.5f * p
                    drawRect(Color.Black, Offset(0f, size.height * 0.5f - sliceH), Size(size.width, sliceH * 2f))
                }
                TransitionOverlayStyle.SHUTTER_BLADES -> {
                    val bh = size.height / 5f
                    for (i in 0..4) {
                        drawRect(Color.Black, Offset(0f, i * bh), Size(size.width, bh * p))
                    }
                }
                TransitionOverlayStyle.LIQUID_WAVE -> {
                    drawCircle(Color(0xFF22D3EE).copy(alpha = 0.5f * pulse), radius = size.maxDimension * 0.45f * p, style = Stroke(width = 8f))
                }
                TransitionOverlayStyle.FILM_REEL_STRIP -> {
                    drawRect(Color.Black, Offset.Zero, Size(size.width * 0.08f, size.height))
                    drawRect(Color.Black, Offset(size.width * 0.92f, 0f), Size(size.width * 0.08f, size.height))
                }
                TransitionOverlayStyle.RADIAL_TUNNEL -> {
                    for (i in 1..4) {
                        drawCircle(
                            color = Color(0xFF22D3EE).copy(alpha = 0.6f * pulse),
                            radius = (size.maxDimension * 0.12f * i) * (0.4f + p),
                            style = Stroke(width = 5f)
                        )
                    }
                }
                TransitionOverlayStyle.CUBE_FOLD -> {
                    drawRect(
                        color = Color.Black.copy(alpha = 0.6f * pulse),
                        topLeft = Offset(size.width * (1f - cos(p * PI * 0.5).toFloat()), 0f),
                        size = Size(size.width, size.height)
                    )
                }
                TransitionOverlayStyle.MOTION_STREAKS -> {
                    val streakCount = 10
                    val shift = (p - 0.5f) * size.width * 1.4f
                    for (i in 0 until streakCount) {
                        val y = size.height * ((i + 0.5f) / streakCount)
                        val streakW = size.width * (0.28f + 0.35f * ((i * 7) % 5) / 4f)
                        val sx = shift + ((i * 37) % 100) / 100f * size.width * 0.6f - streakW * 0.3f
                        val alpha = (0.18f + 0.32f * pulse) * (if (i % 2 == 0) 1f else 0.65f)
                        drawLine(
                            color = if (i % 3 == 0) Color(0xFF38BDF8).copy(alpha = alpha) else Color.White.copy(alpha = alpha),
                            start = Offset(sx, y),
                            end = Offset(sx + streakW, y),
                            strokeWidth = (2.5f + (i % 3) * 2.2f) * (0.6f + pulse)
                        )
                    }
                }
                TransitionOverlayStyle.INK_BLEED -> {
                    for (i in 0..4) {
                        val cx = size.width * (0.18f + i * 0.16f)
                        val cy = size.height * (0.35f + sin(i * 2.1f) * 0.25f)
                        val r = (size.maxDimension * (0.18f + 0.45f * p) * (0.75f + 0.25f * (i % 2))).coerceAtLeast(1f)
                        drawCircle(Color(0xFF09090B).copy(alpha = (0.55f + 0.4f * p).coerceIn(0f, 1f)), r, Offset(cx, cy))
                    }
                }
                TransitionOverlayStyle.SMOKE_MIST -> {
                    for (i in 0..4) {
                        val cx = size.width * (0.15f + i * 0.18f)
                        val cy = size.height * (0.9f - p * 0.55f - (i % 2) * 0.15f)
                        val r = (size.maxDimension * (0.28f + p * 0.3f)).coerceAtLeast(1f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xFFE2E8F0).copy(alpha = 0.55f * pulse), Color.Transparent),
                                center = Offset(cx, cy),
                                radius = r
                            ),
                            radius = r,
                            center = Offset(cx, cy)
                        )
                    }
                }
                TransitionOverlayStyle.FIRE_FLAME -> {
                    val base = size.height * (1.15f - p * 0.9f)
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color(0xFFFF6B35).copy(alpha = 0.72f * pulse),
                                Color(0xFFFDE047).copy(alpha = 0.88f * pulse)
                            ),
                            startY = (base - size.height * 0.65f).coerceAtLeast(0f),
                            endY = size.height
                        )
                    )
                }
                TransitionOverlayStyle.PARTICLES -> {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    for (i in 0..17) {
                        val angle = i * (2f * PI.toFloat() / 18f) + p * 1.4f
                        val dist = size.maxDimension * (0.08f + p * 0.52f) * (0.6f + 0.4f * ((i * 5) % 4) / 3f)
                        val px = cx + cos(angle) * dist
                        val py = cy + sin(angle) * dist
                        val pr = (3f + (i % 4) * 2.5f) * pulse
                        if (pr > 0.4f) {
                            drawCircle(
                                color = if (i % 2 == 0) Color(0xFFFDE047).copy(alpha = 0.85f * pulse) else Color.White.copy(alpha = 0.8f * pulse),
                                radius = pr,
                                center = Offset(px, py)
                            )
                        }
                    }
                }
                TransitionOverlayStyle.PAPER_TEAR -> {
                    val seamX = size.width * (1f - p)
                    val path = Path().apply {
                        moveTo(seamX, 0f)
                        val steps = 10
                        for (i in 1..steps) {
                            val y = size.height * (i / steps.toFloat())
                            val jag = if (i % 2 == 0) 14f else -14f
                            lineTo((seamX + jag).coerceIn(0f, size.width), y)
                        }
                        lineTo(size.width, size.height)
                        lineTo(size.width, 0f)
                        close()
                    }
                    drawPath(path, Color(0xFFF8FAFC).copy(alpha = 0.92f))
                }
                TransitionOverlayStyle.BOKEH_LIGHTS -> {
                    for (i in 0..7) {
                        val bx = size.width * (0.12f + ((i * 31) % 76) / 100f)
                        val by = size.height * (0.15f + ((i * 47) % 70) / 100f)
                        val br = (size.maxDimension * (0.06f + (i % 3) * 0.045f) * (0.5f + pulse)).coerceAtLeast(1f)
                        val col = when (i % 3) {
                            0 -> Color(0xFFFDE047)
                            1 -> Color(0xFF38BDF8)
                            else -> Color(0xFFF472B6)
                        }
                        drawCircle(col.copy(alpha = 0.38f * pulse), br, Offset(bx, by))
                    }
                }
                TransitionOverlayStyle.KALEIDOSCOPE -> {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    val reach = size.maxDimension * 0.72f
                    for (i in 0..5) {
                        val a = i * (PI.toFloat() / 3f) + p * 2.2f
                        val p1 = Offset(cx + cos(a) * reach, cy + sin(a) * reach)
                        val p2 = Offset(cx + cos(a + 0.32f) * reach, cy + sin(a + 0.32f) * reach)
                        val tri = Path().apply {
                            moveTo(cx, cy); lineTo(p1.x, p1.y); lineTo(p2.x, p2.y); close()
                        }
                        drawPath(tri, (if (i % 2 == 0) Color(0xFF22D3EE) else Color(0xFFA855F7)).copy(alpha = 0.32f * pulse))
                    }
                }
                TransitionOverlayStyle.VORTEX_SWIRL -> {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    for (i in 1..5) {
                        val r = (size.maxDimension * 0.09f * i) * (0.45f + p * 0.75f)
                        drawCircle(
                            color = (if (i % 2 == 0) Color(0xFF38BDF8) else Color(0xFFEC4899)).copy(alpha = 0.5f * pulse),
                            radius = r.coerceAtLeast(1f),
                            center = Offset(cx, cy),
                            style = Stroke(width = (3f + i * 1.4f) * (0.5f + pulse))
                        )
                    }
                }
                TransitionOverlayStyle.NONE -> Unit
            }
        }

        if (flashLift > 0.01f) {
            drawRect(Color.White.copy(alpha = flashLift.coerceIn(0f, 1f)))
        }
    }
}

@Composable
private fun MaskStageGuideOverlay(
    mask: com.example.domain.model.MaskSettings,
    stageW: Float,
    stageH: Float,
    onDragCenter: (Float, Float) -> Unit
) {
    val dashStroke = remember {
        Stroke(width = 2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)))
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(mask.preset) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDragCenter(dragAmount.x / stageW, dragAmount.y / stageH)
                }
            }
            .testTag("mask_stage_guide_overlay")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (size.width <= 2f || size.height <= 2f) return@Canvas
            val cx = mask.centerX.coerceIn(0f, 1f) * size.width
            val cy = mask.centerY.coerceIn(0f, 1f) * size.height
            val w = (mask.scaleX.coerceIn(0.1f, 2f) * size.width).coerceAtLeast(1f)
            val h = (mask.scaleY.coerceIn(0.1f, 2f) * size.height).coerceAtLeast(1f)
            drawRect(
                color = Color(0xFF22D3EE).copy(alpha = 0.85f),
                topLeft = Offset(cx - w * 0.5f, cy - h * 0.5f),
                size = Size(w, h),
                style = dashStroke
            )
            drawCircle(
                color = Color(0xFF22D3EE),
                radius = 7.dp.toPx(),
                center = Offset(cx, cy)
            )
            drawCircle(
                color = Color.White,
                radius = 3.dp.toPx(),
                center = Offset(cx, cy)
            )
        }
    }
}

@Composable
private fun ChromaColorPickerOverlay(
    activeClip: VideoClipItem,
    localClipTimeMs: Long,
    textureView: TextureView?,
    stageW: Float,
    stageH: Float,
    initialColorArgb: Long,
    onSampleVideoFrame: (suspend (VideoClipItem, Long) -> Bitmap?)?,
    onColorSampled: (Long) -> Unit,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    var loupePos by remember { mutableStateOf(Offset(stageW * 0.5f, stageH * 0.5f)) }
    var sampledArgb by remember(initialColorArgb) { mutableStateOf(initialColorArgb) }
    val previewColor = Color(sampledArgb.toInt())
    var cachedSampleBitmap by remember(activeClip.id, activeClip.thumbnailPath) {
        mutableStateOf<Bitmap?>(null)
    }

    // Fetch an exact un-keyed frame off the main thread so picking works cleanly even on
    // Android 11 (SDK 30) or when the player surface is paused/transparent.
    LaunchedEffect(activeClip.id, activeClip.sourceUri, activeClip.thumbnailPath, localClipTimeMs / 250L) {
        val loaded = withContext(Dispatchers.IO) {
            if (activeClip.mediaType == MediaType.VIDEO && !activeClip.isFrozen && onSampleVideoFrame != null) {
                onSampleVideoFrame(activeClip, localClipTimeMs)?.let { return@withContext it }
            }
            val path = activeClip.thumbnailPath ?: activeClip.sourceUri
            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            runCatching {
                if (path.startsWith("content://")) {
                    context.contentResolver.openInputStream(Uri.parse(path))?.use {
                        BitmapFactory.decodeStream(it, null, opts)
                    }
                } else {
                    BitmapFactory.decodeFile(path.removePrefix("file://"), opts)
                }
            }.getOrNull()
        }
        if (loaded != null) {
            cachedSampleBitmap = loaded
        }
    }

    fun hasOpaquePixels(bmp: Bitmap): Boolean {
        val sx = bmp.width / 2
        val sy = bmp.height / 2
        val points = listOf(
            0 to 0,
            bmp.width - 1 to 0,
            0 to bmp.height - 1,
            bmp.width - 1 to bmp.height - 1,
            sx to sy
        )
        return points.any { (x, y) ->
            val alpha = (bmp.getPixel(x.coerceIn(0, bmp.width - 1), y.coerceIn(0, bmp.height - 1)) ushr 24) and 0xFF
            alpha > 20
        }
    }

    fun acquireBitmap(): Bitmap? {
        val cached = cachedSampleBitmap?.takeIf { !it.isRecycled }
        if (activeClip.mediaType != MediaType.IMAGE && !activeClip.isFrozen && textureView != null && textureView.isAvailable) {
            val tvBmp = runCatching { textureView.getBitmap(240, 240) }.getOrNull()
            if (tvBmp != null && hasOpaquePixels(tvBmp)) return tvBmp
        }
        return cached
    }

    fun sampleAt(pos: Offset) {
        loupePos = Offset(
            pos.x.coerceIn(0f, stageW),
            pos.y.coerceIn(0f, stageH)
        )
        val bmp = acquireBitmap() ?: return
        val tvW = textureView?.width?.toFloat()?.takeIf { it > 4f } ?: stageW
        val tvH = textureView?.height?.toFloat()?.takeIf { it > 4f } ?: stageH
        val tvLeft = (stageW - tvW) / 2f
        val tvTop = (stageH - tvH) / 2f
        val u = ((loupePos.x - tvLeft) / tvW).coerceIn(0f, 1f)
        val v = ((loupePos.y - tvTop) / tvH).coerceIn(0f, 1f)
        val cx = (u * (bmp.width - 1)).roundToInt().coerceIn(0, bmp.width - 1)
        val cy = (v * (bmp.height - 1)).roundToInt().coerceIn(0, bmp.height - 1)

        var sumR = 0
        var sumG = 0
        var sumB = 0
        var count = 0
        for (dy in -1..1) {
            for (dx in -1..1) {
                val px = (cx + dx).coerceIn(0, bmp.width - 1)
                val py = (cy + dy).coerceIn(0, bmp.height - 1)
                val c = bmp.getPixel(px, py)
                if (((c ushr 24) and 0xFF) < 20) continue
                sumR += (c shr 16) and 0xFF
                sumG += (c shr 8) and 0xFF
                sumB += c and 0xFF
                count++
            }
        }
        if (count > 0) {
            val avgArgb = (0xFF shl 24) or ((sumR / count) shl 16) or ((sumG / count) shl 8) or (sumB / count)
            val packed = avgArgb.toLong() and 0xFFFFFFFFL
            sampledArgb = packed
            onColorSampled(packed)
        }
    }

    val hexLabel = remember(sampledArgb) {
        String.format(Locale.US, "#%06X", sampledArgb.toInt() and 0xFFFFFF)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(activeClip.id, stageW, stageH) {
                detectTapGestures { offset -> sampleAt(offset) }
            }
            .pointerInput(activeClip.id, stageW, stageH) {
                detectDragGestures { change, _ ->
                    change.consume()
                    sampleAt(change.position)
                }
            }
            .testTag("chroma_color_picker_overlay")
    ) {
        // Floating eyedropper ring
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (loupePos.x - 30.dp.toPx()).roundToInt(),
                        (loupePos.y - 30.dp.toPx()).roundToInt()
                    )
                }
                .size(60.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .border(6.dp, previewColor, CircleShape)
                    .border(2.dp, Color.White, CircleShape)
            )
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.85f))
                    .border(1.dp, Color.Black, CircleShape)
            )
        }

        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 8.dp)
                .clickable(onClick = onDone)
                .testTag("chroma_picker_done_pill"),
            shape = RoundedCornerShape(50.dp),
            color = Color.Black.copy(alpha = 0.78f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(previewColor)
                        .border(1.dp, Color.White, CircleShape)
                )
                Icon(
                    imageVector = Icons.Filled.Colorize,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Tap/drag • $hexLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false
                )
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Done picking",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

/**
 * Instant per-pixel 8-channel selective HSL preview for images, frozen clips, and paused video
 * frames on Android 8–12 (API < 33), where AGSL RuntimeShader is unavailable.
 */
@Composable
private fun HslBitmapPreviewOverlay(
    clip: VideoClipItem,
    localClipTimeMs: Long,
    filters: List<FilterSettings>,
    contentScale: ContentScale,
    onSampleVideoFrame: (suspend (VideoClipItem, Long) -> Bitmap?)?,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val timeBucket = if (clip.mediaType == MediaType.VIDEO && !clip.isFrozen) localClipTimeMs / 180L else 0L
    var baseBitmap by remember(clip.id, clip.sourceUri, clip.thumbnailPath) { mutableStateOf<Bitmap?>(null) }
    var gradedBitmap by remember(clip.id, clip.sourceUri, clip.thumbnailPath) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(clip.id, clip.sourceUri, clip.thumbnailPath, timeBucket) {
        val maxDim = 320
        val sampled = withContext(Dispatchers.IO) {
            val raw: Bitmap? = if (clip.mediaType == MediaType.VIDEO && !clip.isFrozen) {
                onSampleVideoFrame?.invoke(clip, localClipTimeMs)
            } else {
                val thumbFile = clip.thumbnailPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 128L }
                decodeDownsampledBitmapForPreview(
                    ctx = ctx,
                    file = thumbFile,
                    uriString = if (thumbFile == null && clip.mediaType == MediaType.IMAGE) clip.sourceUri else null,
                    maxDim = maxDim
                )
            }
            if (raw == null || raw.isRecycled || raw.width <= 0 || raw.height <= 0) {
                null
            } else {
                val longest = maxOf(raw.width, raw.height)
                if (longest > maxDim) {
                    val scale = maxDim.toFloat() / longest.toFloat()
                    val tw = (raw.width * scale).roundToInt().coerceAtLeast(1)
                    val th = (raw.height * scale).roundToInt().coerceAtLeast(1)
                    runCatching { Bitmap.createScaledBitmap(raw, tw, th, true) }.getOrNull()
                } else {
                    raw.copy(Bitmap.Config.ARGB_8888, false)
                }
            }
        }
        if (sampled != null) {
            baseBitmap = sampled
        }
    }

    val hslMap = clip.adjustments.hsl
    LaunchedEffect(baseBitmap, hslMap) {
        val src = baseBitmap ?: return@LaunchedEffect
        if (src.isRecycled || src.width <= 0 || src.height <= 0) return@LaunchedEffect
        val graded = withContext(Dispatchers.Default) {
            runCatching {
                val w = src.width
                val h = src.height
                val pixels = IntArray(w * h)
                src.getPixels(pixels, 0, w, 0, 0, w, h)
                for (i in pixels.indices) {
                    val c = pixels[i]
                    val a = c and -0x1000000
                    if (a == 0) continue
                    val r = ((c shr 16) and 0xFF) / 255f
                    val g = ((c shr 8) and 0xFF) / 255f
                    val b = (c and 0xFF) / 255f
                    val out = HslColorMath.applyHslToRgb(r, g, b, hslMap)
                    val ri = (out.r * 255f).roundToInt().coerceIn(0, 255)
                    val gi = (out.g * 255f).roundToInt().coerceIn(0, 255)
                    val bi = (out.b * 255f).roundToInt().coerceIn(0, 255)
                    pixels[i] = a or (ri shl 16) or (gi shl 8) or bi
                }
                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                    setPixels(pixels, 0, w, 0, 0, w, h)
                }
            }.getOrNull()
        }
        if (graded != null) {
            gradedBitmap = graded
        }
    }

    val basicMatrix = remember(filters, clip.adjustments, clip.chromaKey) {
        VideoEffectProcessor.buildAndroidColorMatrixValues(
            filters = filters,
            adj = clip.adjustments,
            chromaKey = clip.chromaKey,
            includeChromaFallbackMatrix = false,
            includeHslApproxMatrix = false
        )
    }
    val isIdentity = remember(basicMatrix) {
        VideoEffectProcessor.isIdentityColorMatrix(basicMatrix)
    }

    val bmp = gradedBitmap
    if (bmp != null && !bmp.isRecycled) {
        val imageBmp = remember(bmp) { bmp.asImageBitmap() }
        androidx.compose.foundation.Image(
            bitmap = imageBmp,
            contentDescription = null,
            contentScale = contentScale,
            colorFilter = if (isIdentity) null else ColorFilter.colorMatrix(
                androidx.compose.ui.graphics.ColorMatrix(basicMatrix)
            ),
            modifier = modifier
        )
    }
}

private fun decodeDownsampledBitmapForPreview(
    ctx: android.content.Context,
    file: File?,
    uriString: String?,
    maxDim: Int
): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    if (file != null) {
        BitmapFactory.decodeFile(file.absolutePath, bounds)
    } else if (!uriString.isNullOrBlank()) {
        val uri = Uri.parse(uriString)
        ctx.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
    } else {
        return@runCatching null
    }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    var sample = 1
    while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > maxDim * 2) {
        sample *= 2
    }
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    if (file != null) {
        BitmapFactory.decodeFile(file.absolutePath, opts)
    } else {
        val uri = Uri.parse(uriString!!)
        ctx.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
        }
    }
}.getOrNull()

/**
 * Real-time alpha cutout overlay matching [VideoMaskMath.evaluateMaskAlpha] on Android 8–12
 * (API < 33) where AGSL RuntimeShader masks are unavailable.
 */
@Composable
private fun MaskCutoutPreviewOverlay(
    masks: List<MaskSettings>,
    bgColor: Color,
    timeSec: Float,
    modifier: Modifier = Modifier
) {
    val cutoutBitmap = remember(masks, bgColor, timeSec) {
        val res = 96
        val pixels = IntArray(res * res)
        val bgRgb = bgColor.toArgb() and 0x00FFFFFF
        for (y in 0 until res) {
            val v = (y + 0.5f) / res.toFloat()
            val rowOffset = y * res
            for (x in 0 until res) {
                val u = (x + 0.5f) / res.toFloat()
                var combinedAlpha = 1f
                for (i in masks.indices) {
                    combinedAlpha *= VideoMaskMath.evaluateMaskAlpha(u, v, masks[i], timeSec)
                }
                val overlayAlpha = ((1f - combinedAlpha).coerceIn(0f, 1f) * 255f).roundToInt()
                pixels[rowOffset + x] = (overlayAlpha shl 24) or bgRgb
            }
        }
        Bitmap.createBitmap(res, res, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, res, 0, 0, res, res)
        }.asImageBitmap()
    }

    Canvas(modifier = modifier) {
        if (size.width >= 1f && size.height >= 1f) {
            drawImage(
                image = cutoutBitmap,
                dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1))
            )
        }
    }
}

/**
 * Lightweight ExoPlayer TextureView box for live video overlays inside [EditorPreviewStage].
 * Syncs play/pause, mute/volume, looping, and seek position to the main timeline playhead.
 */
@OptIn(UnstableApi::class)
@Composable
private fun OverlayVideoPlayerBox(
    overlay: ImageOverlayItem,
    localTimeMs: Long,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val overlayPlayer = remember(overlay.id, overlay.sourceUri) {
        ExoPlayer.Builder(ctx).build().apply {
            repeatMode = if (overlay.loopVideo) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            volume = if (overlay.isMuted) 0f else overlay.volume.coerceIn(0f, 1f)
            runCatching {
                setMediaItem(MediaItem.fromUri(Uri.parse(overlay.sourceUri)))
                prepare()
            }
        }
    }

    DisposableEffect(overlayPlayer) {
        onDispose {
            runCatching { overlayPlayer.release() }
        }
    }

    LaunchedEffect(overlayPlayer, overlay.loopVideo, overlay.isMuted, overlay.volume) {
        overlayPlayer.repeatMode = if (overlay.loopVideo) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        overlayPlayer.volume = if (overlay.isMuted) 0f else overlay.volume.coerceIn(0f, 1f)
    }

    val targetPosMs = overlay.resolveVideoPositionMs(localTimeMs)
    LaunchedEffect(overlayPlayer, isPlaying, targetPosMs) {
        val current = overlayPlayer.currentPosition
        val drift = kotlin.math.abs(current - targetPosMs)
        if (!isPlaying || drift > 220L) {
            runCatching { overlayPlayer.seekTo(targetPosMs) }
        }
        overlayPlayer.playWhenReady = isPlaying
    }

    AndroidView(
        factory = { viewCtx ->
            runCatching {
                val tempParent = FrameLayout(viewCtx)
                (LayoutInflater.from(viewCtx).inflate(
                    R.layout.ray_texture_player_view,
                    tempParent,
                    false
                ) as PlayerView).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                    player = overlayPlayer
                }
            }.getOrElse {
                PlayerView(viewCtx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                    player = overlayPlayer
                }
            }
        },
        update = { view ->
            val pv = view as? PlayerView ?: return@AndroidView
            if (pv.player !== overlayPlayer) pv.player = overlayPlayer
            if (pv.resizeMode != AspectRatioFrameLayout.RESIZE_MODE_ZOOM) {
                pv.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            }
        },
        onRelease = { view ->
            (view as? PlayerView)?.player = null
        },
        modifier = modifier
    )
}


