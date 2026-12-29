package com.example.engine.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class GeneratedCaptionSegment(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

data class AutoCaptionsResult(
    val detectedLanguage: String,
    val segments: List<GeneratedCaptionSegment>
)

data class CaptionLanguageOption(
    val code: String,
    val label: String
)

val SUPPORTED_CAPTION_LANGUAGES = listOf(
    CaptionLanguageOption("auto", "Auto-Detect"),
    CaptionLanguageOption("en", "English"),
    CaptionLanguageOption("es", "Spanish"),
    CaptionLanguageOption("hi", "Hindi"),
    CaptionLanguageOption("bn", "Bengali"),
    CaptionLanguageOption("ar", "Arabic"),
    CaptionLanguageOption("fr", "French"),
    CaptionLanguageOption("de", "German"),
    CaptionLanguageOption("pt", "Portuguese"),
    CaptionLanguageOption("ru", "Russian"),
    CaptionLanguageOption("zh", "Chinese"),
    CaptionLanguageOption("ja", "Japanese"),
    CaptionLanguageOption("ko", "Korean"),
    CaptionLanguageOption("ur", "Urdu"),
    CaptionLanguageOption("ta", "Tamil"),
    CaptionLanguageOption("id", "Indonesian"),
    CaptionLanguageOption("tr", "Turkish")
)

private const val TAG = "AutoCaptionsRepo"
private const val PRIMARY_TIMEOUT_MS = 40_000L
private const val FALLBACK_TIMEOUT_MS = 45_000L
const val MAX_INLINE_AUDIO_BYTES = 18 * 1024 * 1024 // < 20 MB per request limit
const val CAPTION_CHUNK_DURATION_MS = 60_000L
private const val SINGLE_SHOT_MAX_DURATION_MS = 75_000L
private const val MIN_TRAILING_CHUNK_MS = 12_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

/**
 * Pure parser for unit-testing structured JSON caption responses without Firebase runtime.
 */
fun parseCaptionsJson(rawJson: String, maxDurationMs: Long = Long.MAX_VALUE): AutoCaptionsResult {
    val json = JSONObject(rawJson)
    val detected = json.optString("detectedLanguage", "Unknown").ifBlank { "Unknown" }
    val arr = json.optJSONArray("segments") ?: return AutoCaptionsResult(detected, emptyList())
    val out = mutableListOf<GeneratedCaptionSegment>()
    for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        val text = obj.optString("text", "").trim()
        if (text.isBlank()) continue
        val rawStart = obj.optLong("startMs", 0L).coerceAtLeast(0L)
        val rawEnd = obj.optLong("endMs", rawStart + 1800L)
        val safeStart = if (maxDurationMs < Long.MAX_VALUE) rawStart.coerceIn(0L, maxDurationMs.coerceAtLeast(300L)) else rawStart
        val safeEnd = if (maxDurationMs < Long.MAX_VALUE) {
            maxOf(safeStart + 400L, rawEnd).coerceAtMost(maxDurationMs.coerceAtLeast(safeStart + 400L))
        } else {
            maxOf(safeStart + 400L, rawEnd)
        }
        out.add(GeneratedCaptionSegment(startMs = safeStart, endMs = safeEnd, text = text))
    }
    return AutoCaptionsResult(
        detectedLanguage = detected,
        segments = out.sortedBy { it.startMs }
    )
}

/**
 * Represents one sequential audio window used when captioning long clips/songs.
 * [startMs] and [endMs] are source-media timestamps; [offsetMs] is the offset relative
 * to the start of the selected clip range.
 */
data class AudioCaptionChunk(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val offsetMs: Long
)

/**
 * Splits a clip range into manageable audio windows so full-length songs and long videos
 * stay well under request size, timeout, and output-token limits.
 * Short clips (<= 75s) stay a single fast request; tiny trailing tails (< 12s) fold into the previous chunk.
 */
