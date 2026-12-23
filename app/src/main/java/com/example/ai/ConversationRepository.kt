package com.example.ai

import com.example.data.local.GfChatRepository
import com.example.data.local.GuestChatRepository
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.UserSession
import com.example.data.remote.FirestoreChatRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Unified conversation storage facade maintaining strict isolation between:
 * - Normal Chat (Guest local Room DB `chat_lufash_guest.db` OR Authenticated Firestore)
 * - GF Mode (dedicated local Room DB `chat_lufash_gf.db`)
 */
class ConversationRepository(
    private val guestRepo: GuestChatRepository,
    private val firestoreRepo: FirestoreChatRepository,
    private val gfRepo: GfChatRepository
) {
    fun observeNormalConversations(session: UserSession): Flow<List<Conversation>> =
        when (session) {
            is UserSession.Guest -> guestRepo.observeConversations(session.guestSessionId)
            is UserSession.Authenticated -> firestoreRepo.observeConversations(session.uid)
            UserSession.Unauthenticated -> flowOf(emptyList())
        }

    fun observeNormalMessages(session: UserSession, conversationId: String?): Flow<List<ChatMessage>> {
        if (conversationId.isNullOrBlank()) return flowOf(emptyList())
        return when (session) {
            is UserSession.Guest -> guestRepo.observeMessages(conversationId)
            is UserSession.Authenticated -> firestoreRepo.observeMessages(session.uid, conversationId)
            UserSession.Unauthenticated -> flowOf(emptyList())
        }
    }

    suspend fun createNormalConversation(session: UserSession, conversation: Conversation) {
        when (session) {
            is UserSession.Guest -> guestRepo.createConversation(session.guestSessionId, conversation)
            is UserSession.Authenticated -> firestoreRepo.createConversation(conversation)
            UserSession.Unauthenticated -> Unit
        }
    }

    suspend fun saveNormalMessage(session: UserSession, message: ChatMessage) {
        when (session) {
            is UserSession.Guest -> guestRepo.saveMessage(message)
            is UserSession.Authenticated -> firestoreRepo.saveMessage(message)
            UserSession.Unauthenticated -> Unit
        }
    }

    suspend fun updateNormalPreview(session: UserSession, conversationId: String, preview: String) {
        when (session) {
            is UserSession.Guest -> guestRepo.updateConversationPreview(conversationId, preview)
            is UserSession.Authenticated -> firestoreRepo.updateConversationPreview(conversationId, preview)
            UserSession.Unauthenticated -> Unit
        }
    }

    suspend fun renameNormalConversation(session: UserSession, conversationId: String, title: String) {
        when (session) {
            is UserSession.Guest -> guestRepo.renameConversation(conversationId, title)
            is UserSession.Authenticated -> firestoreRepo.renameConversation(conversationId, title)
            UserSession.Unauthenticated -> Unit
        }
    }

    suspend fun setNormalPinned(session: UserSession, conversationId: String, pinned: Boolean) {
        when (session) {
            is UserSession.Guest -> guestRepo.setConversationPinned(conversationId, pinned)
            is UserSession.Authenticated -> firestoreRepo.setConversationPinned(conversationId, pinned)
            UserSession.Unauthenticated -> Unit
        }
    }

    suspend fun deleteNormalMessage(session: UserSession, conversationId: String, messageId: String) {
        when (session) {
            is UserSession.Guest -> guestRepo.deleteMessage(messageId)
            is UserSession.Authenticated -> firestoreRepo.deleteMessage(conversationId, messageId)
            UserSession.Unauthenticated -> Unit
        }
    }

    suspend fun deleteNormalConversation(session: UserSession, conversationId: String) {
        when (session) {
            is UserSession.Guest -> guestRepo.deleteConversation(conversationId)
            is UserSession.Authenticated -> firestoreRepo.deleteConversation(conversationId)
            UserSession.Unauthenticated -> Unit
        }
    }

    suspend fun deleteAllNormalConversations(session: UserSession) {
        when (session) {
            is UserSession.Guest -> guestRepo.deleteAllConversations(session.guestSessionId)
            is UserSession.Authenticated -> firestoreRepo.deleteAllConversations()
            UserSession.Unauthenticated -> Unit
        }
    }

    suspend fun getGuestConversationsSnapshot(guestSessionId: String): List<Pair<Conversation, List<ChatMessage>>> =
        guestRepo.getConversationsWithMessages(guestSessionId)

    suspend fun migrateGuestToCloud(guestSessionId: String): Result<Int> {
        val items = guestRepo.getConversationsWithMessages(guestSessionId)
        if (items.isEmpty()) return Result.success(0)
        val result = firestoreRepo.migrateGuestConversations(items)
        if (result.isSuccess) {
            guestRepo.deleteAllConversations(guestSessionId)
        }
        return result
    }

    // --- Strictly Isolated GF Mode Storage ---

    fun observeGfConversations(): Flow<List<Conversation>> = gfRepo.observeConversations()

    fun observeGfMessages(conversationId: String?): Flow<List<ChatMessage>> {
        if (conversationId.isNullOrBlank()) return flowOf(emptyList())
        return gfRepo.observeMessages(conversationId)
    }

    suspend fun createGfConversation(conversation: Conversation) {
        gfRepo.createConversation(conversation)
    }

    suspend fun saveGfMessage(message: ChatMessage) {
        gfRepo.saveMessage(message)
    }

    suspend fun updateGfPreview(conversationId: String, preview: String) {
        gfRepo.updateConversationPreview(conversationId, preview)
    }

    suspend fun renameGfConversation(conversationId: String, title: String) {
        gfRepo.renameConversation(conversationId, title)
    }

    suspend fun deleteGfMessage(messageId: String) {
        gfRepo.deleteMessage(messageId)
    }

    suspend fun deleteGfConversation(conversationId: String) {
        gfRepo.deleteConversation(conversationId)
    }

    suspend fun deleteAllGfConversations() {
        gfRepo.deleteAll()
    }
}
