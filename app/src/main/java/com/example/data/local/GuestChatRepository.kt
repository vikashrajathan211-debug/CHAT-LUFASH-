package com.example.data.local

import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.MessageRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private const val LIST_SEPARATOR = "\u001F"

class GuestChatRepository(private val dao: ChatDao) {

    fun observeConversations(guestSessionId: String): Flow<List<Conversation>> =
        dao.observeConversations(guestSessionId).map { entities ->
            entities.map { it.toDomain() }
        }

    fun observeConversationCount(guestSessionId: String): Flow<Int> =
        dao.observeConversationCount(guestSessionId)

    fun observeMessages(conversationId: String): Flow<List<ChatMessage>> =
        dao.observeMessages(conversationId).map { entities ->
            entities.map { it.toDomain() }
        }

    suspend fun getConversationsWithMessages(guestSessionId: String): List<Pair<Conversation, List<ChatMessage>>> {
        val conversations = dao.getConversationsSnapshot(guestSessionId)
        return conversations.map { conv ->
            val messages = dao.getMessagesSnapshot(conv.id).map { it.toDomain() }
            conv.toDomain() to messages
        }
    }

    suspend fun createConversation(guestSessionId: String, conversation: Conversation) {
        dao.upsertConversation(
            GuestConversationEntity(
                id = conversation.id,
                guestSessionId = guestSessionId,
                title = conversation.title.take(160),
                lastMessagePreview = conversation.lastMessagePreview.take(300),
                pinned = conversation.pinned,
                createdAtMillis = conversation.createdAtMillis,
                updatedAtMillis = conversation.updatedAtMillis
            )
        )
    }

    suspend fun renameConversation(conversationId: String, newTitle: String) {
        dao.updateConversationTitle(
            conversationId = conversationId,
            title = newTitle.trim().take(160).ifBlank { "New Chat" },
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun setConversationPinned(conversationId: String, pinned: Boolean) {
        dao.updateConversationPinned(
            conversationId = conversationId,
            pinned = pinned,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun updateConversationPreview(conversationId: String, preview: String) {
        dao.updateConversationPreview(
            conversationId = conversationId,
            preview = preview.replace("\n", " ").trim().take(280),
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun deleteConversation(conversationId: String) {
        dao.deleteConversation(conversationId)
    }

    suspend fun deleteAllConversations(guestSessionId: String) {
        dao.deleteAllForSession(guestSessionId)
    }

    suspend fun saveMessage(message: ChatMessage) {
        dao.upsertMessage(
            GuestMessageEntity(
                id = message.id,
                conversationId = message.conversationId,
                role = message.role.value,
                content = message.content,
                attachmentNamesCsv = message.attachmentNames.joinToString(LIST_SEPARATOR),
                attachmentUrisCsv = message.attachmentUris.joinToString(LIST_SEPARATOR),
                modelName = message.modelName,
                createdAtMillis = message.createdAtMillis
            )
        )
    }

    suspend fun updateMessageContent(messageId: String, content: String, modelName: String?) {
        dao.updateMessageContent(messageId, content, modelName)
    }

    suspend fun deleteMessage(messageId: String) {
        dao.deleteMessage(messageId)
    }

    private fun GuestConversationEntity.toDomain() = Conversation(
        id = id,
        title = title,
        lastMessagePreview = lastMessagePreview,
        pinned = pinned,
        guestMigrated = false,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis
    )

    private fun GuestMessageEntity.toDomain() = ChatMessage(
        id = id,
        conversationId = conversationId,
        role = MessageRole.fromString(role),
        content = content,
        attachmentNames = attachmentNamesCsv.split(LIST_SEPARATOR).filter { it.isNotBlank() },
        attachmentUris = attachmentUrisCsv.split(LIST_SEPARATOR).filter { it.isNotBlank() },
        modelName = modelName,
        createdAtMillis = createdAtMillis
    )
}