fun planAudioChunks(
    trimStartMs: Long,
    trimEndMs: Long,
    chunkDurationMs: Long = CAPTION_CHUNK_DURATION_MS
): List<AudioCaptionChunk> {
    val safeStart = trimStartMs.coerceAtLeast(0L)
    val safeEnd = trimEndMs.coerceAtLeast(safeStart + 1_000L)
    val totalMs = safeEnd - safeStart
    val safeChunkMs = chunkDurationMs.coerceAtLeast(15_000L)

    if (totalMs <= SINGLE_SHOT_MAX_DURATION_MS || totalMs <= safeChunkMs) {
        return listOf(AudioCaptionChunk(index = 0, startMs = safeStart, endMs = safeEnd, offsetMs = 0L))
    }

    val chunks = mutableListOf<AudioCaptionChunk>()
    var cursor = safeStart
    var idx = 0
    while (cursor < safeEnd) {
        val remaining = safeEnd - cursor
        val chunkEnd = if (remaining <= safeChunkMs + MIN_TRAILING_CHUNK_MS) {
            safeEnd
        } else {
            cursor + safeChunkMs
        }
        chunks.add(
            AudioCaptionChunk(
                index = idx++,
                startMs = cursor,
                endMs = chunkEnd,
                offsetMs = cursor - safeStart
            )
        )
        cursor = chunkEnd
    }
    return chunks
}

/**
 * Merges timestamped caption results from sequential audio chunks into one ordered timeline result.
 */
fun mergeChunkedCaptions(results: List<Pair<Long, AutoCaptionsResult>>): AutoCaptionsResult {
    if (results.isEmpty()) return AutoCaptionsResult("Unknown", emptyList())
    val languageCounts = mutableMapOf<String, Int>()
    val merged = mutableListOf<GeneratedCaptionSegment>()

    for ((offsetMs, chunkResult) in results) {
        val lang = chunkResult.detectedLanguage.trim()
        if (lang.isNotBlank() && !lang.equals("Unknown", ignoreCase = true) && chunkResult.segments.isNotEmpty()) {
            languageCounts[lang] = (languageCounts[lang] ?: 0) + chunkResult.segments.size
        }
        for (seg in chunkResult.segments) {
            val text = seg.text.trim()
            if (text.isBlank()) continue
            val start = (offsetMs + seg.startMs).coerceAtLeast(0L)
            val end = maxOf(start + 400L, offsetMs + seg.endMs)
            merged.add(GeneratedCaptionSegment(startMs = start, endMs = end, text = text))
        }
    }

    val sorted = merged.sortedBy { it.startMs }
    val detected = languageCounts.maxByOrNull { it.value }?.key
        ?: results.firstNotNullOfOrNull { (_, r) -> r.detectedLanguage.takeIf { it.isNotBlank() && !it.equals("Unknown", true) } }
        ?: "Unknown"

    return AutoCaptionsResult(detectedLanguage = detected, segments = sorted)
}

/**
 * Reads an audio stream up to [maxBytes], failing fast instead of risking OutOfMemoryError
 * on large full-length music/video files.
 */
fun readStreamBytesWithLimit(inputStream: java.io.InputStream, maxBytes: Int = MAX_INLINE_AUDIO_BYTES): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    var total = 0
    while (true) {
        val read = inputStream.read(buffer)
        if (read == -1) break
        total += read
        if (total > maxBytes) {
            throw IllegalArgumentException(
                "Audio file is larger than ${maxBytes / (1024 * 1024)} MB. Please trim the clip before generating captions."
            )
        }
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}

/**
 * Formats Firebase App Check rejection errors clearly for both Play Integrity (Release)
 * and Debug Provider (Debug) builds without exposing or requiring user API keys.
 */
fun formatAppCheckRejectionMessage(
    provider: String,
    isDebugProvider: Boolean,
    detail: String
): String {
    val cleanDetail = detail.trim().take(220)
    val detailSuffix = if (cleanDetail.isNotBlank()) " Details: $cleanDetail" else ""
    return if (isDebugProvider) {
        "App Check rejected this Debug build (provider: $provider). Register this device's debug token in Firebase App Check or run via AI Studio preview.$detailSuffix"
    } else {
        "App verification failed (provider: $provider). Please install the official version from Google Play and ensure Google Play Services is up to date.$detailSuffix"
    }
}

/**
 * Generates timestamped multilingual captions from audio bytes via Firebase AI Logic (`Firebase.ai`).
 * Uses `gemini-4-hydrogen` (`ThinkingLevel.LOW`, 25s) with split-timeout failover to
 * `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`, 35s).
 */
class AutoCaptionsRepository {

