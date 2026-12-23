package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "guest_conversations",
    indices = [Index(value = ["guestSessionId", "updatedAtMillis"])]
)
data class GuestConversationEntity(
    @PrimaryKey val id: String,
    val guestSessionId: String,
    val title: String,
    val lastMessagePreview: String = "",
    val pinned: Boolean = false,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Entity(
    tableName = "guest_messages",
    foreignKeys = [
        ForeignKey(
            entity = GuestConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["conversationId", "createdAtMillis"])]
)
data class GuestMessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val role: String,
    val content: String,
    val attachmentNamesCsv: String = "",
    val attachmentUrisCsv: String = "",
    val modelName: String? = null,
    val createdAtMillis: Long
)
