package com.example.feature.text

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.util.TimeFormatter
import com.example.engine.ai.GeneratedCaptionSegment
import com.example.engine.ai.SUPPORTED_CAPTION_LANGUAGES

enum class CaptionStylePreset(val label: String) {
    CLASSIC_WHITE("Classic White"),
    YELLOW_POP("Bold Yellow Box"),
    NEON_OUTLINE("Neon Outline"),
    CLEAN_MINIMAL("Clean Minimal")
}

sealed interface AutoCaptionsUiState {
    data object Idle : AutoCaptionsUiState
    data class Generating(val status: String, val progress: Float? = null) : AutoCaptionsUiState
    data class Ready(val detectedLanguage: String, val segments: List<GeneratedCaptionSegment>) : AutoCaptionsUiState
    data class Error(val message: String) : AutoCaptionsUiState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoCaptionsSheet(
    hasVideoSource: Boolean,
    hasAudioSource: Boolean,
    videoLabel: String?,
    audioLabel: String?,
    state: AutoCaptionsUiState,
    onGenerate: (useAudioClip: Boolean, targetLanguageLabel: String) -> Unit,
    onCancel: () -> Unit,
    onApplyToTimeline: (List<GeneratedCaptionSegment>, CaptionStylePreset, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var useAudioClip by remember(hasVideoSource, hasAudioSource) {
        mutableStateOf(!hasVideoSource && hasAudioSource)
    }
    var selectedLangLabel by remember { mutableStateOf("Auto-Detect") }
    var customLanguage by remember { mutableStateOf("") }
    var selectedStyle by remember { mutableStateOf(CaptionStylePreset.CLASSIC_WHITE) }

    val resolvedLanguage = customLanguage.trim().ifBlank { selectedLangLabel }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = 640.dp,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Subtitles,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "Auto Captions",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Generate timed subtitles in any language",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("auto_captions_close_button")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close auto captions")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Source selection
                Text(
                    text = "Audio Source",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !useAudioClip && hasVideoSource,
                        enabled = hasVideoSource,
                        onClick = { useAudioClip = false },
                        label = {
                            Text(
                                text = videoLabel?.let { "Video: $it" } ?: "Selected Video",
                                maxLines = 1,
                                softWrap = false,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("captions_source_video")
                    )
                    FilterChip(
                        selected = useAudioClip && hasAudioSource,
                        enabled = hasAudioSource,
                        onClick = { useAudioClip = true },
                        label = {
                            Text(
                                text = audioLabel?.let { "Audio: $it" } ?: "Selected Audio",
                                maxLines = 1,
                                softWrap = false,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("captions_source_audio")
                    )
                }

                // Target language selector
                Text(
                    text = "Caption Language",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(
                    contentPadding = PaddingValues(end = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(SUPPORTED_CAPTION_LANGUAGES, key = { it.code }) { lang ->
                        FilterChip(
                            selected = customLanguage.isBlank() && selectedLangLabel == lang.label,
                            onClick = {
                                selectedLangLabel = lang.label
                                customLanguage = ""
                            },
                            label = { Text(lang.label, maxLines = 1, softWrap = false) },
                            modifier = Modifier.testTag("caption_lang_${lang.code}")
                        )
                    }
                }
                OutlinedTextField(
                    value = customLanguage,
                    onValueChange = { customLanguage = it.take(40) },
                    label = { Text("Or enter any other language (optional)") },
                    placeholder = { Text("e.g., Punjabi, Italian, Swahili, Nepali") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caption_custom_language_input")
                )

                // Caption style presets
                Text(
                    text = "Caption Style",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CaptionStylePreset.entries, key = { it.name }) { preset ->
                        FilterChip(
                            selected = selectedStyle == preset,
                            onClick = { selectedStyle = preset },
                            label = { Text(preset.label, maxLines = 1, softWrap = false) },
                            modifier = Modifier.testTag("caption_style_${preset.name.lowercase()}")
                        )
                    }
                }

                // State UI
                when (state) {
                    is AutoCaptionsUiState.Generating -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                                    Text(
                                        text = state.status,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                val pct = state.progress
                                if (pct != null) {
                                    androidx.compose.material3.LinearProgressIndicator(
                                        progress = { pct.coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("captions_cancel_button")
                        ) {
                            Text("Cancel")
                        }
                    }

                    is AutoCaptionsUiState.Error -> {
                        val clipboardManager = LocalClipboardManager.current
                        val context = LocalContext.current
                        val debugToken = remember(state.message) {
                            if (com.example.core.ai.AppCheckStatus.isUsingDebugProvider) {
                                com.example.core.ai.getAppCheckDebugTokenForDisplay(context)
                            } else {
                                null
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(vertical = 4.dp)
                                )
                                IconButton(
                                    onClick = { clipboardManager.setText(AnnotatedString(state.message)) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("captions_copy_error_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = "Copy error details",
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        if (!debugToken.isNullOrBlank() && state.message.contains("App Check", ignoreCase = true)) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Device Debug Token",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = debugToken,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    IconButton(
                                        onClick = { clipboardManager.setText(AnnotatedString(debugToken)) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("captions_copy_debug_token_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ContentCopy,
                                            contentDescription = "Copy device debug token",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Button(
                            onClick = { onGenerate(useAudioClip, resolvedLanguage) },
                            enabled = hasVideoSource || hasAudioSource,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("captions_generate_button")
                        ) {
                            Text("Try Again")
                        }
                    }

                    is AutoCaptionsUiState.Ready -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (state.segments.isEmpty()) {
                                        "No clear speech detected in this clip."
                                    } else {
                                        "${state.segments.size} caption line(s) • ${state.detectedLanguage}"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (state.segments.isNotEmpty()) {
                                    LazyColumn(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 180.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        items(state.segments) { seg ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = TimeFormatter.formatDuration(seg.startMs),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = seg.text,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onGenerate(useAudioClip, resolvedLanguage) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Regenerate", maxLines = 1)
                            }
                            Button(
                                onClick = { onApplyToTimeline(state.segments, selectedStyle, useAudioClip) },
                                enabled = state.segments.isNotEmpty(),
                                modifier = Modifier
                                    .weight(1.4f)
                                    .testTag("captions_apply_button")
                            ) {
                                Text("Add to Timeline", maxLines = 1)
                            }
                        }
                    }

                    AutoCaptionsUiState.Idle -> {
                        Button(
                            onClick = { onGenerate(useAudioClip, resolvedLanguage) },
                            enabled = hasVideoSource || hasAudioSource,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("captions_generate_button")
                        ) {
                            Icon(Icons.Filled.Subtitles, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(8.dp))
                            Text("Generate Captions", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
