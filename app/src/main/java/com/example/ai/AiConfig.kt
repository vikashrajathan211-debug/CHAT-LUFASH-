package com.example.ai

import android.graphics.Bitmap
import com.example.data.model.AttachmentItem
import com.example.data.model.ChatMessage
import com.google.firebase.ai.type.ThinkingLevel

enum class AiMode(val storageKey: String, val displayName: String) {
    NORMAL("normal", "Normal Chat"),
    GF("gf", "GF Mode")
}

/**
 * Centralized, replaceable configuration for the Chat Lufash AI Brain Engine.
 * Change model IDs, thinking levels, timeouts, context budgets, or rate limits here
 * without rewriting the chat engines or ViewModel.
 */
data class AiModelConfig(
    val primaryModelName: String = DEFAULT_PRIMARY_MODEL,
    val primaryThinkingLevel: ThinkingLevel = ThinkingLevel.LOW,
    val utilityModelName: String = DEFAULT_UTILITY_MODEL,
    val utilityThinkingLevel: ThinkingLevel = ThinkingLevel.MINIMAL,
    val allowFallbackOnTransientError: Boolean = false,
    val primaryTimeoutMs: Long = 30_000L,
    val utilityTimeoutMs: Long = 15_000L,
    val maxRecentMessages: Int = 20,
    val maxHistoryChars: Int = 24_000,
    val summarizeThresholdMessages: Int = 14,
    val maxMemoryEntriesInContext: Int = 12,
    val maxMemoryCharsInContext: Int = 2_400,
    val maxOutputTokens: Int = 4_096,
    val guestHourlyLimit: Int = 30,
    val guestDailyLimit: Int = 120,
    val registeredHourlyLimit: Int = 60,
    val registeredDailyLimit: Int = 300
) {
    companion object {
        const val DEFAULT_PRIMARY_MODEL = "gemini-4-hydrogen"
        const val DEFAULT_UTILITY_MODEL = "gemini-3.5-flash-lite"
    }
}

enum class AiErrorType {
    OFFLINE,
    MODEL_UNAVAILABLE,
    APP_CHECK_OR_AUTH,
    RATE_LIMITED,
    LOCAL_QUOTA_EXCEEDED,
    TIMEOUT,
    CONTEXT_TOO_LONG,
    UNSUPPORTED_FILE,
    EMPTY_RESPONSE,
    SERVER_ERROR,
    UNKNOWN
}

class AiBrainException(
    val type: AiErrorType,
    override val message: String,
    cause: Throwable? = null
) : Exception(message, cause)

data class MediaPayload(
    val images: List<DecodedImagePayload> = emptyList(),
    val documents: List<DocumentPayload> = emptyList(),
    val textSnippets: List<String> = emptyList(),
    val warnings: List<String> = emptyList()
)

data class DecodedImagePayload(
    val name: String,
    val bitmap: Bitmap,
    val mimeType: String
)

data class DocumentPayload(
    val name: String,
    val bytes: ByteArray,
    val mimeType: String
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DocumentPayload) return false
        return name == other.name && mimeType == other.mimeType && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var result = name.hashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + bytes.contentHashCode()
        return result
    }
}

data class AiConversationTurn(
    val isUser: Boolean,
    val text: String
)

data class PreparedAiContext(
    val mode: AiMode,
    val ownerId: String,
    val conversationId: String,
    val systemInstruction: String,
    val summaryContext: String?,
    val memoryContext: String?,
    val historyTurns: List<AiConversationTurn>,
    val userPrompt: String,
    val attachments: List<AttachmentItem>,
    val mediaPayload: MediaPayload,
    val modelName: String,
    val maxOutputTokens: Int,
    val isContinuation: Boolean = false
)

data class AiStreamDelta(
    val deltaText: String,
    val accumulatedText: String,
    val modelName: String
)

sealed interface StreamEvent {
    data class Started(val modelName: String) : StreamEvent
    data class Delta(val deltaText: String, val accumulatedText: String, val modelName: String) : StreamEvent
    data class Completed(val fullText: String, val modelName: String) : StreamEvent
    data class Stopped(val partialText: String, val modelName: String) : StreamEvent
    data class Error(val errorType: AiErrorType, val message: String, val cause: Throwable? = null) : StreamEvent
}

data class MemoryEntry(
    val id: String,
    val mode: AiMode,
    val ownerId: String,
    val category: String,
    val key: String,
    val value: String,
    val approvedByUser: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class ConversationSummary(
    val conversationId: String,
    val mode: AiMode,
    val ownerId: String,
    val summaryText: String,
    val summarizedMessageCount: Int,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class UsageSnapshot(
    val hourlyUsed: Int,
    val hourlyLimit: Int,
    val dailyUsed: Int,
    val dailyLimit: Int
) {
    val hourlyRemaining: Int get() = (hourlyLimit - hourlyUsed).coerceAtLeast(0)
    val dailyRemaining: Int get() = (dailyLimit - dailyUsed).coerceAtLeast(0)
}

data class EngineContextInput(
    val mode: AiMode,
    val ownerId: String,
    val conversationId: String,
    val historyMessages: List<ChatMessage>,
    val userPrompt: String,
    val attachments: List<AttachmentItem>,
    val isContinuation: Boolean = false
)