    private val captionsSchema = Schema.obj(
        properties = mapOf(
            "detectedLanguage" to Schema.string(description = "Detected or output language name, e.g. English, Hindi, Bengali, Spanish"),
            "segments" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "startMs" to Schema.integer(description = "Start timestamp in milliseconds from start of audio"),
                        "endMs" to Schema.integer(description = "End timestamp in milliseconds from start of audio"),
                        "text" to Schema.string(description = "Concise subtitle line (2-8 words)")
                    )
                ),
                description = "Ordered list of timed subtitle segments"
            )
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = captionsSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient failure; falling back to gemini-3.5-flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun generateCaptions(
        audioBytes: ByteArray,
        mimeType: String,
        targetLanguageLabel: String,
        durationMs: Long,
        onStatus: (String) -> Unit = {}
    ): AutoCaptionsResult {
        if (audioBytes.isEmpty()) {
            throw IllegalArgumentException("Selected clip has no audio data to transcribe.")
        }
        if (audioBytes.size > MAX_INLINE_AUDIO_BYTES) {
            throw IllegalArgumentException(
                "Audio file is ${(audioBytes.size / (1024 * 1024))} MB. Please trim the clip so its audio is under 18 MB."
            )
        }

        val safeMime = mimeType.ifBlank { "audio/mp4" }
        val langInstruction = if (targetLanguageLabel.equals("Auto-Detect", ignoreCase = true) || targetLanguageLabel.isBlank()) {
            "Transcribe in the exact spoken language of the audio."
        } else {
            "Transcribe and output the subtitle text in $targetLanguageLabel (translate accurately if the spoken audio is in a different language)."
        }

        val prompt = content {
            inlineData(audioBytes, safeMime)
            text(
                """
                Generate accurate, well-timed video captions for this audio clip (total duration approximately ${durationMs.coerceAtLeast(1000L)} ms).
                $langInstruction
                Break speech into natural, readable short subtitle segments (about 2 to 7 words each).
                Ensure startMs and endMs are strictly ordered integers in milliseconds within 0..${durationMs.coerceAtLeast(1000L)}.
                If there is no intelligible speech, return an empty segments array.
                """.trimIndent()
            )
        }

        onStatus("Analyzing audio & generating captions...")
        suspend fun executeCaptionStream(): String = runWithFallback { model ->
            val buffer = StringBuilder()
            var firstChunkSeen = false
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    if (!firstChunkSeen) {
                        firstChunkSeen = true
                        onStatus("Streaming timed caption segments...")
                    }
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        var refreshFailureDetail: String? = null
        val rawJson = try {
            try {
                executeCaptionStream()
            } catch (e: CancellationException) {
                throw e
            } catch (firstErr: Exception) {
                val firstMsg = firstErr.message.orEmpty().lowercase()
                val looksLikeAppCheck = "app check" in firstMsg || "attestation" in firstMsg || "invalid token" in firstMsg
                if (!looksLikeAppCheck) throw firstErr
                onStatus("Refreshing verification token...")
                val refreshResult = kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                    com.example.core.ai.forceRefreshAppCheckToken()
                } ?: com.example.core.ai.AppCheckRefreshResult(
                    success = false,
                    errorDetail = "Token refresh timed out after 8s."
                )
                if (!refreshResult.success) {
                    refreshFailureDetail = refreshResult.errorDetail
                    throw firstErr
                }
                executeCaptionStream()
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Auto captions timed out after fallback attempt", e)
            throw IllegalStateException("Caption generation timed out. Try a shorter clip or check your connection.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Auto captions failed", e)
            val rawMessage = e.message.orEmpty().trim()
            val msg = rawMessage.lowercase()
            if ("app check" in msg || "attestation" in msg || "invalid token" in msg) {
                val provider = com.example.core.ai.AppCheckStatus.activeProviderLabel
                val isDebugProvider = com.example.core.ai.AppCheckStatus.isUsingDebugProvider
                val combinedDetail = refreshFailureDetail?.takeIf { it.isNotBlank() } ?: rawMessage
                throw IllegalStateException(
                    formatAppCheckRejectionMessage(
                        provider = provider,
                        isDebugProvider = isDebugProvider,
                        detail = combinedDetail
                    ),
                    e
                )
            }
            throw e
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("AI service returned an empty caption response.")
        }

        return parseCaptionsJson(rawJson, maxDurationMs = durationMs.coerceAtLeast(1000L))
    }
}
