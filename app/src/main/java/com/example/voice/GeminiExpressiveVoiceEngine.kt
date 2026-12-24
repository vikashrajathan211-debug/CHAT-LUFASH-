package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.util.Log
import com.example.data.remote.probeAppCheckTokenStatus
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val TAG = "GeminiVoiceEngine"
private const val DEFAULT_SAMPLE_RATE = 24000
private const val CHUNK_TIMEOUT_MS = 25_000L
private const val MAX_REPLAY_BYTES = 12 * 1024 * 1024 // ~4 min of 24kHz mono 16-bit PCM

enum class VoiceEngineType(val displayLabel: String) {
    GEMINI_TTS("Gemini TTS · Indian Female (${SpeechTextNormalizer.CONSISTENT_VOICE_NAME})"),
    CHIRP_3_HD("Chirp 3 HD (Requires custom Cloud TTS backend)")
}

data class SynthesizedAudioChunk(
    val pcmBytes: ByteArray,
    val sampleRate: Int,
    val mimeType: String
)

/**
 * Primary expressive Indian female voice engine powered by Google Gemini TTS
 * through Firebase AI Logic + App Check (no secret keys or service-account creds in APK).
 *
 * Google Chirp 3 HD is intentionally not simulated locally because it requires a
 * dedicated user-hosted Cloud TTS backend authenticated with Cloud credentials.
 */
