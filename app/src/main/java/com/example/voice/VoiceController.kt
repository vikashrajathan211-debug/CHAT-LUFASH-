package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import java.util.UUID

private const val TAG = "VoiceController"

data class VoiceUiState(
    val isListening: Boolean = false,
    val isSpeaking: Boolean = false,
    val isPaused: Boolean = false,
    val speakingMessageId: String? = null,
    val partialTranscript: String = "",
    val finalTranscript: String = "",
    val amplitude: Float = 0f,
    val isRecognitionAvailable: Boolean = true,
    val isTtsReady: Boolean = false,
    val error: String? = null
)

class VoiceController(private val appContext: Context) {

    private val _state = MutableStateFlow(
        VoiceUiState(isRecognitionAvailable = SpeechRecognizer.isRecognitionAvailable(appContext))
    )
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var onFinalResultCallback: ((String) -> Unit)? = null

    private var currentChunks: List<String> = emptyList()
    private var currentChunkIndex: Int = 0
    private var currentSpeakingMessageId: String? = null
    private var currentSpeakingLanguage: String = "English"
    private var currentSpeechRate: Float = 1.0f
    private var activeSessionToken: String = ""

    init {
        initTts()
    }

    private fun initTts() {
        try {
            textToSpeech = TextToSpeech(appContext) { status ->
                val ready = status == TextToSpeech.SUCCESS
                if (ready) {
                    textToSpeech?.language = Locale.getDefault()
                    textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _state.update { it.copy(isSpeaking = true, isPaused = false, error = null) }
                        }

                        override fun onDone(utteranceId: String?) {
                            if (utteranceId == null || activeSessionToken.isEmpty() || !utteranceId.startsWith(activeSessionToken)) return
                            val idx = utteranceId.substringAfterLast('_').toIntOrNull()
                            if (idx != null && idx + 1 < currentChunks.size && !_state.value.isPaused) {
                                currentChunkIndex = idx + 1
                                speakChunk(currentChunkIndex)
                            } else if (!_state.value.isPaused) {
                                currentChunks = emptyList()
                                currentChunkIndex = 0
                                currentSpeakingMessageId = null
                                _state.update { it.copy(isSpeaking = false, isPaused = false, speakingMessageId = null) }
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            if (activeSessionToken.isEmpty() || utteranceId == null || !utteranceId.startsWith(activeSessionToken)) return
                            if (!_state.value.isPaused) {
                                _state.update { it.copy(isSpeaking = false, isPaused = false, speakingMessageId = null) }
                            }
                        }

                        override fun onStop(utteranceId: String?, interrupted: Boolean) {
                            if (!_state.value.isPaused) {
                                _state.update { it.copy(isSpeaking = false, speakingMessageId = null) }
                            }
                        }
                    })
                }
                _state.update { it.copy(isTtsReady = ready) }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize TextToSpeech", e)
            _state.update { it.copy(isTtsReady = false) }
        }
    }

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

    fun speak(
        text: String,
        messageId: String? = null,
        languageName: String = "English",
        speechRate: Float = 1.0f
    ) {
        val cleaned = stripMarkdownForSpeech(text)
        if (cleaned.isBlank()) return
        if (textToSpeech == null) {
            _state.update { it.copy(error = "Voice playback is not ready yet.") }
            return
        }
        currentChunks = splitIntoSpeechChunks(cleaned.take(3900))
        currentChunkIndex = 0
        currentSpeakingMessageId = messageId
        currentSpeakingLanguage = languageName
        currentSpeechRate = speechRate.coerceIn(0.6f, 1.8f)
        activeSessionToken = UUID.randomUUID().toString()
        _state.update { it.copy(isSpeaking = true, isPaused = false, speakingMessageId = messageId, error = null) }
        speakChunk(0)
    }

    private fun speakChunk(index: Int) {
        val tts = textToSpeech ?: return
        val chunk = currentChunks.getOrNull(index) ?: return
        try {
            tts.language = localeForLanguage(currentSpeakingLanguage)
            tts.setSpeechRate(currentSpeechRate)
            val utteranceId = "${activeSessionToken}_$index"
            tts.speak(chunk, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        } catch (e: Exception) {
            Log.e(TAG, "TTS speak failed", e)
            _state.update {
                it.copy(
                    isSpeaking = false,
                    isPaused = false,
                    speakingMessageId = null,
                    error = e.localizedMessage ?: "Voice playback failed."
                )
            }
        }
    }

    fun pauseSpeaking() {
        if (!_state.value.isSpeaking || _state.value.isPaused) return
        _state.update { it.copy(isSpeaking = false, isPaused = true) }
        try {
            textToSpeech?.stop()
        } catch (_: Exception) {
        }
    }

    fun resumeSpeaking() {
        if (!_state.value.isPaused || currentChunks.isEmpty()) return
        _state.update {
            it.copy(
                isSpeaking = true,
                isPaused = false,
                speakingMessageId = currentSpeakingMessageId,
                error = null
            )
        }
        speakChunk(currentChunkIndex.coerceIn(0, currentChunks.lastIndex))
    }

    fun stopSpeaking() {
        currentChunks = emptyList()
        currentChunkIndex = 0
        currentSpeakingMessageId = null
        activeSessionToken = ""
        try {
            textToSpeech?.stop()
        } catch (_: Exception) {
        }
        _state.update { it.copy(isSpeaking = false, isPaused = false, speakingMessageId = null) }
    }

    private fun splitIntoSpeechChunks(text: String): List<String> {
        val parts = text.split(Regex("(?<=[.!?।\\n])\\s+")).map { it.trim() }.filter { it.isNotBlank() }
        return if (parts.isEmpty()) listOf(text) else parts
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    fun release() {
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
        try {
            textToSpeech?.stop()
            textToSpeech?.shutdown()
        } catch (_: Exception) {
        }
        textToSpeech = null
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
        "Spanish" -> Locale("es", "ES")
        "French" -> Locale.FRENCH
        "German" -> Locale.GERMAN
        "Hindi" -> Locale("hi", "IN")
        "Hinglish" -> Locale("en", "IN")
        "Japanese" -> Locale.JAPANESE
        "Portuguese" -> Locale("pt", "BR")
        "Arabic" -> Locale("ar", "SA")
        else -> Locale.US
    }

    private fun stripMarkdownForSpeech(raw: String): String {
        return raw
            .replace(Regex("```[\\s\\S]*?```"), " Code block omitted. ")
            .replace(Regex("`([^`]+)`"), "$1")
            .replace(Regex("\\*\\*|__|~~"), "")
            .replace(Regex("\\*|_"), "")
            .replace(Regex("^#+\\s*", RegexOption.MULTILINE), "")
            .replace(Regex("\\[([^]]+)]\\([^)]+\\)"), "$1")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
