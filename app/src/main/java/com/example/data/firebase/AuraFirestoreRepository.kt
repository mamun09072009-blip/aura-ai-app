package com.example.data.firebase

import android.util.Log
import com.example.domain.model.AiPersona
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private const val TAG = "AuraFirestoreRepo"

class AuraFirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun validateId(id: String, label: String) {
        require(id.isNotBlank() && id.length <= 128 && id.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
            "$label must match ^[a-zA-Z0-9_-]{1,128}$"
        }
    }

    fun observeConversations(userId: String): Flow<List<ConversationRecord>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/conversations"
        emitAll(
            db.collection("users").document(userId).collection("conversations")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ConversationRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<ConversationRecord> { it.pinned }
                            .thenByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMessages(userId: String, conversationId: String): Flow<List<ChatMessageRecord>> = flow {
        if (userId.isBlank() || conversationId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/conversations/$conversationId/messages"
        emitAll(
            db.collection("users").document(userId)
                .collection("conversations").document(conversationId)
                .collection("messages")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatMessageRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMemories(userId: String): Flow<List<MemoryRecord>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/memories"
        emitAll(
            db.collection("users").document(userId).collection("memories")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MemoryRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun getMessagesSnapshot(userId: String, conversationId: String): List<ChatMessageRecord> {
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            validateId(conversationId, "conversationId")
            db.collection("users").document(userId)
                .collection("conversations").document(conversationId)
                .collection("messages")
                .get()
                .await()
                .toObjects(
                    ChatMessageRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                OperationType.LIST,
                "users/$userId/conversations/$conversationId/messages"
            )
            emptyList()
        }
    }

    suspend fun getMemoriesSnapshot(userId: String): List<MemoryRecord> {
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            db.collection("users").document(userId).collection("memories")
                .get()
                .await()
                .toObjects(
                    MemoryRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "users/$userId/memories")
            emptyList()
        }
    }

    suspend fun createConversation(
        userId: String,
        conversationId: String,
        title: String,
        persona: AiPersona,
        preview: String
    ): Result<Unit> {
        val docPath = "users/$userId/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            validateId(conversationId, "conversationId")
            val safeTitle = title.trim().ifEmpty { "New Chat" }.take(120)
            val safePreview = preview.trim().take(240)
            val payload = mapOf(
                "userId" to uid,
                "title" to safeTitle,
                "personaId" to persona.id,
                "lastMessagePreview" to safePreview,
                "pinned" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateConversationMeta(
        userId: String,
        conversationId: String,
        title: String,
        persona: AiPersona,
        preview: String
    ): Result<Unit> {
        val docPath = "users/$userId/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            validateId(conversationId, "conversationId")
            val safeTitle = title.trim().ifEmpty { "New Chat" }.take(120)
            val safePreview = preview.trim().take(240)
            db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
                .update(
                    mapOf(
                        "title" to safeTitle,
                        "personaId" to persona.id,
                        "lastMessagePreview" to safePreview,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setConversationPinned(
        userId: String,
        conversationId: String,
        pinned: Boolean
    ): Result<Unit> {
        val docPath = "users/$userId/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            validateId(conversationId, "conversationId")
            db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
                .update(
                    mapOf(
                        "pinned" to pinned,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(userId: String, conversationId: String): Result<Unit> {
        val docPath = "users/$userId/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            validateId(conversationId, "conversationId")
            val convRef = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
            val msgSnapshots = convRef.collection("messages").get().await()
            for (doc in msgSnapshots.documents) {
                doc.reference.delete().await()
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

    suspend fun addMessage(
        userId: String,
        conversationId: String,
        messageId: String,
        role: String,
        content: String,
        persona: AiPersona,
        imageUri: String?
    ): Result<Unit> {
        val docPath = "users/$userId/conversations/$conversationId/messages/$messageId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            validateId(conversationId, "conversationId")
            validateId(messageId, "messageId")
            require(role == "user" || role == "assistant") { "Invalid role" }
            val safeContent = content.trim().take(50000)
            require(safeContent.isNotEmpty()) { "Message content must not be empty" }
            val cleanImageUri = imageUri?.trim()?.take(1000)?.takeIf { it.isNotEmpty() }

            val rawMap = mapOf(
                "userId" to uid,
                "conversationId" to conversationId,
                "role" to role,
                "content" to safeContent,
                "personaId" to persona.id,
                "hasImage" to (cleanImageUri != null),
                "imageUri" to cleanImageUri,
                "createdAt" to FieldValue.serverTimestamp()
            )
            @Suppress("UNCHECKED_CAST")
            val payload = rawMap.filterValues { it != null } as Map<String, Any>

            db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
                .collection("messages").document(messageId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(
        userId: String,
        conversationId: String,
        messageId: String
    ): Result<Unit> {
        val docPath = "users/$userId/conversations/$conversationId/messages/$messageId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            validateId(conversationId, "conversationId")
            validateId(messageId, "messageId")
            db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
                .collection("messages").document(messageId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addMemory(
        userId: String,
        memoryId: String,
        category: String,
        fact: String
    ): Result<Unit> {
        val docPath = "users/$userId/memories/$memoryId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            validateId(memoryId, "memoryId")
            val safeCategory = category.trim().ifEmpty { "Preference" }.take(40)
            val safeFact = fact.trim().take(500)
            require(safeFact.isNotEmpty()) { "Memory fact must not be empty" }
            val payload = mapOf(
                "userId" to uid,
                "category" to safeCategory,
                "fact" to safeFact,
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid)
                .collection("memories").document(memoryId)
                .set(payload)
                .await()
            Log.d(TAG, "Saved memory $memoryId")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMemory(userId: String, memoryId: String): Result<Unit> {
        val docPath = "users/$userId/memories/$memoryId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            validateId(memoryId, "memoryId")
            db.collection("users").document(uid)
                .collection("memories").document(memoryId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
