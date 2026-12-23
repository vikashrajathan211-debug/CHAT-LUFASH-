package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.MessageRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private const val GF_LIST_SEPARATOR = "\u001F"

@Entity(
    tableName = "gf_conversations",
    indices = [Index(value = ["updatedAtMillis"])]
)
data class GfConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val lastMessagePreview: String = "",
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Entity(
    tableName = "gf_messages",
    foreignKeys = [
        ForeignKey(
            entity = GfConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["conversationId", "createdAtMillis"])]
)
data class GfMessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val role: String,
    val content: String,
    val attachmentNamesCsv: String = "",
    val attachmentUrisCsv: String = "",
    val modelName: String? = null,
    val createdAtMillis: Long
)

@Dao
interface GfChatDao {
    @Query("SELECT * FROM gf_conversations ORDER BY updatedAtMillis DESC")
    fun observeConversations(): Flow<List<GfConversationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(conversation: GfConversationEntity)

    @Query("UPDATE gf_conversations SET title = :title, updatedAtMillis = :updatedAt WHERE id = :conversationId")
    suspend fun updateConversationTitle(conversationId: String, title: String, updatedAt: Long)

    @Query("UPDATE gf_conversations SET lastMessagePreview = :preview, updatedAtMillis = :updatedAt WHERE id = :conversationId")
    suspend fun updateConversationPreview(conversationId: String, preview: String, updatedAt: Long)

    @Query("DELETE FROM gf_conversations WHERE id = :conversationId")
    suspend fun deleteConversation(conversationId: String)

    @Query("DELETE FROM gf_conversations")
    suspend fun deleteAllConversations()

    @Query("SELECT * FROM gf_messages WHERE conversationId = :conversationId ORDER BY createdAtMillis ASC")
    fun observeMessages(conversationId: String): Flow<List<GfMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: GfMessageEntity)

    @Query("DELETE FROM gf_messages WHERE id = :messageId")
    suspend fun deleteMessage(messageId: String)
}

@Database(
    entities = [GfConversationEntity::class, GfMessageEntity::class],
    version = 1,
    exportSchema = false
)
abstract class GfChatDatabase : RoomDatabase() {
    abstract fun gfChatDao(): GfChatDao

    companion object {
        @Volatile
        private var INSTANCE: GfChatDatabase? = null

        fun getInstance(context: Context): GfChatDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    GfChatDatabase::class.java,
                    "chat_lufash_gf.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class GfChatRepository(private val dao: GfChatDao) {

    fun observeConversations(): Flow<List<Conversation>> =
        dao.observeConversations().map { list ->
            list.map {
                Conversation(
                    id = it.id,
                    title = it.title,
                    lastMessagePreview = it.lastMessagePreview,
                    pinned = false,
                    guestMigrated = false,
                    createdAtMillis = it.createdAtMillis,
                    updatedAtMillis = it.updatedAtMillis
                )
            }
        }

    fun observeMessages(conversationId: String): Flow<List<ChatMessage>> =
        dao.observeMessages(conversationId).map { list ->
            list.map {
                ChatMessage(
                    id = it.id,
                    conversationId = it.conversationId,
                    role = MessageRole.fromString(it.role),
                    content = it.content,
                    attachmentNames = it.attachmentNamesCsv.split(GF_LIST_SEPARATOR).filter { s -> s.isNotBlank() },
                    attachmentUris = it.attachmentUrisCsv.split(GF_LIST_SEPARATOR).filter { s -> s.isNotBlank() },
                    modelName = it.modelName,
                    createdAtMillis = it.createdAtMillis
                )
            }
        }

    suspend fun createConversation(conversation: Conversation) {
        dao.upsertConversation(
            GfConversationEntity(
                id = conversation.id,
                title = conversation.title.take(120),
                lastMessagePreview = conversation.lastMessagePreview.take(280),
                createdAtMillis = conversation.createdAtMillis,
                updatedAtMillis = conversation.updatedAtMillis
            )
        )
    }

    suspend fun updateConversationPreview(conversationId: String, preview: String) {
        dao.updateConversationPreview(
            conversationId = conversationId,
            preview = preview.replace("\n", " ").trim().take(280),
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun renameConversation(conversationId: String, title: String) {
        dao.updateConversationTitle(
            conversationId = conversationId,
            title = title.trim().take(120).ifBlank { "Sweet Chat" },
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun saveMessage(message: ChatMessage) {
        dao.upsertMessage(
            GfMessageEntity(
                id = message.id,
                conversationId = message.conversationId,
                role = message.role.value,
                content = message.content,
                attachmentNamesCsv = message.attachmentNames.joinToString(GF_LIST_SEPARATOR),
                attachmentUrisCsv = message.attachmentUris.joinToString(GF_LIST_SEPARATOR),
                modelName = message.modelName,
                createdAtMillis = message.createdAtMillis
            )
        )
    }

    suspend fun deleteMessage(messageId: String) {
        dao.deleteMessage(messageId)
    }

    suspend fun deleteConversation(conversationId: String) {
        dao.deleteConversation(conversationId)
    }

    suspend fun deleteAll() {
        dao.deleteAllConversations()
    }
}
