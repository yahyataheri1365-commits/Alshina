package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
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

class ShinaRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("برای دسترسی به داده‌ها ابتدا با حساب Google وارد شوید.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private fun handleStreamError(error: Throwable, op: OperationType, path: String, uid: String): Nothing {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError == null && error is CancellationException) throw error
        val target = fsError ?: (error as? Exception)
        if (target != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(target, op, path)
        }
        throw error
    }

    // --- Profile ---
    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            userDoc(userId).snapshots()
                .map { snap ->
                    snap.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { handleStreamError(it, OperationType.GET, path, userId) }
        )
    }

    suspend fun ensureUserProfile(
        displayName: String,
        email: String?,
        photoUrl: String?
    ): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            path = ref.path
            val snap = ref.get().await()
            if (!snap.exists()) {
                val safeName = displayName.trim().ifBlank { "کاربر شینا" }.take(100)
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to safeName,
                    "preferredModel" to ShinaModelChoice.AUTO.name,
                    "memoryEnabled" to true,
                    "voiceSpeed" to 1.0,
                    "voicePitch" to 1.0,
                    "darkMode" to DarkModeChoice.DARK.name,
                    "wakeWordEnabled" to false,
                    "totalMessages" to 0L,
                    "totalTokensEstimate" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!email.isNullOrBlank()) payload["email"] = email.take(150)
                if (!photoUrl.isNullOrBlank()) payload["photoUrl"] = photoUrl.take(500)
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfilePreferences(
        preferredModel: String? = null,
        memoryEnabled: Boolean? = null,
        voiceSpeed: Double? = null,
        voicePitch: Double? = null,
        darkMode: String? = null,
        wakeWordEnabled: Boolean? = null,
        displayName: String? = null
    ): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            path = ref.path
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            preferredModel?.let { updates["preferredModel"] = it }
            memoryEnabled?.let { updates["memoryEnabled"] = it }
            voiceSpeed?.let { updates["voiceSpeed"] = it.coerceIn(0.5, 2.0) }
            voicePitch?.let { updates["voicePitch"] = it.coerceIn(0.5, 2.0) }
            darkMode?.let { updates["darkMode"] = it }
            wakeWordEnabled?.let { updates["wakeWordEnabled"] = it }
            displayName?.trim()?.takeIf { it.isNotEmpty() }?.let { updates["displayName"] = it.take(100) }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun incrementUsageCounters(messagesDelta: Long, tokensDelta: Long): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            path = ref.path
            ref.update(
                mapOf(
                    "totalMessages" to FieldValue.increment(messagesDelta.coerceAtLeast(0L)),
                    "totalTokensEstimate" to FieldValue.increment(tokensDelta.coerceAtLeast(0L)),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Conversations & Messages ---
    fun observeConversations(userId: String): Flow<List<Conversation>> = flow {
        val path = "users/$userId/conversations"
        emitAll(
            userDoc(userId).collection("conversations")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        Conversation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { handleStreamError(it, OperationType.LIST, path, userId) }
        )
    }

    fun observeMessages(userId: String, conversationId: String): Flow<List<ChatMessage>> = flow {
        val path = "users/$userId/conversations/$conversationId/messages"
        emitAll(
            userDoc(userId).collection("conversations")
                .document(conversationId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { handleStreamError(it, OperationType.LIST, path, userId) }
        )
    }

    suspend fun createConversation(title: String, modelUsed: String): Result<String> {
        var path = "users/unknown/conversations"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("conversations").document()
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "title" to title.trim().ifBlank { "گفتگوی جدید" }.take(120),
                "modelUsed" to modelUsed.take(60),
                "messageCount" to 0L,
                "lastMessagePreview" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun addMessage(
        conversationId: String,
        role: String,
        content: String,
        modelId: String,
        tokensEstimate: Long,
        voiceInput: Boolean,
        updateTitleIfFirst: String? = null
    ): Result<String> {
        var path = "users/unknown/conversations/$conversationId/messages"
        return try {
            val uid = requireUserId()
            val convRef = userDoc(uid).collection("conversations").document(conversationId)
            val msgRef = convRef.collection("messages").document()
            path = msgRef.path
            val safeContent = content.trim().ifBlank { " " }.take(32000)
            val msgPayload = mapOf(
                "userId" to uid,
                "role" to role,
                "content" to safeContent,
                "modelId" to modelId.take(60),
                "tokensEstimate" to tokensEstimate.coerceAtLeast(0L),
                "voiceInput" to voiceInput,
                "createdAt" to FieldValue.serverTimestamp()
            )
            msgRef.set(msgPayload).await()

            val convUpdate = mutableMapOf<String, Any>(
                "messageCount" to FieldValue.increment(1L),
                "lastMessagePreview" to safeContent.replace("\n", " ").take(240),
                "modelUsed" to modelId.take(60),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!updateTitleIfFirst.isNullOrBlank()) {
                convUpdate["title"] = updateTitleIfFirst.trim().replace("\n", " ").take(80)
            }
            convRef.update(convUpdate).await()
            Result.success(msgRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(conversationId: String): Result<Unit> {
        var path = "users/unknown/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            val convRef = userDoc(uid).collection("conversations").document(conversationId)
            path = convRef.path
            val msgs = convRef.collection("messages").get().await()
            for (doc in msgs.documents) {
                doc.reference.delete().await()
            }
            convRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Memories ---
    fun observeMemories(userId: String): Flow<List<MemoryItem>> = flow {
        val path = "users/$userId/memories"
        emitAll(
            userDoc(userId).collection("memories")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        MemoryItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { handleStreamError(it, OperationType.LIST, path, userId) }
        )
    }

    suspend fun addMemory(
        category: MemoryCategory,
        keyTitle: String,
        content: String,
        pinned: Boolean = false
    ): Result<String> {
        var path = "users/unknown/memories"
        return try {
            val uid = requireUserId()
            val safeTitle = keyTitle.trim().take(120)
            val safeContent = content.trim().take(2000)
            require(safeTitle.isNotEmpty() && safeContent.isNotEmpty()) {
                "عنوان و متن حافظه نمی‌تواند خالی باشد."
            }
            val ref = userDoc(uid).collection("memories").document()
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "category" to category.name,
                "keyTitle" to safeTitle,
                "content" to safeContent,
                "pinned" to pinned,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMemory(
        memoryId: String,
        category: MemoryCategory,
        keyTitle: String,
        content: String,
        pinned: Boolean
    ): Result<Unit> {
        var path = "users/unknown/memories/$memoryId"
        return try {
            val uid = requireUserId()
            val safeTitle = keyTitle.trim().take(120)
            val safeContent = content.trim().take(2000)
            require(memoryId.isNotBlank() && safeTitle.isNotEmpty() && safeContent.isNotEmpty()) {
                "اطلاعات حافظه نامعتبر است."
            }
            val ref = userDoc(uid).collection("memories").document(memoryId)
            path = ref.path
            ref.update(
                mapOf(
                    "category" to category.name,
                    "keyTitle" to safeTitle,
                    "content" to safeContent,
                    "pinned" to pinned,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMemory(memoryId: String): Result<Unit> {
        var path = "users/unknown/memories/$memoryId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("memories").document(memoryId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Agent Tasks ---
    fun observeAgentTasks(userId: String): Flow<List<AgentTask>> = flow {
        val path = "users/$userId/agentTasks"
        emitAll(
            userDoc(userId).collection("agentTasks")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        AgentTask::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { handleStreamError(it, OperationType.LIST, path, userId) }
        )
    }

    suspend fun createAgentTask(
        goal: String,
        status: AgentTaskStatus,
        summary: String,
        steps: List<AgentStep>
    ): Result<String> {
        var path = "users/unknown/agentTasks"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("agentTasks").document()
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "goal" to goal.trim().take(1000).ifBlank { "وظیفه جدید" },
                "status" to status.name,
                "summary" to summary.take(4000),
                "steps" to steps.take(20).map { it.toMap() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateAgentTask(
        taskId: String,
        status: AgentTaskStatus,
        summary: String,
        steps: List<AgentStep>
    ): Result<Unit> {
        var path = "users/unknown/agentTasks/$taskId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("agentTasks").document(taskId)
            path = ref.path
            ref.update(
                mapOf(
                    "status" to status.name,
                    "summary" to summary.take(4000),
                    "steps" to steps.take(20).map { it.toMap() },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAgentTask(taskId: String): Result<Unit> {
        var path = "users/unknown/agentTasks/$taskId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("agentTasks").document(taskId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Code Projects ---
    fun observeCodeProjects(userId: String): Flow<List<CodeProject>> = flow {
        val path = "users/$userId/codeProjects"
        emitAll(
            userDoc(userId).collection("codeProjects")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        CodeProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { handleStreamError(it, OperationType.LIST, path, userId) }
        )
    }

    suspend fun saveCodeProject(
        existingId: String?,
        name: String,
        language: CodeLanguage,
        description: String,
        fileName: String,
        codeContent: String,
        explanation: String,
        version: Long
    ): Result<String> {
        var path = "users/unknown/codeProjects"
        return try {
            val uid = requireUserId()
            val safeName = name.trim().ifBlank { "پروژه بدون نام" }.take(120)
            val safeFile = fileName.trim().ifBlank { language.defaultFile }.take(120)
            if (existingId.isNullOrBlank()) {
                val ref = userDoc(uid).collection("codeProjects").document()
                path = ref.path
                val payload = mapOf(
                    "userId" to uid,
                    "name" to safeName,
                    "language" to language.name,
                    "description" to description.take(1000),
                    "fileName" to safeFile,
                    "codeContent" to codeContent.take(64000),
                    "explanation" to explanation.take(16000),
                    "version" to version.coerceAtLeast(1L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
                Result.success(ref.id)
            } else {
                val ref = userDoc(uid).collection("codeProjects").document(existingId)
                path = ref.path
                ref.update(
                    mapOf(
                        "name" to safeName,
                        "language" to language.name,
                        "description" to description.take(1000),
                        "fileName" to safeFile,
                        "codeContent" to codeContent.take(64000),
                        "explanation" to explanation.take(16000),
                        "version" to version.coerceAtLeast(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(existingId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCodeProject(projectId: String): Result<Unit> {
        var path = "users/unknown/codeProjects/$projectId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("codeProjects").document(projectId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Usage Telemetry Logs ---
    fun observeUsageLogs(userId: String): Flow<List<UsageLog>> = flow {
        val path = "users/$userId/usageLogs"
        emitAll(
            userDoc(userId).collection("usageLogs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(60)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        UsageLog::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { handleStreamError(it, OperationType.LIST, path, userId) }
        )
    }

    suspend fun logUsage(
        modelId: String,
        feature: String,
        inputTokens: Long,
        outputTokens: Long,
        latencyMs: Long,
        succeeded: Boolean
    ): Result<Unit> {
        var path = "users/unknown/usageLogs"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("usageLogs").document()
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "modelId" to modelId.take(60),
                    "feature" to feature,
                    "inputTokens" to inputTokens.coerceAtLeast(0L),
                    "outputTokens" to outputTokens.coerceAtLeast(0L),
                    "latencyMs" to latencyMs.coerceAtLeast(0L),
                    "succeeded" to succeeded,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Complete User Data Deletion (Privacy Compliance) ---
    suspend fun deleteAllUserData(): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            val uRef = userDoc(uid)
            path = uRef.path
            val convs = uRef.collection("conversations").get().await()
            for (conv in convs.documents) {
                val msgs = conv.reference.collection("messages").get().await()
                for (msg in msgs.documents) msg.reference.delete().await()
                conv.reference.delete().await()
            }
            for (col in listOf("memories", "agentTasks", "codeProjects", "usageLogs")) {
                val docs = uRef.collection(col).get().await()
                for (d in docs.documents) d.reference.delete().await()
            }
            uRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
