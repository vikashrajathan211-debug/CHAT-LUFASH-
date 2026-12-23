package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ThemeMode {
    DARK,
    LIGHT,
    SYSTEM;

    companion object {
        fun fromString(raw: String?): ThemeMode =
            entries.firstOrNull { it.name == raw } ?: DARK
    }
}

enum class ResponseStyle(val label: String, val instruction: String) {
    BALANCED("Balanced", "Provide clear, helpful, well-structured answers."),
    CONCISE("Concise", "Be brief and direct. Prioritize key points over lengthy explanation."),
    DETAILED("Detailed", "Give thorough explanations with context, examples, and nuance."),
    TECHNICAL("Technical", "Use precise technical terminology and include clean code examples where helpful.");

    companion object {
        fun fromString(raw: String?): ResponseStyle =
            entries.firstOrNull { it.name == raw } ?: BALANCED
    }
}

enum class PromptTool(val id: String, val title: String, val description: String, val systemHint: String) {
    DEEP_RESEARCH(
        id = "deep_research",
        title = "Deep Research",
        description = "Thorough multi-angle analysis with structured takeaways",
        systemHint = "Approach this prompt with deep analytical rigor: break down key assumptions, compare trade-offs, verify logic step-by-step, and end with clear actionable conclusions."
    ),
    CODE_MODE(
        id = "code_mode",
        title = "Code Mode",
        description = "Clean, idiomatic production code with explanations",
        systemHint = "Prioritize clean, idiomatic, production-ready code blocks with language tags, brief architectural rationale, and edge-case notes."
    ),
    STEP_BY_STEP(
        id = "step_by_step",
        title = "Step-by-Step",
        description = "Guided reasoning broken into numbered steps",
        systemHint = "Explain your reasoning sequentially using clear numbered steps so the user can follow every stage easily."
    ),
    CONCISE_MODE(
        id = "concise_mode",
        title = "Concise Mode",
        description = "Short, high-signal answers without fluff",
        systemHint = "Respond as concisely as possible using tight bullet points or a few crisp sentences."
    )
}

enum class MessageRole(val value: String) {
    USER("user"),
    ASSISTANT("assistant");

    companion object {
        fun fromString(raw: String?): MessageRole =
            entries.firstOrNull { it.value == raw || it.name.equals(raw, ignoreCase = true) } ?: USER
    }
}

enum class AttachmentType {
    IMAGE,
    FILE
}

data class AttachmentItem(
    val id: String,
    val uriString: String,
    val name: String,
    val mimeType: String,
    val type: AttachmentType,
    val sizeBytes: Long = 0L
)

data class Conversation(
    val id: String,
    val title: String,
    val lastMessagePreview: String = "",
    val pinned: Boolean = false,
    val guestMigrated: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class ChatMessage(
    val id: String,
    val conversationId: String,
    val role: MessageRole,
    val content: String,
    val attachmentNames: List<String> = emptyList(),
    val attachmentUris: List<String> = emptyList(),
    val modelName: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val isStreaming: Boolean = false,
    val isError: Boolean = false
)

sealed interface UserSession {
    data object Unauthenticated : UserSession
    data class Guest(val guestSessionId: String) : UserSession
    data class Authenticated(
        val uid: String,
        val displayName: String,
        val email: String?,
        val photoUrl: String?
    ) : UserSession
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val language: String = "English",
    val personalization: String = "",
    val responseStyle: ResponseStyle = ResponseStyle.BALANCED,
    val chatHistoryEnabled: Boolean = true,
    val voiceAutoSpeak: Boolean = true,
    val speechRate: Float = 1.0f
)

data class GfProfile(
    val name: String,
    val userNickname: String,
    val photoPath: String
)

enum class ConversationTimeGroup(val title: String) {
    PINNED("Pinned"),
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    PREVIOUS_7_DAYS("Previous 7 days"),
    PREVIOUS_30_DAYS("Previous 30 days"),
    OLDER("Older")
}

// --- Firestore DTOs (Strictly aligned with firestore.rules & firebase-blueprint.json) ---

@Keep
@IgnoreExtraProperties
data class FirestoreUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val personalization: String? = null,
    val language: String = "English",
    val themeMode: String = "DARK",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreConversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "New Chat",
    val lastMessagePreview: String? = null,
    val pinned: Boolean = false,
    val guestMigrated: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val conversationId: String = "",
    val role: String = "user",
    val content: String = "",
    val attachmentNames: List<String> = emptyList(),
    val modelName: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)
