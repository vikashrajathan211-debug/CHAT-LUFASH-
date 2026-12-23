package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.model.AppSettings
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.FirestoreChatMessage
import com.example.data.model.FirestoreConversation
import com.example.data.model.FirestoreUserProfile
import com.example.data.model.MessageRole
import com.example.data.model.ThemeMode
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreChatRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing cloud storage.")
        }
        return uid
    }

    private fun sanitizeId(rawId: String): String {
        val cleaned = rawId.replace(Regex("[^a-zA-Z0-9_\\-]"), "").take(120)
        require(cleaned.isNotBlank()) { "Document ID must not be blank." }
        return cleaned
    }

    suspend fun upsertUserProfile(
        displayName: String,
        email: String?,
        settings: AppSettings
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        val docPath = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            val safeName = displayName.trim().take(120).ifBlank { "Chat Lufash User" }
            val safeLang = settings.language.trim().take(40).ifBlank { "English" }
            if (existing.exists()) {
                val updates = mutableMapOf<String, Any?>(
                    "displayName" to safeName,
                    "email" to email?.take(200),
                    "personalization" to settings.personalization.take(2000).ifBlank { null },
                    "language" to safeLang,
                    "themeMode" to settings.themeMode.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updates).await()
            } else {
                val payload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to email?.take(200),
                    "personalization" to settings.personalization.take(2000).ifBlank { null },
                    "language" to safeLang,
                    "themeMode" to settings.themeMode.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun fetchUserProfile(): Result<FirestoreUserProfile?> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        val docPath = "users/$uid"
        return try {
            val snap = db.collection("users").document(uid).get().await()
            Result.success(
                snap.toObject(FirestoreUserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    fun observeConversations(expectedUid: String): Flow<List<Conversation>> = flow {
        if (expectedUid.isBlank() || auth.currentUser?.uid != expectedUid) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$expectedUid/conversations"
        emitAll(
            db.collection("users").document(expectedUid).collection("conversations")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreConversation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { dto ->
                        Conversation(
                            id = dto.id,
                            title = dto.title,
                            lastMessagePreview = dto.lastMessagePreview.orEmpty(),
                            pinned = dto.pinned,
                            guestMigrated = dto.guestMigrated,
                            createdAtMillis = dto.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                            updatedAtMillis = dto.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                        )
                    }.sortedWith(compareByDescending<Conversation> { it.pinned }.thenByDescending { it.updatedAtMillis })
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == expectedUid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMessages(expectedUid: String, conversationId: String): Flow<List<ChatMessage>> = flow {
        if (expectedUid.isBlank() || conversationId.isBlank() || auth.currentUser?.uid != expectedUid) {
            emit(emptyList())
            return@flow
        }
        val safeConvId = sanitizeId(conversationId)
        val path = "users/$expectedUid/conversations/$safeConvId/messages"
        emitAll(
            db.collection("users").document(expectedUid)
                .collection("conversations").document(safeConvId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { dto ->
                        ChatMessage(
                            id = dto.id,
                            conversationId = dto.conversationId,
                            role = MessageRole.fromString(dto.role),
                            content = dto.content,
                            attachmentNames = dto.attachmentNames,
                            modelName = dto.modelName,
                            createdAtMillis = dto.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                        )
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == expectedUid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createConversation(
        conversation: Conversation,
        guestMigrated: Boolean = false
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/conversations/${conversation.id}"
        return try {
            val uid = requireUserId()
            val convId = sanitizeId(conversation.id)
            val docRef = db.collection("users").document(uid)
                .collection("conversations").document(convId)
            docPath = docRef.path
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "title" to conversation.title.trim().take(160).ifBlank { "New Chat" },
                "lastMessagePreview" to conversation.lastMessagePreview.trim().take(300).ifBlank { null },
                "pinned" to conversation.pinned,
                "guestMigrated" to guestMigrated,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun renameConversation(conversationId: String, newTitle: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            val convId = sanitizeId(conversationId)
            val docRef = db.collection("users").document(uid)
                .collection("conversations").document(convId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "title" to newTitle.trim().take(160).ifBlank { "New Chat" },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setConversationPinned(conversationId: String, pinned: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            val convId = sanitizeId(conversationId)
            val docRef = db.collection("users").document(uid)
                .collection("conversations").document(convId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "pinned" to pinned,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateConversationPreview(conversationId: String, preview: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            val convId = sanitizeId(conversationId)
            val docRef = db.collection("users").document(uid)
                .collection("conversations").document(convId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "lastMessagePreview" to preview.replace("\n", " ").trim().take(280),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveMessage(message: ChatMessage): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/conversations/${message.conversationId}/messages/${message.id}"
        return try {
            val uid = requireUserId()
            val convId = sanitizeId(message.conversationId)
            val msgId = sanitizeId(message.id)
            val docRef = db.collection("users").document(uid)
                .collection("conversations").document(convId)
                .collection("messages").document(msgId)
            docPath = docRef.path
            val safeAttachments = message.attachmentNames.take(10).map { it.take(200) }
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "conversationId" to convId,
                "role" to message.role.value,
                "content" to message.content.take(119000),
                "attachmentNames" to safeAttachments,
                "modelName" to message.modelName?.take(100),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateMessageContent(
        conversationId: String,
        messageId: String,
        content: String,
        modelName: String?
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/conversations/$conversationId/messages/$messageId"
        return try {
            val uid = requireUserId()
            val convId = sanitizeId(conversationId)
            val msgId = sanitizeId(messageId)
            val docRef = db.collection("users").document(uid)
                .collection("conversations").document(convId)
                .collection("messages").document(msgId)
            docPath = docRef.path
            val updates = mutableMapOf<String, Any?>(
                "content" to content.take(119000),
                "modelName" to modelName?.take(100)
            ).filterValues { it != null }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(conversationId: String, messageId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/conversations/$conversationId/messages/$messageId"
        return try {
            val uid = requireUserId()
            val convId = sanitizeId(conversationId)
            val msgId = sanitizeId(messageId)
            val docRef = db.collection("users").document(uid)
                .collection("conversations").document(convId)
                .collection("messages").document(msgId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(conversationId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            val convId = sanitizeId(conversationId)
            val convRef = db.collection("users").document(uid)
                .collection("conversations").document(convId)
            docPath = convRef.path
            // Delete messages subcollection first
            val msgs = convRef.collection("messages").get().await()
            msgs.documents.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            convRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAllConversations(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val convs = db.collection("users").document(uid).collection("conversations").get().await()
            for (conv in convs.documents) {
                deleteConversation(conv.id)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid/conversations")
            Result.failure(e)
        }
    }

    suspend fun migrateGuestConversations(
        items: List<Pair<Conversation, List<ChatMessage>>>
    ): Result<Int> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            var migratedCount = 0
            for ((conversation, messages) in items) {
                val convResult = createConversation(conversation, guestMigrated = true)
                if (convResult.isFailure) {
                    return Result.failure(convResult.exceptionOrNull() ?: IllegalStateException("Migration failed"))
                }
                for (msg in messages) {
                    val msgResult = saveMessage(msg.copy(conversationId = conversation.id))
                    if (msgResult.isFailure) {
                        return Result.failure(msgResult.exceptionOrNull() ?: IllegalStateException("Message migration failed"))
                    }
                }
                migratedCount++
            }
            Result.success(migratedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/conversations")
            Result.failure(e)
        }
    }
}
