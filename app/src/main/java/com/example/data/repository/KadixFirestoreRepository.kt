package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.extractFirestoreMessage
import com.example.core.handleFirestoreError
import com.example.data.model.AiMemory
import com.example.data.model.ChatMessage
import com.example.data.model.ChatSession
import com.example.data.model.MemoryCategory
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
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

class KadixFirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUid: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to access cloud storage.")
        if (expectedUid != null) {
            check(uid == expectedUid) { "Active user changed; refusing cross-user access." }
        }
        return uid
    }

    suspend fun ensureUserProfile(
        userId: String,
        displayName: String,
        email: String?,
        photoUrl: String?,
        preferredLanguage: String,
        responseStyle: String,
        memoryConsentEnabled: Boolean
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            val safeName = displayName.trim().ifBlank { "KADIX User" }.take(100)
            val safeEmail = email?.trim()?.takeIf { it.isNotBlank() }?.take(200)
            val safePhoto = photoUrl?.trim()?.takeIf { it.isNotBlank() }?.take(500)

            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "photoUrl" to safePhoto,
                    "preferredLanguage" to sanitizeLanguage(preferredLanguage),
                    "responseStyle" to sanitizeStyle(responseStyle),
                    "memoryConsentEnabled" to memoryConsentEnabled,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to safeName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeEmail != null) updates["email"] = safeEmail
                if (safePhoto != null) updates["photoUrl"] = safePhoto
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(Exception(extractFirestoreMessage(e, "Failed to sync user profile."), e))
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    suspend fun updateCloudPreferences(
        userId: String,
        preferredLanguage: String,
        responseStyle: String,
        memoryConsentEnabled: Boolean
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            db.collection("users").document(uid).update(
                mapOf(
                    "preferredLanguage" to sanitizeLanguage(preferredLanguage),
                    "responseStyle" to sanitizeStyle(responseStyle),
                    "memoryConsentEnabled" to memoryConsentEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(Exception(extractFirestoreMessage(e, "Failed to update preferences."), e))
        }
    }

    fun observeChats(userId: String): Flow<List<ChatSession>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/chats"
        emitAll(
            db.collection("users").document(uid).collection("chats")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatSession::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeMessages(userId: String, chatId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId(userId)
        require(chatId.isNotBlank()) { "Chat ID must not be blank" }
        val path = "users/$uid/chats/$chatId/messages"
        emitAll(
            db.collection("users").document(uid)
                .collection("chats").document(chatId)
                .collection("messages")
                .orderBy("sequenceNumber", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun saveTurnStart(
        userId: String,
        existingChatId: String?,
        userText: String,
        hasImageAttachment: Boolean,
        attachmentLabel: String?,
        nextSequenceNumber: Long
    ): Result<TurnIds> {
        val uid = try {
            requireUserId(userId)
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val chatsCol = db.collection("users").document(uid).collection("chats")
        val chatRef = if (existingChatId.isNullOrBlank()) chatsCol.document() else chatsCol.document(existingChatId)
        val chatId = chatRef.id
        val messagesCol = chatRef.collection("messages")
        val userMsgRef = messagesCol.document()
        val modelMsgRef = messagesCol.document()

        return try {
            val safeUserText = userText.trim().take(32000)
            val derivedTitle = safeUserText.ifBlank {
                attachmentLabel ?: "Image Analysis"
            }.lineSequence().firstOrNull().orEmpty().take(72).ifBlank { "New Conversation" }
            val preview = safeUserText.ifBlank { attachmentLabel ?: "Image attachment" }.take(300)

            val batch = db.batch()
            if (existingChatId.isNullOrBlank()) {
                val chatPayload = mapOf(
                    "userId" to uid,
                    "title" to derivedTitle,
                    "lastMessagePreview" to preview,
                    "messageCount" to 2L,
                    "pinned" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(chatRef, chatPayload)
            } else {
                batch.update(
                    chatRef,
                    mapOf(
                        "lastMessagePreview" to preview,
                        "messageCount" to FieldValue.increment(2L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val userMsgPayload = mapOf(
                "userId" to uid,
                "chatId" to chatId,
                "role" to "user",
                "text" to safeUserText,
                "hasImageAttachment" to hasImageAttachment,
                "attachmentLabel" to attachmentLabel?.take(120),
                "sequenceNumber" to nextSequenceNumber,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            val modelMsgPayload = mapOf(
                "userId" to uid,
                "chatId" to chatId,
                "role" to "model",
                "text" to "",
                "hasImageAttachment" to false,
                "sequenceNumber" to (nextSequenceNumber + 1L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            batch.set(userMsgRef, userMsgPayload)
            batch.set(modelMsgRef, modelMsgPayload)
            batch.commit().await()

            Result.success(TurnIds(chatId = chatId, userMessageId = userMsgRef.id, modelMessageId = modelMsgRef.id))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/chats/$chatId")
            Result.failure(Exception(extractFirestoreMessage(e, "Failed to save message."), e))
        }
    }

    suspend fun finalizeModelMessage(
        userId: String,
        chatId: String,
        modelMessageId: String,
        text: String,
        errorMessage: String? = null
    ): Result<Unit> {
        val path = "users/$userId/chats/$chatId/messages/$modelMessageId"
        return try {
            val uid = requireUserId(userId)
            val chatRef = db.collection("users").document(uid).collection("chats").document(chatId)
            val msgRef = chatRef.collection("messages").document(modelMessageId)

            val safeText = text.take(32000)
            val safeError = errorMessage?.take(500)
            val preview = (safeText.ifBlank { safeError ?: "Response updated" }).take(300)

            val batch = db.batch()
            val msgUpdates = mutableMapOf<String, Any>(
                "text" to safeText,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (safeError != null) {
                msgUpdates["errorMessage"] = safeError
            }
            batch.update(msgRef, msgUpdates)
            batch.update(
                chatRef,
                mapOf(
                    "lastMessagePreview" to preview,
                    "messageCount" to FieldValue.increment(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(Exception(extractFirestoreMessage(e, "Failed to save AI reply."), e))
        }
    }

    suspend fun renameChat(userId: String, chatId: String, newTitle: String): Result<Unit> {
        val path = "users/$userId/chats/$chatId"
        return try {
            val uid = requireUserId(userId)
            val trimmed = newTitle.trim().take(120)
            require(trimmed.isNotEmpty()) { "Conversation title cannot be empty." }
            db.collection("users").document(uid).collection("chats").document(chatId)
                .update(
                    mapOf(
                        "title" to trimmed,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(Exception(extractFirestoreMessage(e, "Failed to rename conversation."), e))
        }
    }

    suspend fun togglePinChat(userId: String, chatId: String, pinned: Boolean): Result<Unit> {
        val path = "users/$userId/chats/$chatId"
        return try {
            val uid = requireUserId(userId)
            db.collection("users").document(uid).collection("chats").document(chatId)
                .update(
                    mapOf(
                        "pinned" to pinned,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(Exception(extractFirestoreMessage(e, "Failed to update conversation."), e))
        }
    }

    suspend fun deleteChat(userId: String, chatId: String): Result<Unit> {
        val path = "users/$userId/chats/$chatId"
        return try {
            val uid = requireUserId(userId)
            val chatRef = db.collection("users").document(uid).collection("chats").document(chatId)
            val msgSnapshots = chatRef.collection("messages").get().await()
            val docs = msgSnapshots.documents
            docs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            chatRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(Exception(extractFirestoreMessage(e, "Failed to delete conversation."), e))
        }
    }

    suspend fun clearAllChats(userId: String): Result<Unit> {
        val path = "users/$userId/chats"
        return try {
            val uid = requireUserId(userId)
            val chats = db.collection("users").document(uid).collection("chats").get().await()
            for (chatDoc in chats.documents) {
                val msgs = chatDoc.reference.collection("messages").get().await()
                msgs.documents.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
                chatDoc.reference.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(Exception(extractFirestoreMessage(e, "Failed to clear chat history."), e))
        }
    }

    fun observeMemories(userId: String): Flow<List<AiMemory>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/memories"
        emitAll(
            db.collection("users").document(uid).collection("memories")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AiMemory::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun addMemory(
        userId: String,
        title: String,
        content: String,
        category: MemoryCategory
    ): Result<String> {
        val uid = try {
            requireUserId(userId)
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "users/$uid/memories"
        return try {
            val safeTitle = title.trim().take(100)
            val safeContent = content.trim().take(1000)
            require(safeTitle.isNotEmpty()) { "Memory title is required." }
            require(safeContent.isNotEmpty()) { "Memory details are required." }

            val docRef = db.collection("users").document(uid).collection("memories").document()
            val payload = mapOf(
                "userId" to uid,
                "title" to safeTitle,
                "content" to safeContent,
                "category" to category.code,
                "enabled" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(Exception(extractFirestoreMessage(e, "Failed to save memory."), e))
        }
    }

    suspend fun updateMemory(
        userId: String,
        memoryId: String,
        title: String,
        content: String,
        category: MemoryCategory,
        enabled: Boolean
    ): Result<Unit> {
        val path = "users/$userId/memories/$memoryId"
        return try {
            val uid = requireUserId(userId)
            require(memoryId.isNotBlank()) { "Memory ID cannot be blank." }
            val safeTitle = title.trim().take(100)
            val safeContent = content.trim().take(1000)
            require(safeTitle.isNotEmpty()) { "Memory title is required." }
            require(safeContent.isNotEmpty()) { "Memory details are required." }

            db.collection("users").document(uid).collection("memories").document(memoryId)
                .update(
                    mapOf(
                        "title" to safeTitle,
                        "content" to safeContent,
                        "category" to category.code,
                        "enabled" to enabled,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(Exception(extractFirestoreMessage(e, "Failed to update memory."), e))
        }
    }

    suspend fun deleteMemory(userId: String, memoryId: String): Result<Unit> {
        val path = "users/$userId/memories/$memoryId"
        return try {
            val uid = requireUserId(userId)
            db.collection("users").document(uid).collection("memories").document(memoryId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(Exception(extractFirestoreMessage(e, "Failed to delete memory."), e))
        }
    }

    suspend fun clearAllMemories(userId: String): Result<Unit> {
        val path = "users/$userId/memories"
        return try {
            val uid = requireUserId(userId)
            val snapshots = db.collection("users").document(uid).collection("memories").get().await()
            snapshots.documents.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(Exception(extractFirestoreMessage(e, "Failed to clear memories."), e))
        }
    }

    private fun handleFlowError(
        error: Throwable,
        operationType: OperationType,
        path: String,
        uid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }

    private fun sanitizeLanguage(value: String): String =
        if (value in setOf("auto", "en", "bn")) value else "auto"

    private fun sanitizeStyle(value: String): String =
        if (value in setOf("balanced", "concise", "detailed")) value else "balanced"
}

data class TurnIds(
    val chatId: String,
    val userMessageId: String,
    val modelMessageId: String
)
