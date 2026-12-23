package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query("SELECT * FROM guest_conversations WHERE guestSessionId = :sessionId ORDER BY pinned DESC, updatedAtMillis DESC")
    fun observeConversations(sessionId: String): Flow<List<GuestConversationEntity>>

    @Query("SELECT * FROM guest_conversations WHERE guestSessionId = :sessionId ORDER BY updatedAtMillis DESC")
    suspend fun getConversationsSnapshot(sessionId: String): List<GuestConversationEntity>

    @Query("SELECT COUNT(*) FROM guest_conversations WHERE guestSessionId = :sessionId")
    fun observeConversationCount(sessionId: String): Flow<Int>

    @Query("SELECT * FROM guest_conversations WHERE id = :conversationId LIMIT 1")
    suspend fun getConversationById(conversationId: String): GuestConversationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(conversation: GuestConversationEntity)

    @Query("UPDATE guest_conversations SET title = :title, updatedAtMillis = :updatedAt WHERE id = :conversationId")
    suspend fun updateConversationTitle(conversationId: String, title: String, updatedAt: Long)

    @Query("UPDATE guest_conversations SET pinned = :pinned, updatedAtMillis = :updatedAt WHERE id = :conversationId")
    suspend fun updateConversationPinned(conversationId: String, pinned: Boolean, updatedAt: Long)

    @Query("UPDATE guest_conversations SET lastMessagePreview = :preview, updatedAtMillis = :updatedAt WHERE id = :conversationId")
    suspend fun updateConversationPreview(conversationId: String, preview: String, updatedAt: Long)

    @Query("DELETE FROM guest_conversations WHERE id = :conversationId")
    suspend fun deleteConversation(conversationId: String)

    @Query("DELETE FROM guest_conversations WHERE guestSessionId = :sessionId")
    suspend fun deleteAllForSession(sessionId: String)

    @Query("SELECT * FROM guest_messages WHERE conversationId = :conversationId ORDER BY createdAtMillis ASC")
    fun observeMessages(conversationId: String): Flow<List<GuestMessageEntity>>

    @Query("SELECT * FROM guest_messages WHERE conversationId = :conversationId ORDER BY createdAtMillis ASC")
    suspend fun getMessagesSnapshot(conversationId: String): List<GuestMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: GuestMessageEntity)

    @Query("UPDATE guest_messages SET content = :content, modelName = :modelName WHERE id = :messageId")
    suspend fun updateMessageContent(messageId: String, content: String, modelName: String?)

    @Query("DELETE FROM guest_messages WHERE id = :messageId")
    suspend fun deleteMessage(messageId: String)
}
