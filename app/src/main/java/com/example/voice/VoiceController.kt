package com.example.voice

import android.content.Context
import android.content.Intent
import android.media.AudioTrack
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.UUID

private const val TAG = "VoiceController"

enum class VoiceEngineStatus(val label: String) {
    READY("Gemini TTS ready"),
    CONNECTING("Connecting to Gemini TTS…"),
    SPEAKING("Speaking"),
    PAUSED("Paused"),
    ERROR("Voice error")
}

data class VoiceUiState(
    val isListening: Boolean = false,
    val isSynthesizing: Boolean = false,
    val isSpeaking: Boolean = false,
    val isPaused: Boolean = false,
    val speakingMessageId: String? = null,
    val partialTranscript: String = "",
    val finalTranscript: String = "",
    val amplitude: Float = 0f,
    val isRecognitionAvailable: Boolean = true,
    val isTtsReady: Boolean = true,
    val engineLabel: String = VoiceEngineType.GEMINI_TTS.displayLabel,
    val engineStatus: VoiceEngineStatus = VoiceEngineStatus.READY,
    val activeLanguageCode: String = "en-IN",
    val activeEmotion: VoiceEmotion = VoiceEmotion.WARM_CARING,
    val canReplay: Boolean = false,
    val playbackProgress: Float = 0f,
    val error: String? = null
)

/**
 * Unified voice controller for CHAT LUFASH:
 * - Microphone input via Android SpeechRecognizer (Hindi/Hinglish/Indian English).
 * - Expressive Indian female voice output via Google Gemini TTS (`gemini-3.1-flash-tts-preview`)
 *   through Firebase AI Logic + App Check, streamed into low-latency AudioTrack PCM playback.
 * - Full Play / Pause / Resume / Stop / Replay controls with zero overlapping speech.
 */
class VoiceController(private val appContext: Context) {

    private val _state = MutableStateFlow(
        VoiceUiState(isRecognitionAvailable = SpeechRecognizer.isRecognitionAvailable(appContext))
    )
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val geminiVoiceEngine = GeminiExpressiveVoiceEngine(appContext)

    private var speechRecognizer: SpeechRecognizer? = null
    private var onFinalResultCallback: ((String) -> Unit)? = null

    private var playbackJob: Job? = null
    @Volatile
    private var activeTrack: AudioTrack? = null
    @Volatile
    private var pausedFlag: Boolean = false
    @Volatile
    private var activeSessionToken: String = ""

    // In-memory replay cache for the most recent reply (zero disk waste, instant replay)
    private var lastReplayPcm: ByteArray? = null
    private var lastReplaySampleRate: Int = 24000
    private var lastReplayMessageId: String? = null
    private var lastReplayLanguageCode: String = "en-IN"
    private var lastReplayEmotion: VoiceEmotion = VoiceEmotion.WARM_CARING

    fun startListening(languageName: String = "English", onFinalResult: (String) -> Unit) {
        stopSpeaking()
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _state.update {
                it.copy(
                    isRecognitionAvailable = false,
                    isListening = false,
                    error = "Speech recognition is not available on this device."
                )
            }
            return
        }

        onFinalResultCallback = onFinalResult
        _state.update {
            it.copy(
                isListening = true,
                partialTranscript = "",
                finalTranscript = "",
                error = null
            )
        }

