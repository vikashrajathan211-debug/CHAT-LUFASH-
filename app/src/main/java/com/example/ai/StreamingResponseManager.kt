package com.example.ai

import android.util.Log
import com.example.data.model.AppSettings
import com.example.data.model.GfProfile
import com.example.data.model.PromptTool
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

private const val TAG = "StreamingResponseMgr"

/**
 * Manages real-time streaming response generation as a cold Kotlin Flow<StreamEvent>.
 * Handles network loss, quota/rate limits, model unavailability, empty replies,
 * context-length errors, unsupported files, and cooperative stop/cancellation cleanly.
 */
class StreamingResponseManager(
    private val aiEngine: AIEngine,
    private val contextManager: ContextManager,
    private val sessionManager: UserSessionManager
) {
    fun executeStream(
        input: EngineContextInput,
        settings: AppSettings,
        activeTool: PromptTool?,
        memoryEnabled: Boolean,
        isGuest: Boolean,
        gfProfile: GfProfile? = null,
        gfAdultConfirmed: Boolean = false
    ): Flow<StreamEvent> = flow {
        val modelName = aiEngine.config.primaryModelName
        emit(StreamEvent.Started(modelName))

        // Enforce local rate limits transparently before making a model call
        val limitCheck = sessionManager.checkAndConsumeQuota(isGuest = isGuest, config = aiEngine.config)
        if (!limitCheck.allowed) {
            emit(
                StreamEvent.Error(
                    errorType = AiErrorType.LOCAL_QUOTA_EXCEEDED,
                    message = limitCheck.errorMessage ?: "Usage limit reached. Please wait and try again later."
                )
            )
            return@flow
        }

        // Fail fast when offline rather than returning fake/cached AI text
        if (!aiEngine.isNetworkAvailable()) {
            emit(
                StreamEvent.Error(
                    errorType = AiErrorType.OFFLINE,
                    message = "No internet connection. Please reconnect and try again."
                )
            )
            return@flow
        }

        var accumulated = ""
        try {
            val prepared = contextManager.prepareContext(
                input = input,
                settings = settings,
                activeTool = activeTool,
                memoryEnabled = memoryEnabled,
                gfProfile = gfProfile,
                gfAdultConfirmed = gfAdultConfirmed
            )

            aiEngine.streamResponse(prepared).collect { delta ->
                accumulated = delta.accumulatedText
                emit(
                    StreamEvent.Delta(
                        deltaText = delta.deltaText,
                        accumulatedText = accumulated,
                        modelName = delta.modelName
                    )
                )
            }

            if (accumulated.isBlank()) {
                emit(
                    StreamEvent.Error(
                        errorType = AiErrorType.EMPTY_RESPONSE,
                        message = "The AI returned an empty response. Please try again."
                    )
                )
            } else {
                emit(StreamEvent.Completed(fullText = accumulated, modelName = modelName))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Stream timed out", e)
            emit(
                StreamEvent.Error(
                    errorType = AiErrorType.TIMEOUT,
                    message = "Request timed out. Please check your connection and try again.",
                    cause = e
                )
            )
        } catch (e: CancellationException) {
            if (accumulated.isNotBlank()) {
                emit(StreamEvent.Stopped(partialText = accumulated, modelName = modelName))
            }
            throw e
        } catch (e: AiBrainException) {
            Log.e(TAG, "AI Brain error (${e.type}): ${e.message}", e)
            emit(StreamEvent.Error(errorType = e.type, message = e.message, cause = e))
        } catch (e: Exception) {
            val mapped = FirebaseAIEngine.mapException(e, modelName)
            Log.e(TAG, "Unexpected stream error (${mapped.type}): ${mapped.message}", e)
            emit(StreamEvent.Error(errorType = mapped.type, message = mapped.message, cause = e))
        }
    }

    suspend fun generateConversationTitle(firstUserPrompt: String): String {
        val trimmed = firstUserPrompt.trim().replace("\n", " ")
        if (trimmed.isBlank()) return "New Chat"
        return try {
            val raw = aiEngine.generateText(
                systemInstruction = "Return only a concise 2 to 5 word title with no quotes or trailing punctuation.",
                prompt = "Summarize this prompt into a short chat title:\n\n$trimmed",
                useUtilityModel = true,
                maxOutputTokens = 48
            )
            raw.removePrefix("\"").removeSuffix("\"").replace("\n", " ").take(60)
                .ifBlank { fallbackTitle(trimmed) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Title generation fallback used: ${e.message}")
            fallbackTitle(trimmed)
        }
    }

    private fun fallbackTitle(prompt: String): String {
        return prompt.split(" ").filter { it.isNotBlank() }.take(5).joinToString(" ")
            .take(50).ifBlank { "New Chat" }
    }
}
