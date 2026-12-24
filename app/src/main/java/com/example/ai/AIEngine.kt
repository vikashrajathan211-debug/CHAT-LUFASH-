package com.example.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.example.BuildConfig
import com.example.data.remote.AppCheckTokenDiagnostic
import com.example.data.remote.probeAppCheckTokenStatus
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

private const val TAG = "FirebaseAIEngine"

interface AIEngine {
    val config: AiModelConfig

    fun isNetworkAvailable(): Boolean

    fun streamResponse(context: PreparedAiContext): Flow<AiStreamDelta>

    suspend fun generateText(
        systemInstruction: String,
        prompt: String,
        useUtilityModel: Boolean = false,
        maxOutputTokens: Int = 512
    ): String

    fun updateConfig(newConfig: AiModelConfig)
}

class FirebaseAIEngine(
    private val appContext: Context,
    initialConfig: AiModelConfig = AiModelConfig()
) : AIEngine {

    @Volatile
    private var _config: AiModelConfig = initialConfig

    override val config: AiModelConfig
        get() = _config

    override fun updateConfig(newConfig: AiModelConfig) {
        _config = newConfig
    }

    override fun isNetworkAvailable(): Boolean {
        return try {
            val cm = appContext.getSystemService(ConnectivityManager::class.java) ?: return true
            val network = cm.activeNetwork ?: return false
            val capabilities = cm.getNetworkCapabilities(network) ?: return false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (e: Exception) {
            Log.w(TAG, "Connectivity check failed; proceeding with network attempt", e)
            true
        }
    }

    private fun createModel(
        modelName: String,
        thinkingLevel: ThinkingLevel,
        systemInstruction: String?,
        maxOutputTokens: Int
    ): GenerativeModel {
        val sysContent: Content? = systemInstruction?.takeIf { it.isNotBlank() }?.let {
            content { text(it) }
        }
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                this.maxOutputTokens = maxOutputTokens
                thinkingConfig = thinkingConfig {
                    this.thinkingLevel = thinkingLevel
                }
            },
            systemInstruction = sysContent
        )
    }

    private fun buildCurrentUserContent(ctx: PreparedAiContext): Content {
        return content("user") {
            ctx.mediaPayload.images.forEach { img ->
                image(img.bitmap)
            }
            ctx.mediaPayload.documents.forEach { doc ->
                inlineData(doc.bytes, doc.mimeType)
            }
            val combinedText = buildString {
                if (ctx.mediaPayload.textSnippets.isNotEmpty()) {
                    append(ctx.mediaPayload.textSnippets.joinToString("\n\n"))
                    append("\n\n")
                }
                if (ctx.mediaPayload.warnings.isNotEmpty()) {
                    append("[Attachment notes: ")
                    append(ctx.mediaPayload.warnings.joinToString("; "))
                    append("]\n\n")
                }
                when {
                    ctx.userPrompt.isNotBlank() -> append(ctx.userPrompt)
                    ctx.mediaPayload.images.isNotEmpty() -> append("Please analyze the attached image(s) carefully.")
                    ctx.mediaPayload.documents.isNotEmpty() -> append("Please summarize and analyze the attached document(s).")
                    ctx.mediaPayload.textSnippets.isNotEmpty() -> append("Please analyze the attached file(s).")
                }
            }
            text(combinedText)
        }
    }

    override fun streamResponse(context: PreparedAiContext): Flow<AiStreamDelta> = flow {
        if (!isNetworkAvailable()) {
            throw AiBrainException(
                type = AiErrorType.OFFLINE,
                message = "No internet connection. Please reconnect and try again."
            )
        }

        val currentConfig = _config
        val selectedModel = context.modelName.ifBlank { currentConfig.primaryModelName }
        val selectedThinking = if (selectedModel == currentConfig.utilityModelName) {
            currentConfig.utilityThinkingLevel
        } else {
            currentConfig.primaryThinkingLevel
        }

        val fullSystemInstruction = buildString {
            append(context.systemInstruction.trim())
            if (!context.summaryContext.isNullOrBlank()) {
                append("\n\n[Earlier conversation summary]\n")
                append(context.summaryContext.trim())
            }
            if (!context.memoryContext.isNullOrBlank()) {
                append("\n\n[User-approved memory for ${context.mode.displayName}]\n")
                append(context.memoryContext.trim())
            }
        }

        val chatHistory = context.historyTurns.map { turn ->
            content(if (turn.isUser) "user" else "model") {
                text(turn.text)
            }
        }
        val userContent = buildCurrentUserContent(context)

        try {
            val model = createModel(
                modelName = selectedModel,
                thinkingLevel = selectedThinking,
                systemInstruction = fullSystemInstruction,
                maxOutputTokens = context.maxOutputTokens
            )
            val accumulated = StringBuilder()
            withTimeout(currentConfig.primaryTimeoutMs) {
                val chat = model.startChat(history = chatHistory)
                chat.sendMessageStream(userContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        emit(
                            AiStreamDelta(
                                deltaText = delta,
                                accumulatedText = accumulated.toString(),
                                modelName = selectedModel
                            )
                        )
                    }
                }
            }
            if (accumulated.isBlank()) {
                throw AiBrainException(
                    type = AiErrorType.EMPTY_RESPONSE,
                    message = "The AI model ($selectedModel) returned an empty response. Please try again."
                )
            }
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                throw AiBrainException(
                    type = AiErrorType.TIMEOUT,
                    message = "Request to $selectedModel timed out. Please check your connection and try again.",
                    cause = e
                )
            }
            throw e
        } catch (e: AiBrainException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI streaming failed on model=$selectedModel", e)
            val mapped = mapException(e, selectedModel)
            if (mapped.type == AiErrorType.APP_CHECK_OR_AUTH) {
                val diag = runAppCheckDiagnosticSafely()
                throw mapException(e, selectedModel, diag)
            }
            throw mapped
        }
    }

    override suspend fun generateText(
        systemInstruction: String,
        prompt: String,
        useUtilityModel: Boolean,
        maxOutputTokens: Int
    ): String {
        if (!isNetworkAvailable()) {
            throw AiBrainException(
                type = AiErrorType.OFFLINE,
                message = "No internet connection. Please reconnect and try again."
            )
        }
        val currentConfig = _config
        val modelName = if (useUtilityModel) currentConfig.utilityModelName else currentConfig.primaryModelName
        val thinkingLevel = if (useUtilityModel) currentConfig.utilityThinkingLevel else currentConfig.primaryThinkingLevel
        val timeoutMs = if (useUtilityModel) currentConfig.utilityTimeoutMs else currentConfig.primaryTimeoutMs

        return try {
            val model = createModel(
                modelName = modelName,
                thinkingLevel = thinkingLevel,
                systemInstruction = systemInstruction,
                maxOutputTokens = maxOutputTokens
            )
            val response = withTimeout(timeoutMs) {
                model.generateContent(prompt)
            }
            response.text?.trim().orEmpty().also {
                if (it.isBlank()) {
                    throw AiBrainException(
                        type = AiErrorType.EMPTY_RESPONSE,
                        message = "Model ($modelName) returned an empty response."
                    )
                }
            }
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                throw AiBrainException(
                    type = AiErrorType.TIMEOUT,
                    message = "Request timed out while contacting $modelName.",
                    cause = e
                )
            }
            throw e
        } catch (e: AiBrainException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "generateText failed on model=$modelName", e)
            val mapped = mapException(e, modelName)
            if (mapped.type == AiErrorType.APP_CHECK_OR_AUTH) {
                val diag = runAppCheckDiagnosticSafely()
                throw mapException(e, modelName, diag)
            }
            throw mapped
        }
    }

    private suspend fun runAppCheckDiagnosticSafely(): AppCheckTokenDiagnostic? {
        return try {
            probeAppCheckTokenStatus()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        fun mapException(
            e: Throwable,
            modelName: String,
            appCheckDiagnostic: AppCheckTokenDiagnostic? = null
        ): AiBrainException {
            if (e is AiBrainException) return e

            val msg = e.message.orEmpty()
            val lower = msg.lowercase()

            return when {
                e is UnknownHostException || e is SocketTimeoutException || e is IOException ||
                    "unable to resolve host" in lower || "failed to connect" in lower || "network is unreachable" in lower -> {
                    AiBrainException(
                        type = AiErrorType.OFFLINE,
                        message = "Unable to reach the AI service. Please check your internet connection.",
                        cause = e
                    )
                }
                e is RequestTimeoutException || e is TimeoutCancellationException || "deadline exceeded" in lower || "timed out" in lower -> {
                    AiBrainException(
                        type = AiErrorType.TIMEOUT,
                        message = "The request to $modelName timed out. Please try again.",
                        cause = e
                    )
                }
                e is QuotaExceededException || "429" in lower || "quota" in lower || "rate limit" in lower || "resource_exhausted" in lower || "resource exhausted" in lower -> {
                    AiBrainException(
                        type = AiErrorType.RATE_LIMITED,
                        message = "AI service rate limit or quota reached for $modelName. Please wait a moment and try again.",
                        cause = e
                    )
                }
                "app check" in lower || "403" in lower || "401" in lower || "permission denied" in lower || "api not enabled" in lower || "service_disabled" in lower || "attestation" in lower -> {
                    AiBrainException(
                        type = AiErrorType.APP_CHECK_OR_AUTH,
                        message = buildAuthDiagnosticMessage(e, msg, lower, appCheckDiagnostic),
                        cause = e
                    )
                }
                "404" in lower || ("not found" in lower && "model" in lower) || "is not supported" in lower || "unknown model" in lower -> {
                    AiBrainException(
                        type = AiErrorType.MODEL_UNAVAILABLE,
                        message = "The configured model \"$modelName\" is unavailable or not supported on this Firebase project. No substitute model was used.",
                        cause = e
                    )
                }
                "413" in lower || "context length" in lower || "token limit" in lower || "too many tokens" in lower || "payload too large" in lower -> {
                    AiBrainException(
                        type = AiErrorType.CONTEXT_TOO_LONG,
                        message = "This conversation or attachment exceeds the model context limit. Start a new chat or attach a smaller file.",
                        cause = e
                    )
                }
                e is ServerException || "503" in lower || "500" in lower || "504" in lower || "overloaded" in lower || "unavailable" in lower -> {
                    AiBrainException(
                        type = AiErrorType.SERVER_ERROR,
                        message = "The AI service ($modelName) is temporarily unavailable. Please try again shortly.",
                        cause = e
                    )
                }
                else -> {
                    AiBrainException(
                        type = AiErrorType.UNKNOWN,
                        message = msg.ifBlank { "AI generation failed on $modelName. Please try again." },
                        cause = e
                    )
                }
            }
        }

        private fun buildAuthDiagnosticMessage(
            e: Throwable,
            rawMessage: String,
            lowerMessage: String,
            diag: AppCheckTokenDiagnostic?
        ): String {
            val cleanCause = rawMessage
                .replace(Regex("[A-Za-z0-9\\-_]{32,}"), "[redacted]")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(180)
                .ifBlank { e::class.java.simpleName }

            val hint = when {
                "api not enabled" in lowerMessage || "service_disabled" in lowerMessage || "firebasevertexai" in lowerMessage ->
                    "Enable the Firebase AI Logic API in Firebase Console for this project."
                diag != null && !diag.isInitialized ->
                    "App Check failed to initialize (${diag.detail})."
                diag != null && !diag.tokenAcquired ->
                    if (BuildConfig.DEBUG) {
                        "Debug App Check token failed (${diag.detail}). Register this device's debug token in Firebase Console > App Check."
                    } else {
                        "Play Integrity App Check token failed (${diag.detail}). Register this release APK's SHA-256 and enable Play Integrity in Firebase Console > App Check."
                    }
                "app check" in lowerMessage || "attestation" in lowerMessage ->
                    if (BuildConfig.DEBUG) {
                        "Verify this device's App Check debug token is registered in Firebase Console."
                    } else {
                        "Verify Play Integrity and the release APK SHA-256 are registered in Firebase Console > App Check."
                    }
                else ->
                    "Verify Firebase AI Logic is enabled, google-services.json matches com.aistudio.chatlufash.kqvmnr, and App Check is configured."
            }

            return "Firebase AI Logic authorization / App Check failed. $hint Detail: $cleanCause"
        }
    }
}