class GeminiExpressiveVoiceEngine(
    private val appContext: Context
) {
    private val sampleRateRegex = Regex("rate=(\\d+)", RegexOption.IGNORE_CASE)

    fun isNetworkAvailable(): Boolean {
        return try {
            val cm = appContext.getSystemService(ConnectivityManager::class.java) ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            true
        }
    }

    @OptIn(PublicPreviewAPI::class)
    private fun createTtsModel(languageCode: String): GenerativeModel {
        return Firebase.ai.generativeModel(
            modelName = SpeechTextNormalizer.GEMINI_TTS_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(
                    voice = Voice(voiceName = SpeechTextNormalizer.CONSISTENT_VOICE_NAME),
                    languageCode = languageCode
                )
            }
        )
    }

    /**
     * Streams synthesized PCM audio chunks from Gemini TTS for one text segment.
     * Uses one safe retry for transient hiccups and surfaces real errors transparently.
     */
    suspend fun streamSynthesizeChunk(
        chunkText: String,
        language: DetectedSpeechLanguage,
        emotion: VoiceEmotion,
        speechRate: Float,
        onAudioChunk: suspend (SynthesizedAudioChunk) -> Unit
    ) {
        if (!isNetworkAvailable()) {
            throw IllegalStateException("No internet connection for Gemini TTS voice playback.")
        }

        val prompt = SpeechTextNormalizer.buildTtsPrompt(
            chunkText = chunkText,
            language = language,
            emotion = emotion,
            speechRate = speechRate
        )

        var lastError: Throwable? = null
        for (attempt in 1..2) {
            try {
                var emittedAny = false
                val model = createTtsModel(language.languageCode)
                withTimeout(CHUNK_TIMEOUT_MS) {
                    model.generateContentStream(prompt).collect { response ->
                        val parts = response.candidates.firstOrNull()?.content?.parts.orEmpty()
                        for (part in parts) {
                            if (part is InlineDataPart && part.mimeType.startsWith("audio/", ignoreCase = true)) {
                                val decoded = normalizePcmAudio(part.inlineData, part.mimeType)
                                if (decoded.pcmBytes.isNotEmpty()) {
                                    emittedAny = true
                                    onAudioChunk(decoded)
                                }
                            }
                        }
                    }
                }
                if (!emittedAny) {
                    throw IllegalStateException(
                        "Gemini TTS (${SpeechTextNormalizer.GEMINI_TTS_MODEL}) returned no audio data."
                    )
                }
                return
            } catch (e: TimeoutCancellationException) {
                lastError = e
                Log.w(TAG, "Gemini TTS attempt $attempt timed out", e)
                if (attempt == 2) {
                    throw IllegalStateException("Voice generation timed out on a slow connection. Please retry.", e)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                val msg = e.message.orEmpty().lowercase()
                val isAuthOrConfig = "app check" in msg || "403" in msg || "401" in msg ||
                    "permission denied" in msg || "api not enabled" in msg || "service_disabled" in msg ||
                    "404" in msg || "not found" in msg
                Log.e(TAG, "Gemini TTS attempt $attempt failed", e)
                if (isAuthOrConfig || attempt == 2) {
                    if (isAuthOrConfig) {
                        val diag = try {
                            probeAppCheckTokenStatus()
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (_: Exception) {
                            null
                        }
                        val detail = sanitize(e.message)
                        val hint = when {
                            diag != null && !diag.tokenAcquired -> "App Check token failed (${diag.detail})."
                            "404" in msg || "not found" in msg -> "Model ${SpeechTextNormalizer.GEMINI_TTS_MODEL} is unavailable on this Firebase project."
                            else -> "Verify Firebase AI Logic and App Check are configured."
                        }
                        throw IllegalStateException("Gemini TTS unavailable. $hint Detail: $detail", e)
                    }
                    throw IllegalStateException("Voice generation failed: ${sanitize(e.message)}", e)
                }
            }
        }
        if (lastError != null) {
            throw IllegalStateException("Voice generation failed: ${sanitize(lastError.message)}", lastError)
        }
    }

    /**
     * Plays raw 16-bit mono PCM audio with low latency using Android AudioTrack.
     * Supports clean pause/resume/stop without blocking the UI thread.
     */
    fun createAudioTrack(sampleRate: Int): AudioTrack {
        val safeRate = sampleRate.coerceIn(16000, 48000)
        val minBuf = AudioTrack.getMinBufferSize(
            safeRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(safeRate / 4)

        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            AudioAttributes.USAGE_ASSISTANT
                        } else {
                            AudioAttributes.USAGE_MEDIA
                        }
                    )
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(safeRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    /**
     * Strips RIFF/WAV header if present and extracts sample rate from MIME type or WAV header.
     */
    internal fun normalizePcmAudio(rawBytes: ByteArray, mimeType: String): SynthesizedAudioChunk {
        if (rawBytes.size >= 44 &&
            rawBytes[0] == 'R'.code.toByte() &&
            rawBytes[1] == 'I'.code.toByte() &&
            rawBytes[2] == 'F'.code.toByte() &&
            rawBytes[3] == 'F'.code.toByte() &&
            rawBytes[8] == 'W'.code.toByte() &&
            rawBytes[9] == 'A'.code.toByte() &&
            rawBytes[10] == 'V'.code.toByte() &&
            rawBytes[11] == 'E'.code.toByte()
        ) {
            val wavRate = ByteBuffer.wrap(rawBytes, 24, 4).order(ByteOrder.LITTLE_ENDIAN).int
            val pcm = rawBytes.copyOfRange(44, rawBytes.size)
            return SynthesizedAudioChunk(
                pcmBytes = pcm,
                sampleRate = if (wavRate in 8000..48000) wavRate else DEFAULT_SAMPLE_RATE,
                mimeType = mimeType
            )
        }
        val parsedRate = sampleRateRegex.find(mimeType)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return SynthesizedAudioChunk(
            pcmBytes = rawBytes,
            sampleRate = if (parsedRate != null && parsedRate in 8000..48000) parsedRate else DEFAULT_SAMPLE_RATE,
            mimeType = mimeType
        )
    }

    suspend fun writeChunkWithPauseSupport(
        track: AudioTrack,
        bytes: ByteArray,
        isPausedCheck: () -> Boolean,
        isCancelledCheck: () -> Boolean,
        replayBuffer: ByteArrayOutputStream?
    ) = withContext(Dispatchers.IO) {
        if (replayBuffer != null && replayBuffer.size() + bytes.size <= MAX_REPLAY_BYTES) {
            replayBuffer.write(bytes)
        }
        var offset = 0
        val sliceSize = 4096
        while (offset < bytes.size && !isCancelledCheck()) {
            while (isPausedCheck() && !isCancelledCheck()) {
                Thread.sleep(60L)
            }
            if (isCancelledCheck()) break
            val count = (bytes.size - offset).coerceAtMost(sliceSize)
            val written = track.write(bytes, offset, count)
            if (written <= 0) {
                break
            }
            offset += written
        }
    }

    private fun sanitize(raw: String?): String {
        if (raw.isNullOrBlank()) return "Unknown voice synthesis error."
        return raw
            .replace(Regex("[A-Za-z0-9\\-_]{32,}"), "[redacted]")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(200)
    }
}