        try {
            if (speechRecognizer == null) {
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                    setRecognitionListener(createListener())
                }
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeForLanguage(languageName).toLanguageTag())
            }
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "SpeechRecognizer startListening failed", e)
            _state.update {
                it.copy(
                    isListening = false,
                    amplitude = 0f,
                    error = e.localizedMessage ?: "Unable to start microphone."
                )
            }
        }
    }

    fun stopListening() {
        try {
            speechRecognizer?.stopListening()
        } catch (_: Exception) {
        }
        _state.update { it.copy(isListening = false, amplitude = 0f) }
    }

    fun cancelListening() {
        try {
            speechRecognizer?.cancel()
        } catch (_: Exception) {
        }
        _state.update { it.copy(isListening = false, partialTranscript = "", amplitude = 0f) }
    }

    /**
     * Speaks a response using Google Gemini TTS with the permanent Indian female voice identity.
     * Cancels any prior playback immediately to prevent overlapping audio.
     */
    fun speak(
        text: String,
        messageId: String? = null,
        languageName: String = "English",
        speechRate: Float = 1.0f
    ) {
        val prepared = SpeechTextNormalizer.prepareForSpeech(
            rawText = text,
            preferredLanguageSetting = languageName
        )
        if (prepared.chunks.isEmpty()) return

        stopSpeaking(preserveReplay = false)
        val sessionToken = UUID.randomUUID().toString()
        activeSessionToken = sessionToken
        pausedFlag = false

        _state.update {
            it.copy(
                isSynthesizing = true,
                isSpeaking = false,
                isPaused = false,
                speakingMessageId = messageId,
                engineStatus = VoiceEngineStatus.CONNECTING,
                activeLanguageCode = prepared.detectedLanguage.languageCode,
                activeEmotion = prepared.emotion,
                playbackProgress = 0f,
                error = null
            )
        }

        val replayOut = ByteArrayOutputStream()
        var chosenSampleRate = 24000
        var localTrack: AudioTrack? = null

        playbackJob = scope.launch {
            try {
                for ((index, chunk) in prepared.chunks.withIndex()) {
                    if (activeSessionToken != sessionToken) break

                    geminiVoiceEngine.streamSynthesizeChunk(
                        chunkText = chunk,
                        language = prepared.detectedLanguage,
                        emotion = prepared.emotion,
                        speechRate = speechRate.coerceIn(0.7f, 1.5f)
                    ) { audioChunk ->
                        if (activeSessionToken != sessionToken) return@streamSynthesizeChunk

                        if (localTrack == null) {
                            chosenSampleRate = audioChunk.sampleRate
                            localTrack = geminiVoiceEngine.createAudioTrack(chosenSampleRate).also { t ->
                                activeTrack = t
                                t.play()
                            }
                            _state.update { st ->
                                if (activeSessionToken == sessionToken) {
                                    st.copy(
                                        isSynthesizing = false,
                                        isSpeaking = !pausedFlag,
                                        isPaused = pausedFlag,
                                        engineStatus = if (pausedFlag) VoiceEngineStatus.PAUSED else VoiceEngineStatus.SPEAKING
                                    )
                                } else st
                            }
                        }

                        localTrack?.let { track ->
                            geminiVoiceEngine.writeChunkWithPauseSupport(
                                track = track,
                                bytes = audioChunk.pcmBytes,
                                isPausedCheck = { pausedFlag },
                                isCancelledCheck = { activeSessionToken != sessionToken },
                                replayBuffer = replayOut
                            )
                        }
                    }

                    if (activeSessionToken == sessionToken) {
                        val progress = (index + 1).toFloat() / prepared.chunks.size.toFloat()
                        _state.update { it.copy(playbackProgress = progress) }
                    }
                }

                if (activeSessionToken == sessionToken) {
                    val savedBytes = replayOut.toByteArray()
                    if (savedBytes.isNotEmpty()) {
                        lastReplayPcm = savedBytes
                        lastReplaySampleRate = chosenSampleRate
                        lastReplayMessageId = messageId
                        lastReplayLanguageCode = prepared.detectedLanguage.languageCode
                        lastReplayEmotion = prepared.emotion
                    }
                    _state.update {
                        it.copy(
                            isSynthesizing = false,
                            isSpeaking = false,
                            isPaused = false,
                            speakingMessageId = null,
                            engineStatus = VoiceEngineStatus.READY,
                            canReplay = savedBytes.isNotEmpty(),
                            playbackProgress = 1f
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini TTS playback failed", e)
                if (activeSessionToken == sessionToken) {
                    _state.update {
                        it.copy(
                            isSynthesizing = false,
                            isSpeaking = false,
                            isPaused = false,
                            speakingMessageId = null,
                            engineStatus = VoiceEngineStatus.ERROR,
                            error = e.message ?: "Gemini TTS playback failed."
                        )
                    }
                }
            } finally {
                releaseTrack(localTrack)
                if (activeTrack === localTrack) activeTrack = null
            }
        }
    }

    fun testVoice(languageName: String = "Hinglish", speechRate: Float = 1.0f) {
        val sample = SpeechTextNormalizer.TEST_SENTENCES[languageName]
            ?: SpeechTextNormalizer.TEST_SENTENCES.getValue("Hinglish")
        speak(
            text = sample,
            messageId = "voice_test_$languageName",
            languageName = languageName,
            speechRate = speechRate
        )
    }

    fun replayLast() {
        val bytes = lastReplayPcm ?: return
        if (bytes.isEmpty()) return

        stopSpeaking(preserveReplay = true)
        val sessionToken = UUID.randomUUID().toString()
        activeSessionToken = sessionToken
        pausedFlag = false

        _state.update {
            it.copy(
                isSynthesizing = false,
                isSpeaking = true,
                isPaused = false,
                speakingMessageId = lastReplayMessageId,
                activeLanguageCode = lastReplayLanguageCode,
                activeEmotion = lastReplayEmotion,
                engineStatus = VoiceEngineStatus.SPEAKING,
                playbackProgress = 0f,
                error = null
            )
        }

        var localTrack: AudioTrack? = null
        playbackJob = scope.launch {
            try {
                localTrack = geminiVoiceEngine.createAudioTrack(lastReplaySampleRate).also { t ->
                    activeTrack = t
                    t.play()
                }
                geminiVoiceEngine.writeChunkWithPauseSupport(
                    track = localTrack!!,
                    bytes = bytes,
                    isPausedCheck = { pausedFlag },
                    isCancelledCheck = { activeSessionToken != sessionToken },
                    replayBuffer = null
                )
                if (activeSessionToken == sessionToken) {
                    _state.update {
                        it.copy(
                            isSpeaking = false,
                            isPaused = false,
                            speakingMessageId = null,
                            engineStatus = VoiceEngineStatus.READY,
                            playbackProgress = 1f
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (activeSessionToken == sessionToken) {
                    _state.update {
                        it.copy(
                            isSpeaking = false,
                            isPaused = false,
                            speakingMessageId = null,
                            engineStatus = VoiceEngineStatus.ERROR,
                            error = e.message ?: "Replay failed."
                        )
                    }
                }
            } finally {
                releaseTrack(localTrack)
                if (activeTrack === localTrack) activeTrack = null
            }
        }
    }

    fun pauseSpeaking() {
        if (!_state.value.isSpeaking || _state.value.isPaused) return
        pausedFlag = true
        try {
            activeTrack?.pause()
        } catch (_: Exception) {
        }
        _state.update {
            it.copy(
                isSpeaking = false,
                isPaused = true,
                engineStatus = VoiceEngineStatus.PAUSED
            )
        }
    }

    fun resumeSpeaking() {
        if (!_state.value.isPaused) return
        pausedFlag = false
        try {
            activeTrack?.play()
        } catch (_: Exception) {
        }
        _state.update {
            it.copy(
                isSpeaking = true,
                isPaused = false,
                engineStatus = VoiceEngineStatus.SPEAKING,
                error = null
            )
        }
    }

    fun stopSpeaking(preserveReplay: Boolean = true) {
        activeSessionToken = ""
        pausedFlag = false
        playbackJob?.cancel()
        playbackJob = null
        releaseTrack(activeTrack)
        activeTrack = null
        if (!preserveReplay) {
            lastReplayPcm = null
        }
        _state.update {
            it.copy(
                isSynthesizing = false,
                isSpeaking = false,
                isPaused = false,
                speakingMessageId = null,
                engineStatus = VoiceEngineStatus.READY,
                canReplay = preserveReplay && (lastReplayPcm?.isNotEmpty() == true),
                playbackProgress = 0f
            )
        }
    }

    fun clearError() {
        _state.update {
            it.copy(
                error = null,
                engineStatus = if (it.isSpeaking) VoiceEngineStatus.SPEAKING else VoiceEngineStatus.READY
            )
        }
    }

    fun release() {
        stopSpeaking(preserveReplay = false)
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
        scope.cancel()
    }

    private fun releaseTrack(track: AudioTrack?) {
        if (track == null) return
        try {
            track.pause()
            track.flush()
            track.stop()
            track.release()
        } catch (_: Exception) {
        }
    }

    private fun createListener() = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            _state.update { it.copy(isListening = true, error = null) }
        }

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            _state.update { it.copy(amplitude = normalized) }
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            _state.update { it.copy(isListening = false, amplitude = 0f) }
        }

        override fun onError(error: Int) {
            val msg = when (error) {
                SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
                SpeechRecognizer.ERROR_CLIENT -> null
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during voice recognition."
                SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Tap mic to try again."
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Voice recognizer is busy. Please retry."
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected."
                else -> "Voice recognition failed."
            }
            _state.update { it.copy(isListening = false, amplitude = 0f, error = msg) }
        }

        override fun onResults(results: Bundle?) {
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            _state.update {
                it.copy(
                    isListening = false,
                    amplitude = 0f,
                    finalTranscript = text,
                    partialTranscript = text,
                    error = if (text.isBlank()) "Didn't catch that." else null
                )
            }
            if (text.isNotBlank()) {
                onFinalResultCallback?.invoke(text)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            if (partial.isNotBlank()) {
                _state.update { it.copy(partialTranscript = partial) }
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    internal fun localeForLanguage(languageName: String): Locale = when (languageName) {
        "Spanish" -> Locale.forLanguageTag("es-ES")
        "French" -> Locale.FRENCH
        "German" -> Locale.GERMAN
        "Hindi" -> Locale.forLanguageTag("hi-IN")
        "Hinglish" -> Locale.forLanguageTag("en-IN")
        "Japanese" -> Locale.JAPANESE
        "Portuguese" -> Locale.forLanguageTag("pt-BR")
        "Arabic" -> Locale.forLanguageTag("ar-SA")
        else -> Locale.forLanguageTag("en-IN")
    }
}
